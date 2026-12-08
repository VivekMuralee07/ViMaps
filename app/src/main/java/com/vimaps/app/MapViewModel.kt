package com.vimaps.app

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.vimaps.app.data.Bengaluru
import com.vimaps.app.data.CameraSpec
import com.vimaps.app.data.LatLon
import com.vimaps.app.data.Place
import com.vimaps.app.map.MapMode
import com.vimaps.app.routing.BridgeLine
import com.vimaps.app.routing.FlyoverDetector
import com.vimaps.app.routing.Geo
import com.vimaps.app.routing.Geocoder
import com.vimaps.app.routing.GuidanceItem
import com.vimaps.app.routing.Navigator
import com.vimaps.app.routing.OsrmClient
import com.vimaps.app.routing.RouteNarrator
import com.vimaps.app.routing.RoutePlan
import com.vimaps.app.ui.MapActions
import com.vimaps.app.ui.NavUi
import com.vimaps.app.ui.SearchStatus
import com.vimaps.app.ui.Sheet
import com.vimaps.app.ui.UiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One-off instructions for the map (camera moves, route drawing...). */
sealed interface MapCommand {
    data class SetMode(val mode: MapMode) : MapCommand
    data class FlyTo(val camera: CameraSpec) : MapCommand
    data class PreviewDestination(val p: LatLon?) : MapCommand
    data class ShowRoute(val plan: RoutePlan) : MapCommand
    data class FocusGuidance(val item: GuidanceItem) : MapCommand
    data object ClearRoute : MapCommand
    data object StartFlyThrough : MapCommand
    data object StopFlyThrough : MapCommand
    data class Pitch(val pitch: Double) : MapCommand
    data class Follow(val on: Boolean) : MapCommand
    data class Speak(val text: String) : MapCommand
}

class MapViewModel(app: Application) : AndroidViewModel(app), MapActions {
    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state
    private val _commands = MutableSharedFlow<MapCommand>(extraBufferCapacity = 32)
    val commands = _commands.asSharedFlow()

    private val osrm = OsrmClient()
    private val detector = FlyoverDetector()
    private val narrator = RouteNarrator()
    private val geocoder = Geocoder()
    private var searchJob: Job? = null
    private var navigator: Navigator? = null

    /** Set by the map host: reads bridges from the currently loaded vector tiles. */
    var bridgesFromTiles: (() -> List<BridgeLine>)? = null

    private fun send(c: MapCommand) { _commands.tryEmit(c) }

    override fun onSplashFinished() = _state.update { it.copy(showSplash = false) }

    override fun onQueryChange(q: String) {
        // Typing always (re)opens the results, even if the box never lost focus.
        _state.update {
            it.copy(
                query = q, searchActive = true, suggestions = Bengaluru.search(q),
                searchStatus = if (q.trim().length >= 3) SearchStatus.SEARCHING else SearchStatus.IDLE,
            )
        }
        searchJob?.cancel()
        if (q.trim().length < 3) return
        searchJob = viewModelScope.launch {
            delay(350)
            val photon = withContext(Dispatchers.IO) { runCatching { geocoder.photon(q.trim()) } }
            var remote = photon.getOrDefault(emptyList())
            var unreachable = photon.isFailure
            if (photon.isFailure) {
                // Photon down or blocked on this network: fall back to Nominatim once typing pauses.
                delay(900)
                val nom = withContext(Dispatchers.IO) { runCatching { geocoder.nominatim(q.trim()) } }
                remote = nom.getOrDefault(emptyList())
                unreachable = nom.isFailure
            }
            publishResults(q, remote, unreachable)
        }
    }

    override fun onSearchSubmit() {
        val q = _state.value.query.trim()
        if (q.isEmpty()) return
        searchJob?.cancel()
        _state.update { it.copy(searchActive = true, searchStatus = SearchStatus.SEARCHING) }
        searchJob = viewModelScope.launch {
            // Ask both services in parallel for the most complete answer.
            val (photon, nom) = withContext(Dispatchers.IO) {
                val a = async { runCatching { geocoder.photon(q) } }
                val b = async { runCatching { geocoder.nominatim(q) } }
                a.await() to b.await()
            }
            val remote = nom.getOrDefault(emptyList()) + photon.getOrDefault(emptyList())
            publishResults(_state.value.query, remote, photon.isFailure && nom.isFailure)
        }
    }

