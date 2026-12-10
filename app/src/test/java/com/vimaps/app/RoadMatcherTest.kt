package com.vimaps.app

import com.vimaps.app.data.LatLon
import com.vimaps.app.routing.OffRouteDetector
import com.vimaps.app.routing.RoadMatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RoadMatcherTest {
    private val m = RoadMatcher.Match(LatLon(12.91, 77.64), "Outer Ring Road", 0.8)

    @Test fun twoMismatchesInARowMeanAnotherRoad() {
        val c = RoadMatcher.Check()
        assertFalse(c.verdict(m, 22.0))
        assertTrue(c.offRoad)
        assertTrue(c.verdict(m, 25.0))
    }

    @Test fun backOnTheRouteResetsAndLowConfidenceIsIgnored() {
        val c = RoadMatcher.Check()
        assertFalse(c.verdict(m, 22.0))
        assertFalse(c.verdict(m, 3.0))
        assertFalse(c.offRoad)
        assertFalse(c.verdict(m.copy(confidence = 0.05), 40.0))
        assertFalse(c.verdict(null, 40.0))
    }

    @Test fun sampleNeedsEnoughDistinctMovement() {
        val r = RoadMatcher()
        var t = 0L
        repeat(10) { r.add(RoadMatcher.Fix(LatLon(12.91, 77.64), t, 10.0, 0.0)); t += 1000 }
        assertNull(r.sample()) // standing still
        repeat(10) { i -> r.add(RoadMatcher.Fix(LatLon(12.91 + 0.0002 * (i + 1), 77.64), t, 10.0, 0.0)); t += 1000 }
        val s = r.sample()
        assertNotNull(s)
        assertTrue(s!!.size in 4..8)
        assertTrue(s.zipWithNext().all { (a, b) -> a.timeMs < b.timeMs })
    }

    @Test fun parsesTheLastMatchedPoint() {
        val json = """{"code":"Ok","matchings":[{"confidence":0.67}],"tracepoints":[null,
            {"matchings_index":0,"name":"22C Main Road","location":[77.648143,12.912792]},
            {"matchings_index":0,"name":"22C Main Road","location":[77.64818,12.914405]}]}"""
        val r = RoadMatcher.parse(json)!!
        assertEquals("22C Main Road", r.name)
        assertEquals(12.914405, r.at.lat, 1e-9)
        assertEquals(0.67, r.confidence, 1e-9)
    }

    @Test fun nextCrossRoadIsNowOffRoute() {
        // 60 m away with ordinary 15 m accuracy: beyond the driving threshold.
        assertTrue(OffRouteDetector(walking = false).threshold(15.0) < 60.0)
    }
}
