package com.vimaps.app.routing

import com.vimaps.app.data.LatLon
import com.vimaps.app.data.MetroLine
import com.vimaps.app.data.MetroNetwork
import java.util.PriorityQueue

enum class TravelMode(val label: String) { DRIVE("Drive"), METRO("Metro") }

enum class TripLegKind { WALK, AUTO, RIDE, CHANGE }

/** One part of a metro trip. Times are estimates (no live timetable). */
data class TripLeg(
    val kind: TripLegKind,
    val title: String,
    val detail: String,
    val from: LatLon,
    val to: LatLon,
    val distance: Double,
    val minutes: Double,
    /** Drawn on the map: the track through each station for rides, a straight line otherwise. */
    val path: List<LatLon>,
    val lineName: String? = null,
    val lineColour: String? = null,
    val stops: Int = 0,
)

data class MetroTrip(
    val legs: List<TripLeg>,
    val minutes: Double,
    val walkMeters: Double,
    val changes: Int,
    val summary: String,
) {
    val usesMetro get() = legs.any { it.kind == TripLegKind.RIDE }
}

/**
 * Door-to-door directions using Namma Metro: get to a station (walk, or auto/cab when it's
 * far), ride, change lines where needed, then get to the destination.
 *
 * Uses the station order from OpenStreetMap and typical speeds, not a live timetable, so all
 * times are approximate.
 */
class MetroRouter(private val net: MetroNetwork) {

    private data class Node(val line: Int, val stop: Int)

    /** A search state: a station on a line, and whether a train has been ridden yet. */
    private data class State(val node: Node, val rode: Boolean)

    private val lines: List<MetroLine> = net.lines.filter { it.stops.size >= 2 }

    /** How you reach or leave a station: walk up to [MAX_WALK_M], otherwise auto/cab. */
    private fun access(d: Double): Pair<TripLegKind, Double> {
        val walk = d * DETOUR / WALK_M_PER_MIN
        return if (d * DETOUR <= MAX_WALK_M) TripLegKind.WALK to walk
        else TripLegKind.AUTO to (d * DETOUR / AUTO_M_PER_MIN + AUTO_PICKUP_MIN)
    }

    fun plan(from: LatLon, fromName: String, to: LatLon, toName: String): MetroTrip? {
        if (lines.isEmpty()) return null
        val nodes = lines.flatMapIndexed { li, l -> l.stops.indices.map { Node(li, it) } }
        fun loc(n: Node) = lines[n.line].stops[n.stop].location

        val board = endpointCosts(from, nodes, ::loc)
        val alight = endpointCosts(to, nodes, ::loc)

        val cost = HashMap<State, Double>()
        val prev = HashMap<State, State?>()
        val queue = PriorityQueue<Pair<Double, State>>(compareBy { it.first })
        fun relax(st: State, c: Double, from: State?) {
            if (c < (cost[st] ?: Double.MAX_VALUE)) { cost[st] = c; prev[st] = from; queue += c to st }
        }
        // Board at any station you can reach: getting there plus half a typical wait.
        for ((n, c) in board) relax(State(n, false), c + WAIT_MIN, null)
        while (queue.isNotEmpty()) {
            val (c, s) = queue.poll()!!
            if (c > (cost[s] ?: Double.MAX_VALUE)) continue
            val n = s.node
            val line = lines[n.line]
            // Ride to the next or previous station.
            for (j in listOf(n.stop - 1, n.stop + 1)) {
                if (j !in line.stops.indices) continue
                relax(State(Node(n.line, j), true), c + rideMinutes(Geo.distance(line.stops[n.stop].location, line.stops[j].location)), s)
            }
            // Change lines at interchanges (same or nearby station), only after riding.
            if (!s.rode) continue
            for ((li, l) in lines.withIndex()) {
                if (li == n.line) continue
                for ((si, st) in l.stops.withIndex()) {
                    val d = Geo.distance(loc(n), st.location)
                    if (d > INTERCHANGE_M) continue
                    relax(State(Node(li, si), true), c + d * DETOUR / WALK_M_PER_MIN + CHANGE_MIN, s)
                }
            }
        }

        val end = alight.keys.mapNotNull { n -> cost[State(n, true)]?.let { State(n, true) to it + alight.getValue(n) } }
            .minByOrNull { it.second }
        val directWalk = Geo.distance(from, to) * DETOUR
        val total = end?.second ?: Double.MAX_VALUE
        if (end == null || directWalk <= MAX_WALK_M && directWalk / WALK_M_PER_MIN <= total) {
            if (directWalk > MAX_WALK_M) return null
            val leg = TripLeg(TripLegKind.WALK, "Walk to $toName", "It's quicker to walk than to take the metro.",
                from, to, directWalk, directWalk / WALK_M_PER_MIN, listOf(from, to))
            return MetroTrip(listOf(leg), leg.minutes, directWalk, 0, "Walk · ${Geo.formatDistance(directWalk)}")
        }

        // Walk back through the chain of stations.
        val chain = ArrayList<Node>()
        var cur: State? = end.first
        while (cur != null) { chain += cur.node; cur = prev[cur] }
        chain.reverse()
        return buildTrip(chain, from, fromName, to, toName, total)
    }

