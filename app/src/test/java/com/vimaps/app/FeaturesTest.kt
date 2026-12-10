package com.vimaps.app

import com.vimaps.app.data.LatLon
import com.vimaps.app.data.MetroRepository
import com.vimaps.app.data.Place
import com.vimaps.app.data.RoutePreference
import com.vimaps.app.data.Saved
import com.vimaps.app.data.SavedStore
import com.vimaps.app.map.MapMode
import com.vimaps.app.map.StyleFactory
import com.vimaps.app.routing.BridgeLine
import com.vimaps.app.routing.FlyoverDetector
import com.vimaps.app.routing.OsrmClient
import com.vimaps.app.routing.RouteChoice
import com.vimaps.app.routing.RouteNarrator
import com.vimaps.app.routing.RoutePlan
import com.vimaps.app.routing.flyoverCount
import com.vimaps.app.util.SunTimes
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class FeaturesTest {
    private fun res(name: String) = javaClass.classLoader!!.getResource(name)!!.readText()

    // ------------------------------------------------------ route options

    /** Two real OSRM routes in one response, as alternatives=3 returns them. */
    private fun twoRoutes(): String {
        val a = JSONObject(res("route_silkboard_ecity.json"))
        val b = JSONObject(res("route_mekhri_manyata.json"))
        a.getJSONArray("routes").put(b.getJSONArray("routes").getJSONObject(0))
        return a.toString()
    }

    private fun bridges(name: String): List<BridgeLine> {
        val arr = JSONArray(res(name))
        return (0 until arr.length()).map { i ->
            val c = arr.getJSONObject(i).getJSONArray("coords")
            BridgeLine(null, (0 until c.length()).map { c.getJSONArray(it).let { p -> LatLon(p.getDouble(0), p.getDouble(1)) } })
        }
    }

    @Test
    fun parsesAllAlternatives() {
        val routes = OsrmClient.parseAll(twoRoutes())
        assertEquals(2, routes.size)
        assertTrue(routes.all { it.steps.isNotEmpty() && it.geometry.size > 10 })
        // parse() still returns the best route.
        assertEquals(routes[0].distance, OsrmClient.parse(twoRoutes()).distance, 0.01)
    }

    @Test
    fun preferenceChoosesRoute() {
        val routes = OsrmClient.parseAll(twoRoutes())
        val narrator = RouteNarrator()
        val plans = routes.zip(listOf("silkboard_ecity", "mekhri_manyata")).map { (r, n) ->
            val f = FlyoverDetector.fromStepNames(r, FlyoverDetector().detectFromTiles(r, bridges("bridges_$n.json")))
            RoutePlan(r.geometry.first(), "A", r.geometry.last(), "B", r, f, narrator.narrate(r, f, "A", "B"), "")
        }
        // Make them comparable in time so the preference decides.
        val p0 = plans[0]; val p1 = plans[1].copy(route = plans[1].route.copy(duration = p0.route.duration * 1.1))
        val list = listOf(p0, p1)
        assertTrue("the Electronic City route has the elevated expressway", p0.flyoverCount > 0)
        assertEquals(0, RouteChoice.preferred(list, RoutePreference.FASTEST))
        val more = RouteChoice.preferred(list, RoutePreference.MORE_FLYOVERS)
        val fewer = RouteChoice.preferred(list, RoutePreference.FEWER_FLYOVERS)
        assertTrue(more != fewer || list[0].flyovers == list[1].flyovers)
        // A much slower option is never chosen for a flyover preference.
        val slow = listOf(p1.copy(route = p1.route.copy(duration = p0.route.duration * 3)), p0)
        assertEquals(1, RouteChoice.preferred(slow, RoutePreference.FEWER_FLYOVERS))
        assertEquals(1, RouteChoice.preferred(slow, RoutePreference.MORE_FLYOVERS))
    }

    // ------------------------------------------------------- saved places

    private val mg = Place("MG Road Metro", "MG Road", LatLon(12.9755, 77.6066), Place.Category.TRANSIT)
    private val ub = Place("UB City", "Vittal Mallya Road", LatLon(12.9716, 77.5960), Place.Category.SHOPPING)

    @Test
    fun recentsAreUniqueNewestFirstAndCapped() {
        var s = Saved()
        s = SavedStore.withRecent(s, mg)
        s = SavedStore.withRecent(s, ub)
        s = SavedStore.withRecent(s, mg.copy(location = LatLon(12.97551, 77.60661)))
        assertEquals(listOf("MG Road Metro", "UB City"), s.recents.map { it.name })
        repeat(20) { s = SavedStore.withRecent(s, Place("P$it", "", LatLon(12.9 + it * 0.01, 77.6))) }
        assertEquals(SavedStore.MAX_RECENTS, s.recents.size)
        assertEquals("P19", s.recents.first().name)
    }

    @Test
    fun favoritesToggleAndRoundTrip() {
        var s = SavedStore.toggleFavorite(Saved(), ub)
        assertTrue(s.isFavorite(ub))
        s = s.copy(home = mg, recents = listOf(ub))
        val back = SavedStore.decodeSaved(SavedStore.encodeSaved(s))
        assertEquals(s, back)
        assertFalse(SavedStore.toggleFavorite(back, ub).isFavorite(ub))
        assertEquals(Saved(), SavedStore.decodeSaved(null))
    }

    // -------------------------------------------------------------- metro

    @Test
    fun parsesMetroLinesAndStations() {
        val json = """
            {"elements":[
              {"type":"relation","tags":{"name":"Namma Metro Purple Line: Whitefield → Challaghatta","colour":"#8E44AD"},
               "members":[{"type":"way","role":"","geometry":[{"lat":12.97,"lon":77.60},{"lat":12.98,"lon":77.62}]},
                          {"type":"way","role":"platform","geometry":[{"lat":12.97,"lon":77.60},{"lat":12.971,"lon":77.601}]},
                          {"type":"node","role":"stop","lat":12.97,"lon":77.60}]},
              {"type":"relation","tags":{"name":"Namma Metro Purple Line: Challaghatta → Whitefield","colour":"#8E44AD"},
               "members":[{"type":"way","role":"","geometry":[{"lat":12.98,"lon":77.62},{"lat":12.97,"lon":77.60}]}]},
              {"type":"relation","tags":{"name":"Green Line"},
               "members":[{"type":"way","role":"","geometry":[{"lat":13.0,"lon":77.55},{"lat":13.02,"lon":77.54}]}]},
              {"type":"node","lat":12.9755,"lon":77.6066,"tags":{"name":"Mahatma Gandhi Road","railway":"station"}},
              {"type":"node","lat":12.9755,"lon":77.6066,"tags":{"name":"Mahatma Gandhi Road","railway":"station"}}
            ]}
        """.trimIndent()
        val net = MetroRepository.parse(json)
        assertEquals(2, net.lines.size)
        val purple = net.lines.first { it.colour == "#8E44AD" }
        assertEquals("Purple Line", purple.name)
        assertEquals("both directions merged, platform skipped", 2, purple.segments.size)
        assertEquals("#22A852", net.lines.first { it.name == "Green Line" }.colour)
        assertEquals(1, net.stations.size)
    }

    // ---------------------------------------------------------- sun times

    private fun utc(y: Int, m: Int, d: Int, h: Int, min: Int) = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        clear(); set(y, m - 1, d, h, min)
    }.timeInMillis

    @Test
    fun bengaluruSunriseAndSunset() {
        val lat = 12.9716; val lon = 77.5946
        // 8 Dec: sunrise ≈ 06:30 IST (01:00 UTC), sunset ≈ 17:55 IST (12:25 UTC).
        val (rise, set) = SunTimes.utcMinutes(342, lat, lon)!!
        val riseIst = ((rise + 330) % 1440 + 1440) % 1440
        val setIst = ((set + 330) % 1440 + 1440) % 1440
        assertEquals(6 * 60 + 30.0, riseIst, 8.0)
        assertEquals(17 * 60 + 55.0, setIst, 8.0)
        assertFalse(SunTimes.isNight(utc(2026, 12, 8, 6, 30), lat, lon)) // noon IST
        assertTrue(SunTimes.isNight(utc(2026, 12, 8, 16, 30), lat, lon)) // 22:00 IST
        assertTrue(SunTimes.isNight(utc(2026, 12, 8, 0, 0), lat, lon)) // 05:30 IST
        assertFalse(SunTimes.isNight(utc(2026, 6, 21, 1, 0), lat, lon)) // 06:30 IST in June: light
    }

    // ------------------------------------------------------- kannada labels

    @Test
    fun kannadaStyleUsesKannadaNamesAndFonts() {
        val style = JSONObject(StyleFactory.build(res("liberty_style.json"), MapMode.CITY_3D, kannada = true))
        val faces = style.getJSONObject("font-faces")
        assertEquals("asset://fonts/NotoSansKannada-Regular.ttf", faces.getJSONArray("Noto Sans Regular").getJSONObject(0).getString("url"))
        val layers = style.getJSONArray("layers")
        val city = (0 until layers.length()).map { layers.getJSONObject(it) }.first { it.getString("id") == "label_city" }
        assertTrue(city.getJSONObject("layout").get("text-field").toString().contains("name:kn"))
        val shield = (0 until layers.length()).map { layers.getJSONObject(it) }.firstOrNull { it.getString("id") == "highway-shield-non-us" }
        assertNotNull(shield)
        assertFalse(shield!!.getJSONObject("layout").get("text-field").toString().contains("name:kn"))
        assertFalse(JSONObject(StyleFactory.build(res("liberty_style.json"), MapMode.CITY_3D)).has("font-faces"))
    }
}

