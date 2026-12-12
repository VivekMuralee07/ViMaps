package com.vimaps.app.routing

import com.vimaps.app.data.LatLon
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit

/** A GPS fix kept for learning: where, when, and GPS speed (m/s) if known. */
data class DriveFix(val at: LatLon, val timeMs: Long, val speed: Double?, val accuracy: Double?) {
    fun toJson(): JSONArray = JSONArray().put(Math.round(at.lat * 1e6) / 1e6).put(Math.round(at.lon * 1e6) / 1e6).put(timeMs)
        .put(speed?.let { Math.round(it * 10) / 10.0 } ?: -1.0).put(accuracy?.let { Math.round(it).toDouble() } ?: -1.0)

    companion object {
        fun fromJson(a: JSONArray) = DriveFix(LatLon(a.getDouble(0), a.getDouble(1)), a.getLong(2),
            a.getDouble(3).takeIf { it >= 0 }, a.getDouble(4).takeIf { it >= 0 })

        fun encode(trip: List<DriveFix>): String = JSONArray(trip.map { it.toJson() }).toString()
        fun decode(s: String): List<DriveFix> = JSONArray(s).let { a -> (0 until a.length()).map { fromJson(a.getJSONArray(it)) } }
    }
}

/**
 * Notices drives without navigation, from a stream of location fixes. Idle, it watches cheap
 * occasional fixes; once you're clearly in a vehicle (moving faster than about 18 km/h, or
 * 500 m within 2 minutes) it asks for GPS every second ([wantsGps]) and keeps the fixes. The drive
 * ends after 8 minutes without going faster than 9 km/h (parked, or walking away), or when
 * fixes stop for 10 minutes. A finished drive is returned only if it looks like a real drive.
 */
class DriveDetector {
    enum class State { IDLE, DRIVING }

    var state = State.IDLE
        private set
    val wantsGps: Boolean get() = state == State.DRIVING

    private val recent = ArrayDeque<DriveFix>()
    private val fixes = ArrayList<DriveFix>()
    private var lastFastMs = 0L

    fun reset() { state = State.IDLE; recent.clear(); fixes.clear() }

    /** Feeds one fix; returns a finished drive's fixes, or null. */
    fun add(f: DriveFix): List<DriveFix>? {
        if ((f.accuracy ?: 0.0) > MAX_ACCURACY) return null
        return when (state) {
            State.IDLE -> {
                recent.addLast(f)
                while (recent.size > 1 && f.timeMs - recent.first().timeMs > 150_000) recent.removeFirst()
                val fast = (f.speed ?: 0.0) >= START_MPS
                val moved = recent.any { f.timeMs - it.timeMs in 1..120_000 && Geo.distance(it.at, f.at) >= 500 }
                if (fast || moved) {
                    state = State.DRIVING
                    fixes.clear(); fixes += f
                    lastFastMs = f.timeMs
                    recent.clear()
                }
                null
            }
            State.DRIVING -> {
                val last = fixes.last()
                if (f.timeMs <= last.timeMs) return null
                val speed = f.speed ?: (Geo.distance(last.at, f.at) / ((f.timeMs - last.timeMs) / 1000.0))
                if (speed >= SLOW_MPS) lastFastMs = f.timeMs
                if (Geo.distance(last.at, f.at) >= 5 || f.timeMs - last.timeMs >= 5_000) fixes += f
                if (f.timeMs - lastFastMs >= STILL_MS) finish() else null
            }
        }
    }

    /** Call now and then: a drive whose fixes stopped coming (phone off, no GPS) is finished. */
    fun timeout(nowMs: Long): List<DriveFix>? =
        if (state == State.DRIVING && fixes.isNotEmpty() && nowMs - fixes.last().timeMs > 600_000) finish() else null

    private fun finish(): List<DriveFix>? {
        // Leave out the slow tail (parking, walking away).
        val trip = fixes.filter { it.timeMs <= lastFastMs + 30_000 }
        reset()
        return trip.takeIf { looksLikeDrive(it) }
    }

