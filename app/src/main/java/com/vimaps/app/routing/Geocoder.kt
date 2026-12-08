package com.vimaps.app.routing

import com.vimaps.app.data.Bengaluru
import com.vimaps.app.data.LatLon
import com.vimaps.app.data.Place
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.Locale

/** Free place search with Photon (komoot, OpenStreetMap data), restricted to Bengaluru. */
class Geocoder(private val http: OkHttpClient = OsrmClient.defaultHttp) {

    fun search(query: String, limit: Int = 8): List<Place> {
        if (query.isBlank()) return emptyList()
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
        val body = http.newCall(Request.Builder().url(url).header("User-Agent", OsrmClient.USER_AGENT).build())
            .execute().use { if (it.isSuccessful) it.body?.string() else null } ?: return emptyList()
        return parse(body)
    }

    companion object {
        fun parse(json: String): List<Place> {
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
    }
}
