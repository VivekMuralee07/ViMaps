package com.vimaps.app.ui

import com.vimaps.app.data.LatLon
import com.vimaps.app.data.Place
import com.vimaps.app.map.MapMode
import com.vimaps.app.routing.GuidanceItem
import com.vimaps.app.routing.RoutePlan

enum class Sheet { NONE, PLACE, ROUTE, NAVIGATING }

/** What the search box is doing, shown as a status row under the results. */
enum class SearchStatus { IDLE, SEARCHING, NO_RESULTS, UNREACHABLE }

data class NavUi(
    val nextIndex: Int,
    val distanceToNext: Double,
    val remaining: Double,
    val onFlyover: Boolean,
    val offRoute: Boolean,
)

/** Pure UI state: no Android/map types, so screens can be rendered in screenshot tests. */
data class UiState(
    val mode: MapMode = MapMode.PHOTO_3D,
    val showSplash: Boolean = true,
    val query: String = "",
    val searchActive: Boolean = false,
    val suggestions: List<Place> = emptyList(),
    val searchStatus: SearchStatus = SearchStatus.IDLE,
    val selectedPlace: Place? = null,
    val origin: Place? = null,
    val myLocation: LatLon? = null,
    val routing: Boolean = false,
    val error: String? = null,
    val plan: RoutePlan? = null,
    val selectedGuidance: Int? = null,
    val sheet: Sheet = Sheet.NONE,
    val flyThroughAt: Double? = null,
    val nav: NavUi? = null,
    val tilted: Boolean = true,
    val voiceOn: Boolean = true,
    val stepsExpanded: Boolean = false,
    val greeting: String = "Namaskara, Bengaluru",
) {
    val currentGuidance: GuidanceItem?
        get() = plan?.guidance?.getOrNull(nav?.nextIndex ?: selectedGuidance ?: -1)
}

/** Everything the UI can ask for. */
interface MapActions {
    fun onSplashFinished() {}
    fun onQueryChange(q: String) {}
    fun onSearchActive(active: Boolean) {}
    /** Keyboard Search key, or the "Search all of Bengaluru" row. */
    fun onSearchSubmit() {}
    fun onPlaceChosen(place: Place) {}
    fun onDirections() {}
    fun onChooseOrigin(place: Place?) {}
    fun onCloseSheet() {}
    fun onGuidanceTap(index: Int) {}
    fun onToggleSteps() {}
    fun onFlyThrough() {}
    fun onStartNavigation() {}
    fun onStopNavigation() {}
    fun onModeChange(mode: MapMode) {}
    fun onToggleTilt() {}
    fun onRecenter() {}
    fun onToggleVoice() {}
    fun onDismissError() {}
    fun onMapLongPress(p: LatLon) {}
    fun onMapTap(p: LatLon, feature: Place?) {}
}
