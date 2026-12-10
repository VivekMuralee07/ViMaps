package com.vimaps.app.routing

import com.vimaps.app.data.LatLon
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Which road am I actually on? Raw GPS can't tell a service road from the main road 20 m
 * beside it, or one cross road from the next 60 m away. OSRM's map matching can: given the
 * last few fixes, it finds the road a car could really have driven along to produce them.
 *
 * Navigation asks every few seconds while driving. If the matched road isn't the route
 * ([Check.verdict]) twice in a row, it reroutes from the matched point, on the right road.
 */
class RoadMatcher(
    private val http: OkHttpClient = OsrmClient.defaultHttp.newBuilder().callTimeout(6, TimeUnit.SECONDS).build(),
    private val baseUrl: String = "https://router.project-osrm.org",
) {
    data class Fix(val at: LatLon, val timeMs: Long, val accuracy: Double?, val heading: Double?)

    /** Where the trace ends on the road network, and that road's name. */
    data class Match(val at: LatLon, val name: String, val confidence: Double)

    private val trail = ArrayDeque<Fix>()

    fun add(f: Fix) {
        trail.addLast(f)
        while (trail.size > 2 && f.timeMs - trail.first().timeMs > 45_000) trail.removeFirst()
    }

    fun clear() = trail.clear()

    /** Up to 8 fixes at least 15 m apart, ending with the newest; null if the trail is too short to judge. */
    fun sample(): List<Fix>? {
        val pts = ArrayList<Fix>()
        for (f in trail.reversed()) {
            if (pts.isEmpty() || Geo.distance(pts.last().at, f.at) >= 15) pts += f
            if (pts.size == 8) break
        }
        if (pts.size < 4) return null
        val span = pts.zipWithNext { a, b -> Geo.distance(a.at, b.at) }.sum()
        return if (span < 60) null else pts.reversed()
    }

    /** Throws on network errors; null if OSRM couldn't match the trace. */
    fun match(points: List<Fix>): Match? {
        val coords = points.joinToString(";") { String.format(Locale.US, "%.6f,%.6f", it.at.lon, it.at.lat) }
        val radiuses = points.joinToString(";") { String.format(Locale.US, "%.0f", ((it.accuracy ?: 15.0) * 2.0).coerceIn(15.0, 40.0)) }
        val t0 = points.first().timeMs
        val times = points.joinToString(";") { ((it.timeMs - t0) / 1000).toString() }
        val url = "$baseUrl/match/v1/driving/$coords?overview=false&gaps=ignore&tidy=true&radiuses=$radiuses&timestamps=$times"
        val body = http.newCall(Request.Builder().url(url).header("User-Agent", OsrmClient.USER_AGENT).build()).execute().use { r ->
            if (!r.isSuccessful && r.code != 400) throw IOException("Match HTTP ${r.code}")
            r.body?.string() ?: throw IOException("Empty match response")
        }
        return parse(body)
    }

    companion object {
        fun parse(json: String): Match? {
            val o = JSONObject(json)
            if (o.optString("code") != "Ok") return null
            val tps = o.optJSONArray("tracepoints") ?: return null
            val matchings = o.optJSONArray("matchings")
            for (i in tps.length() - 1 downTo 0) {
                val tp = tps.optJSONObject(i) ?: continue
                val loc = tp.getJSONArray("location")
                val conf = matchings?.optJSONObject(tp.optInt("matchings_index"))?.optDouble("confidence", 0.0) ?: 0.0
                return Match(LatLon(loc.getDouble(1), loc.getDouble(0)), tp.optString("name"), conf)
            }
            return null
        }
    }

    /**
     * The decision, kept pure for testing: feed it how far each matched point is from the route.
     * Two mismatches in a row (more than [OFF_M] off) mean "you're on a different road".
     */
    class Check {
        private var misses = 0
        /** True while the last check put you on another road: don't snap the arrow onto the route then. */
        var offRoad = false
            private set

        fun verdict(match: Match?, distanceToRoute: Double): Boolean {
            if (match == null || match.confidence < 0.2) return false
            if (distanceToRoute > OFF_M) misses++ else misses = 0
            offRoad = misses > 0
            return misses >= 2
        }

        fun reset() { misses = 0; offRoad = false }

        companion object { const val OFF_M = 14.0 }
    }
}
