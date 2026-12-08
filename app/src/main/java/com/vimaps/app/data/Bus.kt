package com.vimaps.app.data

import com.vimaps.app.routing.Geo
import com.vimaps.app.routing.OsrmClient
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * BMTC bus routes from OpenStreetMap (route=bus relations with their stops in order).
 * OpenStreetMap's bus data for Bengaluru is incomplete, so bus options are best-effort.
 * Cached on the phone for 30 days.
 */
class BusRepository(
    private val cacheFile: File,
    private val http: OkHttpClient = OsrmClient.defaultHttp.newBuilder().readTimeout(120, TimeUnit.SECONDS).build(),
    private val overpassUrl: String = "https://overpass-api.de/api/interpreter",
) {
    fun cached(): List<MetroLine>? = runCatching { cacheFile.takeIf { it.exists() }?.readText()?.let(::parse) }.getOrNull()

    fun isStale() = !cacheFile.exists() || System.currentTimeMillis() - cacheFile.lastModified() > 30L * 24 * 3600_000

    fun fetch(): List<MetroLine> {
        val req = Request.Builder().url(overpassUrl)
            .header("User-Agent", OsrmClient.USER_AGENT)
            .post(FormBody.Builder().add("data", QUERY).build())
            .build()
        val body = http.newCall(req).execute().use { r ->
            if (!r.isSuccessful) throw IOException("Overpass HTTP ${r.code}")
            r.body?.string() ?: throw IOException("Empty Overpass response")
        }
        val lines = parse(body)
        if (lines.isNotEmpty()) runCatching { cacheFile.writeText(body) }
        return lines
    }

    companion object {
        private val BBOX = "${Bengaluru.SOUTH},${Bengaluru.WEST},${Bengaluru.NORTH},${Bengaluru.EAST}"

        // Only member lists (no track geometry) plus the stop nodes: small enough for a phone.
        val QUERY = """
            [out:json][timeout:120];
            relation["route"="bus"]($BBOX)->.routes;
            .routes out body;
            node(r.routes);
            out body;
        """.trimIndent()

        const val BUS_COLOUR = "#2F80ED"

        fun parse(json: String): List<MetroLine> {
            val els = JSONObject(json).optJSONArray("elements") ?: JSONArray()
            val nodes = HashMap<Long, MetroStation>()
            val rels = ArrayList<JSONObject>()
            for (i in 0 until els.length()) {
                val e = els.getJSONObject(i)
                when (e.optString("type")) {
                    "node" -> {
                        val t = e.optJSONObject("tags") ?: JSONObject()
                        val name = t.optString("name:en").ifBlank { t.optString("name") }
                        if (name.isNotBlank()) nodes[e.optLong("id")] = MetroStation(name.trim(), LatLon(e.getDouble("lat"), e.getDouble("lon")))
                    }
                    "relation" -> rels += e
                }
            }
            val out = ArrayList<MetroLine>()
            for (r in rels) {
                val t = r.optJSONObject("tags") ?: JSONObject()
                val members = r.optJSONArray("members") ?: continue
                val stops = ArrayList<MetroStation>()
                for (m in 0 until members.length()) {
                    val mem = members.getJSONObject(m)
                    if (mem.optString("type") != "node") continue
                    val role = mem.optString("role")
                    if (!role.startsWith("stop") && !role.startsWith("platform")) continue
                    val st = nodes[mem.optLong("ref")] ?: continue
                    // Stop position and platform of the same stop come in pairs: keep one.
                    val last = stops.lastOrNull()
                    if (last != null && (last.name.equals(st.name, true) || Geo.distance(last.location, st.location) < 60)) continue
                    stops += st
                }
                if (stops.size < 3) continue
                val ref = t.optString("ref").ifBlank { null }
                val name = ref?.let { "Bus $it" } ?: t.optString("name").ifBlank { "Bus" }
                out += MetroLine(name, BUS_COLOUR, emptyList(), stops, TransitMode.BUS, ref)
            }
            // Each direction is its own relation; keep both (they may stop at different places).
            return out
        }
    }
}
