package com.vimaps.app.data

import com.vimaps.app.routing.OsrmClient
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException

/** One Namma Metro line (a direction of an OSM route=subway relation), drawn in its own colour. */
data class MetroLine(val name: String, val colour: String, val segments: List<List<LatLon>>)

data class MetroStation(val name: String, val location: LatLon)

data class MetroNetwork(val lines: List<MetroLine>, val stations: List<MetroStation>) {
    val isEmpty get() = lines.isEmpty() && stations.isEmpty()
}

/**
 * Namma Metro lines and stations from OpenStreetMap (Overpass API), cached on the phone
 * for 30 days so the overlay also shows offline.
 */
class MetroRepository(
    private val cacheFile: File,
    private val http: OkHttpClient = OsrmClient.defaultHttp,
    private val overpassUrl: String = "https://overpass-api.de/api/interpreter",
) {
    fun cached(): MetroNetwork? = runCatching { cacheFile.takeIf { it.exists() }?.readText()?.let(::parse) }.getOrNull()

    fun isStale() = !cacheFile.exists() || System.currentTimeMillis() - cacheFile.lastModified() > 30L * 24 * 3600_000

    fun fetch(): MetroNetwork {
        val req = Request.Builder().url(overpassUrl)
            .header("User-Agent", OsrmClient.USER_AGENT)
            .post(FormBody.Builder().add("data", QUERY).build())
            .build()
        val body = http.newCall(req).execute().use { r ->
            if (!r.isSuccessful) throw IOException("Overpass HTTP ${r.code}")
            r.body?.string() ?: throw IOException("Empty Overpass response")
        }
        val net = parse(body)
        if (!net.isEmpty) runCatching { cacheFile.writeText(body) }
        return net
    }

    companion object {
        private val BBOX = "${Bengaluru.SOUTH},${Bengaluru.WEST},${Bengaluru.NORTH},${Bengaluru.EAST}"
        val QUERY = """
            [out:json][timeout:40];
            (
              relation["route"="subway"]($BBOX);
              relation["route"="light_rail"]["network"~"Namma Metro|BMRCL",i]($BBOX);
              node["railway"="station"]["station"~"subway|light_rail"]($BBOX);
            );
            out geom;
        """.trimIndent()

        /** Line colours used when a relation has no `colour` tag. */
        private fun fallbackColour(name: String): String {
            val n = name.lowercase()
            return when {
                "purple" in n -> "#8E44AD"
                "green" in n -> "#22A852"
                "yellow" in n -> "#F2C200"
                "pink" in n -> "#E85A9B"
                "blue" in n -> "#2F80ED"
                "orange" in n -> "#F2994A"
                "red" in n -> "#E53935"
                else -> "#8F6BFF"
            }
        }

        fun parse(json: String): MetroNetwork {
            val els = JSONObject(json).optJSONArray("elements") ?: JSONArray()
            val lines = LinkedHashMap<String, MetroLine>()
            val stations = ArrayList<MetroStation>()
            for (i in 0 until els.length()) {
                val e = els.getJSONObject(i)
                val tags = e.optJSONObject("tags") ?: JSONObject()
                when (e.optString("type")) {
                    "relation" -> {
                        val name = tags.optString("name").ifBlank { tags.optString("ref", "Metro") }
                        val colour = tags.optString("colour").takeIf { it.matches(Regex("#[0-9A-Fa-f]{6}")) } ?: fallbackColour(name)
                        val members = e.optJSONArray("members") ?: continue
                        val segs = (0 until members.length()).mapNotNull { m ->
                            val mem = members.getJSONObject(m)
                            if (mem.optString("type") != "way") return@mapNotNull null
                            val role = mem.optString("role")
                            if (role == "platform" || role.startsWith("stop")) return@mapNotNull null
                            val g = mem.optJSONArray("geometry") ?: return@mapNotNull null
                            (0 until g.length()).map { g.getJSONObject(it).let { p -> LatLon(p.getDouble("lat"), p.getDouble("lon")) } }
                                .takeIf { it.size >= 2 }
                        }
                        if (segs.isEmpty()) continue
                        // Both directions of a line share the colour: merge them under one key.
                        val key = colour.lowercase()
                        val prev = lines[key]
                        lines[key] = if (prev == null) MetroLine(shortName(name), colour, segs) else prev.copy(segments = prev.segments + segs)
                    }
                    "node" -> {
                        val name = tags.optString("name:en").ifBlank { tags.optString("name") }
                        if (name.isNotBlank()) stations += MetroStation(name, LatLon(e.getDouble("lat"), e.getDouble("lon")))
                    }
                }
            }
            return MetroNetwork(lines.values.toList(), stations.distinctBy { it.name.lowercase() })
        }

        /** "Namma Metro Purple Line: Whitefield → Challaghatta" → "Purple Line". */
        private fun shortName(name: String): String {
            Regex("(\\w+ Line)", RegexOption.IGNORE_CASE).find(name)?.let { return it.value }
            return name.substringBefore(':').trim()
        }
    }
}
