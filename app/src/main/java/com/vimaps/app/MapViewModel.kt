package com.vimaps.app

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.vimaps.app.data.Bengaluru
import com.vimaps.app.data.CameraSpec
import com.vimaps.app.data.LatLon
import com.vimaps.app.data.LabelLanguage
import com.vimaps.app.data.MetroRepository
import com.vimaps.app.data.Place
import com.vimaps.app.data.RoutePreference
import com.vimaps.app.data.Saved
import com.vimaps.app.data.SavedStore
import com.vimaps.app.map.OfflineMaps
import com.vimaps.app.nav.NavSession
import com.vimaps.app.nav.NavigationService
import com.vimaps.app.routing.RouteChoice
import com.vimaps.app.routing.MetroRouter
import com.vimaps.app.routing.TravelMode
import com.vimaps.app.routing.WalkPlanner
import com.vimaps.app.util.SunTimes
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
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.graphics.asImageBitmap

/** One-off instructions for the map (camera moves, route drawing...). */
sealed interface MapCommand {
    data class FlyTo(val camera: CameraSpec) : MapCommand
    data class PreviewDestination(val p: LatLon?, val fly: Boolean = true) : MapCommand
    data class Progress(val travelled: Double, val turnAt: Double?) : MapCommand
    data class ShowRoute(val plan: RoutePlan, val alternatives: List<RoutePlan> = emptyList(), val fit: Boolean = true, val animate: Boolean = true) : MapCommand
    data class FocusGuidance(val item: GuidanceItem) : MapCommand
    data object ClearRoute : MapCommand
    /** Draw a metro trip (null clears it). */
    data class ShowTrip(val trip: com.vimaps.app.routing.MetroTrip?) : MapCommand
    data class ShowExtras(val extras: com.vimaps.app.routing.RouteExtras?) : MapCommand
    /** Food place markers (empty clears them); [selected] is highlighted. */
    data class ShowEats(val eats: List<com.vimaps.app.data.Eatery>, val selected: String? = null) : MapCommand
    data object StartFlyThrough : MapCommand
    data object StopFlyThrough : MapCommand
    data class Pitch(val pitch: Double) : MapCommand
    data class Follow(val on: Boolean, val walking: Boolean = false) : MapCommand
    data class Overview(val plan: RoutePlan, val travelled: Double) : MapCommand
}

class MapViewModel(app: Application) : AndroidViewModel(app), MapActions {
    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state
    private val _commands = MutableSharedFlow<MapCommand>(extraBufferCapacity = 32)
    val commands = _commands.asSharedFlow()

    private val osrm = OsrmClient()
    /** Walking routes (footpaths, both directions of one-way streets), from the FOSSGIS OSRM server. */
    private val footOsrm = OsrmClient(baseUrl = "https://routing.openstreetmap.de/routed-foot", profile = "foot")
    private val detector = FlyoverDetector()
    private val narrator = RouteNarrator()
    private val geocoder = Geocoder()
    private var searchJob: Job? = null
    private var navigator: Navigator? = null

    /** Set by the map host: instant offline search over places in the loaded map tiles. */
    var tileSearch: ((String) -> List<Place>)? = null
    /** Set by the map host: an instant "Near <road>, <area>" for a point, from the loaded tiles. */
    var describeSpot: ((LatLon) -> String?)? = null
    private var instant: List<Place> = emptyList()
    private var tapJob: Job? = null
    private val updater = Updater(app)
    private var updateInfo: UpdateInfo? = null
    private var downloadedApk: java.io.File? = null
    private val prefs = app.getSharedPreferences("vimaps", android.content.Context.MODE_PRIVATE)
    private val store = SavedStore(prefs)
    /** App-level voice: keeps talking while the screen is off during navigation. */
    private val voice = Voice(app)
    private val metroRepo = MetroRepository(java.io.File(app.filesDir, "metro.json"))
    private val offline by lazy { OfflineMaps(app) { st -> _state.update { it.copy(offline = st) } } }
    private val busRepo = com.vimaps.app.data.BusRepository(java.io.File(app.filesDir, "buses.json"))
    private var buses: List<com.vimaps.app.data.MetroLine> = emptyList()
    private val extrasClient = com.vimaps.app.routing.RouteExtrasClient()
    private val refiner = com.vimaps.app.routing.TripRefiner()
    private var extrasJob: Job? = null
    private var tripJob: Job? = null
    private var metroNavigator: com.vimaps.app.routing.MetroNavigator? = null
    // Drive recording for the trip history.
    private var driveStart = 0L
    private var driveMeters = 0.0
    private var driveMax = 0
    private var driveLast: LatLon? = null
    private var cameraWarned = -1.0
    private val timetableRepo = com.vimaps.app.data.MetroTimetableRepository(app.filesDir, { runCatching { app.assets.open("bmrcl-gtfs.zip") }.getOrNull() })
    private var timetable: com.vimaps.app.data.MetroTimetable? = null
    private val alertsClient = com.vimaps.app.data.MetroAlertsClient()
    private var alertsAt = 0L
    private val poiTiles = com.vimaps.app.data.TilePois.withDiskCache(getApplication<Application>().cacheDir)
    private val eatsClient = com.vimaps.app.data.EatsClient(tiles = poiTiles)
    /** Radius the current Nearby list was fetched for (the larger one may be fetched on demand). */
    private var nearbyFetched = 0
    private val wiki = com.vimaps.app.data.WikiClient()
    private var wikiJob: Job? = null
    private var eatsJob: Job? = null
    private var lastAutoNight: Boolean? = null
    private var lastFixAt = 0L

