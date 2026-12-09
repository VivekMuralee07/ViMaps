package com.vimaps.app.data

import com.vimaps.app.routing.Geo
import com.vimaps.app.routing.OsrmClient
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException

/** A Wikipedia article about a place: short summary and a photo URL. */
data class WikiPage(val title: String, val extract: String?, val imageUrl: String?, val location: LatLon?)

/**
 * Finds the English Wikipedia article for a place (free API, CC BY-SA text, photos from
 * Wikimedia Commons). Only accepts an article that is about this place: same name (or a
 * redirect to it) and located near it, so a random article is never shown.
 */
class WikiClient(private val http: OkHttpClient = OsrmClient.defaultHttp) {
    private val cache = HashMap<String, WikiPage?>()

    @Volatile private var pausedUntil = 0L

    /** Null when there is no article; failures (offline, rate limited) are not cached so they are retried later. */
    fun lookup(name: String, at: LatLon): WikiPage? {
        if (name.length < 3 || name in SKIP) return null
        val key = "$name@${(at.lat * 1000).toInt()},${(at.lon * 1000).toInt()}"
        synchronized(cache) { if (cache.containsKey(key)) return cache[key] }
        if (System.currentTimeMillis() < pausedUntil) return null
        val page = try {
            // 1) The article with this title (following redirects, e.g. "Lalbagh" → "Lal Bagh").
            pages(get(base().addQueryParameter("titles", name).addQueryParameter("redirects", "1")))
                .firstOrNull { it.location != null && Geo.distance(it.location, at) < 1_500 }
            // 2) Otherwise an article geotagged near the place whose title matches the name.
                ?: pages(get(base().addQueryParameter("generator", "geosearch")
                    .addQueryParameter("ggscoord", String.format(java.util.Locale.US, "%.6f|%.6f", at.lat, at.lon))
                    .addQueryParameter("ggsradius", "500").addQueryParameter("ggslimit", "15")))
                    .filter { matches(name, it.title) }.minByOrNull { p -> p.location?.let { Geo.distance(it, at) } ?: 1e9 }
        } catch (e: Exception) {
            if (e is RateLimited) pausedUntil = System.currentTimeMillis() + 10 * 60_000
            return null
        }
        synchronized(cache) {
            if (cache.size > 200) cache.clear()
            cache[key] = page
        }
        return page
    }

    private class RateLimited : IOException("Wikipedia rate limit")

    fun image(url: String): ByteArray =
        http.newCall(Request.Builder().url(url).header("User-Agent", OsrmClient.USER_AGENT).build()).execute().use { r ->
            if (!r.isSuccessful) throw IOException("Image HTTP ${r.code}")
            r.body?.bytes() ?: throw IOException("Empty image")
        }

    private fun base() = API.toHttpUrl().newBuilder()
        .addQueryParameter("action", "query").addQueryParameter("format", "json").addQueryParameter("formatversion", "2")
        .addQueryParameter("prop", "pageimages|extracts|coordinates")
        .addQueryParameter("piprop", "thumbnail").addQueryParameter("pithumbsize", "800")
        .addQueryParameter("exintro", "1").addQueryParameter("explaintext", "1").addQueryParameter("exsentences", "3")
        .addQueryParameter("exlimit", "20").addQueryParameter("colimit", "20")

    private fun get(url: okhttp3.HttpUrl.Builder): String =
        http.newCall(Request.Builder().url(url.build()).header("User-Agent", OsrmClient.USER_AGENT).build()).execute().use { r ->
            if (r.code == 429) throw RateLimited()
            if (!r.isSuccessful) throw IOException("Wikipedia HTTP ${r.code}")
            val body = r.body?.string() ?: throw IOException("Empty Wikipedia response")
            // The API sometimes answers a throttled request with 200 and a plain-text notice.
            if (!body.trimStart().startsWith("{")) throw RateLimited()
            body
        }

    companion object {
        const val API = "https://en.wikipedia.org/w/api.php"
        private val SKIP = setOf("Selected location", "Your location", "Home", "Work")
        private val STOP = setOf("the", "of", "and", "road", "main", "cross", "station", "metro", "bengaluru", "bangalore", "karnataka",
            "india", "nagar", "layout", "block", "stage", "phase", "sector", "junction", "circle", "new", "old")

        fun pages(json: String): List<WikiPage> {
            val arr = JSONObject(json).optJSONObject("query")?.optJSONArray("pages") ?: return emptyList()
            return (0 until arr.length()).map { arr.getJSONObject(it) }.filter { !it.has("missing") && !it.optBoolean("missing") }.map { p ->
                val c = p.optJSONArray("coordinates")?.optJSONObject(0)
                WikiPage(
                    p.optString("title"),
                    p.optString("extract").trim().takeIf { it.length > 20 },
                    p.optJSONObject("thumbnail")?.optString("source")?.takeIf { it.startsWith("http") },
                    c?.let { LatLon(it.getDouble("lat"), it.getDouble("lon")) },
                )
            }
        }

        private fun tokens(s: String) = s.lowercase().replace(Regex("[^a-z0-9 ]"), " ").split(' ').filter { it.length >= 3 && it !in STOP }.toSet()

        /** Title is about the place: most words of each appear in the other. */
        fun matches(name: String, title: String): Boolean {
            val a = tokens(name); val b = tokens(title.substringBefore(" ("))
            if (a.isEmpty() || b.isEmpty()) return false
            val shared = a.intersect(b)
            return shared.any { it.length >= 4 } && shared.size * 2 >= b.size && shared.size * 2 >= a.size
        }
    }
}