    companion object {
        const val START_MPS = 5.0
        const val SLOW_MPS = 2.5
        const val STILL_MS = 8 * 60_000L
        const val MAX_ACCURACY = 50.0

        fun looksLikeDrive(t: List<DriveFix>): Boolean {
            if (t.size < 10) return false
            val dist = t.zipWithNext { a, b -> Geo.distance(a.at, b.at) }.sum()
            val secs = (t.last().timeMs - t.first().timeMs) / 1000.0
            if (dist < 1_500 || secs < 180) return false
            if (dist / secs < 10 / 3.6) return false // slower than 10 km/h on average: walking or cycling
            val top = t.mapNotNull { it.speed }.maxOrNull() ?: (dist / secs * 1.5)
            return top >= 25 / 3.6
        }

        /**
         * A metro ride, not a drive: it stops only at stations. True if it stopped at least twice
         * (15 s or more under 5 km/h) and nearly every stop was at a metro station.
         */
        fun looksLikeMetro(t: List<DriveFix>, stations: List<LatLon>): Boolean {
            if (stations.isEmpty()) return false
            val stops = ArrayList<LatLon>()
            var i = 0
            while (i < t.size) {
                if ((t[i].speed ?: 99.0) >= 1.5) { i++; continue }
                var j = i
                while (j + 1 < t.size && (t[j + 1].speed ?: 99.0) < 1.5) j++
                if (t[j].timeMs - t[i].timeMs >= 15_000) stops += t[i].at
                i = j + 1
            }
            if (stops.size < 2) return false
            val atStation = stops.count { s -> stations.any { Geo.distance(it, s) <= 200 } }
            return atStation >= stops.size * 0.8
        }
    }
}

/**
 * Turns a drive made without navigation into road-by-road speeds: OSRM map matching finds the
 * roads driven (about 1.5 km per request, as the public server takes at most 10 points), then
 * every GPS fix is placed along those roads to time each stretch, as during navigation.
 */
