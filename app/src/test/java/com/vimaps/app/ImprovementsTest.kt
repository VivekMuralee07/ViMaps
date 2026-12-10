package com.vimaps.app

import com.vimaps.app.data.LatLon
import com.vimaps.app.data.SavedStore
import com.vimaps.app.data.TripRecord
import com.vimaps.app.map.MapMode
import com.vimaps.app.map.StyleFactory
import com.vimaps.app.routing.MetroInfo
import com.vimaps.app.routing.MetroNavigator
import com.vimaps.app.routing.MetroRouter
import com.vimaps.app.routing.OsrmClient
import com.vimaps.app.routing.PoiKind
import com.vimaps.app.routing.RouteExtrasClient
import com.vimaps.app.routing.TripLegKind
import com.vimaps.app.routing.TripRefiner
import com.vimaps.app.util.SunTimes
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class ImprovementsTest {
    private fun res(name: String) = javaClass.classLoader!!.getResource(name)!!.readText()

    private fun ist(y: Int, m: Int, d: Int, h: Int, min: Int) = Calendar.getInstance(MetroInfo.IST).apply {
        clear(); set(y, m - 1, d, h, min)
    }.timeInMillis

    // ------------------------------------------------- metro timings & fares

    @Test
    fun faresFollowBmrclSlabs() {
        assertEquals(10, MetroInfo.fare(1.5))
        assertEquals(30, MetroInfo.fare(5.9))
        assertEquals(70, MetroInfo.fare(14.0))
        assertEquals(90, MetroInfo.fare(40.0))
        assertEquals(38, MetroInfo.cardFare(7.0))
    }

    @Test
    fun headwaysAndServiceHours() {
        val peak = MetroInfo.clock(ist(2026, 12, 8, 9, 0)) // Tuesday 9 am
        val sundayEarly = MetroInfo.clock(ist(2026, 12, 6, 6, 0)) // Sunday 6 am
        assertEquals(4.0, MetroInfo.headway("Purple Line", peak), 0.0)
        assertTrue(MetroInfo.headway("Yellow Line", peak) > 4.0)
        assertTrue(MetroInfo.isRunning(peak))
        assertFalse(MetroInfo.isRunning(sundayEarly))
        assertEquals("11:00 pm", MetroInfo.format(23 * 60))
    }

    @Test
    fun tripHasFareArrivalAndLateWarning() {
        val r = MetroRouter(TestMetro.network)
        val day = r.plan(LatLon(12.9796, 77.5906), "Vidhana Soudha", LatLon(12.9507, 77.5848), "Lalbagh", ist(2026, 12, 8, 10, 0))!!
        assertNotNull(day.fare)
        assertTrue(day.fare!! in 20..40)
        assertEquals(10 * 60 + day.minutes.toInt(), day.arriveMinute)
        // 10 am on a weekday: only the rush-hour crowding note.
        assertEquals(1, day.warnings.size)
        assertTrue(day.warnings.single().contains("Rush hour"))
        val night = r.plan(LatLon(12.9796, 77.5906), "Vidhana Soudha", LatLon(12.9507, 77.5848), "Lalbagh", ist(2026, 12, 8, 23, 50))!!
        assertTrue(night.warnings.any { it.contains("isn't running") })
        // Off-peak waits are longer than peak waits.
        val peak = r.plan(LatLon(12.9796, 77.5906), "A", LatLon(12.9507, 77.5848), "B", ist(2026, 12, 8, 9, 0))!!
        val late = r.plan(LatLon(12.9796, 77.5906), "A", LatLon(12.9507, 77.5848), "B", ist(2026, 12, 8, 22, 0))!!
        assertTrue(late.minutes > peak.minutes)
    }

    // ------------------------------------------------------------- buses

    @Test
    fun busesReachPlacesFarFromTheMetro() {
        val metroOnly = MetroRouter(TestMetro.network).plan(LatLon(13.0450, 77.6200), "Manyata Tech Park", LatLon(12.9755, 77.6066), "MG Road")!!
        assertEquals(TripLegKind.AUTO, metroOnly.legs.first().kind)
        val withBus = MetroRouter(TestMetro.network, listOf(TestMetro.bus))
            .plan(LatLon(13.0450, 77.6200), "Manyata Tech Park", LatLon(12.9755, 77.6066), "MG Road")!!
        val ride = withBus.legs.first { it.kind == TripLegKind.RIDE }
        assertEquals("Bus 290T", ride.lineName)
        assertEquals(TripLegKind.WALK, withBus.legs.first().kind)
        assertTrue(withBus.warnings.any { it.contains("Bus routes") })
        assertTrue(withBus.legs.first { it.kind == TripLegKind.RIDE }.title.endsWith("towards Cubbon Road"))
    }

    @Test
    fun busesOnlyRunForwards() {
        // From the city towards Manyata needs the reverse direction, which this route doesn't have.
        val t = MetroRouter(TestMetro.network, listOf(TestMetro.bus))
            .plan(LatLon(12.9790, 77.6040), "Cubbon Road", LatLon(13.0450, 77.6200), "Manyata")
        assertTrue(t == null || t.legs.none { it.lineName == "Bus 290T" })
    }

    @Test
    fun parsesBusRelations() {
        val json = """
            {"elements":[
              {"type":"relation","id":1,"tags":{"route":"bus","ref":"500D","name":"500D Hebbal - Silk Board"},"members":[
                {"type":"node","ref":1,"role":"stop"},{"type":"node","ref":2,"role":"platform"},
                {"type":"node","ref":3,"role":"platform"},{"type":"node","ref":4,"role":"stop_entry_only"},{"type":"way","ref":9,"role":""}]},
              {"type":"node","id":1,"lat":13.0350,"lon":77.5970,"tags":{"name":"Hebbal"}},
              {"type":"node","id":2,"lat":13.0351,"lon":77.5971,"tags":{"name":"Hebbal"}},
              {"type":"node","id":3,"lat":13.0100,"lon":77.6500,"tags":{"name":"Kalyan Nagar"}},
              {"type":"node","id":4,"lat":12.9177,"lon":77.6238,"tags":{"name":"Silk Board"}}
            ]}
        """.trimIndent()
        val lines = com.vimaps.app.data.BusRepository.parse(json)
        assertEquals(1, lines.size)
        assertEquals("Bus 500D", lines[0].name)
        assertEquals(listOf("Hebbal", "Kalyan Nagar", "Silk Board"), lines[0].stops.map { it.name })
    }

    // -------------------------------------------------- metro navigation

    @Test
    fun metroNavigatorAnnouncesStations() {
        val trip = MetroRouter(TestMetro.network).plan(LatLon(12.9796, 77.5906), "Vidhana Soudha", LatLon(12.9507, 77.5848), "Lalbagh")!!
        val nav = MetroNavigator(trip)
        val said = ArrayList<String>()
        // Walk the whole trip along its path, point by point.
        val pts = trip.legs.flatMap { leg -> leg.path.zipWithNext { a, b -> (0..4).map { k -> LatLon(a.lat + (b.lat - a.lat) * k / 5, a.lon + (b.lon - a.lon) * k / 5) } }.flatten() + leg.path.last() }
        var last: MetroNavigator.Progress? = null
        for (p in pts) { last = nav.update(p); last.speak?.let { said += it } }
        assertTrue(said.first().startsWith("Walk to"))
        assertTrue(said.any { it.startsWith("Take the Purple Line") })
        assertTrue(said.any { it == "Get off at the next station, Nadaprabhu Kempegowda Station, Majestic." })
        assertTrue(said.any { it.startsWith("Next station: Chickpete") })
        assertTrue(said.any { it == "Get off at the next station, Lalbagh." })
        assertTrue(last!!.arrived)
        assertEquals("You have arrived.", said.last())
    }

    // --------------------------------------------------- walking routes

    @Test
    fun refinedWalkUsesRealPath() {
        val trip = MetroRouter(TestMetro.network).plan(LatLon(12.9796, 77.5906), "Vidhana Soudha", LatLon(12.9507, 77.5848), "Lalbagh")!!
        val walk = trip.legs.first()
        val fake = com.vimaps.app.routing.Route(listOf(walk.from, LatLon(walk.from.lat, walk.to.lon), walk.to), emptyList(), 480.0, 360.0, emptyList())
        val leg = TripRefiner.refined(walk, fake)
        assertTrue(leg.routed)
        assertEquals(3, leg.path.size)
        assertEquals(6.0, leg.minutes, 0.01)
        assertTrue(leg.detail.contains("480 m"))
        val t2 = TripRefiner.withLegs(trip, listOf(leg) + trip.legs.drop(1))
        assertEquals(trip.minutes + (leg.minutes - walk.minutes), t2.minutes, 0.001)
    }

    // ------------------------------------------ speed limits, cameras, POIs

    @Test
    fun routeExtrasFromOverpass() {
        val route = OsrmClient.parse(res("route_silkboard_ecity.json"))
        val n = route.nodes
        assertTrue(n.size > 50)
        val cum = route.cumulative
        val mid = route.geometry[n.size / 2]
        val json = JSONObject().put("elements", JSONArray()
            .put(JSONObject().put("type", "way").put("id", 1).put("tags", JSONObject().put("highway", "trunk").put("maxspeed", "60"))
                .put("nodes", JSONArray(n.subList(10, 40))))
            .put(JSONObject().put("type", "way").put("id", 2).put("tags", JSONObject().put("highway", "secondary").put("maxspeed", "40"))
                .put("nodes", JSONArray(listOf(n[45], 999L)))) // crossing road: one shared node only
            .put(JSONObject().put("type", "node").put("id", 3).put("lat", mid.lat).put("lon", mid.lon).put("tags", JSONObject().put("highway", "speed_camera")))
            .put(JSONObject().put("type", "node").put("id", 4).put("lat", mid.lat + 0.0005).put("lon", mid.lon).put("tags", JSONObject().put("amenity", "fuel").put("brand", "Indian Oil")))
            .put(JSONObject().put("type", "way").put("id", 5).put("center", JSONObject().put("lat", mid.lat).put("lon", mid.lon + 0.0006)).put("tags", JSONObject().put("amenity", "charging_station")))
            .put(JSONObject().put("type", "node").put("id", 6).put("lat", mid.lat + 0.02).put("lon", mid.lon).put("tags", JSONObject().put("amenity", "toilets"))) // 2 km away
        ).toString()
        val ex = RouteExtrasClient.parse(json, route)
        assertEquals(1, ex.speedZones.size)
        assertEquals(60, ex.speedLimitAt((cum[10] + cum[39]) / 2))
        assertNull(ex.speedLimitAt(cum[45]))
        assertEquals(1, ex.cameras.size)
        assertEquals(cum[n.size / 2], ex.cameras.first(), 30.0)
        assertEquals("Indian Oil", ex.next(PoiKind.FUEL, 0.0)!!.name)
        assertEquals(1, ex.count(PoiKind.EV))
        assertEquals(0, ex.count(PoiKind.TOILET))
        assertEquals(48, RouteExtrasClient.parseMaxspeed("30 mph"))
        assertEquals(50, RouteExtrasClient.parseMaxspeed("50 km/h"))
        assertNull(RouteExtrasClient.parseMaxspeed("IN:urban"))
        assertTrue(RouteExtrasClient.query(route).contains("way(bn.r)[highway][maxspeed]"))
    }

    // ------------------------------------------------------- trip history

    @Test
    fun historyRoundTripsAndIsCapped() {
        var h = emptyList<TripRecord>()
        repeat(60) { h = SavedStore.withTrip(h, TripRecord("A$it", "B", 1_000L * it, 600, 5000.0, 62, it % 2 == 0)) }
        assertEquals(SavedStore.MAX_HISTORY, h.size)
        assertEquals("A59", h.first().from)
        assertEquals(h, SavedStore.decodeHistory(SavedStore.encodeHistory(h)))
    }

    // ------------------------------------------------------ sun & shading

    @Test
    fun sunPositionInBengaluru() {
        // Noon IST in December: sun to the south, about 54° up.
        val (az, alt) = SunTimes.position(ist(2026, 12, 21, 12, 15), 12.97, 77.59)
        assertEquals(180.0, az, 8.0)
        assertEquals(54.0, alt, 3.0)
        // Morning: sun in the east-southeast, low.
        val (azM, altM) = SunTimes.position(ist(2026, 12, 21, 7, 30), 12.97, 77.59)
        assertTrue(azM in 100.0..140.0)
        assertTrue(altM in 5.0..25.0)
        val low = StyleFactory.sunLight(MapMode.CITY_3D, azM, 6.0)
        val high = StyleFactory.sunLight(MapMode.CITY_3D, az, alt)
        assertEquals("map", low.getString("anchor"))
        assertTrue(low.getString("color") != "#FFFFFF")
        assertEquals("#FFFFFF", high.getString("color"))
        assertEquals(azM, low.getJSONArray("position").getDouble(1), 0.001)
    }
}

