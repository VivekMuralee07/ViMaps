package com.vimaps.app.routing

import com.vimaps.app.data.LatLon
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Turn-by-turn routing with the free public OSRM server (OpenStreetMap data).
 * Traffic is deliberately ignored, as ViMaps is about clear, detailed directions.
 */
class OsrmClient(
    private val http: OkHttpClient = defaultHttp,
    private val baseUrl: String = "https://router.project-osrm.org",
    private val profile: String = "driving",
) {
    fun route(from: LatLon, to: LatLon, heading: Double? = null): Route = routes(from, to, alternatives = false, heading = heading).first()

    /**
     * The best route first, then up to two alternatives OSRM found. [heading]: the direction the
     * user is moving (degrees), so a reroute carries on that way instead of starting with a U-turn.
     */
    /**
     * [arriveLeft]: end with the destination on your left (kerb side: India drives on the left).
     * The public server is set up for right-hand traffic, where "opposite" means the left side.
     */
    fun routes(from: LatLon, to: LatLon, alternatives: Boolean = true, heading: Double? = null, arriveLeft: Boolean = false): List<Route> {
        val url = String.format(
            Locale.US,
            "%s/route/v1/%s/%.6f,%.6f;%.6f,%.6f?steps=true&overview=full&geometries=geojson&annotations=nodes&alternatives=%s",
            baseUrl, profile, from.lon, from.lat, to.lon, to.lat, if (alternatives) "3" else "false",
        ) + (heading?.let { String.format(Locale.US, "&bearings=%d,60;", ((it % 360 + 360) % 360).toInt()) } ?: "") +
            (if (arriveLeft && profile == "driving") "&approaches=;opposite" else "")
        val body = http.newCall(Request.Builder().url(url).header("User-Agent", USER_AGENT).build())
            .execute().use { resp ->
                if (!resp.isSuccessful) throw IOException("Routing server returned HTTP ${resp.code}")
                resp.body?.string() ?: throw IOException("Empty routing response")
            }
        return parseAll(body)
    }

    companion object {
        const val USER_AGENT = "ViMaps/1.0 (personal Android app)"

        val defaultHttp: OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .build()

        fun parse(json: String): Route = parseAll(json).first()

        fun parseAll(json: String): List<Route> {
            val root = JSONObject(json)
            if (root.optString("code") != "Ok") {
                throw IOException(root.optString("message", "No route found"))
            }
            val arr = root.getJSONArray("routes")
            if (arr.length() == 0) throw IOException("No route found")
            return (0 until arr.length()).map { parseRoute(arr.getJSONObject(it)) }
        }

        private fun parseRoute(r: JSONObject): Route {
            val coords = r.getJSONObject("geometry").getJSONArray("coordinates")
            val geometry = (0 until coords.length()).map {
                val c = coords.getJSONArray(it)
                LatLon(c.getDouble(1), c.getDouble(0))
            }
            val legs = r.getJSONArray("legs")
            val nodes = ArrayList<Long>()
            val steps = ArrayList<RouteStep>()
            var run = 0.0
            for (l in 0 until legs.length()) {
                val leg = legs.getJSONObject(l)
                leg.optJSONObject("annotation")?.optJSONArray("nodes")?.let { arr ->
                    for (i in 0 until arr.length()) nodes += arr.getLong(i)
                }
                val s = leg.getJSONArray("steps")
                for (i in 0 until s.length()) {
                    val step = parseStep(s.getJSONObject(i), run)
                    steps += step
                    run += step.distance
                }
            }
            return Route(
                geometry = geometry,
                nodes = if (nodes.size == geometry.size) nodes else emptyList(),
                distance = r.getDouble("distance"),
                duration = r.getDouble("duration"),
                steps = steps,
            )
        }

        private fun parseStep(o: JSONObject, startDistance: Double): RouteStep {
            val m = o.getJSONObject("maneuver")
            val loc = m.getJSONArray("location")
            val lanes = o.optJSONArray("intersections")?.optJSONObject(0)?.optJSONArray("lanes")
            return RouteStep(
                maneuverType = m.getString("type"),
                modifier = m.optString("modifier").ifBlank { null },
                exitNumber = if (m.has("exit")) m.getInt("exit") else null,
                location = LatLon(loc.getDouble(1), loc.getDouble(0)),
                bearingAfter = m.optInt("bearing_after"),
                name = o.optString("name"),
                ref = o.optString("ref").ifBlank { null },
                destinations = o.optString("destinations").ifBlank { null },
                exits = o.optString("exits").ifBlank { null },
                rotaryName = o.optString("rotary_name").ifBlank { null },
                distance = o.getDouble("distance"),
                duration = o.getDouble("duration"),
                lanes = parseLanes(lanes),
                startDistance = startDistance,
            )
        }

        private fun parseLanes(arr: JSONArray?): List<Lane> {
            if (arr == null) return emptyList()
            return (0 until arr.length()).map { i ->
                val l = arr.getJSONObject(i)
                val ind = l.optJSONArray("indications")
                Lane(
                    indications = if (ind == null) emptyList() else (0 until ind.length()).map { ind.getString(it) },
                    valid = l.optBoolean("valid"),
                )
            }
        }
    }
}
