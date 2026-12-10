package com.vimaps.app.routing

import com.vimaps.app.data.LatLon
import com.vimaps.app.data.MetroLine
import com.vimaps.app.data.MetroNetwork
import com.vimaps.app.data.TransitMode
import java.util.PriorityQueue
import kotlin.math.floor

enum class TravelMode(val label: String) { DRIVE("Drive"), WALK("Walk"), METRO("Metro") }

enum class TripLegKind { WALK, AUTO, RIDE, CHANGE }

/** One part of a public-transport trip. Times are estimates (no live timetable). */
data class TripLeg(
    val kind: TripLegKind,
    val title: String,
    val detail: String,
    val from: LatLon,
    val to: LatLon,
    val distance: Double,
    val minutes: Double,
    /** Drawn on the map: through each stop for rides, a straight line (or real path) otherwise. */
    val path: List<LatLon>,
    val lineName: String? = null,
    val lineColour: String? = null,
    val stops: Int = 0,
    /** Names of the stops along a ride, boarding stop first. */
    val stopNames: List<String> = emptyList(),
    val mode: TransitMode = TransitMode.METRO,
    /** True once the path follows real streets (walking/driving router). */
    val routed: Boolean = false,
    /** Timetabled departure and arrival for metro rides, seconds after midnight (IST). */
    val departAt: Int? = null,
    val arriveAt: Int? = null,
    /** Where each stop in [stopNames] is, for drawing the stations along a ride. */
    val stopLocations: List<LatLon> = emptyList(),
) {
    /** Where this leg ends, by name ("Walk to X" → "X"). */
    val toName: String get() = title.removePrefix("Walk to ").removePrefix("Take an auto or cab to ").removePrefix("Go to ")

    /** A walk long enough that an auto is worth offering, or a leg that already is an auto. */
    val autoWorthIt: Boolean get() = kind == TripLegKind.AUTO || (kind == TripLegKind.WALK && distance > AutoFare.OFFER_OVER_M)
}

/**
 * Bengaluru auto-rickshaw meter fare (Karnataka 2025 rates: ₹36 for the first 2 km, ₹18 a km
 * after). Apps and drivers often ask a bit more, so ViMaps shows a range up to about 30% above
 * the meter.
 */
object AutoFare {
    const val OFFER_OVER_M = 1_200.0
    fun meter(meters: Double): Int = (36 + 18 * ((meters / 1000.0) - 2).coerceAtLeast(0.0)).toInt()

    /** Night fare (10 pm – 5 am): one and a half times the meter. */
    fun isNight(hour: Int) = hour >= 22 || hour < 5

    fun range(meters: Double, hour: Int = java.time.LocalTime.now(java.time.ZoneId.of("Asia/Kolkata")).hour): Pair<Int, Int> {
        val m = meter(meters) * (if (isNight(hour)) 1.5 else 1.0)
        return roundTo10(m) to roundTo10(m * 1.3).coerceAtLeast(roundTo10(m) + 10)
    }
    private fun roundTo10(x: Number) = ((x.toDouble() + 5) / 10).toInt() * 10
    /**
     * Minutes by auto plus a few to get one: about 26 km/h on empty roads, slowed by [traffic]
     * (the hour's typical traffic and any jam spot on the way, see [LegTraffic]).
     */
    fun minutes(meters: Double, traffic: Double = LegTraffic.TYPICAL) = meters / FREE_M_PER_MIN * traffic + 4
    const val FREE_M_PER_MIN = 26_000.0 / 60
}

data class MetroTrip(
    val legs: List<TripLeg>,
    val minutes: Double,
    val walkMeters: Double,
    val changes: Int,
    val summary: String,
    /** Metro token fare in rupees (null if the trip has no metro ride). Buses not included. */
    val fare: Int? = null,
    val cardFare: Int? = null,
    val warnings: List<String> = emptyList(),
    val departMinute: Int? = null,
    /** True when metro rides use the published timetable rather than typical frequencies. */
    val timetabled: Boolean = false,
) {
    val usesMetro get() = legs.any { it.kind == TripLegKind.RIDE }
    val arriveMinute get() = departMinute?.let { it + minutes.toInt() }
}

