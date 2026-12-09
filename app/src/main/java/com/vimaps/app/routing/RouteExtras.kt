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
) {
    fun fetch(route: Route): RouteExtras {
        if (route.geometry.size < 2) return RouteExtras()
        val body = runCatching { com.vimaps.app.data.Overpass.query(query(route), timeoutSec = 40, rounds = 1) }.getOrNull()
        if (body != null) return parse(body, route)
        // Overpass busy (common): petrol / EV / toilets from Photon instead. Speed limits and
        // cameras need Overpass, so they're missing this time.
        return parse(photonPois(route), route)
    }

    /** Photon lookups at points every ~1.5 km along the route, as Overpass-style JSON. */
    private fun photonPois(route: Route): String {
        val cum = route.cumulative
        val total = cum.last()
        val n = (total / 1500).toInt().coerceIn(1, 20)
        val points = (0..n).map { Geo.along(route.geometry, cum, total * it / n) }
        val pool = java.util.concurrent.Executors.newFixedThreadPool(4)
        val elements = LinkedHashMap<String, JSONObject>()
        try {
            points.map { p -> pool.submit<String?> { runCatching { photon(p) }.getOrNull() } }.forEach { f ->
                val body = f.get() ?: return@forEach
                val feats = JSONObject(body).optJSONArray("features") ?: return@forEach
                for (i in 0 until feats.length()) {
                    val ft = feats.getJSONObject(i)
                    val pr = ft.optJSONObject("properties") ?: continue
                    val c = ft.optJSONObject("geometry")?.optJSONArray("coordinates") ?: continue
                    val tags = JSONObject().put("amenity", pr.optString("osm_value"))
                    pr.optString("name").takeIf { it.isNotEmpty() }?.let { tags.put("name", it) }
                    elements[pr.optString("osm_type") + pr.optLong("osm_id")] = JSONObject().put("type", "node").put("id", pr.optLong("osm_id"))
                        .put("lat", c.getDouble(1)).put("lon", c.getDouble(0)).put("tags", tags)
                }
            }
        } finally { pool.shutdown() }
        if (elements.isEmpty() && points.isNotEmpty()) throw java.io.IOException("No places service answered")
        return JSONObject().put("elements", org.json.JSONArray(elements.values)).toString()
    }

    private fun photon(p: LatLon): String {
        val url = String.format(java.util.Locale.US,
            "https://photon.komoot.io/reverse?lat=%.6f&lon=%.6f&radius=0.9&limit=50&osm_tag=amenity:fuel&osm_tag=amenity:charging_station&osm_tag=amenity:toilets",
            p.lat, p.lon)
        val req = okhttp3.Request.Builder().url(url).header("User-Agent", OsrmClient.USER_AGENT).build()
        return http.newCall(req).execute().use { r ->
            if (!r.isSuccessful) throw java.io.IOException("Photon HTTP ${r.code}")
            r.body?.string() ?: throw java.io.IOException("Empty Photon response")
        }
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