    init {
        _state.update {
            it.copy(
                update = it.update.copy(currentVersion = BuildConfig.VERSION_NAME),
                saved = store.load(), settings = store.loadSettings(), history = store.loadHistory(),
            )
        }
        // "Learn from all my drives": keep the learning service running while it's on.
        if (_state.value.settings.learnAllDrives) com.vimaps.app.learn.DriveLearningService.start(app)
        viewModelScope.launch {
            com.vimaps.app.learn.LearningStore.stopped.collect { _state.update { it.copy(settings = it.settings.copy(learnAllDrives = false)) } }
        }
        // Daylight shading follows the real sun.
        viewModelScope.launch {
            while (true) {
                _state.update { it.copy(sun = SunTimes.position(System.currentTimeMillis(), Bengaluru.home.center.lat, Bengaluru.home.center.lon)) }
                delay(10 * 60_000L)
            }
        }
        // Night 3D after sunset (checked every few minutes), unless switched off in settings.
        viewModelScope.launch {
            while (true) { applyAutoNight(); delay(5 * 60_000L) }
        }
        loadMetro()
        loadLandmarks()
        loadTimetable()
        // Station boards and alerts stay current while open.
        viewModelScope.launch {
            while (true) {
                delay(30_000L)
                if (_state.value.stationBoard != null) onRefreshBoard()
                refreshNearbyMetro()
                if (_state.value.travelMode == TravelMode.METRO || _state.value.stationBoard != null) loadAlerts()
            }
        }
        // Background navigation: GPS fixes and the notification's Stop button.
        viewModelScope.launch {
            NavSession.locations.collect { raw ->
                val it = smooth(raw) ?: return@collect
                onLocation(LatLon(it.latitude, it.longitude), if (it.hasSpeed()) it.speed * 3.6 else null,
                    if (it.hasAccuracy()) it.accuracy.toDouble() else null, if (it.hasBearing()) it.bearing.toDouble() else null)
            }
        }
        viewModelScope.launch { NavSession.stopRequests.collect { if (navigator != null || metroNavigator != null) onStopNavigation() } }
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

    private fun speak(text: String) {
        voice.enabled = _state.value.voiceOn
        voice.say(text)
    }

    override fun onCleared() {
        NavigationService.stop(getApplication())
        voice.shutdown()
        tone?.release()
        super.onCleared()
    }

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
            // Names in the map tiles around you (or the map), about 3 km: quick, and works
            // offline from tiles already saved on the phone. Then the search service for the rest.
            val around = _state.value.myLocation?.takeIf { Bengaluru.contains(it) } ?: mapCenter?.invoke() ?: Bengaluru.home.center
            val tileHits = withContext(Dispatchers.IO) {
                runCatching { poiTiles.search(query, around, offlineOnly = false, limit = 4) }.getOrNull()
                    ?: runCatching { poiTiles.search(query, around, offlineOnly = true, limit = 4) }.getOrDefault(emptyList())
            }
            if (tileHits.isNotEmpty()) {
                instant = merge(instant, tileHits)
                publishResults(q, emptyList(), unreachable = false, final = false)
            }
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

    /** [final] false: more results may still come (the spinner stays on if nothing is shown yet). */
    private fun publishResults(q: String, remote: List<Place>, unreachable: Boolean, final: Boolean = true) {
        _state.update { s ->
            if (s.query != q) return@update s
            val merged = merge(instant, remote)
            s.copy(
                suggestions = merged,
                searchStatus = when {
                    merged.isNotEmpty() -> SearchStatus.IDLE
                    !final -> SearchStatus.SEARCHING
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
        if (place.name != "Your location") saveSaved(SavedStore.withRecent(_state.value.saved, place))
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
                suggestions = emptyList(), searchStatus = SearchStatus.IDLE,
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
        onRefreshBoard()
        loadPlaceInfo(place)
    }

    /** Wikipedia summary and photo for the open place, when there's an article about it. */
    private fun loadPlaceInfo(place: Place) {
        wikiJob?.cancel()
        if (_state.value.placeInfo?.placeName != place.name) _state.update { it.copy(placeInfo = null) }
        if (place.category == Place.Category.CUSTOM && place.area == "Looking up address…") return
        wikiJob = viewModelScope.launch {
            val page = withContext(Dispatchers.IO) { runCatching { wiki.lookup(place.name, place.location) }.getOrNull() } ?: return@launch
            _state.update { it.copy(placeInfo = com.vimaps.app.ui.PlaceInfo(place.name, page.title, page.extract)) }
            val url = page.imageUrl ?: return@launch
            val bmp = withContext(Dispatchers.IO) {
                runCatching { wiki.image(url).let { b -> android.graphics.BitmapFactory.decodeByteArray(b, 0, b.size) } }.getOrNull()
            } ?: return@launch
            _state.update { st -> if (st.placeInfo?.placeName == place.name) st.copy(placeInfo = st.placeInfo.copy(photo = bmp.asImageBitmap())) else st }
        }
    }

    // ------------------------------------------------------------ metro timetable & alerts

    private fun loadTimetable() {
        viewModelScope.launch {
            timetable = withContext(Dispatchers.IO) { runCatching { timetableRepo.load() }.getOrNull() }
            onRefreshBoard()
            refreshNearbyMetro()
            if (timetableRepo.isStale()) {
                withContext(Dispatchers.IO) { runCatching { timetableRepo.refresh() }.getOrNull() }?.let { fresh ->
                    if (fresh.version >= (timetable?.version ?: "")) { timetable = fresh; onRefreshBoard() }
                }
            }
        }
    }

    private fun loadAlerts(force: Boolean = false) {
        if (!force && System.currentTimeMillis() - alertsAt < 5 * 60_000L) return
        alertsAt = System.currentTimeMillis()
        viewModelScope.launch {
            val list = withContext(Dispatchers.IO) { runCatching { alertsClient.fetch() }.getOrNull() } ?: return@launch
            val now = System.currentTimeMillis()
            _state.update { it.copy(metroAlerts = list.filter { a -> a.activeAt(now) }) }
        }
    }

    /** A metro station within 250 m of a place: Namma Metro stations, mapped stops, landmarks next to one. */
    private fun stationFor(place: Place): Int? {
        val tt = timetable ?: return null
        val idx = tt.nearestStation(place.location, 250.0) ?: return null
        val metroish = place.category == Place.Category.TRANSIT || place.name.contains("metro", true) || place.name.contains("station", true) ||
            Geo.distance(place.location, tt.stations[idx].location) < 120 ||
            tt.stations[idx].name.split(' ', '(').firstOrNull()?.let { place.name.startsWith(it, true) } == true
        return if (metroish) idx else null
    }

    /** Next trains at the station nearest you, if one is within about 1.5 km. */
    private fun refreshNearbyMetro() {
        val tt = timetable ?: return
        val here = _state.value.myLocation?.takeIf { Bengaluru.contains(it) }
        val idx = here?.let { tt.nearestStation(it, NEARBY_METRO_M) }
        if (idx == null) { if (_state.value.nearbyMetro != null) _state.update { it.copy(nearbyMetro = null) }; return }
        val (date, sec) = com.vimaps.app.data.MetroTimetableRepository.today()
        val st = tt.stations[idx]
        val board = com.vimaps.app.ui.StationBoardUi(st.name, tt.board(idx, date, sec, perGroup = 2), sec, tt.validUntil)
        _state.update { it.copy(nearbyMetro = com.vimaps.app.ui.NearbyMetroUi(board, st.location, Geo.distance(here, st.location))) }
    }

    override fun onRefreshBoard() {
        val s = _state.value
        val place = s.selectedPlace
        val tt = timetable
        if (place == null || tt == null || s.sheet != Sheet.PLACE) { if (s.stationBoard != null) _state.update { it.copy(stationBoard = null) }; return }
        val idx = stationFor(place) ?: run { if (s.stationBoard != null) _state.update { it.copy(stationBoard = null) }; return }
        val (date, sec) = com.vimaps.app.data.MetroTimetableRepository.today()
        val groups = tt.board(idx, date, sec)
        _state.update { it.copy(stationBoard = com.vimaps.app.ui.StationBoardUi(tt.stations[idx].name, groups, sec, tt.validUntil)) }
        loadAlerts()
    }

    // ------------------------------------------------------------ food nearby

    /** Set by the map host: the centre of the map, for "nearby" searches when there's no GPS. */
    var mapCenter: (() -> LatLon?)? = null

    override fun onShowNearby(category: com.vimaps.app.data.NearbyCategory, place: Place?) {
        val s = _state.value
        val p = place
            ?: s.selectedPlace?.takeIf { s.sheet != Sheet.NONE }
            ?: s.plan?.takeIf { s.sheet != Sheet.NONE }?.let { Place(it.destinationName, "", it.destination) }
            ?: run {
                // Near you, unless you've moved the map to look at another area.
                val me = s.myLocation?.takeIf { Bengaluru.contains(it) }
                val centre = mapCenter?.invoke()
                when {
                    me != null && (centre == null || Geo.distance(me, centre) < 2_000) -> Place("you", "GPS", me, Place.Category.CUSTOM)
                    centre != null -> Place("this area", "", centre, Place.Category.CUSTOM)
                    else -> null
                }
            }
            ?: return
        loadNearby(com.vimaps.app.ui.EatsUi(p.name, p.location, radius = category.radii.first(), category = category))
    }

    override fun onNearbyCategory(category: com.vimaps.app.data.NearbyCategory) {
        val e = _state.value.eats ?: return
        if (e.category == category) return
        loadNearby(e.copy(category = category, radius = category.radii.first(), all = emptyList(), loading = true, error = null, selectedId = null,
            filters = if (category == com.vimaps.app.data.NearbyCategory.FOOD) e.filters else e.filters.intersect(setOf(com.vimaps.app.ui.EatFilter.OPEN_NOW))))
    }

    override fun onNearbyRetry() { _state.value.eats?.let { loadNearby(it.copy(loading = true, error = null)) } }

    private fun loadNearby(ui: com.vimaps.app.ui.EatsUi) {
        _state.update { it.copy(eats = ui.copy(at = java.time.LocalDateTime.now(java.time.ZoneId.of("Asia/Kolkata"))), showAbout = false, searchActive = false) }
        send(MapCommand.ShowEats(emptyList()))
        eatsJob?.cancel()
        eatsJob = viewModelScope.launch {
            // Smaller radius first, so the list appears straight away; then the larger one if
            // it's only a few more map tiles (the 5 km petrol/EV circle is fetched on demand).
            val small = ui.radius
            val big = ui.category.radii.last()
            val r = withContext(Dispatchers.IO) { runCatching { eatsClient.find(ui.centre, small, ui.category) } }
            nearbyFetched = small
            applyNearby(ui, r)
            if (r.isFailure) return@launch
            var radius = small
            if (big > small && com.vimaps.app.data.TilePois.tilesAround(ui.centre, big.toDouble()).size <= 9) {
                val more = withContext(Dispatchers.IO) { runCatching { eatsClient.find(ui.centre, big, ui.category) } }
                if (more.isSuccess) { nearbyFetched = big; radius = big; applyNearby(ui, more) }
            }
            enrichNearby(ui, radius)
        }
    }

    private fun applyNearby(ui: com.vimaps.app.ui.EatsUi, r: Result<List<com.vimaps.app.data.Eatery>>) {
        _state.update { st ->
            val e = st.eats?.takeIf { it.category == ui.category && it.centre == ui.centre } ?: return@update st
            r.fold(
                { list -> st.copy(eats = e.copy(all = list, loading = false, error = null)) },
                { err ->
                    st.copy(eats = e.copy(loading = false, error = if (err is java.io.IOException && err.message?.contains("busy") == true)
                        "The free OpenStreetMap servers are busy right now. Tap Try again in a few seconds."
                        else "Couldn't load places. Check your internet connection, then tap Try again."))
                },
            )
        }
        showEatMarkers()
    }

    /** Then fill in cuisine, hours, veg, brand… when an Overpass server answers (in the background). */
    private suspend fun enrichNearby(ui: com.vimaps.app.ui.EatsUi, radius: Int) {
        val basic = _state.value.eats?.takeIf { it.category == ui.category && it.centre == ui.centre }?.all ?: return
        if (eatsClient.cached(ui.centre, radius, ui.category) != null && basic.any { it.hours != null || it.cuisine.isNotEmpty() || it.details.isNotEmpty() }) return
        val rich = withContext(Dispatchers.IO) { eatsClient.details(basic, ui.centre, radius, ui.category) } ?: return
        _state.update { st ->
            val e = st.eats?.takeIf { it.category == ui.category && it.centre == ui.centre } ?: return@update st
            st.copy(eats = e.copy(all = rich))
        }
        showEatMarkers()
    }

    private fun showEatMarkers() {
        val e = _state.value.eats
        send(MapCommand.ShowEats(e?.shown.orEmpty(), e?.selectedId))
    }

    override fun onEatsRadius(meters: Int) {
        _state.update { it.copy(eats = it.eats?.copy(radius = meters, selectedId = null)) }
        showEatMarkers()
        val e = _state.value.eats ?: return
        if (meters > nearbyFetched && !e.loading) {
            // The wider circle wasn't fetched up front: get it now, keeping the current list meanwhile.
            _state.update { it.copy(eats = e.copy(loading = true)) }
            eatsJob?.cancel()
            eatsJob = viewModelScope.launch {
                val r = withContext(Dispatchers.IO) { runCatching { eatsClient.find(e.centre, meters, e.category) } }
                if (r.isSuccess) nearbyFetched = meters
                applyNearby(e, r.recoverCatching { if (e.all.isNotEmpty()) e.all else throw it })
                if (r.isSuccess) enrichNearby(e, meters)
            }
        }
    }

    override fun onEatsFilter(f: com.vimaps.app.ui.EatFilter) {
        _state.update { st -> st.copy(eats = st.eats?.let { e -> e.copy(filters = if (f in e.filters) e.filters - f else e.filters + f, selectedId = null) }) }
        showEatMarkers()
    }

    override fun onEaterySelect(id: String?) {
        val e = _state.value.eats ?: return
        val sel = if (e.selectedId == id) null else id
        _state.update { it.copy(eats = e.copy(selectedId = sel)) }
        showEatMarkers()
        e.all.firstOrNull { it.id == sel }?.let { send(MapCommand.PreviewDestination(it.location, true)) }
    }

    override fun onEateryDirections(e: com.vimaps.app.data.Eatery) {
        onCloseEats()
        val s = _state.value
        val place = Place(e.name, listOfNotNull(e.kind.label, e.cuisineLabel.ifEmpty { null }).joinToString(" · "), e.location, Place.Category.CUSTOM)
        if (s.sheet == Sheet.NAVIGATING) onStopNavigation()
        // From wherever you are now (or were heading) to the eatery.
        if (s.arrivedAt != null) _state.update { it.copy(arrivedAt = null, origin = null) }
        selectPlace(place, fly = true)
        onDirections()
    }

    override fun onCloseEats() {
        eatsJob?.cancel()
        _state.update { it.copy(eats = null) }
        send(MapCommand.ShowEats(emptyList()))
    }

    /**
     * A tap on the map. [feature] is the named place under the finger (from the map tiles), if any.
     * The card opens instantly; the address is filled in from Nominatim a moment later.
     */
    override fun onMapTap(p: LatLon, feature: Place?) {
        val s = _state.value
        if (s.sheet == Sheet.ROUTE || s.sheet == Sheet.NAVIGATING || s.flyThroughAt != null) return
        if (s.searchActive) { onSearchActive(false); return }
        // Show something useful at once from the map itself; the full address replaces it later.
        val near = runCatching { describeSpot?.invoke(feature?.location ?: p) }.getOrNull()
        val first = feature?.let { f -> if (near != null && f.area.isBlank()) f.copy(area = near) else f }
            ?: Place(
                name = near?.substringBefore(", ") ?: "Selected location", // "Near 80 Feet Road"
                area = near?.substringAfter(", ", "")?.ifBlank { null } ?: "Looking up address…", // "Koramangala"
                location = p, category = Place.Category.CUSTOM,
            )
        selectPlace(first, fly = false)
        tapJob?.cancel()
        tapJob = viewModelScope.launch {
            val found = withContext(Dispatchers.IO) { runCatching { geocoder.reverse(first.location) }.getOrNull() }
            _state.update { st ->
                if (st.selectedPlace != first) return@update st
                val better = when {
                    feature == null && found != null -> found
                    feature == null && near != null -> first.copy(area = listOfNotNull(near.substringAfter(", ", "").ifBlank { null }, String.format(java.util.Locale.US, "%.5f, %.5f", p.lat, p.lon)).joinToString(" · "))
                    feature == null -> first.copy(name = "Dropped pin", area = String.format(java.util.Locale.US, "%.5f, %.5f", p.lat, p.lon))
                    found != null -> feature.copy(area = listOf(feature.area.takeIf { it != near }.orEmpty(), found.area).filter { it.isNotBlank() }.joinToString(" · "))
                    else -> feature
                }
                st.copy(selectedPlace = better, query = better.name)
            }
            _state.value.selectedPlace?.let { if (it.name != first.name && _state.value.sheet == Sheet.PLACE) loadPlaceInfo(it) }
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
        _state.update { it.copy(routing = true, error = null, sheet = Sheet.ROUTE, selectedLeg = null) }
        tripEnds = originPlace to dest
        computeTrip()
        if (s.travelMode == TravelMode.WALK) return walkDirections(originPlace, dest, s.origin)
        flyoverJob?.cancel()
        viewModelScope.launch {
            try {
                // Show the route as soon as the router answers. Flyovers come first from the map's
                // own tiles (instant); the slower, more complete OpenStreetMap lookup refines them
                // in the background (see refineFlyovers) instead of holding the route back.
                val tiles = bridgesFromTiles?.invoke().orEmpty()
                val plans = withContext(Dispatchers.Default) {
                    // Starting from where you are while moving: begin in the direction you're going, so
                    // the route doesn't start with a U-turn or on the road beside yours.
                    val heading = fixHeading.takeIf { originPlace.name == "Your location" && (fixSpeedKmh ?: 0.0) > 8 }
                    val routes = withContext(Dispatchers.IO) {
                        fun ask(left: Boolean) = heading?.let { h -> runCatching { osrm.routes(originPlace.location, dest.location, heading = h, arriveLeft = left) }.getOrNull() }
                            ?: osrm.routes(originPlace.location, dest.location, arriveLeft = left)
                        // Arrive with the destination on your left (no U-turn or crossing at the end),
                        // unless that costs more than 3 minutes, e.g. a divided highway.
                        val kerb = async { runCatching { ask(true) }.getOrNull() }
                        val plain = async { ask(false) }
                        val k = kerb.await(); val pl = plain.await()
                        if (k != null && k.isNotEmpty() && k.first().duration <= pl.first().duration + 180) k else pl
                    }
                    val stitched = FlyoverDetector.stitch(tiles)
                    // Fastest first once traffic is added: a route through Silk Board can look quickest on empty roads.
                    routes.map { route -> buildPlan(originPlace, dest, route, FlyoverDetector.classify(route, stitched, "map tiles")) }
                        .sortedBy { it.route.duration }
                }
                val pick = pickPlan(plans)
                val plan = plans[pick]
                _state.update {
                    it.copy(routing = false, plans = plans, planIndex = pick, plan = plan, selectedGuidance = null,
                        origin = s.origin ?: if (originPlace.name == "Your location") null else originPlace)
                }
                if (_state.value.travelMode == TravelMode.WALK) return@launch // switched to Walk while this was loading
                if (_state.value.travelMode == TravelMode.DRIVE || navigator != null) send(MapCommand.ShowRoute(plan, plans - plan))
                loadExtras(plan)
                refineFlyovers(addUsualWay(plans, originPlace, dest), originPlace, dest)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                // The metro option doesn't need the road router; only complain in Drive mode.
                if (_state.value.travelMode == TravelMode.METRO && _state.value.trip != null) _state.update { it.copy(routing = false) }
                else _state.update { it.copy(routing = false, error = "Couldn't find a route: ${e.message ?: "network error"}") }
            }
        }
    }

    private fun pickPlan(plans: List<RoutePlan>): Int {
        val st = _state.value.settings
        return RouteChoice.preferred(plans, st.routePreference, st.avoidTolls, st.avoidJams, st.preferUsual)
    }

    // ------------------------------------------------------- learning from your drives

    private val roadSpeeds get() = com.vimaps.app.learn.LearningStore.roadSpeeds(getApplication())
    private val habits by lazy { com.vimaps.app.routing.RouteHabits(java.io.File(getApplication<Application>().filesDir, "route-habits.json")) }
    /** Where you actually drove (points about 25 m apart), the route first suggested, and the routes followed. */
    private val driveTrack = ArrayList<LatLon>()
    private var drivePlanned: com.vimaps.app.routing.Route? = null
    private val drivePlans = ArrayList<com.vimaps.app.routing.Route>()
    /** Progress along the route being followed, over time: becomes road-by-road speeds. */
    private val speedSamples = ArrayList<com.vimaps.app.routing.RoadSpeeds.Sample>()
    private var samplesRoute: com.vimaps.app.routing.Route? = null
    private var samplesStart = 0L

    private fun flushSpeeds() {
        val r = samplesRoute ?: return
        val s = speedSamples.toList()
        val start = samplesStart
        samplesRoute = null; speedSamples.clear()
        if (r.edgeDurations.isEmpty() || s.size < 2) return
        viewModelScope.launch(Dispatchers.IO) { runCatching { roadSpeeds.record(r, s, com.vimaps.app.routing.istTime(start)) } }
    }

    private fun learnWhileDriving(plan: RoutePlan, pr: com.vimaps.app.routing.Navigator.Progress, p: LatLon, now: Long, offRoute: Boolean) {
        if (plan.walking) return
        if (driveTrack.isEmpty() || Geo.distance(driveTrack.last(), p) >= 25) { if (driveTrack.size < 6_000) driveTrack += p }
        if (samplesRoute !== plan.route) {
            flushSpeeds()
            samplesRoute = plan.route; samplesStart = now
            if (drivePlans.none { it === plan.route }) drivePlans += plan.route
        }
        if (!offRoute && pr.offRouteBy < 30) speedSamples += com.vimaps.app.routing.RoadSpeeds.Sample(pr.travelled, now)
    }

    private fun learnFromDrive(arrived: Boolean) {
        flushSpeeds()
        val planned = drivePlanned
        val track = driveTrack.toList()
        val routes = drivePlans.toList()
        drivePlanned = null; driveTrack.clear(); drivePlans.clear()
        if (!arrived || planned == null || track.size < 20) return
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { habits.learn(planned, track, routes, java.time.LocalDate.now(com.vimaps.app.routing.IST_ZONE).toEpochDay()) }
        }
    }

    /**
     * After the options are on screen: if one follows a way you usually take, label it; if none
     * does but a learnt way fits this trip, ask the router for a route along it and add it as
     * "Your usual way". Returns the options now on screen.
     */
    private suspend fun addUsualWay(plans: List<RoutePlan>, originPlace: Place, dest: Place): List<RoutePlan> {
        if (!_state.value.settings.preferUsual || plans.isEmpty()) return plans
        val active = withContext(Dispatchers.Default) { runCatching { habits.active() }.getOrDefault(emptyList()) }
        if (active.isEmpty()) return plans
        var result = withContext(Dispatchers.Default) {
            plans.map { p -> active.firstOrNull { h -> habits.follows(p.base ?: p.route, h) }?.let { p.copy(usual = it.label) } ?: p }
        }
        if (result.none { it.usual != null }) {
            val first = plans.first()
            val h = withContext(Dispatchers.Default) { habits.candidate(first.base ?: first.route) } ?: return plans
            val r = withContext(Dispatchers.IO) { runCatching { osrm.routeVia(originPlace.location, listOf(h.mid), dest.location) }.getOrNull() } ?: return plans
            if (!habits.follows(r, h)) return plans
            val tiles = bridgesFromTiles?.invoke().orEmpty()
            val p = withContext(Dispatchers.Default) {
                buildPlan(originPlace, dest, r, FlyoverDetector.classify(r, FlyoverDetector.stitch(tiles), "map tiles")).copy(usual = h.label)
            }
            // A way that's become much slower (roadworks, a new one-way) isn't worth offering.
            if (p.route.duration > plans.minOf { it.route.duration } * 1.6) return plans
            result = (result + p).sortedBy { it.route.duration }
        }
        val s = _state.value
        if (s.plans !== plans || s.sheet != Sheet.ROUTE || navigator != null) return s.plans
        val keepChoice = s.planIndex != pickPlan(plans) // you picked another option meanwhile
        val pick = if (keepChoice) result.indexOfFirst { it.route === s.plan?.route }.coerceAtLeast(0) else pickPlan(result)
        _state.update { it.copy(plans = result, planIndex = pick, plan = result[pick]) }
        if (s.travelMode == TravelMode.DRIVE) send(MapCommand.ShowRoute(result[pick], result - result[pick], fit = false, animate = false))
        if (result[pick].route !== s.plan?.route) loadExtras(result[pick])
        return result
    }

    override fun onToggleLearnAllDrives() {
        updateSettings { it.copy(learnAllDrives = !it.learnAllDrives) }
        if (_state.value.settings.learnAllDrives) {
            com.vimaps.app.learn.DriveLearningService.start(getApplication())
            toast("ViMaps will learn road speeds from your drives, on this phone only")
        } else com.vimaps.app.learn.DriveLearningService.stop(getApplication())
    }

    override fun onTogglePreferUsual() {
        updateSettings { it.copy(preferUsual = !it.preferUsual) }
        repick()
    }

    override fun onForgetLearning() {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { roadSpeeds.clear(); habits.clear(); calibration.clear() }
            com.vimaps.app.learn.LearningStore.pendingDir(getApplication()).listFiles()?.forEach { it.delete() }
            _state.update { it.copy(learntStretches = 0) }
        }
        toast("Forgot your road speeds, usual ways and traffic tuning")
    }

    /**
     * [raw]: the router's empty-road route. Typical traffic is added for the chosen departure
     * (now, "leave at", or worked back from "arrive by"). [already]: a plan for the same route
     * whose times to keep (only the flyovers changed).
     */
    private fun buildPlan(originPlace: Place, dest: Place, raw: com.vimaps.app.routing.Route, found: List<com.vimaps.app.routing.Flyover>,
        already: RoutePlan? = null): RoutePlan {
        val dep = _state.value.departure
        val leave = already?.leaveMillis ?: when {
            dep == null -> null
            dep.arriveBy -> com.vimaps.app.routing.LeaveTime.leaveFor(raw, dep.millis, calibration::factor)
            else -> dep.millis
        }
        val (route, traffic) = already?.let { it.route to it.traffic } ?: withTraffic(raw, leave)
        val flyovers = FlyoverDetector.fromStepNames(route, found)
        val guidance = narrator.narrate(route, flyovers, originPlace.name, dest.name)
        val better = if (already != null) already.betterLeave
            else if (dep?.arriveBy == true) null
            else com.vimaps.app.routing.LeaveTime.better(raw, leave ?: System.currentTimeMillis(), calibration::factor)
        return RoutePlan(originPlace.location, originPlace.name, dest.location, dest.name, route, flyovers, guidance, narrator.summary(route, flyovers),
            traffic = traffic, base = raw, leaveMillis = leave, toll = com.vimaps.app.routing.Tolls.onRoute(raw),
            jamMeters = com.vimaps.app.routing.JamSpots.meters(raw), betterLeave = better, usual = already?.usual)
    }

    private var flyoverJob: Job? = null

    /**
     * Asks OpenStreetMap (Overpass) for the exact flyovers on each option, with a short time limit,
     * and swaps the improved plans in only if the same options are still on screen and navigation
     * hasn't started. If Overpass is slow or down, the tile-based flyovers simply stay.
     */
    private fun refineFlyovers(plans: List<RoutePlan>, originPlace: Place, dest: Place) {
        flyoverJob?.cancel()
        flyoverJob = viewModelScope.launch {
            val refined = withContext(Dispatchers.IO) {
                plans.map { p ->
                    async {
                        val f = runCatching { detector.detectWithOverpass(p.route, timeoutSec = 15, rounds = 1) }.getOrNull()
                        if (f == null) p else buildPlan(originPlace, dest, p.base ?: p.route, f, already = p)
                    }
                }.awaitAll()
            }
            val s = _state.value
            if (s.plans !== plans || s.sheet != Sheet.ROUTE || navigator != null) return@launch
            fun key(l: List<RoutePlan>) = l.map { p -> p.flyovers.map { f -> Triple(f.startDistance.toInt() / 20, f.endDistance.toInt() / 20, f.onRoute) } }
            if (key(refined) == key(plans)) return@launch
            val plan = refined[s.planIndex]
            _state.update { it.copy(plans = refined, plan = plan, selectedGuidance = null) }
            if (s.travelMode == TravelMode.DRIVE) send(MapCommand.ShowRoute(plan, refined - plan, fit = false, animate = false))
        }
    }

    /** Walking directions: the foot router, or the car router timed at walking pace if it's down. */
    private fun walkDirections(originPlace: Place, dest: Place, chosenOrigin: Place?) {
        extrasJob?.cancel()
        _state.update { it.copy(extras = null) }
        send(MapCommand.ShowExtras(null))
        viewModelScope.launch {
            try {
                val plan = withContext(Dispatchers.IO) {
                    val foot = runCatching { footOsrm.route(originPlace.location, dest.location) }.getOrNull()
                    val route = foot ?: osrm.route(originPlace.location, dest.location)
                    WalkPlanner.plan(route, originPlace.location, originPlace.name, dest.location, dest.name, narrator, estimated = foot == null)
                }
                if (_state.value.travelMode != TravelMode.WALK) return@launch
                _state.update {
                    it.copy(routing = false, plans = listOf(plan), planIndex = 0, plan = plan, selectedGuidance = null,
                        origin = chosenOrigin ?: if (originPlace.name == "Your location") null else originPlace)
                }
                send(MapCommand.ShowRoute(plan, emptyList()))
            } catch (e: Exception) {
                _state.update { it.copy(routing = false, error = "Couldn't find a walking route: ${e.message ?: "network error"}") }
            }
        }
    }

    override fun onCloseSheet() {
        val s = _state.value
        when (s.sheet) {
            Sheet.ROUTE -> {
                send(MapCommand.StopFlyThrough); send(MapCommand.ClearRoute)
                send(MapCommand.ShowTrip(null))
                _state.update { it.copy(sheet = Sheet.PLACE, plan = null, plans = emptyList(), planIndex = 0, flyThroughAt = null, selectedGuidance = null, stepsExpanded = false, trip = null, tripMessage = null, selectedLeg = null) }
                s.selectedPlace?.let { send(MapCommand.PreviewDestination(it.location)) }
            }
            Sheet.PLACE -> {
                send(MapCommand.PreviewDestination(null))
                _state.update { it.copy(sheet = Sheet.NONE, selectedPlace = null, query = "", stationBoard = null) }
            }
            Sheet.NAVIGATING -> onStopNavigation()
            Sheet.NONE -> Unit
        }
    }

    override fun onGuidanceTap(index: Int) {
        val item = _state.value.plan?.guidance?.getOrNull(index) ?: return
        _state.update { it.copy(selectedGuidance = index) }
        send(MapCommand.FocusGuidance(item))
        speak(item.spoken)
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
        if (_state.value.travelMode == TravelMode.METRO) return startMetroNavigation()
        val planned = _state.value.plan ?: return
        val resumed = navigator != null
        // Planned for another time: going now, so use now's traffic.
        val plan = planned.base?.takeIf { !resumed && planned.leaveMillis != null }?.let { b ->
            val (r, t) = withTraffic(b)
            planned.copy(route = r, traffic = t, leaveMillis = null, betterLeave = null).also { p -> _state.update { it.copy(plan = p) } }
        } ?: planned
        if (!resumed) {
            driveStart = System.currentTimeMillis(); driveMeters = 0.0; driveMax = 0; driveLast = null; cameraWarned = -1.0; parkingLookedUp = false
            driveTrack.clear(); drivePlans.clear(); speedSamples.clear(); samplesRoute = null
            drivePlanned = plan.base ?: plan.route
        }
        navigator = Navigator(plan)
        lastProgress = null
        eta = com.vimaps.app.routing.EtaEstimator(plan.route)
        if (!resumed && !plan.walking) {
            // The plain typical-traffic estimate (no tuning from your drives), to learn the hour's correction from.
            val now = com.vimaps.app.routing.Traffic.now()
            driveEstimate = (plan.base?.let { com.vimaps.app.routing.Traffic.apply(it, now).first.duration }
                ?: (plan.route.duration / (plan.traffic?.personal ?: 1.0))) to now.hour
            // After dark, drive with the Night map (easier on the eyes); back to your map after.
            if (SunTimes.isNight(System.currentTimeMillis(), Bengaluru.home.center.lat, Bengaluru.home.center.lon) && _state.value.mode != MapMode.NIGHT_3D) {
                modeBeforeNav = _state.value.mode
                _state.update { it.copy(mode = MapMode.NIGHT_3D) }
            }
        }
        roadMatcher.clear(); roadCheck.reset(); matchJob?.cancel()
        val walking = plan.walking
        offRouteDetector = com.vimaps.app.routing.OffRouteDetector(walking)
        send(MapCommand.StopFlyThrough)
        // Only the chosen route is drawn while driving.
        send(MapCommand.ShowRoute(plan, emptyList(), fit = false))
        _state.update { it.copy(sheet = Sheet.NAVIGATING, flyThroughAt = null, stepsExpanded = false, following = true, arrivedAt = null, parking = null,
            nav = NavUi(0, plan.guidance.firstOrNull()?.legDistance ?: 0.0, plan.route.distance, false, false)) }
        send(MapCommand.Follow(true, walking))
        plan.guidance.firstOrNull()?.let { NavSession.instruction.value = it.title to it.detail }
        NavigationService.start(getApplication())
        if (!resumed) speak("Let's go. ${plan.guidance.first().spoken}")
    }

    override fun onStopNavigation() {
        if (metroNavigator != null) {
            metroNavigator = null
            NavigationService.stop(getApplication())
            _state.update { it.copy(sheet = Sheet.ROUTE, metroNav = null, following = true) }
            send(MapCommand.Follow(false))
            _state.value.trip?.let { send(MapCommand.ShowTrip(it)) }
            return
        }
        if (navigator != null) { recordDrive(arrived = false); learnFromDrive(arrived = false) }
        navigator = null
        driveEstimate = null
        restoreModeAfterNav()
        NavigationService.stop(getApplication())
        send(MapCommand.Follow(false))
        _state.update { it.copy(sheet = Sheet.ROUTE, nav = null, following = true, parking = null) }
        val s = _state.value
        s.plan?.let { send(MapCommand.ShowRoute(it, s.plans - it)) }
    }

    /** The user moved the map by hand: during navigation, stop following until Re-centre. */
    fun onMapGesture() {
        if (_state.value.sheet != Sheet.NAVIGATING) return
        if (_state.value.following) {
            _state.update { it.copy(following = false) }
            send(MapCommand.Follow(false))
        }
        // Like other nav apps: follow again by itself 8 s after you stop touching the map.
        recentreJob?.cancel()
        recentreJob = viewModelScope.launch {
            delay(8_000)
            if (_state.value.sheet == Sheet.NAVIGATING && !_state.value.following) onRecenter()
        }
    }

    fun onLocation(p: LatLon, speedKmh: Double? = null, accuracy: Double? = null, heading: Double? = null) {
        // The activity and the navigation service can both report the same fix.
        val now = System.currentTimeMillis()
        val prev = _state.value.myLocation
        if (prev != null && now - lastFixAt < 400 && Geo.distance(prev, p) < 3) return
        lastFixAt = now
        if (heading != null && (speedKmh ?: 0.0) > 8) fixHeading = heading
        fixSpeedKmh = speedKmh
        _state.update { it.copy(myLocation = p) }
        if (navigator == null && metroNavigator == null && _state.value.sheet == Sheet.NONE) refreshCommute(p)
        // First fix, or moved a fair way: update the nearest metro station.
        if (navigator == null && metroNavigator == null && (nearbyMetroAt == null || Geo.distance(nearbyMetroAt!!, p) > 300)) {
            nearbyMetroAt = p; refreshNearbyMetro()
        }
        metroNavigator?.let { return onMetroLocation(it, p) }
        val nav = navigator ?: return
        val plan = _state.value.plan ?: return
        // Trip history: distance driven and top speed.
        driveLast?.let { last -> Geo.distance(last, p).takeIf { it < 500 }?.let { driveMeters += it } }
        driveLast = p
        speedKmh?.let { driveMax = maxOf(driveMax, it.toInt()) }
        val pr = nav.update(p, speedKmh)
        lastProgress = pr
        val left = eta?.update(pr.travelled, now)
        if (pr.turnNow) buzz()
        if (!plan.walking) checkRoad(nav, p, speedKmh, accuracy, heading, now)
        val offRoute = !rerouting && offRouteDetector.update(pr.offRouteBy, accuracy, heading, pr.routeBearing, speedKmh, now) &&
            now - lastRerouteAt > 12_000
        if (offRoute) lastHeading = heading
        learnWhileDriving(plan, pr, p, now, offRoute)
        if (!offRoute && pr.remaining < 30) return arrive(plan)
        val extras = _state.value.extras.takeIf { !plan.walking }
        val cam = extras?.nextCamera(pr.travelled)?.let { it - pr.travelled }?.takeIf { it < 800 }
        val limit = extras?.speedLimitAt(pr.travelled)
        if (speedAlert.update(speedKmh?.toInt(), limit, now)) beep()
        lookForParking(plan, pr.remaining)
        _state.update {
            it.copy(nav = NavUi(
                pr.nextIndex, pr.distanceToNext, pr.remaining, pr.onFlyover, offRoute,
                speedLimit = limit,
                speedKmh = speedKmh?.toInt(),
                overLimit = speedAlert.isOver(speedKmh?.toInt(), limit),
                cameraIn = cam,
                poisAhead = com.vimaps.app.routing.PoiKind.entries.mapNotNull { k -> extras?.next(k, pr.travelled)?.let { k to it.along - pr.travelled } },
                remainingSec = left, pace = eta?.pace ?: 1.0,
            ))
        }
        // Speed camera warning, once per camera.
        val camAt = extras?.nextCamera(pr.travelled)
        if (camAt != null && cam != null && cam < 400 && camAt != cameraWarned) {
            cameraWarned = camAt
            val lim = extras.speedLimitAt(camAt)
            speak("Speed camera ahead" + (lim?.let { ". The limit is $it." } ?: "."))
        }
        plan.guidance.getOrNull(pr.nextIndex)?.let { g ->
            NavSession.instruction.value = "${Geo.formatDistance(pr.distanceToNext)} · ${g.title}" to
                "${Geo.formatDistance(pr.remaining)} to ${plan.destinationName}. ${g.detail}"
        }
        pr.speak?.let { speak(it) }
        val turn = plan.guidance.getOrNull(pr.nextIndex)?.takeIf { it.kind in ARROW_KINDS }
        send(MapCommand.Progress(pr.travelled, turn?.atDistance))
        if (offRoute) reroute(p)
    }

    private var rerouting = false
    private var lastRerouteAt = 0L
    private var nearbyMetroAt: LatLon? = null
    private val NEARBY_METRO_M = 1_500.0
    /** Instructions that get a turn arrow painted on the road. */
    private val ARROW_KINDS = setOf(com.vimaps.app.routing.GuidanceKind.TURN, com.vimaps.app.routing.GuidanceKind.KEEP,
        com.vimaps.app.routing.GuidanceKind.ROUNDABOUT, com.vimaps.app.routing.GuidanceKind.RAMP, com.vimaps.app.routing.GuidanceKind.MERGE)
    private var lastHeading: Double? = null
    // Which road am I really on? (see RoadMatcher)
    private val roadMatcher = com.vimaps.app.routing.RoadMatcher()
    private val roadCheck = com.vimaps.app.routing.RoadMatcher.Check()
    private var matchJob: Job? = null
    private var lastMatchAt = 0L
    private var lastProgress: com.vimaps.app.routing.Navigator.Progress? = null
    /** Latest GPS heading and speed, so a route started while moving begins in the direction you're going. */
    private var fixHeading: Double? = null
    private var fixSpeedKmh: Double? = null
    private var recentreJob: Job? = null
    private var eta: com.vimaps.app.routing.EtaEstimator? = null
    private val calibration = com.vimaps.app.routing.TrafficCalibration(java.io.File(getApplication<Application>().filesDir, "traffic-calibration.json"))
    /** The plain typical-traffic estimate for the drive (before your own calibration), and its hour. */
    private var driveEstimate: Pair<Double, Int>? = null
    /** Map mode to go back to after a drive that switched to Night colours at dusk. */
    private var modeBeforeNav: MapMode? = null

    /** [r] with typical traffic leaving at [millis] (null: now) and your own correction for that hour. */
    private fun withTraffic(r: com.vimaps.app.routing.Route, millis: Long? = null): Pair<com.vimaps.app.routing.Route, com.vimaps.app.routing.TrafficInfo?> {
        val t = millis?.let { com.vimaps.app.routing.istTime(it) } ?: com.vimaps.app.routing.Traffic.now()
        val (timed, info) = com.vimaps.app.routing.Traffic.apply(r, t, calibration.factor(t.hour))
        // Roads you've driven often at this time of day: your own times instead of the city-wide guess.
        val (own, meters) = runCatching { roadSpeeds.apply(r, timed, t) }.getOrDefault(timed to 0.0)
        if (meters < 1) return timed to info
        val extra = own.duration - r.duration
        return own to (info ?: com.vimaps.app.routing.TrafficInfo(extra, com.vimaps.app.routing.Traffic.hourLabel(t), null, calibration.factor(t.hour)))
            .copy(extraSec = extra, ownMeters = meters)
    }

    /**
     * While navigating with no GPS for a few seconds (under a flyover, in an underpass), keep the
     * arrow moving along the route at your last speed for up to 12 s instead of freezing it.
     */
    fun deadReckon(): android.location.Location? {
        val nav = navigator ?: return null
        val pr = lastProgress ?: return null
        val plan = _state.value.plan ?: return null
        val gap = System.currentTimeMillis() - lastFixAt
        val v = (fixSpeedKmh ?: 0.0) / 3.6
        if (gap < 2_500 || gap > 12_000 || v < 3 || rerouting || nav !== navigator) return null
        val ahead = (pr.travelled + v * gap / 1000.0).coerceAtMost(plan.route.distance)
        val g = plan.route.geometry
        val cum = plan.route.cumulative
        val at = Geo.along(g, cum, ahead)
        val next = Geo.along(g, cum, (ahead + 5).coerceAtMost(plan.route.distance))
        return android.location.Location("dead-reckoning").apply {
            latitude = at.lat; longitude = at.lon
            if (at != next) bearing = Geo.bearing(at, next).toFloat()
            speed = v.toFloat(); accuracy = 30f; time = System.currentTimeMillis()
        }
    }

    private fun buzz() {
        val ctx = getApplication<Application>()
        runCatching {
            val vib = if (android.os.Build.VERSION.SDK_INT >= 31)
                (ctx.getSystemService(android.os.VibratorManager::class.java)).defaultVibrator
            else @Suppress("DEPRECATION") ctx.getSystemService(android.os.Vibrator::class.java)
            vib?.vibrate(android.os.VibrationEffect.createWaveform(longArrayOf(0, 60, 90, 60), -1))
        }
    }

    /** Route overview while navigating: the rest of the route on screen; Re-centre to follow again. */
    override fun onRouteOverview() {
        val plan = _state.value.plan ?: return
        if (_state.value.sheet != Sheet.NAVIGATING) return
        recentreJob?.cancel()
        _state.update { it.copy(following = false) }
        send(MapCommand.Follow(false))
        send(MapCommand.Overview(plan, lastProgress?.travelled ?: 0.0))
    }

    /**
     * Where to draw your arrow: on the route line while you're on it (GPS wobbles by 5–20 m,
     * which made the arrow drift onto the next lane or building), your raw position otherwise.
     */
    fun displayLocation(loc: android.location.Location): android.location.Location {
        val pr = lastProgress ?: return loc
        val plan = _state.value.plan ?: return loc
        if (navigator == null || rerouting || roadCheck.offRoad) return loc
        val limit = if (plan.walking) 12.0 else (if (loc.hasAccuracy()) loc.accuracy.toDouble() else 15.0).coerceIn(15.0, 30.0)
        val at = pr.snapped ?: return loc
        if (pr.offRouteBy > limit) return loc
        return android.location.Location(loc).apply {
            latitude = at.lat; longitude = at.lon
            val rb = pr.routeBearing
            if (rb != null && (!loc.hasBearing() || loc.speed < 2f ||
                    com.vimaps.app.routing.OffRouteDetector.angleBetween(loc.bearing.toDouble(), rb) < 60)) bearing = rb.toFloat()
        }
    }

    /** While driving: every 5 s, check the road you're on against the route (map matching). */
    private fun checkRoad(nav: Navigator, p: LatLon, speedKmh: Double?, accuracy: Double?, heading: Double?, now: Long) {
        roadMatcher.add(com.vimaps.app.routing.RoadMatcher.Fix(p, now, accuracy, heading))
        if (rerouting || now - lastMatchAt < 5_000 || matchJob?.isActive == true || (speedKmh ?: 0.0) < 5) return
        val pts = roadMatcher.sample() ?: return
        lastMatchAt = now
        matchJob = viewModelScope.launch {
            val m = withContext(Dispatchers.IO) { runCatching { roadMatcher.match(pts) }.getOrNull() }
            if (navigator !== nav || rerouting) return@launch
            val d = m?.let { nav.distanceNear(it.at) } ?: 0.0
            if (roadCheck.verdict(m, d) && System.currentTimeMillis() - lastRerouteAt > 12_000) {
                // Head the new route the way you're actually moving.
                lastHeading = Geo.bearing(pts[pts.size - 2].at, pts.last().at)
                val road = m!!.name.takeIf { it.isNotBlank() }
                reroute(m.at, if (road != null) "You're on $road. Recalculating." else "Recalculating")
            }
        }
    }
    private var offRouteDetector = com.vimaps.app.routing.OffRouteDetector(walking = false)

    /**
     * Left the planned route: a quick new route from here, continuing in the direction of travel.
     * Skips alternatives and the slow Overpass flyover lookup (flyovers come from the map tiles),
     * so the new route usually appears within a couple of seconds.
     */
    private fun reroute(here: LatLon, say: String = "Recalculating") {
        val s = _state.value
        val old = s.plan ?: return
        val dest = s.selectedPlace?.location ?: old.destination
        val destName = s.selectedPlace?.name ?: old.destinationName
        rerouting = true
        lastRerouteAt = System.currentTimeMillis()
        roadMatcher.clear(); roadCheck.reset(); matchJob?.cancel()
        speak(say)
        _state.update { it.copy(rerouting = true) }
        viewModelScope.launch {
            try {
                val plan = withContext(Dispatchers.IO) {
                    if (old.walking) {
                        val foot = runCatching { footOsrm.route(here, dest) }.getOrNull()
                        WalkPlanner.plan(foot ?: osrm.route(here, dest), here, "Your location", dest, destName, narrator, estimated = foot == null)
                    } else {
                        val (route, traffic) = withTraffic(
                            runCatching { osrm.routes(here, dest, alternatives = false, heading = lastHeading, arriveLeft = true).first() }
                                .getOrElse { osrm.route(here, dest) })
                        val t = withContext(Dispatchers.Main) { bridgesFromTiles?.invoke().orEmpty() }
                        val fly = FlyoverDetector.fromStepNames(route, detector.detectFromTiles(route, t))
                        RoutePlan(here, "Your location", dest, destName, route, fly, narrator.narrate(route, fly, "your location", destName),
                            narrator.summary(route, fly), traffic = traffic, toll = com.vimaps.app.routing.Tolls.onRoute(route))
                    }
                }
                if (navigator == null) return@launch // navigation was stopped meanwhile
                navigator = Navigator(plan)
                eta = com.vimaps.app.routing.EtaEstimator(plan.route, eta?.pace ?: 1.0)
                offRouteDetector.reset()
                _state.update { it.copy(plan = plan, plans = listOf(plan), planIndex = 0, origin = null, rerouting = false,
                    nav = it.nav?.copy(offRoute = false, remaining = plan.route.distance)) }
                send(MapCommand.ShowRoute(plan, emptyList(), fit = false))
                if (!plan.walking) loadExtras(plan)
                plan.guidance.firstOrNull { it.kind != com.vimaps.app.routing.GuidanceKind.DEPART }?.let { speak(it.spoken) }
            } catch (e: Exception) {
                _state.update { it.copy(rerouting = false) }
            } finally {
                rerouting = false
                lastRerouteAt = System.currentTimeMillis()
            }
        }
    }

    /** After a drive: back to the map style you had, if navigation switched to Night at dusk. */
    private fun restoreModeAfterNav() {
        modeBeforeNav?.let { m -> _state.update { it.copy(mode = m) } }
        modeBeforeNav = null
    }

    private fun arrive(plan: RoutePlan) {
        recordDrive(arrived = true)
        learnFromDrive(arrived = true)
        // Learn from this drive: actual time against the typical-traffic estimate for the
        // distance really driven (detours included).
        driveEstimate?.let { (est, hour) ->
            val actual = (System.currentTimeMillis() - driveStart) / 1000.0
            val scale = (driveMeters / plan.route.distance.coerceAtLeast(1.0)).coerceIn(0.7, 1.5)
            if (!plan.walking && plan.route.distance > 2_000) calibration.record(hour, est * scale, actual)
        }
        driveEstimate = null
        restoreModeAfterNav()
        navigator = null
        NavigationService.stop(getApplication())
        send(MapCommand.Follow(false))
        speak("You have arrived at ${plan.destinationName}")
        _state.update { it.copy(nav = null, arrivedAt = plan.destinationName, following = true, parking = null) }
    }

    private fun recordDrive(arrived: Boolean) {
        val plan = _state.value.plan ?: return
        if (plan.walking) return // trip history is for drives
        val dur = (System.currentTimeMillis() - driveStart) / 1000
        if (dur < 60 || driveMeters < 200) return // ignore accidental starts
        val h = SavedStore.withTrip(_state.value.history,
            com.vimaps.app.data.TripRecord(plan.originName, plan.destinationName, driveStart, dur, driveMeters, driveMax, arrived))
        store.saveHistory(h)
        _state.update { it.copy(history = h) }
    }

    override fun onClearHistory() {
        store.saveHistory(emptyList())
        _state.update { it.copy(history = emptyList()) }
    }

    // ------------------------------------------------------- route extras

    private fun loadExtras(plan: RoutePlan) {
        extrasJob?.cancel()
        _state.update { it.copy(extras = null) }
        send(MapCommand.ShowExtras(null))
        extrasJob = viewModelScope.launch {
            val ex = withContext(Dispatchers.IO) { runCatching { extrasClient.fetch(plan.route) }.getOrNull() } ?: return@launch
            if (_state.value.plan !== plan) return@launch
            _state.update { it.copy(extras = ex) }
            if (_state.value.travelMode == TravelMode.DRIVE) send(MapCommand.ShowExtras(ex))
        }
    }

    // ------------------------------------------------------ metro navigation

    private fun startMetroNavigation() {
        val trip = _state.value.trip ?: return
        if (!trip.usesMetro) return
        metroNavigator = com.vimaps.app.routing.MetroNavigator(trip)
        _state.update {
            it.copy(sheet = Sheet.NAVIGATING, following = true, arrivedAt = null,
                metroNav = com.vimaps.app.ui.MetroNavUi(0, null, 0, trip.legs.first().distance, trip.minutes, false))
        }
        send(MapCommand.Follow(true))
        NavSession.instruction.value = trip.legs.first().title to trip.legs.first().detail
        NavigationService.start(getApplication())
        speak(trip.legs.first().title)
        _state.value.myLocation?.let { onMetroLocation(metroNavigator!!, it) }
    }

    private fun onMetroLocation(nav: com.vimaps.app.routing.MetroNavigator, p: LatLon) {
        val trip = _state.value.trip ?: return
        val pr = nav.update(p)
        if (pr.arrived) {
            metroNavigator = null
            NavigationService.stop(getApplication())
            send(MapCommand.Follow(false))
            speak("You have arrived at ${tripEnds?.second?.name ?: "your destination"}")
            _state.update { it.copy(metroNav = null, arrivedAt = tripEnds?.second?.name ?: "your destination") }
            return
        }
        _state.update {
            it.copy(metroNav = com.vimaps.app.ui.MetroNavUi(pr.legIndex, pr.nextStop, pr.stopsLeft, pr.metersLeftInLeg, pr.minutesLeft, pr.offTrip > 300))
        }
        val leg = trip.legs[pr.legIndex]
        NavSession.instruction.value = leg.title to (pr.nextStop?.let { "Next station: $it · ${pr.stopsLeft} stop${if (pr.stopsLeft == 1) "" else "s"} to go" } ?: leg.detail)
        pr.speak?.let { speak(it) }
    }

    override fun onToggleBuses() {
        updateSettings { it.copy(includeBuses = !it.includeBuses) }
        computeTrip()
    }

    override fun onArrivalDone() {
        send(MapCommand.ClearRoute)
        send(MapCommand.ShowTrip(null))
        _state.update {
            it.copy(arrivedAt = null, sheet = Sheet.NONE, plan = null, plans = emptyList(), planIndex = 0,
                selectedPlace = null, query = "", origin = null, selectedGuidance = null)
        }
        onRecenter()
    }

    private fun onDirectionsThenNavigate() {
        onDirections()
        viewModelScope.launch {
            while (_state.value.routing) delay(100)
            if (_state.value.plan != null) onStartNavigation()
        }
    }

    override fun onModeChange(mode: MapMode) = _state.update { it.copy(mode = mode) }

    private fun applyAutoNight() {
        if (!_state.value.settings.autoNight) return
        val night = SunTimes.isNight(System.currentTimeMillis(), Bengaluru.home.center.lat, Bengaluru.home.center.lon)
        // Only switch at sunset/sunrise (or at launch), so a mode picked by hand is respected.
        if (night == lastAutoNight) return
        lastAutoNight = night
        _state.update {
            it.copy(mode = when {
                night -> MapMode.NIGHT_3D
                it.mode == MapMode.NIGHT_3D -> MapMode.PHOTO_3D
                else -> it.mode
            })
        }
    }

    // ------------------------------------------------------- route options

    override fun onSelectAlternative(index: Int) {
        val s = _state.value
        val plan = s.plans.getOrNull(index) ?: return
        if (index == s.planIndex || s.sheet != Sheet.ROUTE) return
        send(MapCommand.StopFlyThrough)
        _state.update { it.copy(plan = plan, planIndex = index, selectedGuidance = null, flyThroughAt = null) }
        send(MapCommand.ShowRoute(plan, s.plans - plan, fit = false))
        loadExtras(plan)
    }

    override fun onRoutePreference(pref: RoutePreference) {
        updateSettings { it.copy(routePreference = pref) }
        repick()
    }

    override fun onToggleAvoidTolls() {
        updateSettings { it.copy(avoidTolls = !it.avoidTolls) }
        repick()
    }

    override fun onToggleAvoidJams() {
        updateSettings { it.copy(avoidJams = !it.avoidJams) }
        repick()
    }

    private fun repick() {
        val s = _state.value
        if (s.plans.size > 1 && s.sheet == Sheet.ROUTE) onSelectAlternative(pickPlan(s.plans))
    }

    override fun onDeparture(d: com.vimaps.app.ui.Departure?) {
        _state.update { it.copy(departure = d) }
        if (_state.value.sheet == Sheet.ROUTE && _state.value.selectedPlace != null) onDirections()
    }

    override fun onCommuteGo() {
        val c = _state.value.commute ?: return
        onGoSaved(c.home)
    }

    override fun onParkHere(e: com.vimaps.app.data.Eatery) {
        val here = _state.value.myLocation ?: return
        if (navigator == null) return
        val name = e.name.ifBlank { "Parking" }
        _state.update { it.copy(selectedPlace = Place(name, "Parking", e.location, Place.Category.CUSTOM), parking = null) }
        reroute(here, "Going to $name")
    }

    private var commuteAt = 0L

    /** Home screen card: how long the drive Home (or to Work, when you're home) takes right now. */
    private fun refreshCommute(here: LatLon) {
        val now = System.currentTimeMillis()
        if (now - commuteAt < 10 * 60_000L) return
        val saved = _state.value.saved
        val home = saved.home; val work = saved.work
        val target = when {
            home != null && Geo.distance(here, home.location) > 1_000 -> true to home
            work != null && Geo.distance(here, work.location) > 1_000 -> false to work
            else -> null
        } ?: return _state.update { it.copy(commute = null) }
        commuteAt = now
        viewModelScope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { osrm.route(here, target.second.location) }.getOrNull() } ?: return@launch
            val (timed, _) = withContext(Dispatchers.Default) { withTraffic(r) }
            val usual = com.vimaps.app.routing.UsualTime.seconds(_state.value.history, if (target.first) "Home" else "Work")
            val via = r.steps.filter { it.distance > 600 }.maxByOrNull { it.distance }?.roadLabel
            _state.update { it.copy(commute = com.vimaps.app.ui.CommuteUi(target.first, target.second, timed.duration, usual, via)) }
        }
    }

    private val positionFilter = com.vimaps.app.routing.PositionFilter()

    /**
     * Steadier GPS for the arrow and navigation (see [com.vimaps.app.routing.PositionFilter]);
     * null to skip a fix that jumped implausibly far.
     */
    fun smooth(loc: android.location.Location): android.location.Location? {
        val f = positionFilter.update(com.vimaps.app.routing.PositionFilter.Fix(
            LatLon(loc.latitude, loc.longitude), if (loc.hasAccuracy()) loc.accuracy.toDouble() else 20.0,
            if (loc.hasSpeed()) loc.speed.toDouble() else null, if (loc.hasBearing()) loc.bearing.toDouble() else null, loc.time)) ?: return null
        return android.location.Location(loc).apply {
            latitude = f.at.lat; longitude = f.at.lon
            if (loc.hasAccuracy()) accuracy = f.accuracy.toFloat()
            // Nearly stopped with no trusted heading: drop GPS's noisy one so the arrow doesn't spin.
            if (f.bearing != null) bearing = f.bearing.toFloat() else if (loc.hasBearing() && loc.speed < 2f) @Suppress("DEPRECATION") removeBearing()
        }
    }

    private val speedAlert = com.vimaps.app.routing.SpeedAlert()
    private var tone: android.media.ToneGenerator? = null

    private fun beep() {
        runCatching {
            val t = tone ?: android.media.ToneGenerator(android.media.AudioManager.STREAM_MUSIC, 70).also { tone = it }
            t.startTone(android.media.ToneGenerator.TONE_PROP_BEEP2, 250)
        }
    }

    private var parkingLookedUp = false

    /** Getting close: look for parking within about 600 m of the destination, once per drive. */
    private fun lookForParking(plan: RoutePlan, remaining: Double) {
        if (parkingLookedUp || plan.walking || remaining > 1_500) return
        parkingLookedUp = true
        viewModelScope.launch {
            val found = withContext(Dispatchers.IO) {
                runCatching { poiTiles.find(plan.destination, 600, com.vimaps.app.data.NearbyCategory.PARKING) }.getOrNull()
            }?.minByOrNull { it.distance } ?: return@launch
            if (navigator != null && _state.value.plan?.destination == plan.destination) _state.update { it.copy(parking = found) }
        }
    }

    // -------------------------------------------------------- saved places

    private fun saveSaved(s: Saved) {
        store.save(s)
        _state.update { it.copy(saved = s) }
    }

    override fun onToggleFavorite(place: Place) {
        val was = _state.value.saved.isFavorite(place)
        saveSaved(SavedStore.toggleFavorite(_state.value.saved, place))
        toast(if (was) "Removed from saved places" else "Saved ${place.name}")
    }

    override fun onSetHome(place: Place) {
        saveSaved(_state.value.saved.copy(home = place.copy(category = Place.Category.CUSTOM)))
        toast("Home set to ${place.name}")
    }

    override fun onSetWork(place: Place) {
        saveSaved(_state.value.saved.copy(work = place.copy(category = Place.Category.CUSTOM)))
        toast("Work set to ${place.name}")
    }

    override fun onGoSaved(home: Boolean) {
        val p = if (home) _state.value.saved.home else _state.value.saved.work
        if (p == null) {
            toast("Open a place and tap “Set as ${if (home) "Home" else "Work"}”")
            onEditField(SearchTarget.DESTINATION)
            return
        }
        selectPlace(p.copy(name = if (home) "Home" else "Work", area = p.name), fly = true)
        onDirections()
    }

    override fun onClearRecents() = saveSaved(_state.value.saved.copy(recents = emptyList()))

    private fun toast(m: String) = _state.update { it.copy(error = m) }

    // ------------------------------------------------------------ settings

    private fun updateSettings(f: (com.vimaps.app.data.Settings) -> com.vimaps.app.data.Settings) {
        val n = f(_state.value.settings)
        store.saveSettings(n)
        _state.update { it.copy(settings = n) }
    }

    override fun onToggleMetro() {
        updateSettings { it.copy(showMetro = !it.showMetro) }
        if (_state.value.settings.showMetro && _state.value.metro == null) loadMetro()
    }

    override fun onLabelLanguage(language: LabelLanguage) = updateSettings { it.copy(labels = language) }

    override fun onAutoNight(on: Boolean) {
        updateSettings { it.copy(autoNight = on) }
        lastAutoNight = null
        if (on) applyAutoNight()
    }

    private var metroLoading = false

    private fun loadMetro() {
        if (metroLoading) return
        metroLoading = true
        viewModelScope.launch {
            val cached = withContext(Dispatchers.IO) { metroRepo.cached() }
            if (cached != null) { _state.update { it.copy(metro = cached) }; computeTrip(); noteStations(cached) }
            if (cached == null || metroRepo.isStale()) {
                val r = withContext(Dispatchers.IO) { runCatching { metroRepo.fetch() } }
                r.onSuccess { net -> if (!net.isEmpty) { _state.update { it.copy(metro = net) }; computeTrip(); noteStations(net) } }
                if (_state.value.metro == null) computeTrip(failed = true)
            }
            metroLoading = false
        }
    }

    // ------------------------------------------------------ metro directions

    private var tripEnds: Pair<Place, Place>? = null

    /** Works out the metro option for the current From/To (instant, on the phone). */
    private fun computeTrip(failed: Boolean = false) {
        val (from, to) = tripEnds ?: return
        if (_state.value.sheet != Sheet.ROUTE && _state.value.sheet != Sheet.NAVIGATING) return
        val net = _state.value.metro
        if (net == null) {
            _state.update {
                it.copy(trip = null, tripMessage = if (failed) "Couldn't download the Namma Metro map. Check your internet connection, then switch to Metro again."
                    else "Loading Namma Metro stations…")
            }
            if (!failed) loadMetro()
            return
        }
        val withBuses = _state.value.settings.includeBuses
        if (withBuses && buses.isEmpty()) loadBuses()
        tripJob?.cancel()
        tripJob = viewModelScope.launch {
            val lines = if (withBuses) buses else emptyList()
            val dep = _state.value.departure
            var at = dep?.millis ?: System.currentTimeMillis()
            val raw = withContext(Dispatchers.Default) {
                runCatching {
                    val router = MetroRouter(net, lines)
                    var t = router.plan(from.location, from.name, to.location, to.name, at)
                    // Arrive by: work back from the arrival time (twice, as waits and traffic depend on it).
                    if (dep?.arriveBy == true) repeat(2) {
                        at = dep.millis - ((t?.minutes ?: 0.0) * 60_000).toLong()
                        t = router.plan(from.location, from.name, to.location, to.name, at)
                    }
                    t
                }.getOrNull()
            }
            val trip = raw?.let { timetabled(it, at) }
            loadAlerts()
            _state.update {
                it.copy(trip = trip, selectedLeg = null,
                    tripMessage = if (trip == null) "No metro route found: the metro line data is incomplete for this trip." else null)
            }
            if (_state.value.travelMode == TravelMode.METRO && _state.value.sheet == Sheet.ROUTE) send(MapCommand.ShowTrip(trip))
            // Then swap the straight-line walks for real footpaths.
            val better = raw?.let { withContext(Dispatchers.IO) { runCatching { refiner.refine(it) }.getOrNull() } }?.let { timetabled(it, at) } ?: return@launch
            if (_state.value.trip !== trip) return@launch
            _state.update { it.copy(trip = better) }
            if (_state.value.travelMode == TravelMode.METRO && _state.value.sheet == Sheet.ROUTE) send(MapCommand.ShowTrip(better))
        }
    }

    /** Puts scheduled trains on the metro rides, if the timetable is loaded. */
    private fun timetabled(trip: com.vimaps.app.routing.MetroTrip, millis: Long = System.currentTimeMillis()): com.vimaps.app.routing.MetroTrip {
        val tt = timetable ?: return trip
        val (date, sec) = com.vimaps.app.data.MetroTimetableRepository.today(millis)
        return runCatching { com.vimaps.app.routing.TimetableTrip.apply(trip, tt, date, sec) }.getOrDefault(trip)
    }

    private fun loadLandmarks() {
        val repo = com.vimaps.app.data.LandmarkRepository(java.io.File(getApplication<Application>().filesDir, "landmarks.json"))
        viewModelScope.launch {
            val cached = withContext(Dispatchers.IO) { repo.cached() }
            if (!cached.isNullOrEmpty()) _state.update { it.copy(landmarks = cached) }
            if (cached.isNullOrEmpty() || repo.isStale()) {
                withContext(Dispatchers.IO) { runCatching { repo.fetch() } }.onSuccess { l -> if (l.isNotEmpty()) _state.update { it.copy(landmarks = l) } }
            }
        }
    }

    private var busesLoading = false

    private fun loadBuses() {
        if (busesLoading) return
        busesLoading = true
        _state.update { it.copy(busesLoading = true) }
        viewModelScope.launch {
            val cached = withContext(Dispatchers.IO) { runCatching { busRepo.cached() }.getOrNull() }
            if (!cached.isNullOrEmpty()) { buses = cached; computeTrip() }
            if (cached.isNullOrEmpty() || busRepo.isStale()) {
                withContext(Dispatchers.IO) { runCatching { busRepo.fetch() } }.onSuccess { if (it.isNotEmpty()) { buses = it; computeTrip() } }
            }
            busesLoading = false
            _state.update { it.copy(busesLoading = false) }
        }
    }

    override fun onTravelMode(mode: TravelMode) {
        val s = _state.value
        if (mode == s.travelMode) return
        send(MapCommand.StopFlyThrough)
        _state.update { it.copy(travelMode = mode, flyThroughAt = null, selectedLeg = null, selectedGuidance = null) }
        // Walking and driving use different routes: fetch the right ones for the new tab.
        if ((mode == TravelMode.WALK || s.travelMode == TravelMode.WALK) && s.selectedPlace != null && s.sheet == Sheet.ROUTE) {
            send(MapCommand.ClearRoute); send(MapCommand.ShowExtras(null))
            _state.update { it.copy(plan = null, plans = emptyList(), planIndex = 0, extras = null) }
            if (mode == TravelMode.METRO) s.trip?.let { send(MapCommand.ShowTrip(it)) } else send(MapCommand.ShowTrip(null))
            onDirections()
            return
        }
        if (mode == TravelMode.METRO) {
            send(MapCommand.ClearRoute)
            if (s.trip != null) send(MapCommand.ShowTrip(s.trip)) else computeTrip()
        } else {
            send(MapCommand.ShowTrip(null))
            s.plan?.let { send(MapCommand.ShowRoute(it, s.plans - it)) }
        }
    }

    override fun onTripLegTap(index: Int) {
        val leg = _state.value.trip?.legs?.getOrNull(index) ?: return
        _state.update { it.copy(selectedLeg = index) }
        val mid = leg.path[leg.path.size / 2]
        send(MapCommand.FlyTo(CameraSpec(if (leg.path.size > 2) mid else leg.from, if (leg.kind == com.vimaps.app.routing.TripLegKind.RIDE) 13.6 else 16.2, 50.0, 0.0)))
        speak(leg.title)
    }

    // --------------------------------------------------------- offline map

    override fun onOfflineDownload() = offline.download()
    override fun onOfflinePause() = offline.pause()
    override fun onOfflineDelete() = offline.delete()

    override fun onToggleTilt() {
        val t = !_state.value.tilted
        _state.update { it.copy(tilted = t) }
        send(MapCommand.Pitch(if (t) 60.0 else 0.0))
    }

    override fun onRecenter() {
        if (_state.value.sheet == Sheet.NAVIGATING) {
            _state.update { it.copy(following = true) }
            send(MapCommand.Follow(true, walking = metroNavigator == null && _state.value.plan?.walking == true))
            return
        }
        val me = _state.value.myLocation
        send(MapCommand.FlyTo(if (me != null) myCamera(me) else Bengaluru.home))
    }

    override fun onToggleVoice() = _state.update { it.copy(voiceOn = !it.voiceOn) }

    // ------------------------------------------------------------- updates

    private fun noteStations(net: com.vimaps.app.data.MetroNetwork) {
        com.vimaps.app.learn.LearningStore.metroStations = net.stations.map { it.location }
    }

    override fun onOpenAbout() {
        _state.update { it.copy(showAbout = true, searchActive = false) }
        viewModelScope.launch {
            val n = withContext(Dispatchers.IO) { runCatching { roadSpeeds.size }.getOrDefault(0) }
            _state.update { it.copy(learntStretches = n) }
        }
        if (_state.value.offline.phase != com.vimaps.app.map.OfflinePhase.DOWNLOADING) offline.refresh()
    }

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
