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
    )

    fun saveSettings(s: Settings) = prefs.edit()
        .putBoolean("autoNight", s.autoNight)
        .putString("labels", s.labels.name)
        .putBoolean("showMetro", s.showMetro)
        .putString("routePref", s.routePreference.name)
        .apply()

    companion object {
        private const val KEY_SAVED = "saved_places"
        const val MAX_RECENTS = 8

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
