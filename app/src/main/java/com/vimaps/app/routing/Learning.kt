package com.vimaps.app.routing

import com.vimaps.app.data.LatLon
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDateTime

/**
 * Your own speeds, road by road. While you drive along a route, ViMaps notes how long each
 * stretch between two OpenStreetMap nodes really took, against the router's empty-road time for
 * it, separately for the morning rush, daytime, the evening rush and night. Once a stretch has
 * been driven twice in that part of the day, its time on future routes comes from your drives
 * instead of the city-wide traffic guess. Stays on the phone.
 */
class RoadSpeeds(private val file: File?) {
    enum class Bucket { MORNING, DAY, EVENING, NIGHT }

    private class Edge(val ratio: DoubleArray = DoubleArray(4), val count: IntArray = IntArray(4), var day: Long = 0)

    private val edges = HashMap<String, Edge>()

    init { load() }

    data class Sample(val travelled: Double, val ms: Long)

    val size: Int get() = edges.size

    /** Learns from driving [route] (positions along it over time, in [samples]) starting around [t]. */
    @Synchronized
    fun record(route: Route, samples: List<Sample>, t: LocalDateTime, save: Boolean = true, edgeSkip: Double = 100.0): Int {
        if (!usable(route) || samples.size < 2) return 0
        // Along-route distance only goes forward; drop the jitter.
        val s = ArrayList<Sample>()
        for (x in samples.sortedBy { it.ms }) if (s.isEmpty() || x.travelled > s.last().travelled) s += x
        if (s.size < 2 || s.last().travelled - s.first().travelled < 300) return 0
        val b = bucket(t).ordinal
        val cum = route.cumulative
        val today = t.toLocalDate().toEpochDay()
        var j = 0
        fun timeAt(d: Double): Double? {
            if (d < s.first().travelled || d > s.last().travelled) return null
            while (j + 1 < s.size && s[j + 1].travelled < d) j++
            val a = s[j]; val c = s.getOrNull(j + 1) ?: return a.ms.toDouble()
            // A long gap means a stop (fuel, tea, parking), not traffic: skip that bit.
            if (c.ms - a.ms > MAX_GAP_MS) return null
            val f = ((d - a.travelled) / (c.travelled - a.travelled)).coerceIn(0.0, 1.0)
            return a.ms + f * (c.ms - a.ms)
        }
        var learnt = 0
        for (i in 0 until route.geometry.size - 1) {
            val d0 = cum[i]; val d1 = cum[i + 1]
            // The first and last 100 m of a drive are getting going and parking.
            if (d0 < edgeSkip || d1 > route.distance - edgeSkip || d1 - d0 < 3) continue
            val osrm = route.edgeDurations[i]
            if (osrm < 0.3) continue
            val t0 = timeAt(d0) ?: continue
            val t1 = timeAt(d1) ?: continue
            val ratio = ((t1 - t0) / 1000.0 / osrm).coerceIn(0.4, 6.0)
            val e = edges.getOrPut(key(route.nodes[i], route.nodes[i + 1])) { Edge() }
            e.ratio[b] = if (e.count[b] == 0) ratio else e.ratio[b] + ALPHA * (ratio - e.ratio[b])
            e.count[b] = (e.count[b] + 1).coerceAtMost(99)
            e.day = today
            learnt++
        }
        if (learnt > 0) { prune(); if (save) save() }
        return learnt
    }

    /**
     * [timed] (the [raw] route with typical traffic) with the stretches you've driven at least
     * twice in this part of the day re-timed from your own drives. Also returns the metres re-timed.
     */
    @Synchronized
    fun apply(raw: Route, timed: Route, t: LocalDateTime): Pair<Route, Double> {
        if (!usable(raw) || timed.steps.size != raw.steps.size || edges.isEmpty()) return timed to 0.0
        val b = bucket(t).ordinal
        val cum = raw.cumulative
        val stepFree = DoubleArray(raw.steps.size)
        val learntFree = DoubleArray(raw.steps.size)
        val learntSec = DoubleArray(raw.steps.size)
        var meters = 0.0
        var k = 0
        for (i in 0 until raw.geometry.size - 1) {
            val mid = (cum[i] + cum[i + 1]) / 2
            while (k + 1 < raw.steps.size && raw.steps[k + 1].startDistance <= mid) k++
            val free = raw.edgeDurations[i]
            stepFree[k] += free
            val e = edges[key(raw.nodes[i], raw.nodes[i + 1])] ?: continue
            if (e.count[b] < MIN_COUNT) continue
            learntFree[k] += free
            learntSec[k] += free * e.ratio[b]
            meters += cum[i + 1] - cum[i]
        }
        if (meters == 0.0) return timed to 0.0
        val steps = timed.steps.mapIndexed { n, st ->
            if (learntFree[n] <= 0 || stepFree[n] <= 0) st
            else {
                val share = (learntFree[n] / stepFree[n]).coerceIn(0.0, 1.0)
                st.copy(duration = learntSec[n] + st.duration * (1 - share))
            }
        }
        val before = timed.steps.sumOf { it.duration }.coerceAtLeast(1.0)
        return timed.copy(steps = steps, duration = timed.duration * steps.sumOf { it.duration } / before) to meters
    }