/**
 * Door-to-door public transport directions: get to a station or stop (walk, or auto/cab when
 * none is walkable), ride metro and/or BMTC buses, change where needed, then the last stretch.
 *
 * Uses stop order from OpenStreetMap, typical speeds and BMRCL's published frequencies, not a
 * live timetable, so times are approximate.
 */
class MetroRouter(net: MetroNetwork, buses: List<MetroLine> = emptyList()) {

    private data class Node(val line: Int, val stop: Int)
    /** A search state: a stop on a line, and whether anything has been ridden yet. */
    private data class State(val node: Node, val rode: Boolean)

    private val lines: List<MetroLine> = (net.lines + buses).filter { it.stops.size >= 2 }
    private val nodes: List<Node> = lines.flatMapIndexed { li, l -> l.stops.indices.map { Node(li, it) } }
    private fun loc(n: Node) = lines[n.line].stops[n.stop].location
    private fun isBus(n: Node) = lines[n.line].mode == TransitMode.BUS

    /** Grid of stops (~330 m cells) for fast "what's nearby" lookups. */
    private val grid: Map<Long, List<Node>> = nodes.groupBy { cell(loc(it)) }

    private fun cell(p: LatLon) = cellKey(floor(p.lat / CELL).toLong(), floor(p.lon / CELL).toLong())
    private fun cellKey(a: Long, b: Long) = a * 1_000_003L + b

    private fun near(p: LatLon, radius: Double): List<Node> {
        val r = (radius / 330.0).toInt() + 1
        val a = floor(p.lat / CELL).toLong(); val b = floor(p.lon / CELL).toLong()
        val out = ArrayList<Node>()
        for (i in -r..r) for (j in -r..r) grid[cellKey(a + i, b + j)]?.forEach { if (Geo.distance(p, loc(it)) <= radius) out += it }
        return out
    }

    /** The departure time, for traffic on auto and bus legs (null: a typical daytime hour). */
    private var time: java.time.LocalDateTime? = null

    private fun access(a: LatLon, b: LatLon): Pair<TripLegKind, Double> {
        val d = Geo.distance(a, b)
        val walk = d * DETOUR / WALK_M_PER_MIN
        return if (d * DETOUR <= MAX_WALK_M) TripLegKind.WALK to walk
        else TripLegKind.AUTO to (d * DETOUR / AutoFare.FREE_M_PER_MIN * LegTraffic.factor(a, b, time) + AUTO_PICKUP_MIN)
    }

    /** Minutes to change lines at [n]: longer at the big interchanges (Majestic's two levels). */
    private fun changeMin(n: Node, m: Node): Double =
        if (isBus(n) || isBus(m)) CHANGE_MIN else MetroInfo.interchangeMinutes(lines[n.line].stops[n.stop].name)

    private fun waitAt(n: Node, clock: MetroInfo.Clock?): Double =
        if (isBus(n)) BUS_WAIT_MIN
        else clock?.let { MetroInfo.headway(lines[n.line].name, it) / 2 } ?: METRO_WAIT_MIN

    private fun rideMinutes(n: Node, a: LatLon, b: LatLon): Double {
        val d = Geo.distance(a, b)
        return if (isBus(n)) d * BUS_DETOUR / BUS_FREE_M_PER_MIN * LegTraffic.factor(a, b, time) + BUS_DWELL_MIN
        else d / METRO_M_PER_MIN + METRO_DWELL_MIN
    }

