package com.vimaps.app

import com.vimaps.app.data.EatKind
import com.vimaps.app.data.EatsClient
import com.vimaps.app.data.LatLon
import com.vimaps.app.data.MetroAlertsClient
import com.vimaps.app.data.MetroTimetable
import com.vimaps.app.data.OpeningHours
import com.vimaps.app.data.Veg
import com.vimaps.app.routing.MetroRouter
import com.vimaps.app.routing.TimetableTrip
import com.vimaps.app.routing.TripLegKind
import com.vimaps.app.ui.EatFilter
import com.vimaps.app.ui.EatsUi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime

class MetroTimetableTest {
    private val tt by lazy { File("src/main/assets/bmrcl-gtfs.zip").inputStream().use { MetroTimetable.parse(it) } }
    private val tuesday = LocalDate.of(2026, 12, 8)
    private fun st(code: String) = tt.stations.indexOfFirst { it.code == code }

    @Test
    fun parsesBundledFeed() {
        assertTrue(tt.stations.size > 60)
        assertTrue(tt.version.isNotEmpty())
        assertTrue("weekday" in tt.services(tuesday))
    }

    @Test
    fun majesticBoardHasPurpleAndGreenBothWays() {
        val board = tt.board(st("KGWA"), tuesday, 9 * 3600)
        val lines = board.map { it.line }.toSet()
        assertTrue(lines.toString(), "Purple Line" in lines && "Green Line" in lines)
        assertEquals(4, board.size)
        board.forEach { g ->
            assertEquals(3, g.next.size)
            assertTrue(g.next.first().sec >= 9 * 3600)
            assertTrue(g.next.first().sec < 9 * 3600 + 20 * 60) // morning peak: a train within 20 min
            assertTrue(g.first!! < 7 * 3600 && g.last!! > 22 * 3600)
        }
    }

    @Test
    fun nextRideAndLastTrain() {
        val ride = tt.nextRide(st("VDSA"), st("KGWA"), tuesday, 9 * 3600)
        assertNotNull(ride)
        assertEquals("Purple Line", ride!!.line)
        assertTrue(ride.departSec >= 9 * 3600 && ride.arriveSec > ride.departSec)
        assertTrue(ride.arriveSec - ride.departSec in 120..900)
        assertTrue(ride.laterTrain)
        // Very late: either nothing, or flagged as the last train.
        val late = tt.nextRide(st("VDSA"), st("KGWA"), tuesday, 23 * 3600 + 50 * 60)
        if (late != null) assertTrue(late.departSec >= 23 * 3600 + 50 * 60)
        assertNull(tt.nextRide(st("VDSA"), st("KGWA"), tuesday, 26 * 3600))
    }

    @Test
    fun tripGetsScheduledTrains() {
        val from = LatLon(12.9796, 77.5907); val to = LatLon(12.9507, 77.5848)
        val trip = MetroRouter(TestMetro.network).plan(from, "Vidhana Soudha", to, "Lalbagh")!!
        val timed = TimetableTrip.apply(trip, tt, tuesday, 9 * 3600)
        assertTrue(timed.timetabled)
        val rides = timed.legs.filter { it.kind == TripLegKind.RIDE }
        assertTrue(rides.all { it.departAt != null && it.arriveAt != null })
        assertTrue(rides.first().detail.startsWith("Train at "))
        // Second ride leaves after the first arrives.
        if (rides.size > 1) assertTrue(rides[1].departAt!! >= rides[0].arriveAt!!)
        assertEquals(540, timed.departMinute)
        // 3 am: waits for the first train and says so.
        val night = TimetableTrip.apply(trip, tt, tuesday, 3 * 3600)
        assertTrue(night.warnings.toString(), night.warnings.any { it.startsWith("The metro isn't running now") })
        assertTrue(night.legs.first { it.kind == TripLegKind.RIDE }.departAt!! >= 5 * 3600)
    }
}

class MetroAlertsTest {
    private fun varint(o: ByteArrayOutputStream, v: Long) { var x = v; while (x >= 0x80) { o.write(((x and 0x7F) or 0x80).toInt()); x = x ushr 7 }; o.write(x.toInt()) }
    private fun field(o: ByteArrayOutputStream, n: Int, bytes: ByteArray) { varint(o, (n shl 3 or 2).toLong()); varint(o, bytes.size.toLong()); o.write(bytes) }
    private fun field(o: ByteArrayOutputStream, n: Int, v: Long) { varint(o, (n shl 3).toLong()); varint(o, v) }
    private fun msg(block: (ByteArrayOutputStream) -> Unit) = ByteArrayOutputStream().also(block).toByteArray()
    private fun text(s: String, lang: String = "en") = msg { t -> field(t, 1, msg { tr -> field(tr, 1, s.toByteArray()); field(tr, 2, lang.toByteArray()) }) }

