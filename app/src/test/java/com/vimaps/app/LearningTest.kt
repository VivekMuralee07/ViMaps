package com.vimaps.app

import com.vimaps.app.data.LatLon
import com.vimaps.app.data.RoutePreference
import com.vimaps.app.routing.Geo
import com.vimaps.app.routing.RoadSpeeds
import com.vimaps.app.routing.Route
import com.vimaps.app.routing.RouteChoice
import com.vimaps.app.routing.RouteHabits
import com.vimaps.app.routing.RoutePlan
import com.vimaps.app.routing.RouteStep
import com.vimaps.app.routing.Traffic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDateTime

class LearningTest {
    /** A straight road through [pts], 10 m/s on empty roads, with OSM node ids from [firstNode]. */
    private fun road(pts: List<LatLon>, firstNode: Long = 1): Route {
        val cum = Geo.cumulative(pts)
        val edges = (0 until pts.size - 1).map { (cum[it + 1] - cum[it]) / 10.0 }
        val step = RouteStep("depart", null, null, pts.first(), 90, "Test Road", null, null, null, null, cum.last(), cum.last() / 10, emptyList(), 0.0)
        return Route(pts, pts.indices.map { firstNode + it }, cum.last(), cum.last() / 10, listOf(step), edges)
    }

    /** About 3 km due east from Yelahanka (no jam spot nearby), a point every ~50 m. */
    private val east = (0..60).map { LatLon(13.10, 77.58 + 0.03 * it / 60) }

    private fun drive(r: Route, mps: Double, startMs: Long = 0): List<RoadSpeeds.Sample> =
        (0..(r.distance / mps).toInt() step 2).map { RoadSpeeds.Sample(it * mps, startMs + it * 1000L) }

    private val wedEvening = LocalDateTime.of(2026, 12, 9, 18, 0)

    @Test fun roadSpeedsReplaceTheGuessOnceDrivenTwice() {
        val sp = RoadSpeeds(null)
        val r = road(east)
        val (timed, _) = Traffic.apply(r, wedEvening)
        // Driven once at half the empty-road speed: not used yet.
        sp.record(r, drive(r, 5.0), wedEvening, save = false)
        assertEquals(timed.duration, sp.apply(r, timed, wedEvening).first.duration, 0.01)
        sp.record(r, drive(r, 5.0), wedEvening, save = false)
        val (own, meters) = sp.apply(r, timed, wedEvening)
        assertTrue(meters > 2_500)
        // ~2.9 km at 5 m/s from your drives + the first/last 100 m from the typical guess.
        val expected = (r.distance - 200) / 5.0 + 200 / 10.0 * Traffic.hourFactor(wedEvening)
        assertEquals(expected, own.duration, 25.0)
        assertEquals(own.duration, own.steps.sumOf { it.duration }, 1.0)
        // Another part of the day isn't affected.
        val night = LocalDateTime.of(2026, 12, 9, 23, 0)
        val (tn, _) = Traffic.apply(r, night)
        assertEquals(0.0, sp.apply(r, tn, night).second, 0.0)
    }

    @Test fun longStopsAreNotCountedAsTraffic() {
        val sp = RoadSpeeds(null)
        val r = road(east)
        // Halfway, a 10-minute stop.
        val s = drive(r, 10.0).map { if (it.travelled > 1500) it.copy(ms = it.ms + 600_000) else it }
        repeat(2) { sp.record(r, s, wedEvening, save = false) }
        val (timed, _) = Traffic.apply(r, wedEvening)
        val (own, _) = sp.apply(r, timed, wedEvening)
        assertTrue("${own.duration}", own.duration < r.duration * 1.6)
    }

    @Test fun roadSpeedsAreSavedAndDirectional() {
        val f = File.createTempFile("speeds", ".json").apply { deleteOnExit() }
        val r = road(east)
        RoadSpeeds(f).apply { repeat(2) { record(r, drive(r, 5.0), wedEvening) } }
        val again = RoadSpeeds(f)
        assertTrue(again.size > 50)
        val (timed, _) = Traffic.apply(r, wedEvening)
        assertTrue(again.apply(r, timed, wedEvening).second > 2_500)
        // The same road the other way round has its own times.
        val back = road(east.reversed(), firstNode = 1).let { it.copy(nodes = it.nodes.reversed()) }
        val (tb, _) = Traffic.apply(back, wedEvening)
        assertEquals(0.0, again.apply(back, tb, wedEvening).second, 0.0)
    }

    // ------------------------------------------------- usual ways