    private fun publishResults(q: String, remote: List<Place>, unreachable: Boolean) {
        _state.update { s ->
            if (s.query != q) return@update s
            val merged = (Bengaluru.search(q, 3) + remote)
                .distinctBy { it.name.lowercase() + "@" + (it.location.lat * 500).toInt() + "," + (it.location.lon * 500).toInt() }
                .take(10)
            s.copy(
                suggestions = merged,
                searchStatus = when {
                    merged.isNotEmpty() -> SearchStatus.IDLE
                    unreachable -> SearchStatus.UNREACHABLE
                    else -> SearchStatus.NO_RESULTS
                },
            )
        }
    }

    override fun onSearchActive(active: Boolean) = _state.update {
        it.copy(
            searchActive = active,
            suggestions = if (active && it.suggestions.isEmpty()) Bengaluru.search(it.query) else it.suggestions,
        )
    }

    override fun onPlaceChosen(place: Place) {
        searchJob?.cancel()
        _state.update { it.copy(selectedPlace = place, query = place.name, searchActive = false, searchStatus = SearchStatus.IDLE, sheet = Sheet.PLACE) }
        send(MapCommand.PreviewDestination(place.location))
    }

    override fun onMapLongPress(p: LatLon) {
        if (_state.value.sheet == Sheet.NAVIGATING) return
        onPlaceChosen(Place("Dropped pin", String.format(java.util.Locale.US, "%.5f, %.5f", p.lat, p.lon), p, Place.Category.CUSTOM))
    }

    override fun onChooseOrigin(place: Place?) {
        _state.update { it.copy(origin = place) }
        if (_state.value.plan != null) onDirections()
    }

    override fun onDirections() {
        val s = _state.value
        val dest = s.selectedPlace ?: return
        val originPlace = s.origin
            ?: s.myLocation?.takeIf { Bengaluru.contains(it) }?.let { Place("Your location", "GPS", it, Place.Category.CUSTOM) }
            ?: Bengaluru.places.first { it.name.startsWith("KSR") }
        _state.update { it.copy(routing = true, error = null, sheet = Sheet.ROUTE) }
        viewModelScope.launch {
            try {
                val plan = withContext(Dispatchers.IO) {
                    val route = osrm.route(originPlace.location, dest.location)
                    var flyovers = detector.detectWithOverpass(route)
                    if (flyovers == null) {
                        val tiles = withContext(Dispatchers.Main) { bridgesFromTiles?.invoke().orEmpty() }
                        flyovers = detector.detectFromTiles(route, tiles)
                    }
                    flyovers = FlyoverDetector.fromStepNames(route, flyovers)
                    val guidance = narrator.narrate(route, flyovers, originPlace.name, dest.name)
                    RoutePlan(originPlace.location, originPlace.name, dest.location, dest.name, route, flyovers, guidance,
                        narrator.summary(route, flyovers))
                }
                _state.update { it.copy(routing = false, plan = plan, selectedGuidance = null, origin = s.origin ?: if (originPlace.name == "Your location") null else originPlace) }
                send(MapCommand.ShowRoute(plan))
            } catch (e: Exception) {
                _state.update { it.copy(routing = false, error = "Couldn't find a route: ${e.message ?: "network error"}") }
            }
        }
    }

    override fun onCloseSheet() {
        val s = _state.value
        when (s.sheet) {
            Sheet.ROUTE -> {
                send(MapCommand.StopFlyThrough); send(MapCommand.ClearRoute)
                _state.update { it.copy(sheet = Sheet.PLACE, plan = null, flyThroughAt = null, selectedGuidance = null, stepsExpanded = false) }
                s.selectedPlace?.let { send(MapCommand.PreviewDestination(it.location)) }
            }
            Sheet.PLACE -> {
                send(MapCommand.PreviewDestination(null))
                _state.update { it.copy(sheet = Sheet.NONE, selectedPlace = null, query = "") }
            }
            Sheet.NAVIGATING -> onStopNavigation()
            Sheet.NONE -> Unit
        }
    }