    /**
     * Best trip from [from] to [to], leaving at [departMillis] (for frequencies, last-train
     * warnings and arrival time; null = ignore the clock).
     */
    fun plan(from: LatLon, fromName: String, to: LatLon, toName: String, departMillis: Long? = null): MetroTrip? {
        if (lines.isEmpty()) return null
        val clock = departMillis?.let { MetroInfo.clock(it) }
        time = departMillis?.let { istTime(it) }
        val board = endpointCosts(from)
        val alight = endpointCosts(to)

        val cost = HashMap<State, Double>()
        val prev = HashMap<State, State?>()
        val queue = PriorityQueue<Pair<Double, State>>(compareBy { it.first })
        fun relax(st: State, c: Double, from: State?) {
            if (c < (cost[st] ?: Double.MAX_VALUE)) { cost[st] = c; prev[st] = from; queue += c to st }
        }
        for ((n, c) in board) relax(State(n, false), c + waitAt(n, clock), null)
        while (queue.isNotEmpty()) {
            val (c, s) = queue.poll()!!
            if (c > (cost[s] ?: Double.MAX_VALUE)) continue
            val n = s.node
            val line = lines[n.line]
            for (j in listOf(n.stop - 1, n.stop + 1)) {
                if (j !in line.stops.indices) continue
                // Bus relations run one way: only forward along the stop order.
                if (line.mode == TransitMode.BUS && j < n.stop) continue
                relax(State(Node(n.line, j), true), c + rideMinutes(n, line.stops[n.stop].location, line.stops[j].location), s)
            }
            if (!s.rode) continue
            // Change: metro↔metro at interchanges (up to 350 m), anything involving a bus within 250 m.
            for (m in near(loc(n), INTERCHANGE_M)) {
                if (m.line == n.line) continue
                val d = Geo.distance(loc(n), loc(m))
                if ((isBus(n) || isBus(m)) && d > BUS_CHANGE_M) continue
                relax(State(m, true), c + d * DETOUR / WALK_M_PER_MIN + changeMin(n, m) + waitAt(m, clock), s)
            }
        }

        val end = alight.keys.mapNotNull { n -> cost[State(n, true)]?.let { State(n, true) to it + alight.getValue(n) } }
            .minByOrNull { it.second }
        val directWalk = Geo.distance(from, to) * DETOUR
        val total = end?.second ?: Double.MAX_VALUE
        if (end == null || directWalk <= MAX_WALK_M && directWalk / WALK_M_PER_MIN <= total) {
            if (directWalk > MAX_WALK_M) return null
            val leg = TripLeg(TripLegKind.WALK, "Walk to $toName", "It's quicker to walk than to take the metro or a bus.",
                from, to, directWalk, directWalk / WALK_M_PER_MIN, listOf(from, to))
            return MetroTrip(listOf(leg), leg.minutes, directWalk, 0, "Walk · ${Geo.formatDistance(directWalk)}", departMinute = clock?.minuteOfDay)
        }

        val chain = ArrayList<Node>()
        var cur: State? = end.first
        while (cur != null) { chain += cur.node; cur = prev[cur] }
        chain.reverse()
        return buildTrip(chain, from, fromName, to, toName, total, clock)
    }

    /**
     * Stops you can start or finish at, with minutes to get between them and [p]: every stop
     * within walking distance, or, if none is, an auto/cab to the 3 nearest metro stations.
     */
    private fun endpointCosts(p: LatLon): Map<Node, Double> {
        val walkable = near(p, MAX_WALK_M / DETOUR)
        if (walkable.isNotEmpty()) return walkable.associateWith { access(p, loc(it)).second }
        val metro = nodes.filter { !isBus(it) }.ifEmpty { nodes }
        val nearest = metro.map { loc(it) }.distinct().sortedBy { Geo.distance(p, it) }.take(3).toSet()
        return metro.filter { loc(it) in nearest }.associateWith { access(p, loc(it)).second }
    }

