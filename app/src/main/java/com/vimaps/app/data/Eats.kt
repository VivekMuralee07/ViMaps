package com.vimaps.app.data

import com.vimaps.app.routing.Geo
import okhttp3.HttpUrl.Companion.toHttpUrl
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
    FUEL("Petrol pump", "⛽", "#FF7A45"),
    EV("EV charging", "🔌", "#2EE6C5"),
    TOILET("Toilet", "🚻", "#7FA8FF"),
    ATM("ATM", "🏧", "#4FC3F7"),
    BANK("Bank", "🏦", "#4FC3F7"),
    HOSPITAL("Hospital", "🏥", "#FF5C6C"),
    CLINIC("Clinic", "🩺", "#FF8A9A"),
    PHARMACY("Pharmacy", "💊", "#5CD68A"),
    PARKING("Parking", "🅿️", "#5B8CFF"),
}

/** What the Nearby panel looks for. Each has two search radii (metres). */
enum class NearbyCategory(val label: String, val title: String, val emoji: String, val radii: List<Int>) {
    FOOD("Food", "Food", "🍽", listOf(500, 1000)),
    PETROL("Petrol", "Petrol pumps", "⛽", listOf(2000, 5000)),
    EV("EV charging", "EV charging", "🔌", listOf(2000, 5000)),
    TOILETS("Toilets", "Toilets", "🚻", listOf(500, 1000)),
    ATM("ATM", "ATMs & banks", "🏧", listOf(500, 1000)),
    HOSPITAL("Hospitals", "Hospitals & clinics", "🏥", listOf(1000, 3000)),
    PHARMACY("Pharmacy", "Pharmacies", "💊", listOf(500, 1000)),
    PARKING("Parking", "Parking", "🅿️", listOf(500, 1000));

    /** Photon osm_tag filters, one request per group (Photon returns at most 50 per request). */
    val photonGroups: List<List<String>> get() = when (this) {
        FOOD -> listOf(listOf("amenity:restaurant"), listOf("amenity:cafe", "amenity:fast_food", "amenity:food_court"),
            listOf("shop:bakery", "shop:confectionery", "shop:pastry", "shop:beverages", "amenity:ice_cream"))
        PETROL -> listOf(listOf("amenity:fuel"))
        EV -> listOf(listOf("amenity:charging_station"))
        TOILETS -> listOf(listOf("amenity:toilets"))
        ATM -> listOf(listOf("amenity:atm"), listOf("amenity:bank"))
        HOSPITAL -> listOf(listOf("amenity:hospital", "healthcare:hospital"), listOf("amenity:clinic", "amenity:doctors", "healthcare:clinic"))
        PHARMACY -> listOf(listOf("amenity:pharmacy", "shop:chemist"))
        PARKING -> listOf(listOf("amenity:parking", "amenity:motorcycle_parking"))
    }

    /** Overpass filters (without the area), one per line. */
    val filters: List<String> get() = when (this) {
        FOOD -> listOf("""["amenity"~"^(restaurant|cafe|fast_food|food_court|ice_cream)$"]["name"]""", """["shop"~"^(bakery|confectionery|pastry|beverages)$"]["name"]""")
        PETROL -> listOf("""["amenity"="fuel"]""")
        EV -> listOf("""["amenity"="charging_station"]""")
        TOILETS -> listOf("""["amenity"="toilets"]""")
        ATM -> listOf("""["amenity"="atm"]""", """["amenity"="bank"]["name"]""")
        HOSPITAL -> listOf("""["amenity"~"^(hospital|clinic|doctors)$"]["name"]""", """["healthcare"~"^(hospital|clinic)$"]["name"]""")
        PHARMACY -> listOf("""["amenity"="pharmacy"]""", """["shop"="chemist"]["name"]""")
        PARKING -> listOf("""["amenity"~"^(parking|motorcycle_parking)$"]["access"!~"^(private|no|customers)$"]""")
    }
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
    /** Short facts for non-food places: brand, fuels, sockets, fee, 24 hours… */
    val details: List<String> = emptyList(),
) {
    /** True/false from the posted opening hours; null when they're missing or too complex to read. */
    fun openAt(t: LocalDateTime): Boolean? = hours?.let { OpeningHours.isOpen(it, t) }
    val cuisineLabel: String get() = cuisine.take(3).joinToString(", ") { c ->
        c.replace('_', ' ').replaceFirstChar { it.uppercase() }
    }
}

