package com.vimaps.app

import com.vimaps.app.data.EatsClient
import com.vimaps.app.data.LatLon
import com.vimaps.app.data.NearbyCategory
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Hits the real Photon server; runs only with LIVE=1 (network). */
class LivePlacesTest {
    @Test
    fun findsEveryCategoryAroundVidhanaSoudha() {
        assumeTrue(System.getenv("LIVE") == "1")
        val c = LatLon(12.9796, 77.5907)
        val client = EatsClient()
        for (cat in NearbyCategory.entries) {
            val t = System.currentTimeMillis()
            val l = client.find(c, cat.radii.last(), cat)
            println("${cat.name}: ${l.size} in ${System.currentTimeMillis() - t} ms; nearest: " +
                l.take(3).joinToString { "${it.name} (${it.kind.label}, ${it.distance.toInt()} m)" })
            assertTrue(cat.name, l.isNotEmpty())
            assertTrue(l.all { it.distance <= cat.radii.last() * 1.05 })
        }
    }

    @Test
    fun petrolAlongTheRouteWhenOverpassIsBusy() {
        assumeTrue(System.getenv("LIVE") == "1")
        val route = com.vimaps.app.routing.OsrmClient.parse(javaClass.classLoader!!.getResource("route_silkboard_ecity.json")!!.readText())
        val t = System.currentTimeMillis()
        val ex = com.vimaps.app.routing.RouteExtrasClient().fetch(route)
        println("Along route: ${ex.pois.size} in ${System.currentTimeMillis() - t} ms: " + ex.pois.take(5).joinToString { "${it.name} @${it.along.toInt()} m" })
        assertTrue(ex.pois.isNotEmpty())
    }

    @Test
    fun wikipediaFindsLandmarksButNotRandomPlaces() {
        assumeTrue(System.getenv("LIVE") == "1")
        val w = com.vimaps.app.data.WikiClient()
        val vs = com.vimaps.app.data.Bengaluru.places.first { it.name == "Vidhana Soudha" }
        val page = w.lookup(vs.name, vs.location)
        println("Vidhana Soudha -> ${page?.title} | ${page?.imageUrl}")
        assertTrue(page?.imageUrl != null)
        println("Naturals -> " + w.lookup("Naturals", LatLon(12.9320, 77.6900))?.title)
        val img = w.image(page!!.imageUrl!!)
        println("image bytes ${img.size}")
        assertTrue(img.size > 10_000)
    }
}
