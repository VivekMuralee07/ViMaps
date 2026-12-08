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
import androidx.compose.runtime.rememberCoroutineScope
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
import com.vimaps.app.ui.theme.ViMapsTheme
import kotlinx.coroutines.launch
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
                MapScreen(state = state, actions = vm, mapContent = { MapHost(vm, state.showSplash) })
            }
        }
    }
}

/** Hosts MapLibre's MapView and translates [MapCommand]s into map animations. */
@Composable
private fun MapHost(vm: MapViewModel, splashShowing: Boolean) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val scope = rememberCoroutineScope()
    val styles = remember { StyleRepository(context.applicationContext) }
    val voice = remember { Voice(context) }
    val tracker = remember { LocationTracker(context) }
    var controller by remember { mutableStateOf<MapController?>(null) }
    var styleLoaded by remember { mutableStateOf(false) }
    var introPlayed by remember { mutableStateOf(false) }
    var following by remember { mutableStateOf(false) }

    val mapView = remember {
        MapView(context).apply { onCreate(null) }
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
        if (granted.values.any { it }) {
            controller?.enableLocationPuck()
            tracker.start { loc ->
                vm.onLocation(LatLon(loc.latitude, loc.longitude))
                controller?.updateUserLocation(loc, following)
            }
        }
    }

    DisposableEffect(lifecycle) {
        val obs = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                else -> Unit
            }
        }
        lifecycle.addObserver(obs)
        onDispose {
            lifecycle.removeObserver(obs)
            tracker.stop(); voice.shutdown(); controller?.onDestroy(); mapView.onDestroy()
        }
    }

    LaunchedEffect(Unit) {
        mapView.getMapAsync { map ->
            val c = MapController(context, map)
            controller = c
            vm.bridgesFromTiles = { c.bridgesFromTiles() }
            vm.tileSearch = { q -> c.searchLoaded(q) }
            map.addOnMapClickListener { p ->
                val at = LatLon(p.latitude, p.longitude)
                vm.onMapTap(at, c.placeAt(map.projection.toScreenLocation(p), at))
                true
            }
            map.addOnMapLongClickListener { p -> vm.onMapLongPress(LatLon(p.latitude, p.longitude)); true }
            scope.launch {
                try {
                    c.applyStyle(styles.style(vm.state.value.mode)) { styleLoaded = true }
                } catch (e: Exception) {
                    vm.showError(e.message ?: "Map style unavailable")
                }
            }
            // Park the camera at the intro start while the splash plays.
            map.cameraPosition = org.maplibre.android.camera.CameraPosition.Builder()
                .target(org.maplibre.android.geometry.LatLng(Bengaluru.introStart.center.lat, Bengaluru.introStart.center.lon))
                .zoom(Bengaluru.introStart.zoom).build()
        }
        permission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    }

    // Opening animation once the splash is gone and the style has loaded.
    LaunchedEffect(splashShowing, styleLoaded, controller) {
        val c = controller ?: return@LaunchedEffect
        if (!splashShowing && styleLoaded && !introPlayed) {
            introPlayed = true
            c.playIntro(Bengaluru.introStart, Bengaluru.home)
        }
    }

    LaunchedEffect(controller) {
        val c = controller ?: return@LaunchedEffect
        vm.commands.collect { cmd ->
            when (cmd) {
                is MapCommand.SetMode -> scope.launch {
                    try { c.applyStyle(styles.style(cmd.mode)) } catch (e: Exception) { vm.showError(e.message ?: "Map style unavailable") }
                }
                is MapCommand.FlyTo -> c.flyTo(cmd.camera)
                is MapCommand.PreviewDestination -> c.showDestinationPreview(cmd.p, cmd.fly)
                is MapCommand.ShowRoute -> c.showRoute(cmd.plan)
                is MapCommand.FocusGuidance -> c.focusGuidance(cmd.item)
                MapCommand.ClearRoute -> c.clearRoute()
                MapCommand.StartFlyThrough -> c.playFlyThrough(vm::onFlyThroughProgress, vm::onFlyThroughEnded)
                MapCommand.StopFlyThrough -> c.stopFlyThrough()
                is MapCommand.Pitch -> c.setPitch(cmd.pitch)
                is MapCommand.Follow -> { following = cmd.on; if (!cmd.on) c.stopFollowing() }
                is MapCommand.Speak -> { voice.enabled = vm.state.value.voiceOn; voice.say(cmd.text) }
            }
        }
    }

    AndroidView(factory = { mapView }, modifier = Modifier.fillMaxSize())
}