    override fun onGuidanceTap(index: Int) {
        val item = _state.value.plan?.guidance?.getOrNull(index) ?: return
        _state.update { it.copy(selectedGuidance = index) }
        send(MapCommand.FocusGuidance(item))
        send(MapCommand.Speak(item.spoken))
    }

    override fun onToggleSteps() = _state.update { it.copy(stepsExpanded = !it.stepsExpanded) }

    override fun onFlyThrough() {
        if (_state.value.flyThroughAt != null) {
            send(MapCommand.StopFlyThrough); _state.update { it.copy(flyThroughAt = null) }
        } else {
            _state.update { it.copy(flyThroughAt = 0.0, stepsExpanded = false) }
            send(MapCommand.StartFlyThrough)
        }
    }

    fun onFlyThroughProgress(d: Double) {
        val plan = _state.value.plan ?: return
        val idx = plan.guidance.indexOfLast { it.atDistance <= d + 1 }.coerceAtLeast(0)
        _state.update { it.copy(flyThroughAt = d, selectedGuidance = idx) }
    }

    fun onFlyThroughEnded() = _state.update { it.copy(flyThroughAt = null) }

    override fun onStartNavigation() {
        val plan = _state.value.plan ?: return
        navigator = Navigator(plan)
        send(MapCommand.StopFlyThrough)
        _state.update { it.copy(sheet = Sheet.NAVIGATING, flyThroughAt = null, stepsExpanded = false,
            nav = NavUi(0, plan.guidance.firstOrNull()?.legDistance ?: 0.0, plan.route.distance, false, false)) }
        send(MapCommand.Follow(true))
        send(MapCommand.Speak("Let's go. ${plan.guidance.first().spoken}"))
    }

    override fun onStopNavigation() {
        navigator = null
        send(MapCommand.Follow(false))
        _state.update { it.copy(sheet = Sheet.ROUTE, nav = null) }
        _state.value.plan?.let { send(MapCommand.ShowRoute(it)) }
    }

    fun onLocation(p: LatLon) {
        _state.update { it.copy(myLocation = p) }
        val nav = navigator ?: return
        val pr = nav.update(p)
        val offRoute = pr.offRouteBy > 70
        _state.update { it.copy(nav = NavUi(pr.nextIndex, pr.distanceToNext, pr.remaining, pr.onFlyover, offRoute)) }
        pr.speak?.let { send(MapCommand.Speak(it)) }
        if (offRoute && !_state.value.routing) {
            send(MapCommand.Speak("Recalculating"))
            _state.update { it.copy(origin = null) }
            onDirectionsThenNavigate()
        }
    }

    private fun onDirectionsThenNavigate() {
        onDirections()
        viewModelScope.launch {
            while (_state.value.routing) delay(100)
            if (_state.value.plan != null) onStartNavigation()
        }
    }

    override fun onModeChange(mode: MapMode) {
        _state.update { it.copy(mode = mode) }
        send(MapCommand.SetMode(mode))
    }

    override fun onToggleTilt() {
        val t = !_state.value.tilted
        _state.update { it.copy(tilted = t) }
        send(MapCommand.Pitch(if (t) 60.0 else 0.0))
    }

    override fun onRecenter() {
        val me = _state.value.myLocation
        send(MapCommand.FlyTo(if (me != null && Bengaluru.contains(me)) CameraSpec(me, 16.6, 60.0, 0.0) else Bengaluru.home))
    }

    override fun onToggleVoice() = _state.update { it.copy(voiceOn = !it.voiceOn) }

    override fun onDismissError() = _state.update { it.copy(error = null) }

    fun showError(message: String) = _state.update { it.copy(error = message) }

    fun distanceLabel(m: Double) = Geo.formatDistance(m)
}
