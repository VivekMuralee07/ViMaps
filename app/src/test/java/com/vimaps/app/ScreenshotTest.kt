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

    private fun shot(name: String, map: String, state: UiState, layers: Boolean = false, metroOpen: Boolean = false, stopsOpen: Boolean = false) {
        assumeTrue("run tools/screenshots/render_map.js first", preview.resolve("map_$map.png").exists())
        paparazzi.snapshot(name) {
            ViMapsTheme {
                androidx.compose.runtime.CompositionLocalProvider(com.vimaps.app.ui.LocalStopsOpen provides stopsOpen) {
                    MapScreen(state, actions, mapContent = { MapImage(map) }, animateSplash = false, initialLayers = layers, initialMetroOpen = metroOpen)
                }
            }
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
    @Test fun layersPicker() = shot("20_layers_picker", "photo_3d", UiState(showSplash = false), layers = true)
    @Test fun cityPlaceCard() = shot(
        "21_place_card_city", "city_3d",
        UiState(showSplash = false, mode = MapMode.CITY_3D, sheet = Sheet.PLACE,
            selectedPlace = Bengaluru.places.first { it.name == "Cubbon Park" },
            placeInfo = com.vimaps.app.ui.PlaceInfo("Cubbon Park", "Cubbon Park",
                "Sri Chamarajendra Park, formerly known as Cubbon Park, is a landmark park in the heart of Bengaluru, spread over about 300 acres.", null)),
    )
    private fun nearbyMetro(): com.vimaps.app.ui.NearbyMetroUi {
        fun dep(line: String, colour: String, to: String, inMin: Int) =
            com.vimaps.app.data.MetroTimetable.Departure(line, line, colour, to, 18 * 3600 + inMin * 60)
        val board = com.vimaps.app.ui.StationBoardUi("Sir M. Visvesvaraya Station, Central College", listOf(
            com.vimaps.app.data.MetroTimetable.BoardGroup("Purple Line", "#8E3FBF", "Whitefield (Kadugodi)", listOf(dep("Purple Line", "#8E3FBF", "Whitefield (Kadugodi)", 3)), null, null),
            com.vimaps.app.data.MetroTimetable.BoardGroup("Purple Line", "#8E3FBF", "Challaghatta", listOf(dep("Purple Line", "#8E3FBF", "Challaghatta", 6)), null, null),
        ), 18 * 3600)
        return com.vimaps.app.ui.NearbyMetroUi(board, com.vimaps.app.data.LatLon(12.9740, 77.5843), 650.0)
    }
    @Test fun nearestMetroButton() = shot("22_nearest_metro", "city_3d", UiState(showSplash = false, mode = MapMode.CITY_3D, nearbyMetro = nearbyMetro()))
    @Test fun nearestMetroOpen() = shot("24_nearest_metro_open", "city_3d",
        UiState(showSplash = false, mode = MapMode.CITY_3D, nearbyMetro = nearbyMetro()), metroOpen = true)
    @Test fun walkingRoute() {
        val drive = flyoverPlan()
        // As the walking router would time it: about 4.7 km/h.
        val r = drive.route.copy(duration = drive.route.distance / 1.3, steps = drive.route.steps.map { it.copy(duration = it.distance / 1.3) })
        val walk = com.vimaps.app.routing.WalkPlanner.plan(r, drive.origin, drive.originName, drive.destination, drive.destinationName,
            com.vimaps.app.routing.RouteNarrator())
        shot("23_walk_route", "route_photo_3d", UiState(
            showSplash = false, sheet = Sheet.ROUTE, travelMode = com.vimaps.app.routing.TravelMode.WALK,
            plan = walk, plans = listOf(walk), selectedPlace = ecity, origin = silk,
        ))
    }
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
            UiState(showSplash = false, sheet = Sheet.ROUTE, plan = Traffic6pm(plan), selectedPlace = ecity, origin = silk, selectedGuidance = flyIdx),
        )
    }

    @Test fun routeOptions() {
        val plan = flyoverPlan()
        // Illustrative second option (service road below the expressway): slower, no flyovers.
        val alt = plan.copy(route = plan.route.copy(duration = plan.route.duration * 1.35, distance = plan.route.distance * 1.04), flyovers = emptyList())
        shot(
            "8_route_options", "route_photo_3d",
            UiState(showSplash = false, sheet = Sheet.ROUTE, plan = plan, plans = listOf(plan, alt), planIndex = 0, selectedPlace = ecity, origin = silk,
                clockMillis = 1_796_820_900_000L),
        )
    }

    /** Leave at 6:30 pm: arrival time, a quieter time to leave, a toll option, avoid chips. */
    @Test fun leaveAtAndAvoid() {
        val now = 1_796_820_900_000L // Wed 6:25 pm IST
        val leave = now + 5 * 60_000L
        val base = flyoverPlan()
        val plan = base.copy(leaveMillis = leave, betterLeave = com.vimaps.app.routing.LeaveTime.Better(leave + 105 * 60_000L, 16 * 60.0),
            traffic = com.vimaps.app.routing.TrafficInfo(14 * 60.0, "6 pm", "Silk Board"))
        val toll = plan.copy(route = plan.route.copy(duration = plan.route.duration * 0.85, distance = plan.route.distance * 1.02), toll = "Electronic City Flyover")
        shot(
            "28_leave_at", "route_photo_3d",
            UiState(showSplash = false, sheet = Sheet.ROUTE, plan = plan, plans = listOf(toll, plan), planIndex = 1, selectedPlace = ecity, origin = silk,
                clockMillis = now, departure = com.vimaps.app.ui.Departure(leave, arriveBy = false),
                settings = com.vimaps.app.data.Settings(avoidTolls = true)),
        )
    }

    /** A way learnt from your drives, offered and chosen as "Your usual way". */
    @Test fun usualWay() {
        val base = flyoverPlan()
        val usual = base.copy(route = base.route.copy(duration = base.route.duration * 1.12, distance = base.route.distance * 0.97),
            usual = "your usual way via Begur Road",
            traffic = com.vimaps.app.routing.TrafficInfo(11 * 60.0, "6 pm", "Silk Board", ownMeters = 6_400.0))
        shot(
            "31_usual_way", "route_photo_3d",
            UiState(showSplash = false, sheet = Sheet.ROUTE, plan = usual, plans = listOf(base, usual), planIndex = 1, selectedPlace = ecity, origin = silk,
                clockMillis = 1_796_820_900_000L),
        )
    }

    @Test fun commuteCard() {
        val home = Bengaluru.places.first { it.name == "Jayanagar 4th Block" }
        shot("29_commute", "city_3d", UiState(showSplash = false, mode = MapMode.CITY_3D, nearbyMetro = nearbyMetro(),
            commute = com.vimaps.app.ui.CommuteUi(true, home, 42 * 60.0, 35 * 60.0, "Outer Ring Road")))
    }

    /** Close to the destination, over the limit: red speed readout and parking offered. */
    @Test fun navigatingParkingAndSpeed() {
        val plan = flyoverPlan()
        val i = plan.guidance.lastIndex - 1
        val park = com.vimaps.app.data.Eatery("way/1", "Electronic City Phase 1 Parking", com.vimaps.app.data.EatKind.PARKING, plan.destination, 180.0)
        shot(
            "30_nav_parking_speed", "route_photo_3d",
            UiState(
                showSplash = false, sheet = Sheet.NAVIGATING, plan = plan, selectedPlace = ecity, origin = silk, following = true,
                clockMillis = 1_796_820_900_000L, parking = park,
                nav = com.vimaps.app.ui.NavUi(i, 350.0, 900.0, false, false, speedLimit = 60, speedKmh = 74, overLimit = true),
            ),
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
                clockMillis = 1_796_820_900_000L,
                nav = com.vimaps.app.ui.NavUi(i, 420.0, plan.route.distance - plan.guidance[i].atDistance + 420, false, false,
                    speedLimit = 60, speedKmh = 64, cameraIn = 650.0,
                    poisAhead = listOf(com.vimaps.app.routing.PoiKind.FUEL to 1800.0, com.vimaps.app.routing.PoiKind.TOILET to 4200.0)),
            ),
        )
    }

    /** Following, in a jam: the arrival time has learnt the slow pace; Overview button. */
    @Test fun navigatingInTraffic() {
        val plan = flyoverPlan()
        val i = plan.guidance.indexOfFirst { it.kind == GuidanceKind.FLYOVER_UP }
        shot(
            "27_navigating_traffic", "route_photo_3d",
            UiState(
                showSplash = false, sheet = Sheet.NAVIGATING, plan = plan, selectedPlace = ecity, origin = silk, following = true,
                clockMillis = 1_796_820_900_000L,
                nav = com.vimaps.app.ui.NavUi(i, 900.0, plan.route.distance - plan.guidance[i].atDistance + 900, false, false,
                    speedKmh = 9, remainingSec = 1260.0, pace = 1.6),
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
        val raw = com.vimaps.app.routing.MetroRouter(TestMetro.network).plan(from.location, from.name, to.location, to.name)!!
        val trip = com.vimaps.app.routing.TimetableTrip.apply(raw, timetable, java.time.LocalDate.of(2026, 12, 8), 9 * 3600 + 5 * 60)
        shot(
            "13_metro_directions", "city_3d",
            UiState(showSplash = false, mode = MapMode.CITY_3D, sheet = Sheet.ROUTE, selectedPlace = to, origin = from,
                travelMode = com.vimaps.app.routing.TravelMode.METRO, trip = trip, selectedLeg = 1,
                metroAlerts = listOf(com.vimaps.app.data.MetroAlert("a", "Purple Line: trains running 5–10 minutes late due to a technical issue near Trinity.", "", listOf("PURPLE"), emptyList(), null, null))),
        )
    }

    /** The plan as it would be planned on a weekday at 6 pm, with the typical-traffic line. */
    private fun Traffic6pm(plan: RoutePlan): RoutePlan {
        val (r, info) = com.vimaps.app.routing.Traffic.apply(plan.route, java.time.LocalDateTime.of(2026, 12, 9, 18, 0))
        return plan.copy(route = r, traffic = info)
    }

    @Test fun metroWithAuto() {
        val from = Bengaluru.places.first { it.name == "Manyata Tech Park" }
        val to = Bengaluru.places.first { it.name == "Vidhana Soudha" }
        val raw = com.vimaps.app.routing.MetroRouter(TestMetro.network).plan(from.location, from.name, to.location, to.name)!!
        val trip = com.vimaps.app.routing.TimetableTrip.apply(raw, timetable, java.time.LocalDate.of(2026, 12, 8), 9 * 3600 + 5 * 60)
        shot(
            "26_metro_auto", "city_3d",
            UiState(showSplash = false, mode = MapMode.CITY_3D, sheet = Sheet.ROUTE, selectedPlace = to, origin = from,
                travelMode = com.vimaps.app.routing.TravelMode.METRO, trip = trip, selectedLeg = 0),
        )
    }

    @Test fun metroStopsInBetween() {
        val from = Bengaluru.places.first { it.name == "Vidhana Soudha" }
        val to = Bengaluru.places.first { it.name == "Lalbagh Botanical Garden" }
        val raw = com.vimaps.app.routing.MetroRouter(TestMetro.network).plan(from.location, from.name, to.location, to.name)!!
        val trip = com.vimaps.app.routing.TimetableTrip.apply(raw, timetable, java.time.LocalDate.of(2026, 12, 8), 9 * 3600 + 5 * 60)
        shot(
            "25_metro_stops", "city_3d",
            UiState(showSplash = false, mode = MapMode.CITY_3D, sheet = Sheet.ROUTE, selectedPlace = to, origin = from,
                // Only the Green Line ride, so its expanded stop list fits on screen.
                travelMode = com.vimaps.app.routing.TravelMode.METRO, trip = trip.copy(legs = trip.legs.filter { it.kind == com.vimaps.app.routing.TripLegKind.RIDE }.takeLast(1)), selectedLeg = 0),
            stopsOpen = true,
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

    private val timetable by lazy { java.io.File("src/main/assets/bmrcl-gtfs.zip").inputStream().use { com.vimaps.app.data.MetroTimetable.parse(it) } }

    @Test fun stationBoard() {
        val tt = timetable
        val idx = tt.stations.indexOfFirst { it.code == "KGWA" }
        val st = tt.stations[idx]
        val sec = 9 * 3600 + 5 * 60
        val board = com.vimaps.app.ui.StationBoardUi(st.name, tt.board(idx, java.time.LocalDate.of(2026, 12, 8), sec), sec, tt.validUntil)
        shot("17_station_next_trains", "city_3d",
            UiState(showSplash = false, mode = MapMode.CITY_3D, sheet = Sheet.PLACE,
                selectedPlace = com.vimaps.app.data.Place(st.name, "Namma Metro", st.location, com.vimaps.app.data.Place.Category.TRANSIT),
                stationBoard = board))
    }

    @Test fun foodNearby() {
        val c = Bengaluru.places.first { it.name == "Vidhana Soudha" }.location
        fun at(dLat: Double, dLon: Double) = com.vimaps.app.data.LatLon(c.lat + dLat, c.lon + dLon)
        val json = """
            {"elements":[
              {"type":"node","id":1,"lat":${c.lat + 0.0012},"lon":${c.lon + 0.0010},"tags":{"amenity":"restaurant","name":"Udupi Grand","cuisine":"south_indian","diet:vegetarian":"only","opening_hours":"Mo-Su 07:00-22:30","phone":"+91 80 1234 5678"}},
              {"type":"node","id":2,"lat":${c.lat - 0.0020},"lon":${c.lon + 0.0015},"tags":{"amenity":"cafe","name":"Brew Corner","cuisine":"coffee_shop","opening_hours":"Mo-Su 08:00-23:00"}},
              {"type":"node","id":3,"lat":${c.lat + 0.0030},"lon":${c.lon - 0.0008},"tags":{"amenity":"fast_food","name":"Biryani Point","cuisine":"biryani","diet:vegetarian":"no","opening_hours":"Mo-Su 12:00-15:30,19:00-23:30"}},
              {"type":"node","id":4,"lat":${c.lat - 0.0025},"lon":${c.lon - 0.0022},"tags":{"shop":"bakery","name":"Iyengar Bakery"}},
              {"type":"node","id":5,"lat":${c.lat + 0.0005},"lon":${c.lon - 0.0035},"tags":{"amenity":"restaurant","name":"Darshini Tiffins","cuisine":"south_indian;breakfast","diet:vegetarian":"only","opening_hours":"Mo-Sa 06:30-11:30; Su off"}}
            ]}
        """.trimIndent()
        val list = com.vimaps.app.data.EatsClient.parse(json, c)
        shot("18_food_nearby", "city_3d",
            UiState(showSplash = false, mode = MapMode.CITY_3D, sheet = Sheet.PLACE, selectedPlace = Bengaluru.places.first { it.name == "Vidhana Soudha" },
                eats = com.vimaps.app.ui.EatsUi("Vidhana Soudha", c, 500, all = list, loading = false, selectedId = list.first().id,
                    at = java.time.LocalDateTime.of(2026, 12, 8, 13, 0))))
    }

    @Test fun nearbyPetrol() {
        val c = Bengaluru.places.first { it.name == "Electronic City" }.location
        val json = """
            {"elements":[
              {"type":"node","id":1,"lat":${c.lat + 0.004},"lon":${c.lon + 0.002},"tags":{"amenity":"fuel","brand":"Indian Oil","fuel:diesel":"yes","fuel:cng":"yes","opening_hours":"24/7"}},
              {"type":"node","id":2,"lat":${c.lat - 0.007},"lon":${c.lon + 0.006},"tags":{"amenity":"fuel","brand":"Bharat Petroleum","fuel:diesel":"yes","opening_hours":"Mo-Su 06:00-22:00"}},
              {"type":"node","id":3,"lat":${c.lat + 0.010},"lon":${c.lon - 0.009},"tags":{"amenity":"fuel","brand":"Shell","fuel:diesel":"yes"}},
              {"type":"node","id":4,"lat":${c.lat - 0.013},"lon":${c.lon - 0.004},"tags":{"amenity":"fuel","brand":"HP","opening_hours":"24/7"}}
            ]}
        """.trimIndent()
        val list = com.vimaps.app.data.EatsClient.parse(json, c)
        shot("19_nearby_petrol", "city_3d",
            UiState(showSplash = false, mode = MapMode.CITY_3D,
                eats = com.vimaps.app.ui.EatsUi("you", c, 2000, com.vimaps.app.data.NearbyCategory.PETROL, all = list, loading = false,
                    at = java.time.LocalDateTime.of(2026, 12, 9, 13, 0))))
    }
}