    @Test
    fun decodesGtfsRealtimeAlerts() {
        val feed = msg { f ->
            field(f, 1, msg { h -> field(h, 1, "2.0".toByteArray()); field(h, 3, 1_765_000_000L) }) // header
            field(f, 2, msg { e ->
                field(e, 1, "a1".toByteArray())
                field(e, 5, msg { a ->
                    field(a, 1, msg { r -> field(r, 1, 1_765_000_000L); field(r, 2, 1_765_100_000L) })
                    field(a, 5, msg { s -> field(s, 2, "PURPLE".toByteArray()) })
                    field(a, 7, 3L) // effect
                    field(a, 10, text("Purple Line: delay of 10 minutes"))
                    field(a, 11, text("ಕನ್ನಡ", "kn"))
                })
            })
            field(f, 2, msg { e -> field(e, 1, "gone".toByteArray()); field(e, 2, 1L); field(e, 5, msg { a -> field(a, 10, text("old")) }) })
        }
        val alerts = MetroAlertsClient.parse(feed)
        assertEquals(1, alerts.size)
        val a = alerts.first()
        assertEquals("a1", a.id)
        assertEquals("Purple Line: delay of 10 minutes", a.header)
        assertEquals("ಕನ್ನಡ", a.description)
        assertEquals(listOf("PURPLE"), a.routes)
        assertTrue(a.concerns("Purple Line")); assertFalse(a.concerns("Green Line"))
        assertTrue(a.activeAt(1_765_050_000_000L)); assertFalse(a.activeAt(1_765_200_000_000L))
    }
}

class EatsTest {
    private val centre = LatLon(12.9716, 77.5946)

    @Test
    fun parsesFoodPlaces() {
        val json = """
            {"elements":[
              {"type":"node","id":1,"lat":12.9720,"lon":77.5950,"tags":{"amenity":"restaurant","name":"Udupi Grand","cuisine":"south_indian;regional","diet:vegetarian":"only","opening_hours":"Mo-Su 07:00-22:30","phone":"+91 80 1234 5678"}},
              {"type":"way","id":2,"center":{"lat":12.9750,"lon":77.5990},"tags":{"amenity":"cafe","name":"Brew Corner","website":"brew.example"}},
              {"type":"node","id":3,"lat":12.9700,"lon":77.5940,"tags":{"shop":"bakery","name":"Iyengar Bakery"}},
              {"type":"node","id":4,"lat":12.9705,"lon":77.5944,"tags":{"amenity":"fast_food","name":"Biryani Point","cuisine":"biryani","diet:vegetarian":"no"}},
              {"type":"node","id":5,"lat":12.9701,"lon":77.5941,"tags":{"amenity":"restaurant"}}
            ]}
        """.trimIndent()
        val l = EatsClient.parse(json, centre)
        assertEquals(4, l.size)
        assertEquals(listOf("Udupi Grand", "Biryani Point", "Iyengar Bakery", "Brew Corner"), l.map { it.name })
        val u = l.first()
        assertEquals(EatKind.RESTAURANT, u.kind); assertEquals(Veg.PURE_VEG, u.veg); assertEquals("South indian, Regional", u.cuisineLabel)
        assertEquals(EatKind.SWEETS, l[2].kind); assertEquals(EatKind.CAFE, l[3].kind); assertEquals(Veg.NON_VEG, l[1].veg)
        assertTrue(l[3].distance > 500)

        val at = LocalDateTime.of(2026, 12, 8, 13, 0)
        val ui = EatsUi("MG Road", centre, all = l, loading = false, at = at)
        assertEquals(3, ui.shown.size) // 500 m
        assertEquals(4, ui.copy(radius = 1000).shown.size)
        assertEquals(listOf("Udupi Grand"), ui.copy(filters = setOf(EatFilter.VEG)).shown.map { it.name })
        assertEquals(listOf("Udupi Grand"), ui.copy(filters = setOf(EatFilter.OPEN_NOW)).shown.map { it.name })
        assertEquals(listOf("Iyengar Bakery", "Brew Corner"), ui.copy(radius = 1000, filters = setOf(EatFilter.CAFE)).shown.map { it.name })
    }