class MetroRouterTest {
    private val router = com.vimaps.app.routing.MetroRouter(TestMetro.network)
    private val kinds = { t: com.vimaps.app.routing.MetroTrip -> t.legs.map { it.kind.name } }

    @Test
    fun vidhanaSoudhaToLalbaghChangesAtMajestic() {
        val t = router.plan(LatLon(12.9796, 77.5906), "Vidhana Soudha", LatLon(12.9507, 77.5848), "Lalbagh Botanical Garden")!!
        assertEquals(listOf("WALK", "RIDE", "CHANGE", "RIDE", "WALK"), kinds(t))
        val ride1 = t.legs[1]
        assertEquals("Purple Line", ride1.lineName)
        assertTrue(ride1.title.endsWith("Krantivira Sangolli Rayanna Railway Station"))
        assertTrue(t.legs[2].title.contains("Majestic"))
        assertEquals("Green Line towards Rashtreeya Vidyalaya Road", t.legs[3].title)
        assertTrue(t.legs[3].detail.contains("get off at Lalbagh"))
        assertEquals(1, t.changes)
        // Includes about 4.5 min to get into and out of the stations.
        assertTrue("about 35–45 min, was ${t.minutes}", t.minutes in 25.0..50.0)
    }

    @Test
    fun mgRoadToElectronicCityUsesThreeLines() {
        val t = router.plan(LatLon(12.9755, 77.6066), "MG Road", LatLon(12.8452, 77.6602), "Electronic City")!!
        assertEquals(listOf("Purple Line", "Green Line", "Yellow Line"), t.legs.mapNotNull { it.lineName.takeIf { _ -> it.kind.name == "RIDE" } })
        assertEquals(2, t.changes)
    }