    /** Your usual way: off the main road at 0.6 km, along a road ~180 m north, back on at 2.2 km. */
    private val detour: List<LatLon> = buildList {
        for (i in 0..12) add(LatLon(13.10, 77.58 + 0.0055 * i / 12))
        for (i in 1..4) add(LatLon(13.10 + 0.0016 * i / 4, 77.5855))
        for (i in 1..30) add(LatLon(13.1016, 77.5855 + 0.0145 * i / 30))
        for (i in 1..4) add(LatLon(13.1016 - 0.0016 * i / 4, 77.60))
        for (i in 1..20) add(LatLon(13.10, 77.60 + 0.01 * i / 20))
    }
    private val straight = (0..60).map { LatLon(13.10, 77.58 + 0.03 * it / 60) }

    @Test fun learnsAWayYouTakeTwiceAndOffersIt() {
        val h = RouteHabits(null)
        val planned = road(east)
        assertEquals(1, h.learn(planned, detour, emptyList(), day = 1, save = false))
        assertNull(h.candidate(planned)) // once isn't a habit
        h.learn(planned, detour, emptyList(), day = 2, save = false)
        val c = h.candidate(planned)
        assertNotNull(c)
        assertTrue(c!!.length in 1_800.0..2_400.0)
        assertTrue(h.follows(road(detour), c))
        assertFalse(h.follows(planned, c))
        // A route already going that way doesn't need it.
        assertNull(h.candidate(road(detour)))
    }

    @Test fun forgetsAWayYouStopTaking() {
        val h = RouteHabits(null)
        val planned = road(east)
        h.learn(planned, detour, emptyList(), 1, save = false)
        h.learn(planned, detour, emptyList(), 2, save = false)
        h.learn(planned, straight, emptyList(), 3, save = false)
        assertNotNull(h.candidate(planned)) // 2 times taken, 1 passed up
        h.learn(planned, straight, emptyList(), 4, save = false)
        assertNull(h.candidate(planned)) // 2 and 2: not a habit any more
    }

    @Test fun aStopOffTheRouteIsNotAHabit() {
        val h = RouteHabits(null)
        val planned = road(east)
        // Out to a petrol pump 300 m north and back to the same spot.
        val track = buildList {
            for (i in 0..20) add(LatLon(13.10, 77.58 + 0.01 * i / 20))
            for (i in 1..8) add(LatLon(13.10 + 0.0027 * i / 8, 77.59))
            for (i in 7 downTo 0) add(LatLon(13.10 + 0.0027 * i / 8, 77.5901))
            for (i in 1..20) add(LatLon(13.10, 77.59 + 0.01 * i / 20))
        }
        assertEquals(0, h.learn(planned, track, emptyList(), 1, save = false))
    }

    @Test fun habitsAreSaved() {
        val f = File.createTempFile("habits", ".json").apply { deleteOnExit() }
        val planned = road(east)
        RouteHabits(f).apply { learn(planned, detour, listOf(road(detour)), 1); learn(planned, detour, emptyList(), 2) }
        val again = RouteHabits(f)
        assertEquals(1, again.active().size)
        assertEquals("Test Road", again.active().single().name)
        assertNotNull(again.candidate(planned))
    }

    @Test fun usualWayIsPreferredIfNotMuchSlower() {
        fun p(sec: Double, usual: String? = null) = road(east).let { r ->
            RoutePlan(r.geometry.first(), "A", r.geometry.last(), "B", r.copy(duration = sec), emptyList(), emptyList(), "", usual = usual)
        }
        val fast = p(1200.0)
        assertEquals(1, RouteChoice.preferred(listOf(fast, p(1440.0, "your usual way")), RoutePreference.FASTEST, preferUsual = true))
        assertEquals(0, RouteChoice.preferred(listOf(fast, p(1440.0, "your usual way")), RoutePreference.FASTEST, preferUsual = false))
        assertEquals(0, RouteChoice.preferred(listOf(fast, p(1900.0, "your usual way")), RoutePreference.FASTEST, preferUsual = true))
    }

    @Test fun bucketsSplitTheDay() {
        assertEquals(RoadSpeeds.Bucket.MORNING, RoadSpeeds.bucket(LocalDateTime.of(2026, 12, 9, 9, 0)))
        assertEquals(RoadSpeeds.Bucket.EVENING, RoadSpeeds.bucket(LocalDateTime.of(2026, 12, 9, 18, 0)))
        assertEquals(RoadSpeeds.Bucket.DAY, RoadSpeeds.bucket(LocalDateTime.of(2026, 12, 12, 9, 0))) // Saturday
        assertEquals(RoadSpeeds.Bucket.NIGHT, RoadSpeeds.bucket(LocalDateTime.of(2026, 12, 9, 23, 0)))
    }
}
