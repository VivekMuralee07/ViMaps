package com.vimaps.app

import com.vimaps.app.data.LatLon
import com.vimaps.app.data.MetroTimetable
import com.vimaps.app.data.RoutePreference
import com.vimaps.app.data.TripRecord
import com.vimaps.app.routing.AutoFare
import com.vimaps.app.routing.Geo
import com.vimaps.app.routing.IST_ZONE
import com.vimaps.app.routing.JamSpots
import com.vimaps.app.routing.LeaveTime
import com.vimaps.app.routing.LegTraffic
import com.vimaps.app.routing.MetroInfo
import com.vimaps.app.routing.MetroRouter
import com.vimaps.app.routing.PositionFilter
import com.vimaps.app.routing.Route
import com.vimaps.app.routing.RouteChoice
import com.vimaps.app.routing.RoutePlan
import com.vimaps.app.routing.RouteStep
import com.vimaps.app.routing.SpeedAlert
import com.vimaps.app.routing.TimetableTrip
import com.vimaps.app.routing.Tolls
import com.vimaps.app.routing.TripLegKind
import com.vimaps.app.routing.UsualTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime

class TripPlanningTest {
    private fun millis(y: Int, m: Int, d: Int, h: Int, min: Int) = LocalDateTime.of(y, m, d, h, min).atZone(IST_ZONE).toInstant().toEpochMilli()

    /** A straight drive east from [a], [km] long, at free-flow 36 km/h, with one step named [name]. */
    private fun road(a: LatLon, km: Double, name: String = "Hosur Road"): Route {
        val b = LatLon(a.lat, a.lon + km / 108.6)
        val g = (0..60).map { LatLon(a.lat, a.lon + (b.lon - a.lon) * it / 60) }
        val d = Geo.cumulative(g).last()
        val step = RouteStep("depart", null, null, a, 90, name, null, null, null, null, d, d / 10, emptyList(), 0.0)
        return Route(g, emptyList(), d, d / 10, listOf(step))
    }

    private val silkBoard = LatLon(12.9172, 77.6090)
    private val farFromJams = LatLon(13.0700, 77.4800)

    private fun plan(r: Route, toll: String? = null) = RoutePlan(r.geometry.first(), "A", r.geometry.last(), "B", r, emptyList(), emptyList(), "",
        toll = toll, jamMeters = JamSpots.meters(r))

    // ------------------------------------------------- autos and buses in traffic

    @Test fun autoLegsSlowDownInTheEveningRushAndThroughJams() {
        val a = LatLon(12.9300, 77.6000); val b = LatLon(12.9100, 77.6400) // crosses Silk Board
        val rush = LegTraffic.factor(a, b, LocalDateTime.of(2026, 12, 9, 18, 0))
        val night = LegTraffic.factor(a, b, LocalDateTime.of(2026, 12, 9, 2, 0))
        val quiet = LegTraffic.factor(LatLon(13.07, 77.48), LatLon(13.08, 77.50), LocalDateTime.of(2026, 12, 9, 18, 0))
        assertEquals(1.0, night, 0.01)
        assertTrue(rush > quiet)
        assertTrue(AutoFare.minutes(4000.0, rush) > AutoFare.minutes(4000.0, night) + 5)
    }

    @Test fun metroTripsTimeTheAutoForTheHour() {
        val from = LatLon(13.0450, 77.6200); val to = LatLon(12.9755, 77.6066) // Manyata → MG Road: auto to the metro
        val r = MetroRouter(TestMetro.network)
        val rush = r.plan(from, "Manyata", to, "MG Road", millis(2026, 12, 9, 18, 0))!!
        val late = r.plan(from, "Manyata", to, "MG Road", millis(2026, 12, 9, 21, 45))!!
        val autoRush = rush.legs.first { it.kind == TripLegKind.AUTO }.minutes
        val autoLate = late.legs.first { it.kind == TripLegKind.AUTO }.minutes
        assertTrue("$autoRush vs $autoLate", autoRush > autoLate)
    }

    // ------------------------------------------------- metro details

