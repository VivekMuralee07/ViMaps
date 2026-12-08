package com.vimaps.app

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.vimaps.app.data.Bengaluru
import com.vimaps.app.data.LatLon
import com.vimaps.app.map.MapMode
import com.vimaps.app.routing.BridgeLine
import com.vimaps.app.routing.FlyoverDetector
import com.vimaps.app.routing.GuidanceKind
import com.vimaps.app.routing.OsrmClient
import com.vimaps.app.routing.RouteNarrator
import com.vimaps.app.routing.RoutePlan
import com.vimaps.app.ui.MapActions
import com.vimaps.app.ui.MapScreen
import com.vimaps.app.ui.Sheet
import com.vimaps.app.ui.UiState
import com.vimaps.app.ui.theme.ViMapsTheme
import org.json.JSONArray
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import java.io.File

/**
 * Screenshots of the real Compose UI. The map layer is a MapLibre GL JS render of the
 * exact styles StyleFactory generates (see tools/screenshots/render_map.js), because the
 * native GL map can't run inside the JVM screenshot renderer.
 */
class ScreenshotTest {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_6, maxPercentDifference = 0.5)

    private val preview = File("build/vimaps-preview")
    private val actions = object : MapActions {}

    @Composable
    private fun MapImage(name: String) {
        val f = preview.resolve("map_$name.png")
        val bmp = BitmapFactory.decodeFile(f.absolutePath)
        Image(bmp.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }

    private fun shot(name: String, map: String, state: UiState) {
        assumeTrue("run tools/screenshots/render_map.js first", preview.resolve("map_$map.png").exists())
        paparazzi.snapshot(name) {
            ViMapsTheme { MapScreen(state, actions, mapContent = { MapImage(map) }, animateSplash = false) }
        }
    }

    @Test fun openingPhoto3d() = shot("1_opening_photo_3d", "photo_3d", UiState(showSplash = false))
    @Test fun openingCity3d() = shot("2_opening_city_3d", "city_3d", UiState(showSplash = false, mode = MapMode.CITY_3D))
    @Test fun openingNight3d() = shot("3_opening_night_3d", "night_3d", UiState(showSplash = false, mode = MapMode.NIGHT_3D))
    @Test fun tappedPlace() = shot(
        "5_tapped_place", "photo_3d",
        UiState(showSplash = false, sheet = Sheet.PLACE, query = "Vidhana Soudha",
            selectedPlace = Bengaluru.places.first { it.name == "Vidhana Soudha" }.copy(area = "Attraction · Ambedkar Veedhi, Sampangi Rama Nagara")),
    )
    @Test fun choosingStartPoint() = shot(
        "6_choose_start", "photo_3d",
        UiState(
            showSplash = false, sheet = Sheet.PLACE, searchActive = true,
            searchTarget = com.vimaps.app.ui.SearchTarget.ORIGIN, query = "",
            selectedPlace = Bengaluru.places.first { it.name == "Electronic City" },
            suggestions = Bengaluru.search(""),
        ),
    )
    @Test fun updateAvailable() = shot(
        "7_update", "photo_3d",
        UiState(
            showSplash = false, showAbout = true,
            update = com.vimaps.app.ui.UpdateUi(
                currentVersion = "1.0.4", phase = com.vimaps.app.ui.UpdatePhase.DOWNLOADING, newVersion = "1.0.5",
                notes = "Example release notes", sizeBytes = 15_000_000, progress = 0.42f,
            ),
        ),
    )
    @Test fun splash() = shot("0_splash", "photo_3d", UiState(showSplash = true))

    @Test fun routeWithFlyover() {
        val res = { n: String -> javaClass.classLoader!!.getResource(n)!!.readText() }
        val route = OsrmClient.parse(res("route_silkboard_ecity.json"))
        val arr = JSONArray(res("bridges_silkboard_ecity.json"))
        val bridges = (0 until arr.length()).map { i ->
            val c = arr.getJSONObject(i).getJSONArray("coords")
            BridgeLine(null, (0 until c.length()).map { c.getJSONArray(it).let { p -> LatLon(p.getDouble(0), p.getDouble(1)) } })
        }
        val fly = FlyoverDetector.fromStepNames(route, FlyoverDetector().detectFromTiles(route, bridges))
        val n = RouteNarrator()
        val from = Bengaluru.places.first { it.name.startsWith("Central Silk") }
        val to = Bengaluru.places.first { it.name == "Electronic City" }
        val guidance = n.narrate(route, fly, from.name, to.name)
        val plan = RoutePlan(from.location, from.name, to.location, to.name, route, fly, guidance, n.summary(route, fly))
        val flyIdx = guidance.indexOfFirst { it.kind == GuidanceKind.FLYOVER_UP }
        shot(
            "4_route_flyover", "route_photo_3d",
            UiState(showSplash = false, sheet = Sheet.ROUTE, plan = plan, selectedPlace = to, origin = from, selectedGuidance = flyIdx),
        )
    }
}
