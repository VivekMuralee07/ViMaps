package com.vimaps.app.routing

import com.vimaps.app.data.Bengaluru
import com.vimaps.app.data.LatLon
import com.vimaps.app.data.Place
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Free place search restricted to Bengaluru, using two OpenStreetMap services:
 * - Photon (komoot): fast, typo-tolerant, used while typing.
 * - Nominatim (OpenStreetMap Foundation): used when you press Search, or when Photon
 *   is unreachable. Its usage policy forbids search-as-you-type, so it's never called per keystroke.
 */
class Geocoder(
    // Short timeouts: a slow/unreachable service must not stall the search box.
    private val http: OkHttpClient = OsrmClient.defaultHttp.newBuilder()
        .connectTimeout(3, TimeUnit.SECONDS).readTimeout(5, TimeUnit.SECONDS).callTimeout(6, TimeUnit.SECONDS).build(),
) {
    @Volatile private var lastNominatimCall = 0L

    /** Recent answers, so retyping or going back to a query is instant. */
    private val cache = object : LinkedHashMap<String, List<Place>>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<Place>>?) = size > 60
    }

    fun cached(service: String, query: String): List<Place>? =
        synchronized(cache) { cache["$service|${query.lowercase().trim()}"] }

    private fun remember(service: String, query: String, result: List<Place>): List<Place> =
        result.also { synchronized(cache) { cache["$service|${query.lowercase().trim()}"] = it } }

    /** Throws on network/server errors so the caller can tell "no results" from "offline". */
    fun photon(query: String, limit: Int = 10): List<Place> {
        val url = "https://photon.komoot.io/api/".toHttpUrl().newBuilder()
            .addQueryParameter("q", query)
            .addQueryParameter("limit", limit.toString())
            .addQueryParameter("lang", "en")
            .addQueryParameter("lat", Bengaluru.home.center.lat.toString())
            .addQueryParameter("lon", Bengaluru.home.center.lon.toString())
            .addQueryParameter(
                "bbox",
                String.format(Locale.US, "%.2f,%.2f,%.2f,%.2f", Bengaluru.WEST, Bengaluru.SOUTH, Bengaluru.EAST, Bengaluru.NORTH),
            )
            .build()
        cached("photon", query)?.let { return it }
        return remember("photon", query, parsePhoton(get(url.toString())))
    }

    /** Throws on network/server errors. Rate-limited to 1 request/second per the Nominatim policy. */
    fun nominatim(query: String, limit: Int = 10): List<Place> {
        cached("nominatim", query)?.let { return it }
        throttleNominatim()
        val url = "https://nominatim.openstreetmap.org/search".toHttpUrl().newBuilder()
            .addQueryParameter("q", query)
            .addQueryParameter("format", "jsonv2")
            .addQueryParameter("limit", limit.toString())
            .addQueryParameter("countrycodes", "in")
            .addQueryParameter("accept-language", "en")
            .addQueryParameter(
                "viewbox",
                String.format(Locale.US, "%.2f,%.2f,%.2f,%.2f", Bengaluru.WEST, Bengaluru.NORTH, Bengaluru.EAST, Bengaluru.SOUTH),
            )
            .addQueryParameter("bounded", "1")
            .build()
        return remember("nominatim", query, parseNominatim(get(url.toString())))
    }

    /** "What's here?": the name and address of a tapped point (one request per tap). */
    fun reverse(p: LatLon): Place? {
        throttleNominatim()
        val url = "https://nominatim.openstreetmap.org/reverse".toHttpUrl().newBuilder()
            .addQueryParameter("lat", String.format(Locale.US, "%.6f", p.lat))
            .addQueryParameter("lon", String.format(Locale.US, "%.6f", p.lon))
            .addQueryParameter("format", "jsonv2")
            .addQueryParameter("zoom", "18")
            .addQueryParameter("accept-language", "en")
            .build()
        return parseReverse(get(url.toString()), p)
    }

    private fun throttleNominatim() {
        synchronized(this) {
            val wait = 1100 - (System.currentTimeMillis() - lastNominatimCall)
            if (wait > 0) Thread.sleep(wait)
            lastNominatimCall = System.currentTimeMillis()
        }
    }

    private fun get(url: String): String =
        http.newCall(Request.Builder().url(url).header("User-Agent", OsrmClient.USER_AGENT).build()).execute().use {
            if (!it.isSuccessful) throw IOException("Search service returned HTTP ${it.code}")
            it.body?.string() ?: throw IOException("Empty search response")
        }

    companion object {
        fun parsePhoton(json: String): List<Place> {
            val features = JSONObject(json).optJSONArray("features") ?: return emptyList()
            return (0 until features.length()).mapNotNull { i ->
                val f = features.getJSONObject(i)
                val p = f.getJSONObject("properties")
                val c = f.getJSONObject("geometry").getJSONArray("coordinates")
                val name = p.optString("name").ifBlank { p.optString("street") }.ifBlank { return@mapNotNull null }
                val area = listOf("district", "locality", "suburb", "street", "city")
                    .map { p.optString(it) }.firstOrNull { it.isNotBlank() && it != name } ?: Bengaluru.NAME
                Place(name, area, LatLon(c.getDouble(1), c.getDouble(0)), Place.Category.CUSTOM)
            }.filter { Bengaluru.contains(it.location) }.distinctBy { it.name + it.area }
        }

        /** Nominatim /reverse → a Place at the tapped point [at], named after what's there. */
        fun parseReverse(json: String, at: LatLon): Place? {
            val o = JSONObject(json)
            if (o.has("error")) return null
            val parts = o.optString("display_name").split(", ").map { it.trim() }.filter { it.isNotEmpty() }
            val addr = o.optJSONObject("address")
            val name = o.optString("name").ifBlank {
                listOfNotNull(addr?.optString("house_number")?.ifBlank { null }, addr?.optString("road")?.ifBlank { null })
                    .joinToString(" ").ifBlank { parts.firstOrNull().orEmpty() }
            }.ifBlank { return null }
            val area = parts.filter { it != name && !it.all(Char::isDigit) && !name.contains(it) }
                .filterNot { it in setOf("Karnataka", "India", "Bangalore Urban", "Bengaluru", "Bangalore") }
                .take(2).joinToString(", ").ifBlank { Bengaluru.NAME }
            return Place(name, area, at, Place.Category.CUSTOM)
        }

        fun parseNominatim(json: String): List<Place> {
            val arr = JSONArray(json)
            return (0 until arr.length()).mapNotNull { i ->
                val o = arr.getJSONObject(i)
                val display = o.optString("display_name")
                val parts = display.split(", ").map { it.trim() }.filter { it.isNotEmpty() }
                val name = o.optString("name").ifBlank { parts.firstOrNull().orEmpty() }.ifBlank { return@mapNotNull null }
                // "RMZ Ecospace, Outer Ring Road, Bellandur, Bengaluru, ..." -> area = next 2 useful parts
                val area = parts.drop(1).filter { it != name && !it.all(Char::isDigit) }
                    .filterNot { it in setOf("Karnataka", "India", "Bangalore Urban") }
                    .take(2).joinToString(", ").ifBlank { Bengaluru.NAME }
                Place(name, area, LatLon(o.getString("lat").toDouble(), o.getString("lon").toDouble()), Place.Category.CUSTOM)
            }.filter { Bengaluru.contains(it.location) }.distinctBy { it.name + it.area }
        }
    }
}
