package com.vimaps.app

import com.vimaps.app.data.EatKind
import com.vimaps.app.data.EatsClient
import com.vimaps.app.data.LatLon
import com.vimaps.app.data.NearbyCategory
import com.vimaps.app.data.TilePois
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TilePoisTest {
    // Zoom-14 OpenFreeMap tile around UB City / MG Road, Bengaluru.
    private val tile = javaClass.getResourceAsStream("/tile_14_11723_7596.pbf")!!.readBytes()
    private val centre = LatLon(12.9716, 77.5946)

    private fun find(category: NearbyCategory) = JSONArray().also {
        TilePois.poiElements(tile, 11723, 7596, category.photonGroups.flatten().toSet(), it)
    }.let { EatsClient.parse(JSONObject().put("elements", it).toString(), centre) }

    @Test fun readsRestaurantsWithRealOsmIdsAndPositions() {
        val food = find(NearbyCategory.FOOD)
        println("food ${food.size}: " + food.take(8).joinToString { "${it.id} ${it.name} ${it.kind} ${it.distance.toInt()}m" })
        assertTrue(food.size > 50)
        val farzi = food.first { it.name == "Farzi Cafe" }
        assertEquals("node/7037768785", farzi.id)
        assertTrue(com.vimaps.app.routing.Geo.distance(farzi.location, LatLon(12.9720385, 77.5956455)) < 5)
    }

    @Test fun otherCategoriesOnlyGetTheirOwnKinds() {
        val hosp = find(NearbyCategory.HOSPITAL)
        val fuel = find(NearbyCategory.PETROL)
        println("hosp ${hosp.size}: " + hosp.take(5).joinToString { "${it.name} ${it.kind}" })
        println("fuel ${fuel.size}: " + fuel.take(5).joinToString { "${it.name} ${it.kind}" })
        assertTrue(hosp.isNotEmpty() && hosp.all { it.kind == EatKind.HOSPITAL || it.kind == EatKind.CLINIC })
        assertTrue(fuel.all { it.kind == EatKind.FUEL })
    }

    @Test fun tilesCoverTheSearchCircle() {
        assertEquals(11723 to 7596, TilePois.tileOf(12.9716, 77.5946))
        val t = TilePois.tilesAround(centre, 2000.0)
        assertTrue(t.size in 4..9 && (11723 to 7596) in t)
    }
}