class LandmarkTest {
    @Test
    fun parsesLandmarksAndAddsVidhanaSoudhaDome() {
        val json = """
            {"elements":[
              {"type":"way","id":1,"tags":{"building":"government","name":"Vidhana Soudha","height":"46"},
               "geometry":[{"lat":12.9790,"lon":77.5900},{"lat":12.9790,"lon":77.5915},{"lat":12.9802,"lon":77.5915},{"lat":12.9802,"lon":77.5900},{"lat":12.9790,"lon":77.5900}]},
              {"type":"way","id":2,"tags":{"building":"yes","name":"Bangalore Palace","building:levels":"3"},
               "geometry":[{"lat":12.9985,"lon":77.5918},{"lat":12.9985,"lon":77.5925},{"lat":12.9990,"lon":77.5925},{"lat":12.9985,"lon":77.5918}]}
            ]}
        """.trimIndent()
        val l = com.vimaps.app.data.LandmarkRepository.parse(json)
        assertEquals(2, l.size)
        val vs = l.first()
        assertEquals(30.0, vs.height, 0.01)
        assertEquals(46.0, vs.dome!!.top, 0.01)
        assertEquals(12.9796, vs.dome!!.centre.lat, 0.0001)
        assertEquals(12.6, l[1].height, 0.01)
        assertNull(l[1].dome)
    }
}
