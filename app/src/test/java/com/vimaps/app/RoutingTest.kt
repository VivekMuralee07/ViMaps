package com.vimaps.app

import com.vimaps.app.data.LatLon
import com.vimaps.app.routing.BridgeLine
import com.vimaps.app.routing.FlyoverDetector
import com.vimaps.app.routing.Geo
import com.vimaps.app.routing.GuidanceKind
import com.vimaps.app.routing.OsrmClient
import com.vimaps.app.routing.Route
import com.vimaps.app.routing.RouteNarrator
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class RoutingTest {

    private fun res(name: String) = javaClass.classLoader!!.getResource(name)!!.readText()

    private fun bridges(name: String): List<BridgeLine> {
        val arr = JSONArray(res(name))
        return (0 until arr.length()).map { i ->
            val c = arr.getJSONObject(i).getJSONArray("coords")
            BridgeLine(null, (0 until c.length()).map { c.getJSONArray(it).let { p -> LatLon(p.getDouble(0), p.getDouble(1)) } })
        }
    }

    private fun narrateFixture(name: String, from: String, to: String): Pair<Route, String> {
        val route = OsrmClient.parse(res("route_$name.json"))
        var flyovers = FlyoverDetector().detectFromTiles(route, bridges("bridges_$name.json"))
        flyovers = FlyoverDetector.fromStepNames(route, flyovers)
        val narrator = RouteNarrator()
        val items = narrator.narrate(route, flyovers, from, to)
        val text = buildString {
            appendLine("# $from → $to")
            appendLine(narrator.summary(route, flyovers))
            appendLine()
            flyovers.forEach {
                appendLine("- ${if (it.onRoute) "TAKE" else "STAY BELOW"} flyover ${it.name ?: ""} at ${Geo.formatDistance(it.startDistance)}, length ${Geo.formatDistance(it.length)}")
            }
            appendLine()
            items.forEachIndexed { i, g ->
                appendLine("${i + 1}. [${g.kind}] ${g.title}  (${Geo.formatDistance(g.legDistance)})")
                appendLine("   ${g.detail}")
            }
        }
        File("build/vimaps-preview").apply { mkdirs() }.resolve("directions_$name.md").writeText(text)
        println(text)
        return route to text
    }

    @Test
    fun silkBoardToElectronicCity_takesTheElevatedExpressway() {
        val route = OsrmClient.parse(res("route_silkboard_ecity.json"))
        assertEquals(route.geometry.size, route.nodes.size)
        val flyovers = FlyoverDetector().detectFromTiles(route, bridges("bridges_silkboard_ecity.json"))
        val longest = flyovers.filter { it.onRoute }.maxByOrNull { it.length }
        assertTrue("expected the ~9 km Hosur Road elevated expressway, got $flyovers", longest != null && longest.length > 5000)
        val (_, text) = narrateFixture("silkboard_ecity", "Central Silk Board Junction", "Electronic City")
        assertTrue(text.contains("FLYOVER: go UP"))
        writeRouteGeoJson(route, flyovers)
    }

    /** Route + flyover geometry exactly as the app draws it, for the route screenshot. */
    private fun writeRouteGeoJson(route: Route, flyovers: List<com.vimaps.app.routing.Flyover>) {
        fun coords(l: List<LatLon>) = JSONArray().apply { l.forEach { put(JSONArray().put(it.lon).put(it.lat)) } }
        fun feature(type: String, c: Any, props: JSONObject = JSONObject()) =
            JSONObject().put("type", "Feature").put("properties", props).put("geometry", JSONObject().put("type", type).put("coordinates", c))
        fun fc(list: List<JSONObject>) = JSONObject().put("type", "FeatureCollection").put("features", JSONArray(list))
        val out = JSONObject()
            .put("route", feature("LineString", coords(route.geometry)))
            .put("flyoverLines", fc(flyovers.filter { it.onRoute }.map { feature("LineString", coords(it.geometry)) }))
            .put("flyoverDecks", fc(flyovers.filter { it.onRoute }.map { feature("Polygon", JSONArray().put(coords(Geo.buffer(it.geometry, 5.5)))) }))
            .put("belowLines", fc(flyovers.filter { !it.onRoute }.map { feature("LineString", coords(it.geometry)) }))
            .put("points", fc(listOf(
                feature("Point", coords(listOf(route.geometry.first())).getJSONArray(0), JSONObject().put("color", "#2EE6C5")),
                feature("Point", coords(listOf(route.geometry.last())).getJSONArray(0), JSONObject().put("color", "#FF5C8A")),
            )))
        File("build/vimaps-preview").apply { mkdirs() }.resolve("route_silkboard_ecity.geojson").writeText(out.toString())
    }

    @Test
    fun mekhriToManyata_narratesEveryStep() {
        val (route, text) = narrateFixture("mekhri_manyata", "Mekhri Circle", "Manyata Tech Park")
        assertTrue(route.distance > 1000)
        assertTrue(text.contains("Arrive at Manyata Tech Park"))
    }

    @Test
    fun geometricClassification_upVersusBelow() {
        // Straight 2 km route heading east along latitude 12.97.
        val line = (0..200).map { LatLon(12.97, 77.60 + it * 0.0000925) }
        val route = Route(line, emptyList(), Geo.cumulative(line).last(), 300.0, emptyList())
        val on = BridgeLine("Test Flyover", (40..80).map { LatLon(12.97, 77.60 + it * 0.0000925) })
        val beside = BridgeLine("Other Flyover", (120..170).map { LatLon(12.97 + 0.00016, 77.60 + it * 0.0000925) }) // ~18 m north
        val result = FlyoverDetector.classify(route, listOf(on, beside), "test")
        assertEquals(2, result.size)
        assertTrue(result[0].onRoute && result[0].name == "Test Flyover")
        assertTrue(!result[1].onRoute && result[1].name == "Other Flyover")

        val items = RouteNarrator().narrate(route.copy(steps = emptyList()), result, "A", "B")
        assertTrue(items.any { it.kind == GuidanceKind.FLYOVER_UP && it.title == "Take the Test Flyover" })
        assertTrue(items.any { it.kind == GuidanceKind.FLYOVER_DOWN })
        assertTrue(items.any { it.kind == GuidanceKind.STAY_BELOW })
    }

    @Test
    fun stitch_joinsTileClippedPieces() {
        val a = BridgeLine(null, listOf(LatLon(12.0, 77.0), LatLon(12.0, 77.001)))
        val b = BridgeLine(null, listOf(LatLon(12.0, 77.002), LatLon(12.0, 77.001)))
        val s = FlyoverDetector.stitch(listOf(a, b))
        assertEquals(1, s.size)
        assertEquals(3, s[0].geometry.size)
    }
}
