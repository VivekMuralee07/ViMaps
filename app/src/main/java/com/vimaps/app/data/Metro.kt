package com.vimaps.app.data

import com.vimaps.app.routing.OsrmClient
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException

/**
 * One Namma Metro line, drawn in its own colour. [stops] are its stations in order along
 * the line (from the OSM route relation), used for metro directions.
 */
data class MetroLine(
    val name: String,
    val colour: String,
    val segments: List<List<LatLon>>,
    val stops: List<MetroStation> = emptyList(),
    val mode: TransitMode = TransitMode.METRO,
    /** Route number for buses ("500D"). */
    val ref: String? = null,
)

enum class TransitMode { METRO, BUS }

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
        // Route relations (track geometry + ordered stops), the stop nodes with their names,
        // and the station objects themselves (nodes or building outlines).
        val QUERY = """
            [out:json][timeout:60];
            (
              relation["route"="subway"]($BBOX);
              relation["route"="light_rail"]["network"~"Namma Metro|BMRCL",i]($BBOX);
            )->.routes;
            node(r.routes)->.stops;
            (
              nwr["railway"="station"]["station"~"subway|light_rail"]($BBOX);
              nwr["railway"="station"]["network"~"Namma Metro|BMRCL",i]($BBOX);
            )->.stations;
            (.routes; .stops; .stations;);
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

        private fun cleanName(n: String) = n
            .replace(Regex("\\s*\\(?(Namma )?Metro( Station)?\\)?$", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s+Station$", RegexOption.IGNORE_CASE), "")
            .trim()

        private fun nameOf(tags: JSONObject) =
            cleanName(tags.optString("name:en").ifBlank { tags.optString("name") })

        fun parse(json: String): MetroNetwork {
            val els = JSONObject(json).optJSONArray("elements") ?: JSONArray()
            val stations = ArrayList<MetroStation>()
            val nodeNames = HashMap<Long, MetroStation>()
            val relations = ArrayList<JSONObject>()
            for (i in 0 until els.length()) {
                val e = els.getJSONObject(i)
                val tags = e.optJSONObject("tags") ?: JSONObject()
                val name = nameOf(tags)
                when (e.optString("type")) {
                    "relation" -> relations += e
                    "node" -> if (name.isNotBlank()) {
                        val st = MetroStation(name, LatLon(e.getDouble("lat"), e.getDouble("lon")))
                        nodeNames[e.optLong("id", -1)] = st
                        if (tags.optString("railway") == "station") stations += st
                    }
                    "way" -> if (name.isNotBlank() && tags.optString("railway") == "station") {
                        val g = e.optJSONArray("geometry") ?: continue
                        val pts = (0 until g.length()).map { g.getJSONObject(it).let { p -> LatLon(p.getDouble("lat"), p.getDouble("lon")) } }
                        if (pts.isNotEmpty()) stations += MetroStation(name, LatLon(pts.map { it.lat }.average(), pts.map { it.lon }.average()))
                    }
                }
            }

            /** Station name for a stop member: its own name, else the nearest station within 400 m. */
            fun stopFor(mem: JSONObject): MetroStation? {
                val at = if (mem.has("lat")) LatLon(mem.getDouble("lat"), mem.getDouble("lon")) else nodeNames[mem.optLong("ref")]?.location ?: return null
                val nearest = stations.minByOrNull { com.vimaps.app.routing.Geo.distance(it.location, at) }
                    ?.takeIf { com.vimaps.app.routing.Geo.distance(it.location, at) < 400 }
                val own = nodeNames[mem.optLong("ref")]
                return when {
                    nearest != null -> MetroStation(nearest.name, own?.location ?: at)
                    own != null -> own
                    else -> null
                }
            }

            val lines = LinkedHashMap<String, MetroLine>()
            for (e in relations) {
                val tags = e.optJSONObject("tags") ?: JSONObject()
                val name = tags.optString("name").ifBlank { tags.optString("ref", "Metro") }
                val colour = tags.optString("colour").takeIf { it.matches(Regex("#[0-9A-Fa-f]{6}")) } ?: fallbackColour(name)
                val members = e.optJSONArray("members") ?: continue
                val segs = ArrayList<List<LatLon>>()
                val stops = ArrayList<MetroStation>()
                for (m in 0 until members.length()) {
                    val mem = members.getJSONObject(m)
                    val role = mem.optString("role")
                    when (mem.optString("type")) {
                        "way" -> {
                            if (role == "platform" || role.startsWith("stop")) continue
                            val g = mem.optJSONArray("geometry") ?: continue
                            val pts = (0 until g.length()).map { g.getJSONObject(it).let { p -> LatLon(p.getDouble("lat"), p.getDouble("lon")) } }
                            if (pts.size >= 2) segs += pts
                        }
                        "node" -> if (role.startsWith("stop")) {
                            stopFor(mem)?.let { st -> if (stops.lastOrNull()?.name != st.name) stops += st }
                        }
                    }
                }
                if (segs.isEmpty() && stops.isEmpty()) continue
                // Both directions of a line share the colour: merge them under one key and keep
                // the longest ordered stop list.
                val key = colour.lowercase()
                val prev = lines[key]
                lines[key] = if (prev == null) MetroLine(shortName(name), colour, segs, stops)
                else prev.copy(segments = prev.segments + segs, stops = if (stops.size > prev.stops.size) stops else prev.stops)
            }
            val allStations = (stations + lines.values.flatMap { it.stops }).distinctBy { it.name.lowercase() }
            return MetroNetwork(lines.values.toList(), allStations)
        }

        /** "Namma Metro Purple Line: Whitefield → Challaghatta" → "Purple Line". */
        private fun shortName(name: String): String {
            Regex("(\\w+ Line)", RegexOption.IGNORE_CASE).find(name)?.let { return it.value }
            return name.substringBefore(':').trim()
        }
    }
}