/** Places of a [NearbyCategory] around a point from OpenStreetMap (Overpass). No ratings or reviews: OSM has none. */
class EatsClient(
    private val http: OkHttpClient = com.vimaps.app.routing.OsrmClient.defaultHttp,
    private val photonUrl: String = "https://photon.komoot.io/reverse",
    private val tiles: TilePois? = null,
) {
    /** Photon is only a fallback now: don't wait long for it. */
    private val photonHttp = http.newBuilder().callTimeout(12, TimeUnit.SECONDS).build()

    private val cache = LinkedHashMap<String, Pair<Long, List<Eatery>>>()
    private fun key(centre: LatLon, radius: Int, category: NearbyCategory) =
        String.format(java.util.Locale.US, "%s,%.4f,%.4f,%d", category.name, centre.lat, centre.lon, radius)

    /** Cached result (with details) from the last 30 minutes, if any. */
    fun cached(centre: LatLon, radius: Int, category: NearbyCategory): List<Eatery>? =
        synchronized(cache) { cache[key(centre, radius, category)] }?.takeIf { System.currentTimeMillis() - it.first < 30 * 60_000 }?.second

    /**
     * Finds places quickly: first from the map's own vector tiles (fast and cached, see
     * [TilePois]), then from Photon (komoot's OpenStreetMap search), then Overpass.
     */
    fun find(centre: LatLon, radius: Int, category: NearbyCategory): List<Eatery> {
        cached(centre, radius, category)?.let { return it }
        tiles?.let { t -> runCatching { t.find(centre, radius, category) }.getOrNull()?.let { return it } }
        val photon = runCatching {
            // One request per group: Photon returns at most 50 per request, nearest first.
            val pool = java.util.concurrent.Executors.newFixedThreadPool(category.photonGroups.size)
            try {
                category.photonGroups.map { tags -> pool.submit<String> { photon(centre, radius, tags) } }
                    .map { parsePhoton(it.get(), centre) }.flatten()
            } finally { pool.shutdown() }
        }
        photon.getOrNull()?.let { list -> return tidy(list).filter { it.distance <= radius * 1.05 } }
        // Photon down: try Overpass once (it is often overloaded).
        val body = Overpass.query(query(centre, radius, category), timeoutSec = 30, rounds = 1)
        return parse(body, centre).also { remember(centre, radius, category, it) }
    }

    /**
     * Cuisine, veg, opening hours, phone, brand… from Overpass, merged into [list]. Null if no
     * Overpass server answered in time; the basic list stays as it is then.
     */
    fun details(list: List<Eatery>, centre: LatLon, radius: Int, category: NearbyCategory): List<Eatery>? {
        val body = runCatching { Overpass.query(query(centre, radius, category), timeoutSec = 25, rounds = 1) }.getOrNull() ?: return null
        val rich = runCatching { parse(body, centre) }.getOrNull() ?: return null
        val byId = rich.associateBy { it.id }
        val merged = list.map { byId[it.id] ?: it } + rich.filter { r -> list.none { it.id == r.id } }
        return tidy(merged).also { remember(centre, radius, category, it) }
    }

    private fun remember(centre: LatLon, radius: Int, category: NearbyCategory, list: List<Eatery>) =
        synchronized(cache) { cache[key(centre, radius, category)] = System.currentTimeMillis() to list }

    private fun photon(centre: LatLon, radius: Int, tags: List<String>): String {
        val url = photonUrl.toHttpUrl().newBuilder()
            .addQueryParameter("lat", String.format(java.util.Locale.US, "%.6f", centre.lat))
            .addQueryParameter("lon", String.format(java.util.Locale.US, "%.6f", centre.lon))
            .addQueryParameter("radius", String.format(java.util.Locale.US, "%.2f", radius / 1000.0))
            .addQueryParameter("limit", "50")
            .apply { tags.forEach { addQueryParameter("osm_tag", it) } }
            .build()
        val req = Request.Builder().url(url).header("User-Agent", com.vimaps.app.routing.OsrmClient.USER_AGENT).build()
        return photonHttp.newCall(req).execute().use { r ->
            if (!r.isSuccessful) throw IOException("Photon HTTP ${r.code}")
            r.body?.string() ?: throw IOException("Empty Photon response")
        }
    }

    companion object {
        fun query(c: LatLon, radius: Int, category: NearbyCategory = NearbyCategory.FOOD): String {
            val a = String.format(java.util.Locale.US, "around:%d,%.6f,%.6f", radius, c.lat, c.lon)
            return "[out:json][timeout:30];\n(\n" + category.filters.joinToString("") { "  nwr($a)$it;\n" } + ");\nout center tags 300;"
        }

        /** Photon GeoJSON → the same shape as Overpass elements, then the shared parser. */
        fun parsePhoton(json: String, centre: LatLon): List<Eatery> {
            val feats = JSONObject(json).optJSONArray("features") ?: return emptyList()
            val els = org.json.JSONArray()
            for (i in 0 until feats.length()) {
                val f = feats.getJSONObject(i)
                val pr = f.optJSONObject("properties") ?: continue
                val c = f.optJSONObject("geometry")?.optJSONArray("coordinates") ?: continue
                val tags = JSONObject()
                pr.optString("osm_key").takeIf { it.isNotEmpty() }?.let { tags.put(it, pr.optString("osm_value")) }
                pr.optString("name").takeIf { it.isNotEmpty() }?.let { tags.put("name", it) }
                pr.optString("housenumber").takeIf { it.isNotEmpty() }?.let { tags.put("addr:housenumber", it) }
                pr.optString("street").takeIf { it.isNotEmpty() }?.let { tags.put("addr:street", it) }
                (pr.optString("locality").ifEmpty { pr.optString("district") }).takeIf { it.isNotEmpty() }?.let { tags.put("addr:suburb", it) }
                els.put(JSONObject().put("type", when (pr.optString("osm_type")) { "W" -> "way"; "R" -> "relation"; else -> "node" })
                    .put("id", pr.optLong("osm_id")).put("lat", c.getDouble(1)).put("lon", c.getDouble(0)).put("tags", tags))
            }
            return parse(JSONObject().put("elements", els).toString(), centre)
        }

        /** Nearest first, one entry per outlet. */
        fun tidy(list: List<Eatery>): List<Eatery> =
            list.distinctBy { it.id }.sortedBy { it.distance }
                .distinctBy { it.name.lowercase() to (it.location.lat * 2000).toInt() to (it.location.lon * 2000).toInt() }

        fun parse(json: String, centre: LatLon): List<Eatery> {
            val els = JSONObject(json).optJSONArray("elements") ?: return emptyList()
            val out = ArrayList<Eatery>()
            for (i in 0 until els.length()) {
                val e = els.getJSONObject(i)
                val tags = e.optJSONObject("tags") ?: continue
                fun tag(k: String) = tags.optString(k).trim().takeIf { it.isNotEmpty() }
                val amenity = tag("amenity"); val shop = tag("shop"); val healthcare = tag("healthcare")
                val brand = tag("brand:en") ?: tag("brand") ?: tag("operator")
                val generic = when (amenity) {
                    "fuel" -> brand?.let { "$it petrol pump" } ?: "Petrol pump"
                    "charging_station" -> brand?.let { "$it EV charging" } ?: "EV charging point"
                    "toilets" -> "Public toilet"
                    "atm" -> brand?.let { "$it ATM" } ?: "ATM"
                    "parking" -> "Parking"
                    "motorcycle_parking" -> "Two-wheeler parking"
                    "pharmacy" -> "Pharmacy"
                    else -> null
                }
                val name = tag("name:en") ?: tag("name") ?: generic ?: continue
                val lat = if (e.has("lat")) e.getDouble("lat") else e.optJSONObject("center")?.optDouble("lat") ?: continue
                val lon = if (e.has("lon")) e.getDouble("lon") else e.optJSONObject("center")?.optDouble("lon") ?: continue
                val p = LatLon(lat, lon)
                val cuisine = tag("cuisine")?.split(';')?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()
                val kind = when {
                    amenity == "fuel" -> EatKind.FUEL
                    amenity == "charging_station" -> EatKind.EV
                    amenity == "toilets" -> EatKind.TOILET
                    amenity == "atm" -> EatKind.ATM
                    amenity == "bank" -> EatKind.BANK
                    amenity == "hospital" || healthcare == "hospital" -> EatKind.HOSPITAL
                    amenity == "clinic" || amenity == "doctors" || healthcare == "clinic" -> EatKind.CLINIC
                    amenity == "pharmacy" || shop == "chemist" -> EatKind.PHARMACY
                    amenity == "parking" || amenity == "motorcycle_parking" -> EatKind.PARKING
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
                val details = ArrayList<String>()
                when (kind) {
                    EatKind.FUEL -> {
                        if (brand != null && !name.contains(brand, true)) details += brand
                        if (tag("fuel:cng") == "yes") details += "CNG"
                        if (tag("fuel:lpg") == "yes") details += "LPG"
                        if (tag("fuel:diesel") == "yes") details += "Diesel"
                    }
                    EatKind.EV -> {
                        if (brand != null && !name.contains(brand, true)) details += brand
                        tags.keys().asSequence().filter { it.startsWith("socket:") && it.indexOf(":", 7) < 0 }
                            .map { it.removePrefix("socket:").replace('_', ' ').uppercase() }.take(3).forEach { details += it }
                        tag("capacity")?.let { details += "$it points" }
                    }
                    EatKind.TOILET -> {
                        when (tag("fee")) { "yes" -> details += "Paid"; "no" -> details += "Free" }
                        if (tag("wheelchair") == "yes") details += "Wheelchair access"
                        if (tag("female") == "yes" && tag("male") == "yes" || tag("unisex") == "yes") details += "All genders"
                    }
                    EatKind.HOSPITAL -> if (tag("emergency") == "yes") details += "Emergency"
                    EatKind.PARKING -> {
                        when (tag("fee")) { "yes" -> details += "Paid"; "no" -> details += "Free" }
                        when (tag("parking")) { "multi-storey" -> details += "Multi-level"; "underground" -> details += "Basement" }
                        tag("capacity")?.let { details += "$it spaces" }
                    }
                    EatKind.ATM, EatKind.BANK -> if (brand != null && !name.contains(brand, true)) details += brand
                    else -> Unit
                }
                if (tag("opening_hours") == "24/7") details += "24 hours"
                out += Eatery(
                    "${e.optString("type")}/${e.optLong("id")}", name, kind, p, Geo.distance(centre, p), cuisine, veg,
                    tag("opening_hours"), tag("phone") ?: tag("contact:phone"), tag("website") ?: tag("contact:website"), addr, details,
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