    @Test fun majesticChangesTakeLonger() {
        assertEquals(6.0, MetroInfo.interchangeMinutes(TestMetro.MAJESTIC), 0.0)
        assertEquals(3.0, MetroInfo.interchangeMinutes("Some Other Station"), 0.0)
        // Indiranagar (Purple) to Lalbagh (Green) changes at Majestic.
        val trip = MetroRouter(TestMetro.network).plan(LatLon(12.9783, 77.6387), "Indiranagar", LatLon(12.9465, 77.5800), "Lalbagh")!!
        val change = trip.legs.single { it.kind == TripLegKind.CHANGE }
        assertTrue(change.minutes >= 6.0)
    }

    @Test fun rushHourCrowdingNote() {
        assertNotNull(MetroInfo.crowding(MetroInfo.Clock(9 * 60, sunday = false)))
        assertNotNull(MetroInfo.crowding(MetroInfo.Clock(18 * 60 + 30, sunday = false)))
        assertNull(MetroInfo.crowding(MetroInfo.Clock(9 * 60, sunday = true)))
        assertNull(MetroInfo.crowding(MetroInfo.Clock(14 * 60, sunday = false)))
    }

    @Test fun lastTrainCountdown() {
        val tt = File("src/main/assets/bmrcl-gtfs.zip").inputStream().use { MetroTimetable.parse(it) }
        fun st(code: String) = tt.stations.indexOfFirst { it.code == code }
        val tuesday = LocalDate.of(2026, 12, 8)
        val last = tt.lastDeparture(st("VDSA"), st("KGWA"), tuesday)!!
        assertTrue(last > 22 * 3600)
        val trip = MetroRouter(TestMetro.network).plan(LatLon(12.9796, 77.5907), "Vidhana Soudha", LatLon(12.9507, 77.5848), "Lalbagh")!!
        // Starting 25 minutes before the last train: a countdown warning.
        val timed = TimetableTrip.apply(trip, tt, tuesday, last - 25 * 60)
        assertTrue(timed.warnings.toString(), timed.warnings.any { it.startsWith("Last ") || it.startsWith("That's the last") })
        // Midday: none.
        assertTrue(TimetableTrip.apply(trip, tt, tuesday, 13 * 3600).warnings.none { it.startsWith("Last ") })
    }

    // ------------------------------------------------- tolls and jams

    @Test fun tollRoadsAreRecognised() {
        assertTrue(Tolls.isToll("Electronic City Flyover"))
        assertTrue(Tolls.isToll("NICE Road"))
        assertTrue(Tolls.isToll("Bengaluru-Mysuru Expressway"))
        assertFalse(Tolls.isToll("Hosur Road"))
        assertFalse(Tolls.isToll("Nicely Lane"))
        assertEquals("Electronic City Flyover", Tolls.onRoute(road(silkBoard, 5.0, "Electronic City Flyover")))
        assertNull(Tolls.onRoute(road(silkBoard, 5.0)))
    }

    @Test fun avoidTollsAndJamsPickTheRightOption() {
        val fastToll = plan(road(farFromJams, 5.0), toll = "NICE Road")
        val free = plan(road(farFromJams, 5.5))
        assertEquals(0, RouteChoice.preferred(listOf(fastToll, free), RoutePreference.FASTEST))
        assertEquals(1, RouteChoice.preferred(listOf(fastToll, free), RoutePreference.FASTEST, avoidTolls = true))
        // Every option has a toll: still pick one.
        assertEquals(0, RouteChoice.preferred(listOf(fastToll), RoutePreference.FASTEST, avoidTolls = true))

        val throughJam = plan(road(silkBoard, 3.0))
        val around = plan(road(farFromJams, 3.4))
        assertTrue(throughJam.jamMeters > 1000 && around.jamMeters == 0.0)
        assertEquals(0, RouteChoice.preferred(listOf(throughJam, around), RoutePreference.FASTEST))
        assertEquals(1, RouteChoice.preferred(listOf(throughJam, around), RoutePreference.FASTEST, avoidJams = true))
        // Not if going around costs more than 5 minutes.
        val longWay = plan(road(farFromJams, 9.0))
        assertEquals(0, RouteChoice.preferred(listOf(throughJam, longWay), RoutePreference.FASTEST, avoidJams = true))
    }

