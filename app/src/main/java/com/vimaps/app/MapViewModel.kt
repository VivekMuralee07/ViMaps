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
import com.vimaps.app.ui.UpdatePhase
import com.vimaps.app.ui.UpdateUi
import com.vimaps.app.update.UpdateInfo
import com.vimaps.app.update.Updater
import com.vimaps.app.ui.SearchTarget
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
    data class PreviewDestination(val p: LatLon?, val fly: Boolean = true) : MapCommand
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

    /** Set by the map host: instant offline search over places in the loaded map tiles. */
    var tileSearch: ((String) -> List<Place>)? = null
    private var instant: List<Place> = emptyList()
    private var tapJob: Job? = null
    private val updater = Updater(app)
    private var updateInfo: UpdateInfo? = null
    private var downloadedApk: java.io.File? = null
    private val prefs = app.getSharedPreferences("vimaps", android.content.Context.MODE_PRIVATE)

    init {
        _state.update { it.copy(update = it.update.copy(currentVersion = BuildConfig.VERSION_NAME)) }
        // Quiet check on launch, at most every 12 hours.
        if (System.currentTimeMillis() - prefs.getLong("lastUpdateCheck", 0) > 12 * 3600_000L) checkUpdates(manual = false)
        viewModelScope.launch {
            Updater.installMessages.collect { m ->
                if (m != null) _state.update { it.copy(update = it.update.copy(phase = UpdatePhase.ERROR, message = m)) }
            }
        }
    }

    /** Set by the map host: reads bridges from the currently loaded vector tiles. */
    var bridgesFromTiles: (() -> List<BridgeLine>)? = null

    private fun send(c: MapCommand) { _commands.tryEmit(c) }

    override fun onSplashFinished() = _state.update { it.copy(showSplash = false) }

    override fun onQueryChange(q: String) {
        val query = q.trim()
        // 1) Instant: built-in landmarks + everything named in the map tiles already on the phone.
        instant = (Bengaluru.search(query, 4) + (if (query.length >= 2) runCatching { tileSearch?.invoke(query) }.getOrNull().orEmpty() else emptyList()))
            .distinctBy { it.name.lowercase() }
        val cached = listOfNotNull(geocoder.cached("photon", query), geocoder.cached("nominatim", query)).flatten()
        // Typing always (re)opens the results, even if the box never lost focus.
        _state.update {
            it.copy(
                query = q, searchActive = true, suggestions = merge(instant, cached),
                searchStatus = if (query.length >= 3 && cached.isEmpty()) SearchStatus.SEARCHING else SearchStatus.IDLE,
            )
        }
        searchJob?.cancel()
        if (query.length < 3 || cached.isNotEmpty()) return
        // 2) Online, as soon as typing pauses briefly. Photon is built for search-as-you-type;
        //    if it's down or finds nothing, go straight to Nominatim (no extra waiting).
        searchJob = viewModelScope.launch {
            delay(250)
            val photon = withContext(Dispatchers.IO) { runCatching { geocoder.photon(query) } }
            val found = photon.getOrDefault(emptyList())
            if (found.isNotEmpty()) {
                publishResults(q, found, unreachable = false)
                return@launch
            }
            val nom = withContext(Dispatchers.IO) { runCatching { geocoder.nominatim(query) } }
            publishResults(q, nom.getOrDefault(emptyList()), unreachable = photon.isFailure && nom.isFailure)
        }
    }

    private fun merge(local: List<Place>, remote: List<Place>): List<Place> =
        (local + remote)
            .distinctBy { it.name.lowercase() + "@" + (it.location.lat * 500).toInt() + "," + (it.location.lon * 500).toInt() }
            .take(12)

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
            val merged = merge(instant, remote)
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
            // Closing the search always returns the box to the destination field.
            searchTarget = if (active) it.searchTarget else SearchTarget.DESTINATION,
            query = if (!active && it.searchTarget == SearchTarget.ORIGIN) it.selectedPlace?.name.orEmpty() else it.query,
            suggestions = if (active && it.suggestions.isEmpty()) Bengaluru.search(it.query) else it.suggestions,
        )
    }

    override fun onPlaceChosen(place: Place) {
        val s = _state.value
        when {
            s.searchTarget == SearchTarget.ORIGIN -> chooseOriginFromSearch(place)
            // New destination typed into the To field of a route: recalculate right away.
            s.sheet == Sheet.ROUTE -> {
                searchJob?.cancel()
                _state.update { it.copy(selectedPlace = place, query = place.name, searchActive = false, searchStatus = SearchStatus.IDLE) }
                onDirections()
            }
            else -> selectPlace(place, fly = true)
        }
    }

    private fun chooseOriginFromSearch(place: Place?) {
        searchJob?.cancel()
        _state.update {
            it.copy(
                origin = place, searchTarget = SearchTarget.DESTINATION, searchActive = false,
                searchStatus = SearchStatus.IDLE, query = it.selectedPlace?.name.orEmpty(),
            )
        }
        val s = _state.value
        // With a destination already picked, go straight to the route from the new start.
        if (s.selectedPlace != null && (s.sheet == Sheet.ROUTE || s.sheet == Sheet.PLACE)) onDirections()
    }

    override fun onEditField(target: SearchTarget) {
        searchJob?.cancel()
        _state.update {
            it.copy(
                searchTarget = target, searchActive = true, query = "",
                suggestions = Bengaluru.search(""), searchStatus = SearchStatus.IDLE,
            )
        }
    }

    override fun onUseMyLocation() = chooseOriginFromSearch(null)

    override fun onSwapEnds() {
        val s = _state.value
        val dest = s.selectedPlace ?: return
        val start = s.origin
            ?: s.myLocation?.takeIf { Bengaluru.contains(it) }?.let { Place("Your location", "GPS", it, Place.Category.CUSTOM) }
            ?: Bengaluru.DEFAULT_ORIGIN
        _state.update { it.copy(origin = dest, selectedPlace = start, query = start.name) }
        if (s.sheet == Sheet.ROUTE) onDirections() else send(MapCommand.PreviewDestination(start.location))
    }

    private fun selectPlace(place: Place, fly: Boolean) {
        searchJob?.cancel()
        _state.update { it.copy(selectedPlace = place, query = place.name, searchActive = false, searchStatus = SearchStatus.IDLE, sheet = Sheet.PLACE) }
        send(MapCommand.PreviewDestination(place.location, fly))
    }

    /**
     * A tap on the map. [feature] is the named place under the finger (from the map tiles), if any.
     * The card opens instantly; the address is filled in from Nominatim a moment later.
     */
    override fun onMapTap(p: LatLon, feature: Place?) {
        val s = _state.value
        if (s.sheet == Sheet.ROUTE || s.sheet == Sheet.NAVIGATING || s.flyThroughAt != null) return
        if (s.searchActive) { onSearchActive(false); return }
        val first = feature ?: Place("Selected location", "Looking up address…", p, Place.Category.CUSTOM)
        selectPlace(first, fly = false)
        tapJob?.cancel()
        tapJob = viewModelScope.launch {
            val found = withContext(Dispatchers.IO) { runCatching { geocoder.reverse(first.location) }.getOrNull() }
            _state.update { st ->
                if (st.selectedPlace != first) return@update st
                val better = when {
                    feature == null && found != null -> found
                    feature == null -> first.copy(name = "Dropped pin", area = String.format(java.util.Locale.US, "%.5f, %.5f", p.lat, p.lon))
                    found != null -> feature.copy(area = listOf(feature.area, found.area).filter { it.isNotBlank() }.joinToString(" · "))
                    else -> feature
                }
                st.copy(selectedPlace = better, query = better.name)
            }
        }
    }

    override fun onMapLongPress(p: LatLon) {
        if (_state.value.sheet == Sheet.NAVIGATING) return
        onMapTap(p, null)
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
            ?: Bengaluru.DEFAULT_ORIGIN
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

    // ------------------------------------------------------------- updates

    override fun onOpenAbout() = _state.update { it.copy(showAbout = true, searchActive = false) }

    override fun onCloseAbout() = _state.update { it.copy(showAbout = false) }

    override fun onCheckUpdates() = checkUpdates(manual = true)

    override fun onDismissUpdateBanner() = _state.update { it.copy(update = it.update.copy(bannerDismissed = true)) }

    private fun setUpdate(f: (UpdateUi) -> UpdateUi) = _state.update { it.copy(update = f(it.update)) }

    private fun checkUpdates(manual: Boolean) {
        val phase = _state.value.update.phase
        if (phase == UpdatePhase.CHECKING || phase == UpdatePhase.DOWNLOADING) return
        if (manual) setUpdate { it.copy(phase = UpdatePhase.CHECKING, message = null) }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { updater.check(BuildConfig.VERSION_NAME) } }
            prefs.edit().putLong("lastUpdateCheck", System.currentTimeMillis()).apply()
            result.onSuccess { info ->
                updateInfo = info
                setUpdate {
                    if (info == null) it.copy(phase = if (manual) UpdatePhase.UP_TO_DATE else UpdatePhase.IDLE, message = null)
                    else it.copy(phase = UpdatePhase.AVAILABLE, newVersion = info.version, notes = info.notes, sizeBytes = info.size, message = null, bannerDismissed = false)
                }
            }.onFailure { e ->
                if (manual) setUpdate { it.copy(phase = UpdatePhase.ERROR, message = "Couldn't check for updates: ${e.message ?: "network error"}") }
                else setUpdate { it.copy(phase = UpdatePhase.IDLE) }
            }
        }
    }

    override fun onUpdateAction() {
        when (_state.value.update.phase) {
            UpdatePhase.AVAILABLE -> downloadUpdate()
            UpdatePhase.NEEDS_PERMISSION, UpdatePhase.READY -> installUpdate()
            UpdatePhase.ERROR -> if (updateInfo != null) downloadUpdate() else checkUpdates(manual = true)
            else -> checkUpdates(manual = true)
        }
    }

    private fun downloadUpdate() {
        val info = updateInfo ?: return
        _state.update { it.copy(showAbout = true, update = it.update.copy(phase = UpdatePhase.DOWNLOADING, progress = 0f, message = null)) }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { updater.download(info) { p -> setUpdate { u -> u.copy(progress = p) } } }
            }
            result.onSuccess { apk ->
                downloadedApk = apk
                setUpdate { it.copy(phase = UpdatePhase.READY, progress = 1f) }
                installUpdate()
            }.onFailure { e ->
                setUpdate { it.copy(phase = UpdatePhase.ERROR, message = e.message ?: "Download failed") }
            }
        }
    }

    private fun installUpdate() {
        val apk = downloadedApk ?: return downloadUpdate()
        if (!updater.canInstall()) {
            // One-time Android setting: "Allow from this source" for ViMaps.
            setUpdate { it.copy(phase = UpdatePhase.NEEDS_PERMISSION, message = null) }
            updater.openInstallPermissionSettings()
            return
        }
        setUpdate { it.copy(phase = UpdatePhase.READY, message = null) }
        Updater.postInstallMessage(null)
        runCatching { updater.install(apk) }.onFailure { e ->
            setUpdate { it.copy(phase = UpdatePhase.ERROR, message = "Couldn't start the installer: ${e.message}") }
        }
    }

    override fun onDismissError() = _state.update { it.copy(error = null) }

    fun showError(message: String) = _state.update { it.copy(error = message) }

    fun distanceLabel(m: Double) = Geo.formatDistance(m)
}