    private fun usable(r: Route) = r.nodes.size == r.geometry.size && r.edgeDurations.size == r.geometry.size - 1 && r.geometry.size >= 2

    private fun key(a: Long, b: Long) = "$a>$b"

    private fun prune() {
        if (edges.size <= MAX_EDGES) return
        edges.entries.sortedBy { it.value.day }.take(edges.size - MAX_EDGES).map { it.key }.forEach { edges.remove(it) }
    }

    @Synchronized
    fun clear() { edges.clear(); file?.delete() }

    @Synchronized
    fun save() {
        val f = file ?: return
        val o = JSONObject()
        for ((k, e) in edges) {
            val a = JSONArray()
            for (i in 0 until 4) a.put(Math.round(e.ratio[i] * 1000) / 1000.0).put(e.count[i])
            a.put(e.day)
            o.put(k, a)
        }
        runCatching { f.writeText(o.toString()) }
    }

    private fun load() {
        val f = file?.takeIf { it.exists() } ?: return
        runCatching {
            val o = JSONObject(f.readText())
            for (k in o.keys()) {
                val a = o.getJSONArray(k)
                val e = Edge()
                for (i in 0 until 4) { e.ratio[i] = a.getDouble(i * 2); e.count[i] = a.getInt(i * 2 + 1) }
                e.day = a.optLong(8)
                edges[k] = e
            }
        }
    }

    companion object {
        const val MIN_COUNT = 2
        private const val ALPHA = 0.3
        private const val MAX_GAP_MS = 240_000L
        private const val MAX_EDGES = 40_000

        fun bucket(t: LocalDateTime): Bucket {
            val h = t.hour
            val weekend = t.dayOfWeek == DayOfWeek.SATURDAY || t.dayOfWeek == DayOfWeek.SUNDAY
            return when {
                h < 7 || h >= 21 -> Bucket.NIGHT
                weekend -> Bucket.DAY
                h < 11 -> Bucket.MORNING
                h >= 16 -> Bucket.EVENING
                else -> Bucket.DAY
            }
        }
    }
}

/**
 * Roads you choose instead of the suggested ones. After a drive, the parts where you left the
 * planned route and joined it again later are remembered. Once you've taken the same way twice
 * (and more often than you've passed it up), new routes between the same points are also
 * asked to go your way, shown as "Your usual way".
 */
class RouteHabits(private val file: File?) {
    data class Habit(
        val entry: LatLon,
        val exit: LatLon,
        val path: List<LatLon>,
        val name: String?,
        val length: Double,
        val count: Int = 1,
        val misses: Int = 0,
        val day: Long = 0,
    ) {
        val mid: LatLon get() = path[path.size / 2]
        val active: Boolean get() = count >= 2 && count > misses
        val label: String get() = name?.let { "your usual way via $it" } ?: "your usual way"
    }

    private val habits = ArrayList<Habit>()
    val all: List<Habit> get() = habits

    init { load() }

    /**
     * Learns from one drive: [planned] is the route first suggested, [track] where you actually
     * drove (points about 25 m apart), [driven] the routes followed (for road names).
     */
    @Synchronized
    fun learn(planned: Route, track: List<LatLon>, driven: List<Route>, day: Long, save: Boolean = true): Int {
        if (track.size < 4 || planned.geometry.size < 2) return 0
        val near = track.map { Geo.snap(it, planned.geometry).distance <= NEAR_M }
        var added = 0
        var i = 0
        while (i < track.size) {
            if (near[i]) { i++; continue }
            val start = i
            while (i < track.size && !near[i]) i++
            val end = i - 1
            // Must leave the route and come back to it: a detour, not the end of the trip.
            if (start == 0 || end + 1 >= track.size) continue
            val path = track.subList(start - 1, end + 2)
            val length = path.zipWithNext { a, b -> Geo.distance(a, b) }.sum()
            if (length < MIN_LENGTH_M) continue
            // Out and back to the same spot (a stop for fuel or tea) isn't a different road.
            if (Geo.distance(path.first(), path.last()) < 200) continue
            val simple = simplify(path)
            val h = Habit(path.first(), path.last(), simple, nameAt(simple[simple.size / 2], driven), length, day = day)
            val same = habits.indexOfFirst { same(it, h) }
            if (same >= 0) habits[same] = habits[same].let { it.copy(count = it.count + 1, path = simple, name = h.name ?: it.name, day = day) }
            else habits += h
            added++
        }
        // Passed a known way by: drove from its start to its end some other way.
        for ((n, h) in habits.withIndex()) {
            if (h.day == day) continue
            val a = track.indexOfFirst { Geo.distance(it, h.entry) <= 50 }
            val b = track.indexOfLast { Geo.distance(it, h.exit) <= 50 }
            if (a < 0 || b <= a) continue
            val usedIt = track.subList(a, b + 1).any { Geo.distance(it, h.mid) <= 80 }
            if (!usedIt) habits[n] = h.copy(misses = h.misses + 1)
        }
        if (habits.size > MAX_HABITS) {
            habits.sortWith(compareBy<Habit> { it.count - it.misses }.thenBy { it.day })
            repeat(habits.size - MAX_HABITS) { habits.removeAt(0) }
        }
        if (save) save()
        return added
    }