class DriveLearner(
    private val speeds: RoadSpeeds,
    private val http: OkHttpClient = OsrmClient.defaultHttp.newBuilder().callTimeout(20, TimeUnit.SECONDS).build(),
    private val baseUrl: String = "https://router.project-osrm.org",
) {
    /** Learns from one drive; returns the road stretches updated. Throws IOException when offline. */
    fun process(trip: List<DriveFix>, metroStations: List<LatLon> = emptyList(), pauseMs: Long = 1_000): Int {
        if (!DriveDetector.looksLikeDrive(trip) || DriveDetector.looksLikeMetro(trip, metroStations)) return 0
        var learnt = 0
        for (w in windows(trip)) {
            val body = fetch(w)
            for (road in parse(body)) {
                val dense = trip.filter { it.timeMs in w.first().timeMs..w.last().timeMs }
                val samples = place(road, dense)
                learnt += speeds.record(road, samples, istTime(w.first().timeMs), edgeSkip = 20.0)
            }
            if (pauseMs > 0) Thread.sleep(pauseMs) // be gentle with the free server
        }
        return learnt
    }

    private fun fetch(w: List<DriveFix>): String {
        val coords = w.joinToString(";") { String.format(Locale.US, "%.6f,%.6f", it.at.lon, it.at.lat) }
        val radiuses = w.joinToString(";") { String.format(Locale.US, "%.0f", ((it.accuracy ?: 15.0) * 2).coerceIn(15.0, 45.0)) }
        val t0 = w.first().timeMs
        val times = w.joinToString(";") { ((it.timeMs - t0) / 1000).toString() }
        val url = "$baseUrl/match/v1/driving/$coords?overview=full&geometries=geojson&annotations=nodes,duration" +
            "&gaps=split&tidy=true&radiuses=$radiuses&timestamps=$times"
        return http.newCall(Request.Builder().url(url).header("User-Agent", OsrmClient.USER_AGENT).build()).execute().use { r ->
            if (r.code == 400) return "{}" // couldn't be matched
            if (!r.isSuccessful) throw IOException("Match HTTP ${r.code}")
            r.body?.string() ?: throw IOException("Empty match response")
        }
    }

    companion object {
        const val MAX_POINTS = 10
        private const val SPACING_M = 150.0
        const val MIN_CONFIDENCE = 0.5

        /** Groups of up to 10 fixes about 150 m apart, each starting where the last ended. */
        fun windows(trip: List<DriveFix>): List<List<DriveFix>> {
            val picked = ArrayList<DriveFix>()
            for (f in trip) if (picked.isEmpty() || Geo.distance(picked.last().at, f.at) >= SPACING_M) picked += f
            if (picked.last() != trip.last() && Geo.distance(picked.last().at, trip.last().at) > 30) picked += trip.last()
            val out = ArrayList<List<DriveFix>>()
            var i = 0
            while (i < picked.size - 1) {
                val end = minOf(i + MAX_POINTS, picked.size)
                out += picked.subList(i, end).toList()
                i = end - 1
            }
            return out
        }

        /** The confidently matched roads in a match response, each as a [Route] with node ids and empty-road times. */
        fun parse(json: String): List<Route> {
            val o = runCatching { JSONObject(json) }.getOrNull() ?: return emptyList()
            if (o.optString("code") != "Ok") return emptyList()
            val ms = o.optJSONArray("matchings") ?: return emptyList()
            val out = ArrayList<Route>()
            for (k in 0 until ms.length()) {
                val m = ms.getJSONObject(k)
                if (m.optDouble("confidence", 0.0) < MIN_CONFIDENCE) continue
                val c = m.getJSONObject("geometry").getJSONArray("coordinates")
                val geometry = (0 until c.length()).map { val p = c.getJSONArray(it); LatLon(p.getDouble(1), p.getDouble(0)) }
                val nodes = ArrayList<Long>()
                val durations = ArrayList<Double>()
                val legs = m.getJSONArray("legs")
                for (l in 0 until legs.length()) {
                    val a = legs.getJSONObject(l).optJSONObject("annotation") ?: continue
                    val n = a.getJSONArray("nodes"); val d = a.getJSONArray("duration")
                    if (nodes.isEmpty() && n.length() > 0) nodes += n.getLong(0)
                    // Each piece of road is (node i, node i+1); legs meeting mid-way repeat a piece.
                    for (i in 0 until d.length()) { durations += d.getDouble(i); nodes += n.getLong(i + 1) }
                }
                if (geometry.size < 2 || durations.size != geometry.size - 1 || nodes.size != geometry.size) continue
                val dist = m.optDouble("distance", Geo.cumulative(geometry).last())
                val step = RouteStep("depart", null, null, geometry.first(), 0, "", null, null, null, null, dist, m.optDouble("duration"), emptyList(), 0.0)
                out += Route(geometry, nodes, dist, m.optDouble("duration"), listOf(step), durations)
            }
            return out
        }

        /** Each fix's distance along [road] (only fixes within 35 m of it, never going backwards), with its time. */
        fun place(road: Route, fixes: List<DriveFix>): List<RoadSpeeds.Sample> {
            val cum = road.cumulative
            val out = ArrayList<RoadSpeeds.Sample>()
            var from = 0
            for (f in fixes) {
                val s = Geo.snap(f.at, road.geometry, from, minOf(from + 40, road.geometry.size - 1))
                if (s.distance > 35) continue
                val along = cum[s.index] + (cum[minOf(s.index + 1, cum.size - 1)] - cum[s.index]) * s.fraction
                if (out.isNotEmpty() && along < out.last().travelled) continue
                from = s.index
                out += RoadSpeeds.Sample(along, f.timeMs)
            }
            return out
        }
    }
}
