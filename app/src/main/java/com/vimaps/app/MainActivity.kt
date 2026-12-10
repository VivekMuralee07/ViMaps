package com.vimaps.app

import android.Manifest
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vimaps.app.data.Bengaluru
import com.vimaps.app.data.LatLon
import com.vimaps.app.map.MapController
import com.vimaps.app.map.StyleRepository
import com.vimaps.app.ui.MapScreen
import com.vimaps.app.ui.Sheet
import com.vimaps.app.ui.theme.ViMapsTheme
import org.maplibre.android.MapLibre
import org.maplibre.android.maps.MapView

class MainActivity : ComponentActivity() {
    private val vm: MapViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        MapLibre.getInstance(this)
        enableEdgeToEdge()
        setContent {
            ViMapsTheme {
                val state by vm.state.collectAsStateWithLifecycle()
                MapScreen(state = state, actions = vm, mapContent = { MapHost(vm, state) })
            }
        }
    }
}

/** Hosts MapLibre's MapView and translates [MapCommand]s into map animations. */
@Composable
private fun MapHost(vm: MapViewModel, state: com.vimaps.app.ui.UiState) {
    val splashShowing = state.showSplash
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val styles = remember { StyleRepository(context.applicationContext) }
    val tracker = remember { LocationTracker(context) }
    var controller by remember { mutableStateOf<MapController?>(null) }
    var styleLoaded by remember { mutableStateOf(false) }
    var introPlayed by remember { mutableStateOf(false) }
    // Opening on your location: done once per launch (and again on returning to the app),
    // unless you've already moved the map yourself.
    var centredOnMe by remember { mutableStateOf(false) }
    var userMoved by remember { mutableStateOf(false) }
    var wasStopped by remember { mutableStateOf(false) }
    var following by remember { mutableStateOf(false) }

    val mapView = remember {
        MapView(context).apply {
            onCreate(null)
            // If the Kannada fonts can't be used on this phone, fall back to English labels.
            addOnDidFailLoadingMapListener { msg ->
                if (vm.state.value.settings.labels == com.vimaps.app.data.LabelLanguage.KANNADA) {
                    vm.onLabelLanguage(com.vimaps.app.data.LabelLanguage.ENGLISH)
                    vm.showError("Kannada labels couldn't load ($msg). Switched back to English.")
                }
            }
        }
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
        if (granted.values.any { it }) {
            controller?.enableLocationPuck()
            tracker.start { raw ->
                val loc = vm.smooth(raw) ?: return@start
                vm.onLocation(LatLon(loc.latitude, loc.longitude), if (loc.hasSpeed()) loc.speed * 3.6 else null,
                    if (loc.hasAccuracy()) loc.accuracy.toDouble() else null, if (loc.hasBearing()) loc.bearing.toDouble() else null)
                controller?.updateUserLocation(vm.displayLocation(loc), following, if (loc.hasSpeed()) loc.speed * 3.6 else null)
            }
        }
    }

    DisposableEffect(lifecycle) {
        val obs = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_START -> {
                    mapView.onStart()
                    // Back in the app on the plain map: go to where you are now.
                    if (wasStopped && vm.state.value.sheet == Sheet.NONE) { centredOnMe = false; userMoved = false }
                }
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> { mapView.onStop(); wasStopped = true }
                else -> Unit
            }
        }
        lifecycle.addObserver(obs)
        onDispose {
            lifecycle.removeObserver(obs)
            tracker.stop(); controller?.onDestroy(); mapView.onDestroy()
        }
    }

    LaunchedEffect(Unit) {
        mapView.getMapAsync { map ->
            val c = MapController(context, map)
            controller = c
            vm.bridgesFromTiles = { c.bridgesFromTiles() }
            vm.tileSearch = { q -> c.searchLoaded(q) }
            vm.describeSpot = { p -> c.describeSpot(p) }
            vm.mapCenter = { c.center() }
            c.onUserGesture = { userMoved = true; vm.onMapGesture() }
            map.addOnMapClickListener { p ->
                val at = LatLon(p.latitude, p.longitude)
                val screen = map.projection.toScreenLocation(p)
                // In the route view, tapping a grey alternative selects it.
                val alt = c.alternativeAt(screen)
                if (c.zoomIntoCluster(screen)) {
                    // Tapped a group of nearby places: zoomed in on it.
                } else if (alt != null) {
                    vm.onSelectAlternative(vm.state.value.plans.indexOf(alt))
                } else {
                    vm.onMapTap(at, c.placeAt(screen, at))
                }
                true
            }
            map.addOnMapLongClickListener { p -> vm.onMapLongPress(LatLon(p.latitude, p.longitude)); true }
            // Park the camera at the intro start while the splash plays.
            map.cameraPosition = org.maplibre.android.camera.CameraPosition.Builder()
                .target(org.maplibre.android.geometry.LatLng(Bengaluru.introStart.center.lat, Bengaluru.introStart.center.lon))
                .zoom(Bengaluru.introStart.zoom).build()
        }
        val perms = mutableListOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        // Android 13+: allow the navigation notification (turn-by-turn with the screen off).
        if (android.os.Build.VERSION.SDK_INT >= 33) perms += Manifest.permission.POST_NOTIFICATIONS
        permission.launch(perms.toTypedArray())
    }

    // Map look: mode (auto Night after sunset) and label language. Re-applied when either changes.
    val kannada = state.settings.labels == com.vimaps.app.data.LabelLanguage.KANNADA
    LaunchedEffect(controller, state.mode, kannada) {
        val c = controller ?: return@LaunchedEffect
        try {
            c.applyStyle(styles.style(state.mode, kannada)) { styleLoaded = true }
        } catch (e: Exception) {
            vm.showError(e.message ?: "Map style unavailable")
        }
    }

    // Light from the real sun position.
    LaunchedEffect(controller, state.sun, state.mode, styleLoaded) {
        val c = controller ?: return@LaunchedEffect
        state.sun?.let { (az, alt) -> c.applySun(az, alt, state.mode) }
    }

    // Landmark buildings with Vidhana Soudha's dome.
    LaunchedEffect(controller, state.landmarks, styleLoaded) {
        if (state.landmarks.isNotEmpty()) controller?.showLandmarks(state.landmarks)
    }

    // Namma Metro overlay.
    LaunchedEffect(controller, state.metro, state.settings.showMetro, styleLoaded) {
        controller?.showMetro(state.metro, state.settings.showMetro)
    }

    // Opening animation once the splash is gone and the style has loaded.
    LaunchedEffect(splashShowing, styleLoaded, controller) {
        val c = controller ?: return@LaunchedEffect
        if (!splashShowing && styleLoaded && !introPlayed) {
            introPlayed = true
            val me = vm.state.value.myLocation
            if (me != null) centredOnMe = true
            c.playIntro(Bengaluru.introStart, me?.let { myCamera(it) } ?: Bengaluru.home)
        }
    }

    // Battery: frequent GPS and full frame rate only while navigating needs them.
    val navigatingNow = state.sheet == Sheet.NAVIGATING || state.metroNav != null
    LaunchedEffect(navigatingNow) {
        tracker.navigating = navigatingNow
        val saver = (context.getSystemService(android.content.Context.POWER_SERVICE) as? android.os.PowerManager)?.isPowerSaveMode == true
        mapView.setMaximumFps(when { saver -> 24; navigatingNow -> 30; else -> 60 })
    }

    // No GPS for a few seconds while navigating (under a flyover): keep the arrow moving.
    LaunchedEffect(navigatingNow, controller) {
        val c = controller ?: return@LaunchedEffect
        while (navigatingNow) {
            kotlinx.coroutines.delay(1_000)
            vm.deadReckon()?.let { c.updateUserLocation(it, following, it.speed * 3.6) }
        }
    }

    // GPS answered after the intro started (or you came back to the app): fly to your location.
    val haveFix = state.myLocation != null
    LaunchedEffect(controller, introPlayed, haveFix, centredOnMe) {
        val c = controller ?: return@LaunchedEffect
        val me = vm.state.value.myLocation ?: return@LaunchedEffect
        if (introPlayed && !centredOnMe && !userMoved && vm.state.value.sheet == Sheet.NONE) {
            centredOnMe = true
            c.flyTo(myCamera(me))
        }
    }

    LaunchedEffect(controller) {
        val c = controller ?: return@LaunchedEffect
        vm.commands.collect { cmd ->
            when (cmd) {
                is MapCommand.FlyTo -> c.flyTo(cmd.camera)
                is MapCommand.PreviewDestination -> c.showDestinationPreview(cmd.p, cmd.fly)
                is MapCommand.ShowRoute -> c.showRoute(cmd.plan, cmd.alternatives, animate = cmd.animate, fit = cmd.fit)
                is MapCommand.Progress -> c.showProgress(cmd.travelled, cmd.turnAt)
                is MapCommand.FocusGuidance -> c.focusGuidance(cmd.item)
                MapCommand.ClearRoute -> c.clearRoute()
                is MapCommand.ShowTrip -> c.showTrip(cmd.trip)
                is MapCommand.ShowExtras -> c.showExtras(cmd.extras)
                is MapCommand.ShowEats -> c.showEats(cmd.eats, cmd.selected)
                MapCommand.StartFlyThrough -> c.playFlyThrough(vm::onFlyThroughProgress, vm::onFlyThroughEnded)
                MapCommand.StopFlyThrough -> c.stopFlyThrough()
                is MapCommand.Pitch -> c.setPitch(cmd.pitch)
                is MapCommand.Overview -> c.overview(cmd.plan, cmd.travelled)
                is MapCommand.Follow -> { following = cmd.on; c.walking = cmd.walking; if (cmd.on) c.followNow() else c.stopFollowing() }
            }
        }
    }

    AndroidView(factory = { mapView }, modifier = Modifier.fillMaxSize())
}

/** The camera on your own location: close in and tilted, like the Locate button. */
internal fun myCamera(p: LatLon) = com.vimaps.app.data.CameraSpec(p, 16.6, 60.0, 0.0)
