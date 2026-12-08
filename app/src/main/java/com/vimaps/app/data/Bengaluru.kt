package com.vimaps.app.data

/** A geographic point (WGS84). */
data class LatLon(val lat: Double, val lon: Double)

/** A named place shown in search and used for landmark hints in route narration. */
data class Place(
    val name: String,
    val area: String,
    val location: LatLon,
    val category: Category = Category.LANDMARK,
) {
    enum class Category { LANDMARK, JUNCTION, TRANSIT, PARK, SHOPPING, TECH, CUSTOM }
}

/** Camera definition used for the opening fly-in and the "home" button. */
data class CameraSpec(
    val center: LatLon,
    val zoom: Double,
    val pitch: Double,
    val bearing: Double,
)

/**
 * ViMaps launches with Bengaluru as its first (and currently only) target city.
 * Everything city-specific lives here so more cities can be added later.
 */
object Bengaluru {
    const val NAME = "Bengaluru"

    /** Search and routing are restricted to this bounding box (west, south, east, north). */
    const val WEST = 77.30
    const val SOUTH = 12.70
    const val EAST = 77.90
    const val NORTH = 13.30

    /** Camera at the start of the intro animation: high above the Deccan plateau. */
    val introStart = CameraSpec(LatLon(12.90, 77.45), zoom = 9.2, pitch = 0.0, bearing = 0.0)

    /** Camera at the end of the intro: low, tilted view over Vidhana Soudha and Cubbon Park. */
    val home = CameraSpec(LatLon(12.97710, 77.59310), zoom = 16.15, pitch = 62.0, bearing = -28.0)

    fun contains(p: LatLon) = p.lat in SOUTH..NORTH && p.lon in WEST..EAST

    /**
     * Well-known Bengaluru places. Coordinates are approximate (within ~100 m), which is
     * enough for quick search and for "near X" landmark hints in the route narration.
     */
    val places: List<Place> = listOf(
        Place("Vidhana Soudha", "Ambedkar Veedhi", LatLon(12.9796, 77.5906)),
        Place("Cubbon Park", "Kasturba Road", LatLon(12.9763, 77.5929), Place.Category.PARK),
        Place("Lalbagh Botanical Garden", "Mavalli", LatLon(12.9507, 77.5848), Place.Category.PARK),
        Place("Bangalore Palace", "Vasanth Nagar", LatLon(12.9987, 77.5921)),
        Place("M. Chinnaswamy Stadium", "MG Road", LatLon(12.9788, 77.5996)),
        Place("MG Road Metro", "MG Road", LatLon(12.9755, 77.6066), Place.Category.TRANSIT),
        Place("UB City", "Vittal Mallya Road", LatLon(12.9716, 77.5960), Place.Category.SHOPPING),
        Place("KSR Bengaluru City Railway Station", "Majestic", LatLon(12.9784, 77.5718), Place.Category.TRANSIT),
        Place("Kempegowda Bus Station", "Majestic", LatLon(12.9774, 77.5726), Place.Category.TRANSIT),
        Place("Kempegowda International Airport", "Devanahalli", LatLon(13.1986, 77.7066), Place.Category.TRANSIT),
        Place("Hebbal Flyover", "Hebbal", LatLon(13.0358, 77.5970), Place.Category.JUNCTION),
        Place("Mekhri Circle", "Sadashivanagar", LatLon(13.0140, 77.5843), Place.Category.JUNCTION),
        Place("Central Silk Board Junction", "BTM Layout", LatLon(12.9177, 77.6238), Place.Category.JUNCTION),
        Place("KR Puram", "Tin Factory", LatLon(13.0076, 77.6950), Place.Category.JUNCTION),
        Place("Electronic City", "Hosur Road", LatLon(12.8452, 77.6602), Place.Category.TECH),
        Place("Whitefield", "ITPL", LatLon(12.9698, 77.7500), Place.Category.TECH),
        Place("Manyata Tech Park", "Nagawara", LatLon(13.0450, 77.6200), Place.Category.TECH),
        Place("Koramangala", "Sony World Junction", LatLon(12.9352, 77.6245)),
        Place("Indiranagar 100 Feet Road", "Indiranagar", LatLon(12.9784, 77.6408), Place.Category.SHOPPING),
        Place("Jayanagar 4th Block", "Jayanagar", LatLon(12.9250, 77.5938), Place.Category.SHOPPING),
        Place("Yeshwanthpur", "Tumkur Road", LatLon(13.0285, 77.5409), Place.Category.TRANSIT),
        Place("Marathahalli Bridge", "Outer Ring Road", LatLon(12.9569, 77.7011), Place.Category.JUNCTION),
        Place("ISKCON Temple", "Rajajinagar", LatLon(13.0098, 77.5511)),
        Place("Orion Mall", "Brigade Gateway", LatLon(13.0110, 77.5550), Place.Category.SHOPPING),
        Place("Phoenix Marketcity", "Mahadevapura", LatLon(12.9975, 77.6963), Place.Category.SHOPPING),
        Place("Bannerghatta National Park", "Bannerghatta", LatLon(12.8000, 77.5770), Place.Category.PARK),
        Place("Ulsoor Lake", "Halasuru", LatLon(12.9830, 77.6200), Place.Category.PARK),
        Place("Sankey Tank", "Malleshwaram", LatLon(13.0090, 77.5730), Place.Category.PARK),
        Place("Tipu Sultan's Summer Palace", "Chamrajpet", LatLon(12.9593, 77.5737)),
        Place("Bull Temple", "Basavanagudi", LatLon(12.9425, 77.5680)),
        Place("Commercial Street", "Shivajinagar", LatLon(12.9822, 77.6083), Place.Category.SHOPPING),
        Place("Hosur Road Elevated Expressway", "Bommanahalli", LatLon(12.8920, 77.6410), Place.Category.JUNCTION),
    )

    /** Start point used when no GPS fix is available and none was chosen. */
    val DEFAULT_ORIGIN: Place get() = places.first { it.name.startsWith("KSR") }

    fun search(query: String, limit: Int = 6): List<Place> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return places.take(limit)
        return places
            .map { p ->
                val n = p.name.lowercase()
                val score = when {
                    n.startsWith(q) -> 0
                    n.split(' ', '.', '\'').any { it.startsWith(q) } -> 1
                    n.contains(q) -> 2
                    p.area.lowercase().contains(q) -> 3
                    else -> 99
                }
                score to p
            }
            .filter { it.first < 99 }
            .sortedBy { it.first }
            .map { it.second }
            .take(limit)
    }
}