    // ------------------------------------------------- when to leave

    @Test fun arriveByWorksBackFromTheArrivalTime() {
        val base = road(silkBoard, 8.0)
        val arrive = millis(2026, 12, 9, 19, 0)
        val leave = LeaveTime.leaveFor(base, arrive)
        val took = LeaveTime.durationAt(base, leave)
        assertEquals(arrive.toDouble(), leave + took * 1000, 90_000.0)
        assertTrue(took > base.duration * 1.5) // evening rush
    }

    @Test fun suggestsAQuieterTimeToLeave() {
        val base = road(silkBoard, 12.0) // ~20 min on empty roads
        val better = LeaveTime.better(base, millis(2026, 12, 9, 18, 30))
        assertNotNull(better)
        assertTrue(better!!.savedSec >= 300)
        assertTrue(better.leaveMillis > millis(2026, 12, 9, 18, 30))
        // At 2 am there's nothing to gain.
        assertNull(LeaveTime.better(base, millis(2026, 12, 9, 2, 0)))
    }

    // ------------------------------------------------- steadier GPS

    @Test fun positionFilterDropsJumpsAndHoldsHeadingWhenStopped() {
        val f = PositionFilter()
        var p = LatLon(12.97, 77.60)
        var t = 0L
        repeat(5) {
            p = PositionFilter.move(p, 90.0, 10.0); t += 1000
            assertNotNull(f.update(PositionFilter.Fix(p, 8.0, 10.0, 90.0, t)))
        }
        // A 400 m jump in one second: skipped.
        t += 1000
        assertNull(f.update(PositionFilter.Fix(PositionFilter.move(p, 0.0, 400.0), 8.0, 10.0, 0.0, t)))
        // Stopped at a signal with a noisy heading: the arrow keeps pointing east.
        t += 1000
        val stopped = f.update(PositionFilter.Fix(p, 8.0, 0.3, 200.0, t))!!
        assertEquals(90.0, stopped.bearing!!, 5.0)
        // Noisy fixes around a point: the estimate stays closer than the noise.
        val g = PositionFilter()
        val centre = LatLon(12.95, 77.62)
        var worst = 0.0
        for (i in 0 until 20) {
            val noisy = PositionFilter.move(centre, (i * 137.0) % 360, 12.0)
            val out = g.update(PositionFilter.Fix(noisy, 12.0, 0.0, null, 1000L * i))!!
            if (i > 5) worst = maxOf(worst, Geo.distance(out.at, centre))
        }
        assertTrue("$worst", worst < 9.0)
    }

    @Test fun headingBlendWrapsAroundNorth() {
        assertEquals(0.0, PositionFilter.blend(350.0, 10.0, 0.5).let { if (it > 180) it - 360 else it }, 0.5)
    }

    // ------------------------------------------------- speed alert, usual time

    @Test fun speedAlertBeepsOnceThenEvery30Seconds() {
        val a = SpeedAlert()
        assertFalse(a.update(65, 60, 0))
        assertTrue(a.update(72, 60, 1_000))
        assertFalse(a.update(73, 60, 10_000))
        assertTrue(a.update(73, 60, 32_000))
        assertFalse(a.update(55, 60, 33_000))
        assertTrue(a.update(75, 60, 34_000)) // a new episode
        assertFalse(a.update(90, null, 40_000))
    }

    @Test fun usualTimeIsTheMedianOfPastTrips() {
        fun t(to: String, sec: Long, arrived: Boolean = true) = TripRecord("x", to, 0, sec, 5000.0, 50, arrived)
        assertNull(UsualTime.seconds(listOf(t("Home", 1800)), "Home"))
        assertEquals(2000.0, UsualTime.seconds(listOf(t("Home", 1800), t("Home", 2000), t("Home", 2600), t("Work", 100), t("Home", 9999, arrived = false)), "home")!!, 0.0)
    }
}
