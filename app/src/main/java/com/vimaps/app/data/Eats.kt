package com.vimaps.app.data

import com.vimaps.app.routing.Geo
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit

enum class EatKind(val label: String, val emoji: String, val colour: String) {
    RESTAURANT("Restaurant", "🍽", "#FF8A3D"),
    CAFE("Café", "☕", "#B07A4F"),
    FAST_FOOD("Quick bites", "🍔", "#FFB020"),
    FOOD_COURT("Food court", "🍱", "#FF6B8B"),
    SWEETS("Bakery & sweets", "🥐", "#E8A0FF"),
    ICE_CREAM("Ice cream & juice", "🍦", "#5AD1FF"),
}

enum class Veg { PURE_VEG, VEG_OPTIONS, NON_VEG }

data class Eatery(
    val id: String,
    val name: String,
    val kind: EatKind,
    val location: LatLon,
    /** Straight-line metres from the place you searched around. */
    val distance: Double,
    val cuisine: List<String> = emptyList(),
    val veg: Veg? = null,
    val hours: String? = null,
    val phone: String? = null,
    val website: String? = null,
    val address: String? = null,
) {
    /** True/false from the posted opening hours; null when they're missing or too complex to read. */
    fun openAt(t: LocalDateTime): Boolean? = hours?.let { OpeningHours.isOpen(it, t) }
    val cuisineLabel: String get() = cuisine.take(3).joinToString(", ") { c ->
        c.replace('_', ' ').replaceFirstChar { it.uppercase() }
    }
}

/** Food places around a point from OpenStreetMap (Overpass). No ratings or reviews: OSM has none. */
class EatsClient(
    private val overpassUrl: String = "https://overpass-api.de/api/interpreter",
    private val http: OkHttpClient = OkHttpClient.Builder().callTimeout(45, TimeUnit.SECONDS).build(),
) {
    private val cache = LinkedHashMap<String, Pair<Long, List<Eatery>>>()

    fun fetch(centre: LatLon, radius: Int = 1000): List<Eatery> {
        val key = String.format(java.util.Locale.US, "%.4f,%.4f,%d", centre.lat, centre.lon, radius)
        cache[key]?.let { (t, l) -> if (System.currentTimeMillis() - t < 30 * 60_000) return l }
        val req = Request.Builder().url(overpassUrl)
            .post(FormBody.Builder().add("data", query(centre, radius)).build())
            .header("User-Agent", "ViMaps/1.0 (Android; personal use)").build()
        val body = http.newCall(req).execute().use { r ->
            if (!r.isSuccessful) throw IOException("Overpass HTTP ${r.code}")
            r.body?.string() ?: throw IOException("Empty Overpass response")
        }
        return parse(body, centre).also { cache[key] = System.currentTimeMillis() to it }
    }

    companion object {
        fun query(c: LatLon, radius: Int): String {
            val a = String.format(java.util.Locale.US, "around:%d,%.6f,%.6f", radius, c.lat, c.lon)
            return """
                [out:json][timeout:30];
                (
                  nwr($a)["amenity"~"^(restaurant|cafe|fast_food|food_court|ice_cream)$"]["name"];
                  nwr($a)["shop"~"^(bakery|confectionery|pastry|beverages)$"]["name"];
                );
                out center tags;
            """.trimIndent()
        }

        fun parse(json: String, centre: LatLon): List<Eatery> {
            val els = JSONObject(json).optJSONArray("elements") ?: return emptyList()
            val out = ArrayList<Eatery>()
            for (i in 0 until els.length()) {
                val e = els.getJSONObject(i)
                val tags = e.optJSONObject("tags") ?: continue
                fun tag(k: String) = tags.optString(k).trim().takeIf { it.isNotEmpty() }
                val name = tag("name:en") ?: tag("name") ?: continue
                val lat = if (e.has("lat")) e.getDouble("lat") else e.optJSONObject("center")?.optDouble("lat") ?: continue
                val lon = if (e.has("lon")) e.getDouble("lon") else e.optJSONObject("center")?.optDouble("lon") ?: continue
                val p = LatLon(lat, lon)
                val amenity = tag("amenity"); val shop = tag("shop")
                val cuisine = tag("cuisine")?.split(';')?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()
                val kind = when {
                    amenity == "cafe" -> EatKind.CAFE
                    amenity == "fast_food" -> EatKind.FAST_FOOD
                    amenity == "food_court" -> EatKind.FOOD_COURT
                    amenity == "ice_cream" || shop == "beverages" || cuisine.any { it == "juice" || it == "ice_cream" } -> EatKind.ICE_CREAM
                    shop != null -> EatKind.SWEETS
                    else -> EatKind.RESTAURANT
                }
                val veg = when {
                    tag("diet:vegetarian") == "only" || tag("diet:vegan") == "only" -> Veg.PURE_VEG
                    tag("diet:vegetarian") in setOf("yes", "limited") -> Veg.VEG_OPTIONS
                    tag("diet:vegetarian") == "no" -> Veg.NON_VEG
                    cuisine.any { it == "vegetarian" || it == "vegan" } -> Veg.PURE_VEG
                    else -> null
                }
                val addr = listOfNotNull(tag("addr:housenumber"), tag("addr:street"), tag("addr:suburb") ?: tag("addr:city")).joinToString(", ").ifEmpty { null }
                out += Eatery(
                    "${e.optString("type")}/${e.optLong("id")}", name, kind, p, Geo.distance(centre, p), cuisine, veg,
                    tag("opening_hours"), tag("phone") ?: tag("contact:phone"), tag("website") ?: tag("contact:website"), addr,
                )
            }
            // Chains sometimes map the same outlet as a node and a building: keep one.
            return out.sortedBy { it.distance }.distinctBy { it.name.lowercase() to (it.location.lat * 2000).toInt() to (it.location.lon * 2000).toInt() }
        }
    }
}

