package com.vimaps.app.routing

import com.vimaps.app.data.LatLon
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException
import java.util.Locale

/** A bridge / flyover centre-line from any source (Overpass or the map's vector tiles). */
data class BridgeLine(val name: String?, val geometry: List<LatLon>, val nodes: List<Long> = emptyList())

/**
 * Finds every flyover the route climbs onto, and every flyover the route passes
 * underneath/alongside (where drivers in Bengaluru often take the wrong ramp).
 *
 * Primary source: OpenStreetMap via the free Overpass API, matched by OSM node id
 * (exact: the router returns the node id of every route vertex).
 * Fallback: bridge geometries read from the map's vector tiles, matched geometrically.
 * Last resort: road names containing "flyover" / "elevated".
 */
class FlyoverDetector(
    private val http: OkHttpClient = OsrmClient.defaultHttp,
    private val overpassUrl: String = "https://overpass-api.de/api/interpreter",
) {
    /** Returns null if Overpass could not be reached, so the caller can use a fallback. */
    fun detectWithOverpass(route: Route): List<Flyover>? {
        if (route.geometry.size < 2) return emptyList()
        val bridges = try {
            fetchBridges(route)
        } catch (e: Exception) {
            return null
        }
        return classify(route, bridges, "OpenStreetMap")
    }

    fun detectFromTiles(route: Route, bridges: List<BridgeLine>): List<Flyover> =
        classify(route, stitch(bridges), "map tiles")

    private fun fetchBridges(route: Route): List<BridgeLine> {
        val sb = StringBuilder("[out:json][timeout:30];\n")
        val roads = "[highway~\"^(motorway|trunk|primary|secondary|tertiary|unclassified|residential|" +
            "motorway_link|trunk_link|primary_link|secondary_link|tertiary_link|living_street|service)$\"]" +
            "[bridge][bridge!=no]"
        if (route.nodes.isNotEmpty()) {
            sb.append("node(id:").append(route.nodes.distinct().joinToString(",")).append(")->.r;\n")
            sb.append("way(bn.r)").append(roads).append("->.on;\n")
        }
        // Simplified polyline (~1 point every 60 m) for the "nearby" search.
        val cum = route.cumulative
        val pts = ArrayList<LatLon>()
        var d = 0.0
        while (d < cum.last()) { pts += Geo.along(route.geometry, cum, d); d += 60.0 }
        pts += route.geometry.last()
        sb.append("way(around:28,")
        sb.append(pts.joinToString(",") { String.format(Locale.US, "%.6f,%.6f", it.lat, it.lon) })
        sb.append(")").append(roads).append("->.near;\n")
        sb.append(if (route.nodes.isNotEmpty()) "(.on;.near;);" else ".near;").append("\nout body geom;")

        val req = Request.Builder()
            .url(overpassUrl)
            .header("User-Agent", OsrmClient.USER_AGENT)
            .post(FormBody.Builder().add("data", sb.toString()).build())
            .build()
        val body = http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("Overpass HTTP ${resp.code}")
            resp.body?.string() ?: throw IOException("Empty Overpass response")
        }
        return parseOverpass(body)
    }

    companion object {
        /** Bridges shorter than this are usually culverts over storm drains, not flyovers. */
        const val MIN_FLYOVER_M = 140.0
        private const val ON_ROUTE_M = 7.0
        private const val BESIDE_M = 30.0

        fun parseOverpass(json: String): List<BridgeLine> {
            val els = JSONObject(json).optJSONArray("elements") ?: return emptyList()
            val out = ArrayList<BridgeLine>()
            for (i in 0 until els.length()) {
                val e = els.getJSONObject(i)
                if (e.optString("type") != "way") continue
                val tags = e.optJSONObject("tags")
                val name = tags?.optString("bridge:name")?.ifBlank { null }
                    ?: tags?.optString("name")?.ifBlank { null }
                val geom = e.optJSONArray("geometry") ?: continue
                val pts = (0 until geom.length()).map {
                    val g = geom.getJSONObject(it); LatLon(g.getDouble("lat"), g.getDouble("lon"))
                }
                val nodesArr = e.optJSONArray("nodes")
                val nodes = if (nodesArr == null) emptyList() else (0 until nodesArr.length()).map { nodesArr.getLong(it) }
                out += BridgeLine(name, pts, nodes)
            }
            return out
        }

        /**
         * Vector tiles cut long flyovers at tile edges; join pieces whose ends touch (< 3 m)
         * so each flyover is measured as a whole.
         */
        fun stitch(lines: List<BridgeLine>): List<BridgeLine> {
            val pool = lines.filter { it.geometry.size >= 2 }.map { it.geometry.toMutableList() to it.name }.toMutableList()
            val out = ArrayList<BridgeLine>()
            while (pool.isNotEmpty()) {
                var (cur, name) = pool.removeAt(0)
                var grown = true
                while (grown) {
                    grown = false
                    val it = pool.iterator()
                    while (it.hasNext()) {
                        val (g, n) = it.next()
                        val joined: MutableList<LatLon>? = when {
                            Geo.distance(cur.last(), g.first()) < 3 -> (cur + g.drop(1)).toMutableList()
                            Geo.distance(cur.last(), g.last()) < 3 -> (cur + g.reversed().drop(1)).toMutableList()
                            Geo.distance(cur.first(), g.last()) < 3 -> (g + cur.drop(1)).toMutableList()
                            Geo.distance(cur.first(), g.first()) < 3 -> (g.reversed() + cur.drop(1)).toMutableList()
                            else -> null
                        }
                        if (joined != null) { cur = joined; name = name ?: n; it.remove(); grown = true }
                    }
                }
                out += BridgeLine(name, cur)
            }
            return out
        }

        /** Core matching logic, pure and unit-testable. */
        fun classify(route: Route, bridges: List<BridgeLine>, source: String): List<Flyover> {
            val geom = route.geometry
            val cum = route.cumulative
            val runs = ArrayList<Run>()

            // 1) Exact: route vertices that are nodes of a bridge way.
            if (route.nodes.isNotEmpty()) {
                val elevated = BooleanArray(geom.size - 1)
                val segName = arrayOfNulls<String>(geom.size - 1)
                for (b in bridges) {
                    if (b.nodes.isEmpty()) continue
                    val set = b.nodes.toHashSet()
                    for (i in 0 until geom.size - 1) {
                        if (route.nodes[i] in set && route.nodes[i + 1] in set) {
                            elevated[i] = true
                            if (segName[i] == null) segName[i] = b.name
                        }
                    }
                }
                var i = 0
                while (i < elevated.size) {
                    if (!elevated[i]) { i++; continue }
                    val start = i
                    val names = ArrayList<String>()
                    while (i < elevated.size && elevated[i]) { segName[i]?.let(names::add); i++ }
                    runs += Run(cum[start], cum[i], true, names.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key)
                }
            }

            // 2) Geometric: sample each bridge every ~10 m and snap onto the route.
            for (b in bridges) {
                if (b.geometry.size < 2) continue
                val bCum = Geo.cumulative(b.geometry)
                if (bCum.last() < 20.0) continue
                val samples = ArrayList<LatLon>()
                var d = 0.0
                while (d <= bCum.last()) { samples += Geo.along(b.geometry, bCum, d); d += 10.0 }
                val snaps = samples.map { s ->
                    val sn = Geo.snap(s, geom)
                    val along = cum[sn.index] + (cum[minOf(sn.index + 1, cum.size - 1)] - cum[sn.index]) * sn.fraction
                    along to sn.distance
                }
                val on = snaps.filter { it.second <= ON_ROUTE_M }
                val near = snaps.filter { it.second <= BESIDE_M }
                val usesExact = route.nodes.isNotEmpty() && b.nodes.isNotEmpty()
                if (!usesExact && on.size >= samples.size * 0.7) {
                    runs += Run(on.minOf { it.first }, on.maxOf { it.first }, true, b.name)
                } else if (near.size >= samples.size * 0.7 && on.size < samples.size * 0.5) {
                    // Must actually run alongside (not just cross over the route).
                    val span = near.maxOf { it.first } - near.minOf { it.first }
                    if (span >= MIN_FLYOVER_M) runs += Run(near.minOf { it.first }, near.maxOf { it.first }, false, b.name)
                }
            }

            return finish(runs, geom, cum, source)
        }

        /** Adds flyovers suggested only by road names, if not already covered. */
        fun fromStepNames(route: Route, existing: List<Flyover>): List<Flyover> {
            val keywords = listOf("flyover", "fly over", "elevated", "overpass", "skyway")
            val extra = route.steps.filter { s ->
                val n = (s.name + " " + (s.ref ?: "")).lowercase()
                keywords.any { n.contains(it) } && s.distance >= MIN_FLYOVER_M
            }.filter { s ->
                existing.none { it.onRoute && it.startDistance < s.startDistance + s.distance && it.endDistance > s.startDistance }
            }.map { s ->
                Run(s.startDistance, s.startDistance + s.distance, true, s.name)
            }
            if (extra.isEmpty()) return existing
            return (existing + finish(extra, route.geometry, route.cumulative, "road name")).sortedBy { it.startDistance }
        }

        private data class Run(val start: Double, val end: Double, val onRoute: Boolean, val name: String?)

        private fun finish(runs: List<Run>, geom: List<LatLon>, cum: DoubleArray, source: String): List<Flyover> {
            fun merge(list: List<Run>): List<Run> {
                val sorted = list.sortedBy { it.start }
                val out = ArrayList<Run>()
                for (r in sorted) {
                    val last = out.lastOrNull()
                    if (last != null && r.start <= last.end + 25.0) {
                        out[out.size - 1] = last.copy(end = maxOf(last.end, r.end), name = last.name ?: r.name)
                    } else out += r
                }
                return out
            }
            val up = merge(runs.filter { it.onRoute }).filter { it.end - it.start >= MIN_FLYOVER_M || isNamedFlyover(it.name) && it.end - it.start >= 60 }
            val below = merge(runs.filter { !it.onRoute })
                .filter { it.end - it.start >= MIN_FLYOVER_M }
                // If we're on a flyover, its twin carriageway next to us is not a "stay below" case.
                .filter { b -> up.none { u -> overlap(u, b) > 0.4 * (b.end - b.start) } }
            return (up + below).map {
                Flyover(it.name, it.start, it.end, it.onRoute, Geo.slice(geom, cum, it.start, it.end), source)
            }.sortedBy { it.startDistance }
        }

        private fun overlap(a: Run, b: Run) = maxOf(0.0, minOf(a.end, b.end) - maxOf(a.start, b.start))

        private fun isNamedFlyover(name: String?) =
            name != null && listOf("flyover", "elevated", "fly over").any { name.lowercase().contains(it) }
    }
}
