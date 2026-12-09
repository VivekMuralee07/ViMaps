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
    private val http: OkHttpClient = OkHttpClient.Builder().callTimeout(45, TimeUnit.SECONDS).build(),
) {
    private val cache = LinkedHashMap<String, Pair<Long, List<Eatery>>>()

    fun fetch(centre: LatLon, radius: Int = 1000, category: NearbyCategory = NearbyCategory.FOOD): List<Eatery> {
        val key = String.format(java.util.Locale.US, "%s,%.4f,%.4f,%d", category.name, centre.lat, centre.lon, radius)
        synchronized(cache) { cache[key] }?.let { (t, l) -> if (System.currentTimeMillis() - t < 30 * 60_000) return l }
        val body = Overpass.query(query(centre, radius, category), timeoutSec = 45)
        val list = parse(body, centre)
        synchronized(cache) { cache[key] = System.currentTimeMillis() to list }
        return list
    }

    companion object {
        fun query(c: LatLon, radius: Int, category: NearbyCategory = NearbyCategory.FOOD): String {
            val a = String.format(java.util.Locale.US, "around:%d,%.6f,%.6f", radius, c.lat, c.lon)
            return "[out:json][timeout:30];\n(\n" + category.filters.joinToString("") { "  nwr($a)$it;\n" } + ");\nout center tags 300;"
        }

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