/**
 * Reads the common forms of OpenStreetMap opening_hours, e.g. "24/7", "Mo-Su 07:00-22:30",
 * "Mo-Fr 11:00-15:00,19:00-23:00; Sa,Su 08:00-23:00", "Tu off". Anything it can't read
 * confidently (months, holidays only, sunrise…) gives null rather than a guess.
 */
object OpeningHours {
    private val DAYS = listOf("Mo", "Tu", "We", "Th", "Fr", "Sa", "Su")

    fun isOpen(spec: String, t: LocalDateTime): Boolean? {
        val s = spec.trim()
        if (s == "24/7") return true
        val today = t.dayOfWeek
        val minute = t.hour * 60 + t.minute
        var result: Boolean? = null
        var understood = false
        for (raw in s.split(';')) {
            val rule = raw.trim().removeSuffix(",")
            if (rule.isEmpty()) continue
            if (rule.startsWith("PH") || rule.startsWith("SH")) continue // holidays: ignore
            val m = Regex("""^((?:(?:Mo|Tu|We|Th|Fr|Sa|Su)(?:-(?:Mo|Tu|We|Th|Fr|Sa|Su))?,?)+)?\s*(.*)$""").find(rule) ?: return null
            val dayPart = m.groupValues[1].trimEnd(',')
            val timePart = m.groupValues[2].trim().removePrefix(",").trim()
            val days = if (dayPart.isEmpty()) DayOfWeek.entries.toSet() else parseDays(dayPart) ?: return null
            // A range that runs past midnight also covers early hours of the next day.
            val yesterday = today.minus(1)
            if (timePart == "off" || timePart == "closed") {
                if (today in days) { result = false }
                understood = true
                continue
            }
            if (timePart == "24/7" || timePart == "00:00-24:00") {
                if (today in days) result = true
                understood = true
                continue
            }
            val ranges = timePart.split(',').map { it.trim() }
            var openNow = false
            for (r in ranges) {
                val tm = Regex("""^(\d{1,2}):(\d{2})\s*-\s*(\d{1,2}):(\d{2})\+?$""").find(r) ?: return null
                val a = tm.groupValues[1].toInt() * 60 + tm.groupValues[2].toInt()
                var b = tm.groupValues[3].toInt() * 60 + tm.groupValues[4].toInt()
                if (b <= a) b += 1440
                if (today in days && minute >= a && minute < b) openNow = true
                if (yesterday in days && b > 1440 && minute < b - 1440) openNow = true
            }
            understood = true
            // Later rules override earlier ones for the days they name (OSM semantics).
            if (today in days || (yesterday in days && openNow)) result = openNow
        }
        return if (understood) result ?: false else null
    }

    private fun parseDays(s: String): Set<DayOfWeek>? {
        val out = HashSet<DayOfWeek>()
        for (part in s.split(',')) {
            val p = part.trim()
            if (p.isEmpty()) continue
            val ends = p.split('-')
            val a = DAYS.indexOf(ends[0]); if (a < 0) return null
            val b = if (ends.size > 1) DAYS.indexOf(ends[1]).also { if (it < 0) return null } else a
            var i = a
            while (true) { out += DayOfWeek.of(i + 1); if (i == b) break; i = (i + 1) % 7 }
        }
        return out
    }
}