    /** A learnt way that would replace part of [route] (which doesn't already use it), if any. */
    @Synchronized
    fun candidate(route: Route): Habit? {
        if (route.geometry.size < 2) return null
        return habits.filter { it.active }.mapNotNull { h ->
            val a = Geo.snap(h.entry, route.geometry)
            val b = Geo.snap(h.exit, route.geometry)
            if (a.distance > JOIN_M || b.distance > JOIN_M) return@mapNotNull null
            if (a.index > b.index || (a.index == b.index && a.fraction >= b.fraction)) return@mapNotNull null
            if (Geo.snap(h.mid, route.geometry).distance <= JOIN_M) return@mapNotNull null
            h
        }.maxWithOrNull(compareBy<Habit> { it.count - it.misses }.thenBy { it.count })
    }

    /** True when [route] follows most of [h]. */
    fun follows(route: Route, h: Habit): Boolean {
        if (route.geometry.size < 2) return false
        val on = h.path.count { Geo.snap(it, route.geometry).distance <= 60 }
        return on >= h.path.size * 0.7
    }

    @Synchronized
    fun active(): List<Habit> = habits.filter { it.active }

    @Synchronized
    fun clear() { habits.clear(); file?.delete() }

    private fun same(a: Habit, b: Habit) =
        Geo.distance(a.entry, b.entry) <= 150 && Geo.distance(a.exit, b.exit) <= 150 && Geo.distance(a.mid, b.mid) <= 200

    private fun nameAt(p: LatLon, routes: List<Route>): String? {
        for (r in routes) {
            if (r.geometry.size < 2) continue
            val s = Geo.snap(p, r.geometry)
            if (s.distance > 40) continue
            val cum = r.cumulative
            val along = cum[s.index] + (cum[(s.index + 1).coerceAtMost(cum.size - 1)] - cum[s.index]) * s.fraction
            r.steps.lastOrNull { it.startDistance <= along }?.roadLabel?.let { return it }
        }
        return null
    }

    @Synchronized
    fun save() {
        val f = file ?: return
        val a = JSONArray()
        for (h in habits) {
            val pts = JSONArray()
            h.path.forEach { pts.put(Math.round(it.lat * 1e6) / 1e6).put(Math.round(it.lon * 1e6) / 1e6) }
            a.put(JSONObject().put("path", pts).put("name", h.name ?: JSONObject.NULL).put("len", h.length)
                .put("count", h.count).put("misses", h.misses).put("day", h.day))
        }
        runCatching { f.writeText(a.toString()) }
    }

    private fun load() {
        val f = file?.takeIf { it.exists() } ?: return
        runCatching {
            val a = JSONArray(f.readText())
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                val p = o.getJSONArray("path")
                val path = (0 until p.length() / 2).map { LatLon(p.getDouble(it * 2), p.getDouble(it * 2 + 1)) }
                if (path.size < 2) continue
                habits += Habit(path.first(), path.last(), path, o.optString("name").takeIf { !o.isNull("name") && it.isNotBlank() },
                    o.optDouble("len"), o.optInt("count", 1), o.optInt("misses"), o.optLong("day"))
            }
        }
    }

    companion object {
        /** Further than this from the suggested route counts as off it. */
        const val NEAR_M = 40.0
        const val MIN_LENGTH_M = 300.0
        private const val JOIN_M = 80.0
        private const val MAX_HABITS = 100

        /** Points at least 40 m apart (always keeping the ends), at most 50. */
        fun simplify(path: List<LatLon>): List<LatLon> {
            val out = ArrayList<LatLon>()
            for (p in path) if (out.isEmpty() || Geo.distance(out.last(), p) >= 40) out += p
            if (out.last() != path.last()) out += path.last()
            if (out.size <= 50) return out
            val step = out.size / 50.0
            return (0 until 50).map { out[(it * step).toInt()] } + out.last()
        }
    }
}
