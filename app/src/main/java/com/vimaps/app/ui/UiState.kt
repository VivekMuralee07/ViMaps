package com.vimaps.app.ui

import com.vimaps.app.data.LatLon
import com.vimaps.app.data.LabelLanguage
import com.vimaps.app.data.MetroNetwork
import com.vimaps.app.data.Place
import com.vimaps.app.data.RoutePreference
import com.vimaps.app.data.Saved
import com.vimaps.app.data.Settings
import com.vimaps.app.map.OfflineStatus
import com.vimaps.app.map.MapMode
import com.vimaps.app.routing.GuidanceItem
import com.vimaps.app.routing.RoutePlan

enum class Sheet { NONE, PLACE, ROUTE, NAVIGATING }

/** What the search box is doing, shown as a status row under the results. */
enum class UpdatePhase { IDLE, CHECKING, UP_TO_DATE, AVAILABLE, DOWNLOADING, READY, NEEDS_PERMISSION, ERROR }

/** In-app update status, shown in the About sheet and as a banner. */
data class UpdateUi(
    val currentVersion: String = "",
    val phase: UpdatePhase = UpdatePhase.IDLE,
    val newVersion: String? = null,
    val notes: String = "",
    val sizeBytes: Long = 0,
    val progress: Float = 0f,
    val message: String? = null,
    val bannerDismissed: Boolean = false,
)

/** Which field the search box is filling in. */
enum class SearchTarget { DESTINATION, ORIGIN }

enum class SearchStatus { IDLE, SEARCHING, NO_RESULTS, UNREACHABLE }

data class NavUi(
    val nextIndex: Int,
    val distanceToNext: Double,
    val remaining: Double,
    val onFlyover: Boolean,
    val offRoute: Boolean,
    /** Posted limit here (km/h), when OpenStreetMap has one. */
    val speedLimit: Int? = null,
    /** Your speed from GPS (km/h). */
    val speedKmh: Int? = null,
    /** Metres to the next speed camera, when one is near. */
    val cameraIn: Double? = null,
    /** Next petrol pump / EV charger / toilet ahead, metres. */
    val poisAhead: List<Pair<com.vimaps.app.routing.PoiKind, Double>> = emptyList(),
    /** Seconds left, learning from how you're actually moving (null: use the plan's time). */
    val remainingSec: Double? = null,
    /** Pace against the plan: above 1 = slower than expected (traffic). */
    val pace: Double = 1.0,
    /** More than 10 km/h over the posted limit. */
    val overLimit: Boolean = false,
)

/** "Leave at" or "Arrive by" a time, instead of leaving now. */
data class Departure(val millis: Long, val arriveBy: Boolean)

/** Home screen card: the drive to Home or Work from where you are. */
data class CommuteUi(
    val home: Boolean,
    val place: Place,
    /** With typical traffic for now. */
    val seconds: Double,
    /** Your usual time for this trip, from your trip history (null until you've driven it twice). */
    val usualSeconds: Double? = null,
    val via: String? = null,
)

/** Progress while following a metro/bus trip. */
data class MetroNavUi(
    val legIndex: Int,
    val nextStop: String?,
    val stopsLeft: Int,
    val metersLeftInLeg: Double,
    val minutesLeft: Double,
    val offTrip: Boolean,
)

/** A short description and photo of a place, from Wikipedia. */
data class PlaceInfo(
    val placeName: String,
    val title: String,
    val summary: String?,
    val photo: androidx.compose.ui.graphics.ImageBitmap? = null,
)

/** Timetabled departures from one station. */
data class StationBoardUi(
    val station: String,
    val groups: List<com.vimaps.app.data.MetroTimetable.BoardGroup>,
    /** Seconds after midnight the board was worked out for. */
    val nowSec: Int,
    val validUntil: String? = null,
)

/** The metro station nearest to you (within walking distance), for the home sheet. */
data class NearbyMetroUi(
    val board: StationBoardUi,
    val location: com.vimaps.app.data.LatLon,
    /** Straight-line metres from you. */
    val meters: Double,
)

enum class EatFilter(val label: String) { OPEN_NOW("Open now"), VEG("Veg only"), CAFE("Cafés"), MEALS("Meals"), QUICK("Quick bites") }