    @Test
    fun farFromStationsMeansAutoAndShortTripsMeanWalking() {
        val far = router.plan(LatLon(13.0450, 77.6200), "Manyata Tech Park", LatLon(12.9755, 77.6066), "MG Road")!!
        assertEquals("AUTO", far.legs.first().kind.name)
        val near = router.plan(LatLon(12.9763, 77.5929), "Cubbon Park", LatLon(12.9796, 77.5906), "Vidhana Soudha")!!
        assertEquals(listOf("WALK"), kinds(near))
        assertFalse(near.usesMetro)
    }

    @Test
    fun parsesStopOrderFromRelations() {
        val json = """
            {"elements":[
              {"type":"relation","id":1,"tags":{"name":"Green Line","colour":"#22A852"},"members":[
                {"type":"node","ref":11,"role":"stop","lat":12.9757,"lon":77.5727},
                {"type":"node","ref":12,"role":"stop","lat":12.9668,"lon":77.5747},
                {"type":"node","ref":13,"role":"stop_exit_only","lat":12.9615,"lon":77.5745},
                {"type":"way","ref":99,"role":"","geometry":[{"lat":12.9757,"lon":77.5727},{"lat":12.9615,"lon":77.5745}]}]},
              {"type":"node","id":11,"lat":12.9757,"lon":77.5727,"tags":{"name":"Nadaprabhu Kempegowda Station, Majestic","railway":"stop"}},
              {"type":"node","id":12,"lat":12.9668,"lon":77.5747,"tags":{"name":"Chickpete Metro Station"}},
              {"type":"node","id":13,"lat":12.9615,"lon":77.5745,"tags":{"public_transport":"stop_position"}},
              {"type":"way","id":50,"tags":{"railway":"station","name":"Krishna Rajendra Market"},
               "geometry":[{"lat":12.9613,"lon":77.5743},{"lat":12.9617,"lon":77.5747}]}
            ]}
        """.trimIndent()
        val net = MetroRepository.parse(json)
        assertEquals(listOf("Nadaprabhu Kempegowda Station, Majestic", "Chickpete", "Krishna Rajendra Market"), net.lines.single().stops.map { it.name })
    }
}
