package com.vimaps.app.routing

import com.vimaps.app.data.LatLon
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.Locale

/** A stretch of the route with a posted speed limit (km/h), from OpenStreetMap `maxspeed`. */
data class SpeedZone(val start: Double, val end: Double, val kmh: Int)

enum class PoiKind(val label: String, val emoji: String) {
    FUEL("Petrol pump", "⛽"), EV("EV charger", "🔌"), TOILET("Toilet", "🚻"),
}

/** Something useful near the route, at [along] metres from the start. */
data class RoutePoi(val kind: PoiKind, val name: String, val location: LatLon, val along: Double, val offRoute: Double)

data class RouteExtras(
    val speedZones: List<SpeedZone> = emptyList(),
    /** Speed cameras, as distances along the route. */
    val cameras: List<Double> = emptyList(),
    val pois: List<RoutePoi> = emptyList(),
) {
    fun speedLimitAt(d: Double): Int? = speedZones.firstOrNull { d >= it.start && d <= it.end }?.kmh
    fun nextCamera(d: Double): Double? = cameras.firstOrNull { it > d }
    fun next(kind: PoiKind, d: Double): RoutePoi? = pois.firstOrNull { it.kind == kind && it.along > d }
    fun count(kind: PoiKind) = pois.count { it.kind == kind }
}

/**
 * Speed limits, speed cameras and petrol pumps / EV chargers / toilets along a route, in one
 * Overpass query. OpenStreetMap coverage of these in Bengaluru is partial, so anything
 * missing is simply not shown.
 */
class RouteExtrasClient(
    private val http: OkHttpClient = OsrmClient.defaultHttp,
    private val overpassUrl: String = "https://overpass-api.de/api/interpreter",
) {
    fun fetch(route: Route): RouteExtras {
        if (route.geometry.size < 2) return RouteExtras()
        val req = Request.Builder().url(overpassUrl)
            .header("User-Agent", OsrmClient.USER_AGENT)
            .post(FormBody.Builder().add("data", query(route)).build())
            .build()
        val body = http.newCall(req).execute().use { r ->
            if (!r.isSuccessful) throw IOException("Overpass HTTP ${r.code}")
            r.body?.string() ?: throw IOException("Empty Overpass response")
        }
        return parse(body, route)
    }

    companion object {
        fun query(route: Route): String {
            val cum = route.cumulative
            val pts = ArrayList<LatLon>()
            var d = 0.0
            while (d < cum.last()) { pts += Geo.along(route.geometry, cum, d); d += 80.0 }
            pts += route.geometry.last()
            val line = pts.joinToString(",") { String.format(Locale.US, "%.5f,%.5f", it.lat, it.lon) }
            val sb = StringBuilder("[out:json][timeout:40];\n")
            if (route.nodes.isNotEmpty()) {
                // Exact: the roads whose nodes the route runs along.
                sb.append("node(id:").append(route.nodes.distinct().joinToString(",")).append(")->.r;\n")
                sb.append("way(bn.r)[highway][maxspeed]->.speed;\n")
            } else {
                sb.append("way(around:12,").append(line).append(")[highway][maxspeed]->.speed;\n")
            }
            sb.append("node(around:30,").append(line).append(")[highway=speed_camera]->.cams;\n")
            sb.append("nwr(around:150,").append(line).append(")[amenity~\"^(fuel|charging_station|toilets)$\"]->.pois;\n")
            sb.append("(.speed;.cams;);out body;\n.pois;out center;")
            return sb.toString()
        }

        /** "50", "50 km/h", "30 mph", "IN:urban" → km/h, or null. */
        fun parseMaxspeed(v: String): Int? {
            val m = Regex("(\\d+)\\s*(mph)?").find(v.trim()) ?: return null
            val n = m.groupValues[1].toInt()
            return if (m.groupValues[2] == "mph") (n * 1.609).toInt() else n
        }

        fun parse(json: String, route: Route): RouteExtras {
            val els = JSONObject(json).optJSONArray("elements") ?: JSONArray()
            val vertex = HashMap<Long, Int>()
            route.nodes.forEachIndexed { i, id -> vertex.putIfAbsent(id, i) }
            val cum = route.cumulative
            val zones = ArrayList<SpeedZone>()
            val cams = ArrayList<Double>()
            val pois = ArrayList<RoutePoi>()
            for (i in 0 until els.length()) {
                val e = els.getJSONObject(i)
                val tags = e.optJSONObject("tags") ?: JSONObject()
                when {
                    e.optString("type") == "way" && tags.has("maxspeed") -> {
                        val kmh = parseMaxspeed(tags.optString("maxspeed")) ?: continue
                        val nodes = e.optJSONArray("nodes") ?: continue
                        // Route vertices that belong to this way give the stretch it covers.
                        val idx = (0 until nodes.length()).mapNotNull { vertex[nodes.getLong(it)] }.sorted()
                        if (idx.size >= 2) zones += SpeedZone(cum[idx.first()], cum[idx.last()], kmh)
                    }
                    tags.optString("highway") == "speed_camera" && e.has("lat") -> {
                        val s = Geo.snap(LatLon(e.getDouble("lat"), e.getDouble("lon")), route.geometry)
                        if (s.distance < 40) cams += alongOf(s, cum)
                    }
                    tags.has("amenity") -> {
                        val kind = when (tags.optString("amenity")) {
                            "fuel" -> PoiKind.FUEL; "charging_station" -> PoiKind.EV; "toilets" -> PoiKind.TOILET; else -> continue
                        }
                        val at = when {
                            e.has("lat") -> LatLon(e.getDouble("lat"), e.getDouble("lon"))
                            e.has("center") -> e.getJSONObject("center").let { LatLon(it.getDouble("lat"), it.getDouble("lon")) }
                            else -> continue
                        }
                        val s = Geo.snap(at, route.geometry)
                        if (s.distance > 160) continue
                        val name = tags.optString("name").ifBlank { tags.optString("brand").ifBlank { tags.optString("operator").ifBlank { kind.label } } }
                        pois += RoutePoi(kind, name, at, alongOf(s, cum), s.distance)
                    }
                }
            }
            return RouteExtras(
                zones.sortedBy { it.start },
                cams.sorted().fold(ArrayList()) { acc, d -> if (acc.isEmpty() || d - acc.last() > 100) acc.add(d); acc },
                pois.sortedBy { it.along },
            )
        }

        private fun alongOf(s: Geo.Snap, cum: DoubleArray): Double {
            val next = (s.index + 1).coerceAtMost(cum.size - 1)
            return cum[s.index] + (cum[next] - cum[s.index]) * s.fraction
        }
    }
}