    private fun buildTrip(chain: List<Node>, from: LatLon, fromName: String, to: LatLon, toName: String, total: Double, clock: MetroInfo.Clock?): MetroTrip {
        val legs = ArrayList<TripLeg>()
        fun st(n: Node) = lines[n.line].stops[n.stop]
        fun placeLabel(n: Node) = if (isBus(n)) "${st(n).name} bus stop" else "${st(n).name} metro station"

        // Getting into a metro station (stairs, ticket, security check) and out again takes time
        // the walk alone doesn't show.
        val entry = if (isBus(chain.first())) 0.0 else STATION_ENTRY_MIN
        val exit = if (isBus(chain.last())) 0.0 else STATION_EXIT_MIN
        legs += accessLeg(from, st(chain.first()).location, "Go to ${placeLabel(chain.first())}", fromName, entry,
            "Allow about ${STATION_ENTRY_MIN.toInt()} min to get through the entry and security check.")
        var i = 0
        var changes = 0
        var metroKm = 0.0
        var metroSegments = 0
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
                val bus = line.mode == TransitMode.BUS
                if (!bus) { metroKm += dist / 1000; metroSegments++ }
                legs += TripLeg(
                    TripLegKind.RIDE,
                    "${line.name} towards $towards",
                    if (bus) "Board at ${st(a).name}. Ride $n stop${if (n > 1) "s" else ""} and get off at ${st(b).name}. Check the route number on the bus."
                    else "Board at ${st(a).name}. Ride $n stop${if (n > 1) "s" else ""} and get off at ${st(b).name}.",
                    st(a).location, st(b).location, if (bus) dist * BUS_DETOUR else dist,
                    path.zipWithNext { p, q -> rideMinutes(a, p, q) }.sum(), path,
                    line.name, line.colour, n, range.map { line.stops[it].name }, line.mode,
                    stopLocations = path,
                )
            }
            if (j + 1 < chain.size) {
                val next = chain[j + 1]
                val nl = lines[next.line]
                changes++
                val walk = Geo.distance(st(b).location, st(next).location)
                val changeMinutes = changeMin(b, next)
                val title = if (nl.mode == TransitMode.BUS) "Change to ${nl.name} at ${st(next).name}" else "Change to the ${nl.name} at ${st(b).name}"
                legs += TripLeg(
                    TripLegKind.CHANGE, title,
                    when {
                        nl.mode == TransitMode.BUS -> "Walk about ${Geo.formatDistance(walk * DETOUR)} to the ${st(next).name} bus stop."
                        walk > 60 -> "Walk about ${Geo.formatDistance(walk * DETOUR)} to the ${nl.name} platform at ${st(next).name}."
                        changeMinutes > CHANGE_MIN -> "Follow the signs to the ${nl.name} platforms: a big interchange, allow about ${changeMinutes.toInt()} min."
                        else -> "Follow the signs to the ${nl.name} platforms."
                    },
                    st(b).location, st(next).location, walk, walk * DETOUR / WALK_M_PER_MIN + changeMinutes,
                    listOf(st(b).location, st(next).location), nl.name, nl.colour, mode = nl.mode,
                )
            }
            i = j + 1
        }
        val last = chain.last()
        legs += accessLeg(st(last).location, to, "Go to $toName", if (isBus(last)) "${st(last).name} bus stop" else "${st(last).name} station", exit,
            "Includes a minute or two to leave the station.")

        val walkM = legs.filter { it.kind == TripLegKind.WALK }.sumOf { it.distance }
        val lineNames = legs.filter { it.kind == TripLegKind.RIDE }.mapNotNull { it.lineName }
        val summary = buildString {
            append(lineNames.joinToString(" → "))
            append(" · ")
            append(if (changes == 0) "no change" else "$changes change${if (changes > 1) "s" else ""}")
            append(" · ${Geo.formatDistance(walkM)} walking")
        }
        // One metro ticket covers rides between metro lines (you don't exit at interchanges).
        val fare = if (metroSegments > 0) MetroInfo.fare(metroKm) else null
        val card = if (metroSegments > 0) MetroInfo.cardFare(metroKm) else null
        val warnings = ArrayList<String>()
        if (clock != null && metroSegments > 0) {
            val boardAt = clock.minuteOfDay + legs.first().minutes.toInt()
            val endRide = clock.minuteOfDay + legs.takeWhile { it !== legs.last() }.sumOf { it.minutes }.toInt()
            val first = if (clock.sunday) MetroInfo.FIRST_SUNDAY else MetroInfo.FIRST_WEEKDAY
            when {
                boardAt < first || boardAt >= MetroInfo.LAST + 30 ->
                    warnings += "Metro isn't running at this time. Trains run about ${MetroInfo.format(first)} – ${MetroInfo.format(MetroInfo.LAST)}${if (clock.sunday) " on Sundays" else ""}."
                endRide > MetroInfo.LAST - 10 ->
                    warnings += "Late trip: the last trains leave around ${MetroInfo.format(MetroInfo.LAST)}. You might miss a connection; check the BMRCL app."
            }
        }
        if (clock != null && metroSegments > 0) {
            val boardAt = clock.minuteOfDay + legs.first().minutes.toInt()
            MetroInfo.crowding(MetroInfo.Clock(boardAt % (24 * 60), clock.sunday))?.let { warnings += it }
        }
        if (legs.any { it.mode == TransitMode.BUS && it.kind == TripLegKind.RIDE }) {
            warnings += "Bus routes come from OpenStreetMap and may be incomplete or out of date. Confirm the route number at the stop."
        }
        return MetroTrip(legs, total + entry + exit, walkM, changes, summary, fare, card, warnings, clock?.minuteOfDay)
    }

    private fun accessLeg(a: LatLon, b: LatLon, title: String, fromLabel: String, stationMin: Double = 0.0, stationNote: String = ""): TripLeg {
        val d = Geo.distance(a, b)
        val (kind, min) = access(a, b)
        val note = if (stationMin > 0) " $stationNote" else ""
        return if (kind == TripLegKind.WALK) {
            TripLeg(kind, title.replaceFirst("Go to", "Walk to"),
                "About ${Geo.formatDistance(d * DETOUR)} on foot from $fromLabel.$note", a, b, d * DETOUR, min + stationMin, listOf(a, b))
        } else {
            TripLeg(kind, title.replaceFirst("Go to", "Take an auto or cab to"),
                "It's ${Geo.formatDistance(d * DETOUR)} from $fromLabel: too far to walk.$note", a, b, d * DETOUR, min + stationMin, listOf(a, b))
        }
    }

    companion object {
        /** Namma Metro averages roughly 32 km/h including stops. */
        private const val METRO_M_PER_MIN = 32_000.0 / 60
        private const val METRO_DWELL_MIN = 0.5
        private const val METRO_WAIT_MIN = 4.0
        /** BMTC buses on empty roads, about 20 km/h; about 14 km/h in typical daytime traffic. */
        private const val BUS_FREE_M_PER_MIN = 20_000.0 / 60
        private const val BUS_DWELL_MIN = 0.4
        private const val BUS_WAIT_MIN = 8.0
        private const val BUS_DETOUR = 1.2
        const val WALK_M_PER_MIN = 4_800.0 / 60
        private const val AUTO_PICKUP_MIN = 5.0
        const val CHANGE_MIN = 3.0
        /** Stairs/escalator, token or card gate and the security check at a metro entry. */
        const val STATION_ENTRY_MIN = 3.0
        const val STATION_EXIT_MIN = 1.5
        const val MAX_WALK_M = 1_500.0
        private const val INTERCHANGE_M = 350.0
        private const val BUS_CHANGE_M = 250.0
        /** Streets aren't straight: walking/driving distance ≈ 1.3 × straight line. */
        const val DETOUR = 1.3
        private const val CELL = 0.003
    }
}