    /**
     * Stations you can start or finish at, with the minutes to get between them and [p]:
     * every station within walking distance, or, if none is, an auto/cab to the 3 nearest.
     */
    private fun endpointCosts(p: LatLon, nodes: List<Node>, loc: (Node) -> LatLon): Map<Node, Double> {
        val walkable = nodes.filter { Geo.distance(p, loc(it)) * DETOUR <= MAX_WALK_M }
        if (walkable.isNotEmpty()) return walkable.associateWith { access(Geo.distance(p, loc(it))).second }
        val nearestStations = nodes.map { loc(it) }.distinct().sortedBy { Geo.distance(p, it) }.take(3).toSet()
        return nodes.filter { loc(it) in nearestStations }.associateWith { access(Geo.distance(p, loc(it))).second }
    }

    private fun buildTrip(chain: List<Node>, from: LatLon, fromName: String, to: LatLon, toName: String, total: Double): MetroTrip {
        val legs = ArrayList<TripLeg>()
        fun st(n: Node) = lines[n.line].stops[n.stop]

        val first = st(chain.first())
        legs += accessLeg(from, first.location, "Go to ${first.name} metro station", fromName)

        var i = 0
        var changes = 0
        while (i < chain.size) {
            val line = lines[chain[i].line]
            var j = i
            while (j + 1 < chain.size && chain[j + 1].line == chain[i].line) j++
            val a = chain[i]; val b = chain[j]
            if (b.stop != a.stop) {
                val towards = if (b.stop > a.stop) line.stops.last().name else line.stops.first().name
                val range = if (b.stop > a.stop) a.stop..b.stop else a.stop downTo b.stop
                val path = range.map { line.stops[it].location }
                val dist = path.zipWithNext { p, q -> Geo.distance(p, q) }.sum()
                val n = kotlin.math.abs(b.stop - a.stop)
                legs += TripLeg(
                    TripLegKind.RIDE,
                    "${line.name} towards $towards",
                    "Board at ${st(a).name}. Ride $n stop${if (n > 1) "s" else ""} and get off at ${st(b).name}.",
                    st(a).location, st(b).location, dist, dist / METRO_M_PER_MIN + DWELL_MIN * n, path,
                    line.name, line.colour, n,
                )
            }
            if (j + 1 < chain.size) {
                val next = chain[j + 1]
                val nl = lines[next.line]
                changes++
                val walk = Geo.distance(st(b).location, st(next).location)
                legs += TripLeg(
                    TripLegKind.CHANGE,
                    "Change to the ${nl.name} at ${st(b).name}",
                    if (walk > 60) "Walk about ${Geo.formatDistance(walk * DETOUR)} to the ${nl.name} platform at ${st(next).name}."
                    else "Follow the signs to the ${nl.name} platforms.",
                    st(b).location, st(next).location, walk, walk * DETOUR / WALK_M_PER_MIN + CHANGE_MIN, listOf(st(b).location, st(next).location),
                    nl.name, nl.colour,
                )
            }
            i = j + 1
        }
        val last = st(chain.last())
        legs += accessLeg(last.location, to, "Go to $toName", "${last.name} station")

        val walkM = legs.filter { it.kind == TripLegKind.WALK }.sumOf { it.distance }
        val lineNames = legs.filter { it.kind == TripLegKind.RIDE }.mapNotNull { it.lineName }.distinct()
        val summary = buildString {
            append(lineNames.joinToString(" → "))
            append(" · ")
            append(if (changes == 0) "no change" else "$changes change${if (changes > 1) "s" else ""}")
            append(" · ${Geo.formatDistance(walkM)} walking")
        }
        return MetroTrip(legs, total, walkM, changes, summary)
    }

    private fun accessLeg(a: LatLon, b: LatLon, title: String, fromLabel: String): TripLeg {
        val d = Geo.distance(a, b)
        val (kind, min) = access(d)
        return if (kind == TripLegKind.WALK) {
            TripLeg(kind, title.replaceFirst("Go to", "Walk to"),
                "About ${Geo.formatDistance(d * DETOUR)} on foot from $fromLabel.", a, b, d * DETOUR, min, listOf(a, b))
        } else {
            TripLeg(kind, title.replaceFirst("Go to", "Take an auto or cab to"),
                "It's ${Geo.formatDistance(d * DETOUR)} from $fromLabel: too far to walk.", a, b, d * DETOUR, min, listOf(a, b))
        }
    }

    companion object {
        /** Namma Metro averages roughly 32 km/h including stops. */
        private const val METRO_M_PER_MIN = 32_000.0 / 60
        private const val DWELL_MIN = 0.5
        private const val WALK_M_PER_MIN = 4_800.0 / 60
        private const val AUTO_M_PER_MIN = 18_000.0 / 60
        private const val AUTO_PICKUP_MIN = 5.0
        private const val WAIT_MIN = 4.0
        private const val CHANGE_MIN = 6.0
        private const val MAX_WALK_M = 1_500.0
        private const val INTERCHANGE_M = 350.0
        /** Streets aren't straight: walking/driving distance ≈ 1.3 × straight line. */
        private const val DETOUR = 1.3

        private fun rideMinutes(d: Double) = d / METRO_M_PER_MIN + DWELL_MIN
    }
}