data class EatsUi(
    val placeName: String,
    val centre: com.vimaps.app.data.LatLon,
    val radius: Int = 500,
    val category: com.vimaps.app.data.NearbyCategory = com.vimaps.app.data.NearbyCategory.FOOD,
    /** Everything within the larger radius, nearest first; the list shows those within [radius]. */
    val all: List<com.vimaps.app.data.Eatery> = emptyList(),
    val loading: Boolean = true,
    val error: String? = null,
    val filters: Set<EatFilter> = emptySet(),
    val selectedId: String? = null,
    /** Minute of the week used for "Open now" (refreshed when the panel opens). */
    val at: java.time.LocalDateTime = java.time.LocalDateTime.now(java.time.ZoneId.of("Asia/Kolkata")),
) {
    val shown: List<com.vimaps.app.data.Eatery>
        get() = all.filter { e ->
            e.distance <= radius &&
                (EatFilter.OPEN_NOW !in filters || e.openAt(at) == true) &&
                (category != com.vimaps.app.data.NearbyCategory.FOOD || EatFilter.VEG !in filters || e.veg == com.vimaps.app.data.Veg.PURE_VEG) &&
                (category != com.vimaps.app.data.NearbyCategory.FOOD || setOf(EatFilter.CAFE, EatFilter.MEALS, EatFilter.QUICK).none { it in filters } ||
                    (EatFilter.CAFE in filters && e.kind in setOf(com.vimaps.app.data.EatKind.CAFE, com.vimaps.app.data.EatKind.SWEETS, com.vimaps.app.data.EatKind.ICE_CREAM)) ||
                    (EatFilter.MEALS in filters && e.kind in setOf(com.vimaps.app.data.EatKind.RESTAURANT, com.vimaps.app.data.EatKind.FOOD_COURT)) ||
                    (EatFilter.QUICK in filters && e.kind == com.vimaps.app.data.EatKind.FAST_FOOD))
        }
}

/** Pure UI state: no Android/map types, so screens can be rendered in screenshot tests. */
data class UiState(
    val mode: MapMode = MapMode.PHOTO_3D,
    val showSplash: Boolean = true,
    val query: String = "",
    val searchActive: Boolean = false,
    val suggestions: List<Place> = emptyList(),
    val searchStatus: SearchStatus = SearchStatus.IDLE,
    val searchTarget: SearchTarget = SearchTarget.DESTINATION,
    val selectedPlace: Place? = null,
    val origin: Place? = null,
    val myLocation: LatLon? = null,
    val routing: Boolean = false,
    /** Navigation left the route and a new one is being fetched. */
    val rerouting: Boolean = false,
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
    val showAbout: Boolean = false,
    val update: UpdateUi = UpdateUi(),
    /** All route options for the current trip (best first); [plan] is plans[planIndex]. */
    val plans: List<RoutePlan> = emptyList(),
    val planIndex: Int = 0,
    val saved: Saved = Saved(),
    val settings: Settings = Settings(),
    val offline: OfflineStatus = OfflineStatus(),
    val metro: MetroNetwork? = null,
    /** False once the user pans the map while navigating: shows the Re-centre button. */
    val following: Boolean = true,
    /** Destination name once the trip is finished: shows the arrival card. */
    val arrivedAt: String? = null,
    /** Drive or Metro directions. */
    val travelMode: com.vimaps.app.routing.TravelMode = com.vimaps.app.routing.TravelMode.DRIVE,
    val trip: com.vimaps.app.routing.MetroTrip? = null,
    /** Why there's no metro trip (data still loading, unreachable...). */
    val tripMessage: String? = null,
    val selectedLeg: Int? = null,
    val extras: com.vimaps.app.routing.RouteExtras? = null,
    val metroNav: MetroNavUi? = null,
    val history: List<com.vimaps.app.data.TripRecord> = emptyList(),
    /** Bus routes are being downloaded for Metro directions. */
    val busesLoading: Boolean = false,
    /** Sun azimuth and altitude (degrees), for daylight shading. */
    val sun: Pair<Double, Double>? = null,
    /** Landmark buildings drawn in sandstone. */
    val landmarks: List<com.vimaps.app.data.LandmarkShape> = emptyList(),
    /** Next trains, when the open place is a metro station. */
    val stationBoard: StationBoardUi? = null,
    /** Unofficial Namma Metro service alerts currently in force. */
    val metroAlerts: List<com.vimaps.app.data.MetroAlert> = emptyList(),
    /** Food places panel. */
    val eats: EatsUi? = null,
    /** Fixed clock for screenshots (null = now). */
    val clockMillis: Long? = null,
    /** Wikipedia photo and summary for the open place. */
    val placeInfo: PlaceInfo? = null,
    val nearbyMetro: NearbyMetroUi? = null,
    /** Chosen departure or arrival time for directions (null = leave now). */
    val departure: Departure? = null,
    val commute: CommuteUi? = null,
    /** Parking near the destination, offered as you get close. */
    val parking: com.vimaps.app.data.Eatery? = null,
    /** Road stretches with speeds learnt from your drives (shown in settings). */
    val learntStretches: Int = 0,
) {
    /** What the From field shows: the chosen start, your GPS position, or the fallback start. */
    val originLabel: String
        get() = origin?.name ?: when {
            myLocation != null && com.vimaps.app.data.Bengaluru.contains(myLocation) -> "Your location"
            else -> com.vimaps.app.data.Bengaluru.DEFAULT_ORIGIN.name + " (no GPS)"
        }

    val currentGuidance: GuidanceItem?
        get() = plan?.guidance?.getOrNull(nav?.nextIndex ?: selectedGuidance ?: -1)
}

