package com.vimaps.app

import com.vimaps.app.data.LatLon
import com.vimaps.app.routing.DriveDetector
import com.vimaps.app.routing.DriveFix
import com.vimaps.app.routing.DriveLearner
import com.vimaps.app.routing.Geo
import com.vimaps.app.routing.PositionFilter
import com.vimaps.app.routing.RoadSpeeds
import com.vimaps.app.routing.Traffic
import com.vimaps.app.routing.istTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DriveLearningTest {
    private fun res(name: String) = javaClass.classLoader!!.getResource(name)!!.readText()

    /** Fixes every [everyMs] going east at [mps] for [secs] seconds from [start]. */
    private fun leg(start: LatLon, t0: Long, mps: Double, secs: Int, everyMs: Long = 1_000, bearing: Double = 90.0): List<DriveFix> =
        (0..(secs * 1000L / everyMs).toInt()).map { i ->
            val t = i * everyMs
            DriveFix(PositionFilter.move(start, bearing, mps * t / 1000.0), t0 + t, mps, 8.0)
        }

    private val home = LatLon(13.10, 77.58)

    @Test fun noticesADriveAndEndsItWhenParked() {
        val d = DriveDetector()
        // Idle: sitting at home, occasional fixes.
        for (i in 0..5) assertNull(d.add(DriveFix(home, i * 30_000L, 0.0, 20.0)))
        assertFalse(d.wantsGps)
        // Off we go at 40 km/h for 10 minutes.
        val drive = leg(home, 200_000, 11.0, 600)
        drive.forEach { assertNull(d.add(it)) }
        assertTrue(d.wantsGps)
        // Parked: 9 minutes still.
        val end = drive.last().at
        var trip: List<DriveFix>? = null
        for (i in 1..540) trip = trip ?: d.add(DriveFix(end, drive.last().timeMs + i * 1000L, 0.0, 8.0))
        assertNotNull(trip)
        assertFalse(d.wantsGps)
        // The parked tail is left out.
        assertTrue(trip!!.last().timeMs <= drive.last().timeMs + 31_000)
        assertTrue(Geo.distance(trip.first().at, trip.last().at) > 6_000)
    }

    @Test fun walksAndShortHopsAreNotDrives() {
        assertFalse(DriveDetector.looksLikeDrive(leg(home, 0, 1.4, 1800))) // a 30-minute walk
        assertFalse(DriveDetector.looksLikeDrive(leg(home, 0, 11.0, 60)))  // under 1.5 km
        assertTrue(DriveDetector.looksLikeDrive(leg(home, 0, 11.0, 400)))
    }

    @Test fun aJamDoesNotEndTheDrive() {
        val d = DriveDetector()
        var t = 0L
        leg(home, t, 11.0, 120).forEach { d.add(it); t = it.timeMs }
        // 6 minutes crawling, with a burst of 10 km/h now and then.
        var p = PositionFilter.move(home, 90.0, 11.0 * 120)
        var ended = false
        for (i in 1..360) {
            val v = if (i % 90 == 0) 3.0 else 0.4
            p = PositionFilter.move(p, 90.0, v)
            if (d.add(DriveFix(p, t + i * 1000L, v, 8.0)) != null) ended = true
        }
        assertFalse(ended)
        assertEquals(DriveDetector.State.DRIVING, d.state)
    }

    @Test fun metroRidesAreRecognised() {
        val stations = listOf(LatLon(13.10, 77.59), LatLon(13.10, 77.60), LatLon(13.10, 77.61))
        // Ride between three stations, stopping 30 s at each.
        val ride = ArrayList<DriveFix>()
        var t = 0L
        for (s in stations) {
            for (i in 0..30) ride += DriveFix(s, t + i * 1000L, 0.0, 8.0)
            t += 31_000
            leg(s, t, 15.0, 70).forEach { ride += it }
            t += 71_000
        }
        assertTrue(DriveDetector.looksLikeMetro(ride, stations))
        // A drive stopping at signals elsewhere isn't.
        val signals = listOf(LatLon(13.12, 77.59), LatLon(13.13, 77.60))
        val drive = ArrayList<DriveFix>()
        t = 0
        for (s in signals) { for (i in 0..30) drive += DriveFix(s, t + i * 1000L, 0.0, 8.0); t += 31_000 }
        assertFalse(DriveDetector.looksLikeMetro(drive, stations))
        assertFalse(DriveDetector.looksLikeMetro(ride, emptyList()))
    }

    @Test fun drivesAreSavedAndRead() {
        val trip = leg(home, 1_000, 11.0, 20)
        val back = DriveFix.decode(DriveFix.encode(trip))
        assertEquals(trip.size, back.size)
        assertEquals(trip[5].timeMs, back[5].timeMs)
        assertEquals(trip[5].at.lat, back[5].at.lat, 1e-6)
        assertEquals(11.0, back[5].speed!!, 0.05)
    }

    @Test fun windowsHoldAtMostTenPointsAndJoinUp() {
        val trip = leg(home, 0, 11.0, 900) // ~10 km
        val w = DriveLearner.windows(trip)
        assertTrue(w.all { it.size in 2..DriveLearner.MAX_POINTS })
        for ((a, b) in w.zipWithNext()) assertEquals(a.last(), b.first())
        assertEquals(trip.first(), w.first().first())
        val covered = w.sumOf { win -> win.zipWithNext { x, y -> Geo.distance(x.at, y.at) }.sum() }
        assertEquals(trip.zipWithNext { x, y -> Geo.distance(x.at, y.at) }.sum(), covered, 60.0)
    }

    /** A real OSRM match response (10 points along Hosur Road from Silk Board). */
    @Test fun matchedRoadsAreTimedFromTheFixes() {
        val roads = DriveLearner.parse(res("osrm-match-hosur.json"))
        assertEquals(1, roads.size)
        val road = roads.single()
        assertEquals(road.geometry.size, road.nodes.size)
        assertEquals(road.geometry.size - 1, road.edgeDurations.size)
        assertTrue(road.distance > 1_500)
        // Drive along it at 5 m/s, a fix every second, with a little GPS scatter.
        val cum = road.cumulative
        val fixes = (0..(road.distance / 5).toInt()).map { i ->
            val p = Geo.along(road.geometry, cum, i * 5.0)
            DriveFix(PositionFilter.move(p, (i * 77.0) % 360, 6.0), 1_796_820_900_000L + i * 1000L, 5.0, 8.0)
        }
        val samples = DriveLearner.place(road, fixes)
        // Scatter puts some fixes behind the one before: those are skipped.
        assertTrue("${samples.size} of ${fixes.size}", samples.size > fixes.size * 0.5)
        assertTrue(samples.zipWithNext().all { (a, b) -> b.travelled >= a.travelled })
        val sp = RoadSpeeds(null)
        val t = istTime(fixes.first().timeMs)
        repeat(2) { sp.record(road, samples, t, save = false, edgeSkip = 20.0) }
        val (timed, _) = Traffic.apply(road, t)
        val (own, meters) = sp.apply(road, timed, t)
        assertTrue(meters > road.distance * 0.8)
        // Your 5 m/s, not the router's guess.
        assertEquals(road.distance / 5.0, own.duration, road.distance / 5.0 * 0.15)
    }

    @Test fun unmatchableResponsesGiveNothing() {
        assertTrue(DriveLearner.parse("{}").isEmpty())
        assertTrue(DriveLearner.parse("""{"code":"NoMatch"}""").isEmpty())
        assertTrue(DriveLearner.parse("not json").isEmpty())
    }
}
