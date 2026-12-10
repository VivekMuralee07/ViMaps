package com.vimaps.app

import com.vimaps.app.data.LatLon
import com.vimaps.app.routing.EtaEstimator
import com.vimaps.app.routing.GuidanceKind
import com.vimaps.app.routing.Navigator
import com.vimaps.app.routing.Route
import com.vimaps.app.routing.RouteStep
import com.vimaps.app.routing.TrafficCalibration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EtaCalibrationTest {
    /** 10 km in two 5 km steps: 10 min each as planned. */
    private val route = Route(listOf(LatLon(12.9, 77.6), LatLon(12.99, 77.6)), emptyList(), 10_000.0, 1200.0, listOf(
        RouteStep("depart", null, null, LatLon(12.9, 77.6), 0, "A", null, null, null, null, 5000.0, 600.0, emptyList(), 0.0),
        RouteStep("turn", "left", null, LatLon(12.945, 77.6), 0, "B", null, null, null, null, 5000.0, 600.0, emptyList(), 5000.0),
    ))

    @Test fun onPlanTheEstimateStaysThePlan() {
        val e = EtaEstimator(route)
        var left = 0.0
        for (s in 0..300 step 5) left = e.update(s * (5000.0 / 600), s * 1000L) // exactly planned speed
        assertEquals(1.0, e.pace, 0.05)
        assertEquals(1200.0 - 300, left, 30.0)
    }

    @Test fun crawlingInAJamRaisesTheEstimate() {
        val e = EtaEstimator(route)
        var left = 0.0
        for (s in 0..300 step 5) left = e.update(s * (5000.0 / 600) / 3, s * 1000L) // a third of planned speed
        assertTrue("pace ${e.pace}", e.pace > 2.0)
        val planLeft = 1200.0 - 100
        assertTrue("left $left", left > planLeft * 1.6)
    }

    @Test fun promptsComeEarlierAtSpeed() {
        val nav = Navigator::class.java // promptDistances is an instance method; use a tiny plan-free check
        val slow = navPrompts(15.0); val fast = navPrompts(60.0)
        assertTrue(fast.first > slow.first && fast.second > slow.second)
        assertEquals(60.0 / 3.6 * 25, fast.first, 1.0)
        assertTrue(navPrompts(60.0, GuidanceKind.FLYOVER_UP).first > fast.first)
        assertTrue(nav != null)
    }

    private fun navPrompts(kmh: Double, kind: GuidanceKind = GuidanceKind.TURN): Pair<Double, Double> {
        val plan = com.vimaps.app.routing.RoutePlan(LatLon(0.0, 0.0), "a", LatLon(0.0, 0.0), "b", route, emptyList(), emptyList(), "")
        return Navigator(plan).promptDistances(false, kind, kmh)
    }

    @Test fun calibrationNeedsTwoDrivesAndStaysInBounds() {
        val c = TrafficCalibration(null)
        c.record(18, 1200.0, 1800.0)
        assertEquals(1.0, c.factor(18), 1e-9)
        c.record(18, 1200.0, 1800.0)
        assertEquals(1.5, c.factor(18), 0.01)
        repeat(5) { c.record(9, 600.0, 3000.0) } // absurd: capped
        assertEquals(1.6, c.factor(9), 1e-9)
    }

    @Test fun calibrationIsSaved() {
        val f = java.io.File.createTempFile("cal", ".json")
        TrafficCalibration(f).apply { record(8, 1000.0, 1300.0); record(8, 1000.0, 1300.0) }
        assertEquals(1.3, TrafficCalibration(f).factor(8), 0.01)
        f.delete()
    }
}
