package com.vimaps.app

import com.vimaps.app.data.LatLon
import com.vimaps.app.routing.Navigator
import com.vimaps.app.routing.OsrmClient
import com.vimaps.app.routing.RouteNarrator
import com.vimaps.app.routing.WalkPlanner
import com.vimaps.app.ui.RideEnd
import com.vimaps.app.ui.RideHail
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WalkRideTest {
    private fun res(name: String) = javaClass.classLoader!!.getResource(name)!!.readText()
    private val route = OsrmClient.parse(res("route_mekhri_manyata.json"))
    private fun plan(estimated: Boolean) = WalkPlanner.plan(
        route, route.geometry.first(), "Mekhri Circle", route.geometry.last(), "Manyata Tech Park", RouteNarrator(), estimated,
    )

    @Test fun estimatedWalkIsTimedAtWalkingPace() {
        val p = plan(estimated = true)
        assertTrue(p.walking)
        assertTrue(p.flyovers.isEmpty())
        assertEquals(route.distance / WalkPlanner.SPEED, p.route.duration, 1.0)
        assertTrue(p.route.duration > route.duration * 2) // much slower than the car
        assertTrue(p.note!!.contains("walking pace"))
        assertTrue(p.note!!.contains("long walk")) // the fixture is several km
        assertFalse(p.guidance.any { "safe spot to stop" in it.detail })
        assertFalse(p.guidance.any { it.title.contains("flyover", ignoreCase = true) })
    }

    @Test fun shortRealWalkHasNoNote() {
        val short = route.copy(distance = 900.0, duration = 700.0)
        val p = WalkPlanner.plan(short, short.geometry.first(), "A", short.geometry.last(), "B", RouteNarrator())
        assertNull(p.note)
        assertEquals(700.0, p.route.duration, 0.01)
    }

    @Test fun walkingAnnouncesTurnsCloser() {
        val walk = plan(estimated = true)
        val g = walk.guidance.first { it.atDistance > 600 }
        val before = walk.route.geometry.indices.first { walk.route.cumulative[it] > g.atDistance - 300 }
        // 300 m before a turn: a driver hears "In 300 metres…", a walker hears nothing yet.
        val driving = walk.copy(walking = false)
        val p = walk.route.geometry[before]
        assertNotNull(Navigator(driving).update(p, speedKmh = 50.0).speak) // 50 km/h: ~25 s ahead is ~350 m
        val walker = Navigator(walk)
        assertNull(walker.update(p).speak)
        val near = walk.route.geometry.indices.first { walk.route.cumulative[it] > g.atDistance - 100 }
        assertNotNull(walker.update(walk.route.geometry[near]).speak)
    }

    private val drop = RideEnd("Lalbagh Botanical Garden", "Mavalli, Bengaluru", LatLon(12.9507, 77.5848))

    @Test fun uberLinkFillsDropAndUsesMyLocation() {
        val url = RideHail.uberLink(null, drop)
        assertTrue(url.startsWith("https://m.uber.com/ul/?action=setPickup&pickup=my_location"))
        assertTrue("dropoff[latitude]=12.950700" in url)
        assertTrue("dropoff[longitude]=77.584800" in url)
        assertTrue("dropoff[nickname]=Lalbagh%20Botanical%20Garden" in url)
        assertTrue("dropoff[formatted_address]=Mavalli%2C%20Bengaluru" in url)
    }

    @Test fun uberLinkWithChosenPickupAndAppScheme() {
        val url = RideHail.uberLink(RideEnd("Silk Board", "", LatLon(12.9177, 77.6238)), drop, "uber://?")
        assertTrue(url.startsWith("uber://?action=setPickup&pickup[latitude]=12.917700&pickup[longitude]=77.623800"))
        assertTrue("pickup[nickname]=Silk%20Board" in url)
        assertFalse("my_location" in url)
        assertFalse("pickup[formatted_address]" in url)
    }

    @Test fun rapidoCopiesNameAndArea() {
        assertEquals("Lalbagh Botanical Garden, Mavalli, Bengaluru", RideHail.rapidoText(drop))
        assertEquals("Orion Mall", RideHail.rapidoText(RideEnd("Orion Mall", "", null)))
    }
}
