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

    private fun flyoverPlan(): RoutePlan {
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
        return RoutePlan(from.location, from.name, to.location, to.name, route, fly, guidance, n.summary(route, fly))
    }

    private val ecity get() = Bengaluru.places.first { it.name == "Electronic City" }
    private val silk get() = Bengaluru.places.first { it.name.startsWith("Central Silk") }

    @Test fun routeWithFlyover() {
        val plan = flyoverPlan()
        val flyIdx = plan.guidance.indexOfFirst { it.kind == GuidanceKind.FLYOVER_UP }
        shot(
            "4_route_flyover", "route_photo_3d",
            UiState(showSplash = false, sheet = Sheet.ROUTE, plan = plan, selectedPlace = ecity, origin = silk, selectedGuidance = flyIdx),
        )
    }

    @Test fun routeOptions() {
        val plan = flyoverPlan()
        // Illustrative second option (service road below the expressway): slower, no flyovers.
        val alt = plan.copy(route = plan.route.copy(duration = plan.route.duration * 1.35, distance = plan.route.distance * 1.04), flyovers = emptyList())
        shot(
            "8_route_options", "route_photo_3d",
            UiState(showSplash = false, sheet = Sheet.ROUTE, plan = plan, plans = listOf(plan, alt), planIndex = 0, selectedPlace = ecity, origin = silk),
        )
    }

    @Test fun savedPlaces() {
        val p = { n: String -> Bengaluru.places.first { it.name == n } }
        shot(
            "9_saved_places", "photo_3d",
            UiState(
                showSplash = false, searchActive = true, query = "",
                saved = com.vimaps.app.data.Saved(
                    home = p("Jayanagar 4th Block"), work = p("Manyata Tech Park"),
                    favorites = listOf(p("UB City"), p("Lalbagh Botanical Garden")),
                    recents = listOf(p("Kempegowda International Airport"), p("Orion Mall"), p("Indiranagar 100 Feet Road")),
                ),
            ),
        )
    }

    @Test fun navigatingRecenter() {
        val base = flyoverPlan()
        val i = base.guidance.indexOfFirst { it.kind == GuidanceKind.FLYOVER_UP }
        val lanes = listOf(
            com.vimaps.app.routing.Lane(listOf("left"), false), com.vimaps.app.routing.Lane(listOf("straight"), true),
            com.vimaps.app.routing.Lane(listOf("straight"), true), com.vimaps.app.routing.Lane(listOf("right"), false),
        )
        val plan = base.copy(guidance = base.guidance.mapIndexed { k, g -> if (k == i) g.copy(lanes = lanes) else g })
        shot(
            "10_navigating", "route_photo_3d",
            UiState(
                showSplash = false, sheet = Sheet.NAVIGATING, plan = plan, selectedPlace = ecity, origin = silk, following = false,
                nav = com.vimaps.app.ui.NavUi(i, 420.0, plan.route.distance - plan.guidance[i].atDistance + 420, false, false,
                    speedLimit = 60, speedKmh = 64, cameraIn = 650.0,
                    poisAhead = listOf(com.vimaps.app.routing.PoiKind.FUEL to 1800.0, com.vimaps.app.routing.PoiKind.TOILET to 4200.0)),
            ),
        )
    }

    @Test fun arrived() {
        val plan = flyoverPlan()
        shot("11_arrived", "route_photo_3d",
            UiState(showSplash = false, sheet = Sheet.NAVIGATING, plan = plan, selectedPlace = ecity, arrivedAt = "Electronic City"))
    }

    @Test fun metroDirections() {
        val from = Bengaluru.places.first { it.name == "Vidhana Soudha" }
        val to = Bengaluru.places.first { it.name == "Lalbagh Botanical Garden" }
        val trip = com.vimaps.app.routing.MetroRouter(TestMetro.network).plan(from.location, from.name, to.location, to.name)
        shot(
            "13_metro_directions", "city_3d",
            UiState(showSplash = false, mode = MapMode.CITY_3D, sheet = Sheet.ROUTE, selectedPlace = to, origin = from,
                travelMode = com.vimaps.app.routing.TravelMode.METRO, trip = trip, selectedLeg = 1),
        )
    }

    @Test fun previewFullScreen() {
        val plan = flyoverPlan()
        val i = plan.guidance.indexOfFirst { it.kind == GuidanceKind.FLYOVER_UP }
        shot(
            "14_3d_preview_full_screen", "photo_3d",
            UiState(showSplash = false, sheet = Sheet.ROUTE, plan = plan, selectedPlace = ecity, origin = silk,
                flyThroughAt = plan.guidance[i].atDistance + 300, selectedGuidance = i),
        )
    }

    @Test fun settingsAndOffline() = shot(
        "12_settings_offline", "night_3d",
        UiState(
            showSplash = false, showAbout = true, mode = MapMode.NIGHT_3D,
            update = com.vimaps.app.ui.UpdateUi(currentVersion = "1.0.5", phase = com.vimaps.app.ui.UpdatePhase.UP_TO_DATE),
            settings = com.vimaps.app.data.Settings(autoNight = true, showMetro = true),
            offline = com.vimaps.app.map.OfflineStatus(com.vimaps.app.map.OfflinePhase.DOWNLOADING, 0.37f, 41_000_000),
        ),
    )

    @Test fun metroNavigating() {
        val from = Bengaluru.places.first { it.name == "Vidhana Soudha" }
        val to = Bengaluru.places.first { it.name == "Lalbagh Botanical Garden" }
        val trip = com.vimaps.app.routing.MetroRouter(TestMetro.network).plan(from.location, from.name, to.location, to.name)!!
        val leg = trip.legs.indexOfFirst { it.kind == com.vimaps.app.routing.TripLegKind.RIDE }
        shot(
            "15_metro_navigating", "city_3d",
            UiState(showSplash = false, mode = MapMode.CITY_3D, sheet = Sheet.NAVIGATING, selectedPlace = to, origin = from,
                travelMode = com.vimaps.app.routing.TravelMode.METRO, trip = trip,
                metroNav = com.vimaps.app.ui.MetroNavUi(leg, trip.legs[leg].stopNames.lastOrNull(), 1, 900.0, 9.0, false)),
        )
    }

    @Test fun tripHistory() {
        val now = System.currentTimeMillis()
        val h = listOf(
            com.vimaps.app.data.TripRecord("Silk Board", "Electronic City", now - 3_600_000, 1500, 11200.0, 68, true),
            com.vimaps.app.data.TripRecord("Home", "MG Road", now - 86_400_000, 2100, 9800.0, 52, true),
            com.vimaps.app.data.TripRecord("Koramangala", "Indiranagar", now - 3 * 86_400_000, 1200, 6400.0, 47, false),
        )
        shot("16_trip_history", "city_3d", UiState(showSplash = false, showAbout = true, mode = MapMode.CITY_3D, history = h))
    }
}
