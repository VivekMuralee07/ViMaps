package com.vimaps.app.data

import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

/** Home, Work, starred places and recent searches. */
data class Saved(
    val home: Place? = null,
    val work: Place? = null,
    val favorites: List<Place> = emptyList(),
    val recents: List<Place> = emptyList(),
) {
    fun isFavorite(p: Place) = favorites.any { it.sameAs(p) }
}

/** How to pick among alternative routes. */
enum class RoutePreference(val label: String) { FASTEST("Fastest"), MORE_FLYOVERS("More flyovers"), FEWER_FLYOVERS("Fewer flyovers") }

/** Label language for the map. */
enum class LabelLanguage(val label: String) { ENGLISH("English"), KANNADA("ಕನ್ನಡ") }

data class Settings(
    val autoNight: Boolean = true,
    val labels: LabelLanguage = LabelLanguage.ENGLISH,
    val showMetro: Boolean = true,
    val routePreference: RoutePreference = RoutePreference.FASTEST,
    /** Include BMTC buses (from OpenStreetMap) in Metro directions. */
    val includeBuses: Boolean = true,
    /** Prefer route options without a toll road. */
    val avoidTolls: Boolean = false,
    /** Prefer options through fewer of the city's jam spots, if they cost at most 5 min more. */
    val avoidJams: Boolean = false,
    /** Offer and prefer the ways you usually drive (learnt from your trips). */
    val preferUsual: Boolean = true,
    /** Learn road speeds from every drive, even without directions (background service). */
    val learnAllDrives: Boolean = false,
)

/** A finished drive, for the trip history. */
data class TripRecord(
    val from: String,
    val to: String,
    val startMillis: Long,
    val durationSec: Long,
    val distanceM: Double,
    val maxKmh: Int,
    val arrived: Boolean,
)

/** Two places are "the same" when their names match and they're within ~50 m. */
fun Place.sameAs(o: Place) =
    name.equals(o.name, ignoreCase = true) &&
        kotlin.math.abs(location.lat - o.location.lat) < 0.0005 && kotlin.math.abs(location.lon - o.location.lon) < 0.0005

/** Persists [Saved] and [Settings] in SharedPreferences as JSON. Pure logic is in the companion. */
class SavedStore(private val prefs: SharedPreferences) {

    fun load(): Saved = runCatching { decodeSaved(prefs.getString(KEY_SAVED, null)) }.getOrDefault(Saved())

    fun save(s: Saved) = prefs.edit().putString(KEY_SAVED, encodeSaved(s)).apply()

    fun loadSettings(): Settings = Settings(
        autoNight = prefs.getBoolean("autoNight", true),
        labels = runCatching { LabelLanguage.valueOf(prefs.getString("labels", null)!!) }.getOrDefault(LabelLanguage.ENGLISH),
        showMetro = prefs.getBoolean("showMetro", true),
        routePreference = runCatching { RoutePreference.valueOf(prefs.getString("routePref", null)!!) }.getOrDefault(RoutePreference.FASTEST),
        includeBuses = prefs.getBoolean("includeBuses", true),
        avoidTolls = prefs.getBoolean("avoidTolls", false),
        avoidJams = prefs.getBoolean("avoidJams", false),
        preferUsual = prefs.getBoolean("preferUsual", true),
        learnAllDrives = prefs.getBoolean("learnAllDrives", false),
    )

    fun loadHistory(): List<TripRecord> = runCatching { decodeHistory(prefs.getString(KEY_HISTORY, null)) }.getOrDefault(emptyList())

    fun saveHistory(h: List<TripRecord>) = prefs.edit().putString(KEY_HISTORY, encodeHistory(h)).apply()

    fun saveSettings(s: Settings) = prefs.edit()
        .putBoolean("autoNight", s.autoNight)
        .putString("labels", s.labels.name)
        .putBoolean("showMetro", s.showMetro)
        .putString("routePref", s.routePreference.name)
        .putBoolean("includeBuses", s.includeBuses)
        .putBoolean("avoidTolls", s.avoidTolls)
        .putBoolean("avoidJams", s.avoidJams)
        .putBoolean("preferUsual", s.preferUsual)
        .putBoolean("learnAllDrives", s.learnAllDrives)
        .apply()

    companion object {
        private const val KEY_SAVED = "saved_places"
        private const val KEY_HISTORY = "trip_history"
        const val MAX_RECENTS = 8
        const val MAX_HISTORY = 50

        fun withTrip(h: List<TripRecord>, t: TripRecord) = (listOf(t) + h).take(MAX_HISTORY)

        fun encodeHistory(h: List<TripRecord>): String = JSONArray(h.map {
            JSONObject().put("from", it.from).put("to", it.to).put("start", it.startMillis).put("dur", it.durationSec)
                .put("dist", it.distanceM).put("max", it.maxKmh).put("arrived", it.arrived)
        }).toString()

        fun decodeHistory(json: String?): List<TripRecord> {
            if (json.isNullOrBlank()) return emptyList()
            val a = JSONArray(json)
            return (0 until a.length()).map { a.getJSONObject(it) }.map {
                TripRecord(it.optString("from"), it.optString("to"), it.optLong("start"), it.optLong("dur"),
                    it.optDouble("dist"), it.optInt("max"), it.optBoolean("arrived"))
            }
        }

        fun withRecent(s: Saved, p: Place): Saved =
            s.copy(recents = (listOf(p) + s.recents.filterNot { it.sameAs(p) }).take(MAX_RECENTS))

        fun toggleFavorite(s: Saved, p: Place): Saved =
            if (s.isFavorite(p)) s.copy(favorites = s.favorites.filterNot { it.sameAs(p) })
            else s.copy(favorites = listOf(p) + s.favorites)

        fun encodeSaved(s: Saved): String = JSONObject()
            .put("home", s.home?.let(::enc))
            .put("work", s.work?.let(::enc))
            .put("favorites", JSONArray(s.favorites.map(::enc)))
            .put("recents", JSONArray(s.recents.map(::enc)))
            .toString()

        fun decodeSaved(json: String?): Saved {
            if (json.isNullOrBlank()) return Saved()
            val o = JSONObject(json)
            fun list(k: String) = o.optJSONArray(k)?.let { a -> (0 until a.length()).mapNotNull { dec(a.optJSONObject(it)) } }.orEmpty()
            return Saved(dec(o.optJSONObject("home")), dec(o.optJSONObject("work")), list("favorites"), list("recents"))
        }

        private fun enc(p: Place) = JSONObject()
            .put("name", p.name).put("area", p.area)
            .put("lat", p.location.lat).put("lon", p.location.lon)
            .put("cat", p.category.name)

        private fun dec(o: JSONObject?): Place? {
            if (o == null) return null
            return Place(
                o.optString("name").ifBlank { return null },
                o.optString("area"),
                LatLon(o.getDouble("lat"), o.getDouble("lon")),
                runCatching { Place.Category.valueOf(o.optString("cat")) }.getOrDefault(Place.Category.CUSTOM),
            )
        }
    }
}