/** Everything the UI can ask for. */
interface MapActions {
    /** While navigating: show the rest of the route (Re-centre to follow again). */
    fun onRouteOverview() {}
    fun onSplashFinished() {}
    fun onQueryChange(q: String) {}
    fun onSearchActive(active: Boolean) {}
    /** Keyboard Search key, or the "Search all of Bengaluru" row. */
    fun onSearchSubmit() {}
    fun onPlaceChosen(place: Place) {}
    fun onDirections() {}
    fun onChooseOrigin(place: Place?) {}
    /** Start typing into the From or To field. */
    fun onEditField(target: SearchTarget) {}
    /** "Your location" row in the From search. */
    fun onUseMyLocation() {}
    /** Swap From and To. */
    fun onSwapEnds() {}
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
    fun onOpenAbout() {}
    fun onCloseAbout() {}
    fun onCheckUpdates() {}
    /** Main update button: download, grant install permission, or install, depending on phase. */
    fun onUpdateAction() {}
    fun onDismissUpdateBanner() {}

    // Route options
    fun onSelectAlternative(index: Int) {}
    fun onRoutePreference(pref: RoutePreference) {}
    fun onToggleAvoidTolls() {}
    fun onToggleAvoidJams() {}
    fun onTogglePreferUsual() {}
    fun onToggleLearnAllDrives() {}
    /** Forget learnt road speeds, usual ways and traffic tuning. */
    fun onForgetLearning() {}
    /** Leave now (null), or leave at / arrive by a time. */
    fun onDeparture(d: Departure?) {}
    /** Leave at the suggested quieter time. */
    fun onUseBetterLeave(millis: Long) = onDeparture(Departure(millis, arriveBy = false))
    fun onCommuteGo() {}
    /** While navigating: go to this car park near the destination instead. */
    fun onParkHere(e: com.vimaps.app.data.Eatery) {}

    // Saved places
    fun onToggleFavorite(place: Place) {}
    fun onSetHome(place: Place) {}
    fun onSetWork(place: Place) {}
    /** Home / Work chip: go there, or explain how to set it. */
    fun onGoSaved(home: Boolean) {}
    fun onClearRecents() {}

    // Settings
    fun onToggleMetro() {}
    fun onLabelLanguage(language: LabelLanguage) {}
    fun onAutoNight(on: Boolean) {}

    // Offline map
    fun onOfflineDownload() {}
    fun onOfflinePause() {}
    fun onOfflineDelete() {}

    fun onArrivalDone() {}

    // Metro directions
    fun onTravelMode(mode: com.vimaps.app.routing.TravelMode) {}
    fun onTripLegTap(index: Int) {}
    fun onToggleBuses() {}
    fun onClearHistory() {}

    // Food nearby
    /** Food around [place], or around the open place / destination when null. */
    fun onShowEats(place: com.vimaps.app.data.Place? = null) = onShowNearby(com.vimaps.app.data.NearbyCategory.FOOD, place)
    /** Places of [category] around [place]; null = the open place, the destination, or (from the top bar) you / the map centre. */
    fun onShowNearby(category: com.vimaps.app.data.NearbyCategory, place: com.vimaps.app.data.Place? = null) {}
    /** Switch category inside the open Nearby panel, same spot. */
    fun onNearbyCategory(category: com.vimaps.app.data.NearbyCategory) {}
    fun onNearbyRetry() {}
    fun onEatsRadius(meters: Int) {}
    fun onEatsFilter(f: EatFilter) {}
    fun onEaterySelect(id: String?) {}
    fun onEateryDirections(e: com.vimaps.app.data.Eatery) {}
    fun onCloseEats() {}
    /** Next trains from the metro station nearest the open place. */
    fun onRefreshBoard() {}
}