    @Test
    fun openingHours() {
        val tue1pm = LocalDateTime.of(2026, 12, 8, 13, 0)   // Tuesday
        val tue5pm = tue1pm.withHour(17)
        val wed1am = LocalDateTime.of(2026, 12, 9, 1, 0)
        assertEquals(true, OpeningHours.isOpen("24/7", tue1pm))
        assertEquals(true, OpeningHours.isOpen("Mo-Su 07:00-22:30", tue1pm))
        assertEquals(true, OpeningHours.isOpen("Mo-Fr 11:00-15:00,19:00-23:00; Sa,Su 08:00-23:00", tue1pm))
        assertEquals(false, OpeningHours.isOpen("Mo-Fr 11:00-15:00,19:00-23:00; Sa,Su 08:00-23:00", tue5pm))
        assertEquals(false, OpeningHours.isOpen("Mo-Su 07:00-22:30; Tu off", tue1pm))
        assertEquals(true, OpeningHours.isOpen("Tu 18:00-02:00", wed1am)) // past midnight
        assertEquals(false, OpeningHours.isOpen("We-Mo 09:00-21:00", tue1pm)) // wraps the week, skips Tuesday
        assertEquals(true, OpeningHours.isOpen("09:00-21:00", tue1pm))
        assertNull(OpeningHours.isOpen("Jan-Mar Mo-Fr 09:00-17:00", tue1pm))
        assertNull(OpeningHours.isOpen("sunrise-sunset", tue1pm))
    }
}

class NearbyTest {
    private val centre = LatLon(12.9716, 77.5946)

    @Test
    fun parsesPetrolEvToiletsAndBuildsQueries() {
        val json = """
            {"elements":[
              {"type":"node","id":1,"lat":12.9730,"lon":77.5950,"tags":{"amenity":"fuel","brand":"Indian Oil","fuel:cng":"yes","opening_hours":"24/7"}},
              {"type":"node","id":2,"lat":12.9760,"lon":77.5990,"tags":{"amenity":"charging_station","operator":"Tata Power","socket:type2":"2","socket:ccs":"1","capacity":"3"}},
              {"type":"way","id":3,"center":{"lat":12.9718,"lon":77.5948},"tags":{"amenity":"toilets","fee":"no","wheelchair":"yes"}},
              {"type":"node","id":4,"lat":12.9720,"lon":77.5940,"tags":{"amenity":"hospital","name":"City Hospital","emergency":"yes"}},
              {"type":"node","id":5,"lat":12.9722,"lon":77.5944,"tags":{"amenity":"atm","operator":"SBI"}}
            ]}
        """.trimIndent()
        val l = EatsClient.parse(json, centre)
        assertEquals(5, l.size)
        val byKind = l.associateBy { it.kind }
        assertEquals("Indian Oil petrol pump", byKind[EatKind.FUEL]!!.name)
        assertTrue(byKind[EatKind.FUEL]!!.details.containsAll(listOf("CNG", "24 hours")))
        assertEquals("Tata Power EV charging", byKind[EatKind.EV]!!.name)
        assertTrue(byKind[EatKind.EV]!!.details.toString(), byKind[EatKind.EV]!!.details.containsAll(listOf("TYPE2", "CCS", "3 points")))
        assertEquals(listOf("Free", "Wheelchair access"), byKind[EatKind.TOILET]!!.details)
        assertEquals(listOf("Emergency"), byKind[EatKind.HOSPITAL]!!.details)
        assertEquals("SBI ATM", byKind[EatKind.ATM]!!.name)

        val q = EatsClient.query(centre, 5000, com.vimaps.app.data.NearbyCategory.PETROL)
        assertTrue(q.contains("nwr(around:5000,12.971600,77.594600)[\"amenity\"=\"fuel\"];"))
        val food = EatsClient.query(centre, 1000)
        assertTrue(food.contains("restaurant|cafe") && food.contains("bakery"))

        // Petrol panel: radius 2 km, food-only filters ignored.
        val ui = EatsUi("you", centre, 2000, com.vimaps.app.data.NearbyCategory.PETROL, l.filter { it.kind == EatKind.FUEL }, loading = false,
            filters = setOf(EatFilter.VEG))
        assertEquals(1, ui.shown.size)
    }

    @Test
    fun overpassRuntimeErrorsCountAsBusy() {
        assertTrue(com.vimaps.app.data.Overpass.isRuntimeError("""{"version":0.6,"elements":[],"remark":"runtime error: Query timed out in \"query\" at line 3 after 31 seconds."}"""))
        assertFalse(com.vimaps.app.data.Overpass.isRuntimeError("""{"version":0.6,"elements":[{"type":"node"}]}"""))
        assertEquals(3, com.vimaps.app.data.Overpass.SERVERS.size)
    }
}
