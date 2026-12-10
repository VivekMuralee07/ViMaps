package com.vimaps.app

import com.vimaps.app.data.LatLon
import com.vimaps.app.data.NearbyCategory
import com.vimaps.app.data.TilePois
import com.vimaps.app.routing.AutoFare
import com.vimaps.app.routing.Geo
import com.vimaps.app.routing.Route
import com.vimaps.app.routing.RouteStep
import com.vimaps.app.routing.Traffic
import com.vimaps.app.routing.TripLeg
import com.vimaps.app.routing.TripLegKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class TrafficAutoTest {
    /** A straight 3 km drive through Silk Board junction, 6 free-flow minutes. */
    private fun silkBoardRoute(): Route {
        val a = LatLon(12.9172, 77.6090); val b = LatLon(12.9172, 77.6367)
        val g = (0..60).map { LatLon(a.lat, a.lon + (b.lon - a.lon) * it / 60) }
        val d = Geo.cumulative(g).last()
        val step = RouteStep("depart", null, null, a, 90, "Hosur Road", null, null, null, null, d, 360.0, emptyList(), 0.0)
        return Route(g, emptyList(), d, 360.0, listOf(step))
    }

    @Test fun eveningPeakAddsTimeAndNamesTheJam() {
        val (r, info) = Traffic.apply(silkBoardRoute(), LocalDateTime.of(2026, 12, 9, 18, 0)) // Wednesday 6 pm
        assertNotNull(info)
        assertTrue(r.duration > 360 * 1.7)
        assertEquals("Silk Board", info!!.worstSpot)
        assertEquals("6 pm", info.hourLabel)
        assertEquals(r.duration, r.steps.sumOf { it.duration }, 1.0)
    }

    @Test fun lateNightAndSundaysAreLighter() {
        assertNull(Traffic.apply(silkBoardRoute(), LocalDateTime.of(2026, 12, 9, 2, 0)).second)
        val weekday = Traffic.apply(silkBoardRoute(), LocalDateTime.of(2026, 12, 9, 18, 0)).first.duration
        val sunday = Traffic.apply(silkBoardRoute(), LocalDateTime.of(2026, 12, 13, 18, 0)).first.duration
        assertTrue(sunday < weekday)
    }

    @Test fun autoFareFollowsTheMeter() {
        assertEquals(36, AutoFare.meter(1500.0))
        assertEquals(72, AutoFare.meter(4000.0))
        val (lo, hi) = AutoFare.range(4000.0, hour = 12)
        assertEquals(70, lo); assertTrue(hi in 90..100)
        val (nlo, _) = AutoFare.range(4000.0, hour = 23)
        assertEquals(110, nlo) // night: 1.5 x 72 = 108
    }

    @Test fun longWalksToTheMetroOfferAnAuto() {
        fun walk(m: Double) = TripLeg(TripLegKind.WALK, "Walk to Indiranagar metro station", "", LatLon(0.0, 0.0), LatLon(0.0, 0.0), m, m / 80, emptyList())
        assertTrue(walk(1400.0).autoWorthIt)
        assertTrue(!walk(600.0).autoWorthIt)
        assertEquals("Indiranagar metro station", walk(1400.0).toName)
    }

    @Test fun searchByNameInTiles() {
        val tile = javaClass.getResourceAsStream("/tile_14_11723_7596.pbf")!!.readBytes()
        val all = TilePois.pois(tile, 11723, 7596)
        val hits = TilePois.matchByName(all, "farzi", LatLon(12.9716, 77.5946), 5)
        assertEquals("Farzi Cafe", hits.first().name)
        assertTrue(hits.first().area.startsWith("Restaurant · "))
        assertTrue(TilePois.matchByName(all, "x", LatLon(12.9716, 77.5946), 5).isEmpty())
        // The category reader still works on the same POIs.
        assertTrue(all.size > 500 && NearbyCategory.FOOD.photonGroups.isNotEmpty())
    }
}
