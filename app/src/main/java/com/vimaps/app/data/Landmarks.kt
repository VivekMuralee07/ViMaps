package com.vimaps.app.data

import com.vimaps.app.routing.OsrmClient
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException

/** A landmark building's real outline and height, from OpenStreetMap. */
data class LandmarkShape(
    val name: String,
    val outline: List<LatLon>,
    /** Height of the main body (m). */
    val height: Double,
    val minHeight: Double = 0.0,
    /** A dome on top: centre, radius and top height (m). */
    val dome: Dome? = null,
)

data class Dome(val centre: LatLon, val radius: Double, val top: Double)

/**
 * Footprints of Bengaluru's best-known buildings (Vidhana Soudha, the High Court, Bangalore
 * Palace…) so ViMaps can draw them in sandstone, with Vidhana Soudha's central dome on top.
 * Cached on the phone for 60 days.
 */
class LandmarkRepository(
    private val cacheFile: File,
    private val http: OkHttpClient = OsrmClient.defaultHttp,
    private val overpassUrl: String = "https://overpass-api.de/api/interpreter",
) {
    fun cached(): List<LandmarkShape>? = runCatching { cacheFile.takeIf { it.exists() }?.readText()?.let(::parse) }.getOrNull()

    fun isStale() = !cacheFile.exists() || System.currentTimeMillis() - cacheFile.lastModified() > 60L * 24 * 3600_000

    fun fetch(): List<LandmarkShape> {
        val req = Request.Builder().url(overpassUrl).header("User-Agent", OsrmClient.USER_AGENT)
            .post(FormBody.Builder().add("data", QUERY).build()).build()
        val body = http.newCall(req).execute().use { r ->
            if (!r.isSuccessful) throw IOException("Overpass HTTP ${r.code}")
            r.body?.string() ?: throw IOException("Empty Overpass response")
        }
        val shapes = parse(body)
        if (shapes.isNotEmpty()) runCatching { cacheFile.writeText(body) }
        return shapes
    }

    companion object {
        private const val NAMES = "Vidhana Soudha|Vikasa Soudha|Attara Kacheri|High Court of Karnataka|Karnataka High Court|" +
            "Bangalore Palace|Bengaluru Palace|Glass House|Tipu Sultan|Bull Temple|Dodda Basavana|Radha Krishna|Town Hall|Mayo Hall|" +
            "Central College|St. Mary's Basilica|St Mary's Basilica"
        val QUERY = """
            [out:json][timeout:40];
            way["building"]["name"~"^($NAMES)",i](12.90,77.53,13.03,77.64);
            out geom;
        """.trimIndent()

        fun parse(json: String): List<LandmarkShape> {
            val els = JSONObject(json).optJSONArray("elements") ?: JSONArray()
            val out = ArrayList<LandmarkShape>()
            for (i in 0 until els.length()) {
                val e = els.getJSONObject(i)
                val t = e.optJSONObject("tags") ?: continue
                val g = e.optJSONArray("geometry") ?: continue
                val ring = (0 until g.length()).map { g.getJSONObject(it).let { p -> LatLon(p.getDouble("lat"), p.getDouble("lon")) } }
                if (ring.size < 4) continue
                val name = t.optString("name")
                val tagged = t.optString("height").let { com.vimaps.app.routing.RouteExtrasClient.parseMaxspeed(it)?.toDouble() }
                val levels = t.optString("building:levels").toDoubleOrNull()
                var height = tagged ?: levels?.let { it * 4.2 } ?: 18.0
                var dome: Dome? = null
                if (name.contains("Vidhana Soudha", ignoreCase = true)) {
                    // The central dome tops out around 46 m above a ~30 m main block.
                    val top = if ((tagged ?: 0.0) >= 40) tagged!! else 46.0
                    height = if ((tagged ?: 0.0) >= 40) top - 16 else (tagged ?: 30.0).coerceAtMost(32.0)
                    val lat = ring.map { it.lat }; val lon = ring.map { it.lon }
                    dome = Dome(LatLon((lat.max() + lat.min()) / 2, (lon.max() + lon.min()) / 2), 13.0, top)
                }
                out += LandmarkShape(name, ring, height, t.optString("min_height").toDoubleOrNull() ?: 0.0, dome)
            }
            return out
        }
    }
}
