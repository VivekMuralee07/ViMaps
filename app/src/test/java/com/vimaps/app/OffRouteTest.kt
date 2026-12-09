package com.vimaps.app

import com.vimaps.app.routing.Navigator
import com.vimaps.app.routing.OffRouteDetector
import com.vimaps.app.routing.OsrmClient
import com.vimaps.app.routing.RouteNarrator
import com.vimaps.app.routing.WalkPlanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OffRouteTest {
    @Test fun parallelStreetTriggersAfterAFewSeconds() {
        // On the next cross road, about 60 m from the route: the old 70 m rule never fired.
        val d = OffRouteDetector(walking = false)
        assertFalse(d.update(60.0, 10.0, null, null, 25.0, 0))
        assertFalse(d.update(62.0, 10.0, null, null, 25.0, 2_000))
        assertTrue(d.update(61.0, 10.0, null, null, 25.0, 4_500))
    }

    @Test fun oneJumpyFixDoesNotReroute() {
        val d = OffRouteDetector(walking = false)
        assertFalse(d.update(55.0, 15.0, null, null, 30.0, 0))
        assertFalse(d.update(8.0, 15.0, null, null, 30.0, 1_000)) // back on the route
        assertFalse(d.update(55.0, 15.0, null, null, 30.0, 4_500)) // timer restarted
    }

    @Test fun poorAccuracyWidensTheThreshold() {
        val d = OffRouteDetector(walking = false)
        assertTrue(d.threshold(50.0) > d.threshold(5.0))
        repeat(10) { assertFalse(d.update(50.0, 45.0, null, null, 30.0, it * 1_000L)) }
    }

    @Test fun farOffReroutesImmediately() {
        assertTrue(OffRouteDetector(walking = false).update(150.0, 10.0, null, null, 30.0, 0))
        assertTrue(OffRouteDetector(walking = true).update(90.0, 10.0, null, null, 4.0, 0))
    }

    @Test fun drivingTheWrongWayOnTheRouteReroutes() {
        val d = OffRouteDetector(walking = false)
        assertFalse(d.update(5.0, 8.0, 180.0, 0.0, 30.0, 0))
        assertTrue(d.update(5.0, 8.0, 182.0, 2.0, 30.0, 6_500))
        // Standing still: GPS heading is meaningless, so no wrong-way decision.
        val still = OffRouteDetector(walking = false)
        still.update(5.0, 8.0, 180.0, 0.0, 2.0, 0)
        assertFalse(still.update(5.0, 8.0, 180.0, 0.0, 2.0, 20_000))
    }

    @Test fun walkersGetMoreTime() {
        val d = OffRouteDetector(walking = true)
        assertFalse(d.update(45.0, 10.0, null, null, 4.0, 0))
        assertFalse(d.update(45.0, 10.0, null, null, 4.0, 5_000))
        assertTrue(d.update(45.0, 10.0, null, null, 4.0, 8_500))
    }

    @Test fun angles() {
        assertEquals(20.0, OffRouteDetector.angleBetween(350.0, 10.0), 1e-9)
        assertEquals(180.0, OffRouteDetector.angleBetween(90.0, 270.0), 1e-9)
    }

    @Test fun navigatorReportsRouteBearing() {
        val route = OsrmClient.parse(javaClass.classLoader!!.getResource("route_mekhri_manyata.json")!!.readText())
        val plan = WalkPlanner.plan(route, route.geometry.first(), "A", route.geometry.last(), "B", RouteNarrator())
        val p = Navigator(plan).update(route.geometry[route.geometry.size / 2])
        assertNotNull(p.routeBearing)
        assertTrue(p.routeBearing!! in 0.0..360.0)
        assertTrue(p.offRouteBy < 1.0)
    }
}
