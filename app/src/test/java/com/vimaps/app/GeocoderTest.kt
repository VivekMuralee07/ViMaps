package com.vimaps.app

import com.vimaps.app.routing.Geocoder
import org.junit.Assert.assertEquals
import org.junit.Test

/** Parsers for the two search services, using hand-written samples in each API's documented format. */
class GeocoderTest {
    @Test
    fun parsesNominatimAndDropsPlacesOutsideBengaluru() {
        val json = """[
          {"lat":"12.9280","lon":"77.6812","name":"RMZ Ecospace Road","category":"highway","type":"service",
           "display_name":"RMZ Ecospace Road, Bellandur, Bengaluru, Bangalore Urban, Karnataka, 560103, India"},
          {"lat":"19.0760","lon":"72.8777","name":"Far away","display_name":"Far away, Mumbai, India"}
        ]"""
        val places = Geocoder.parseNominatim(json)
        assertEquals(1, places.size)
        assertEquals("RMZ Ecospace Road", places[0].name)
        assertEquals("Bellandur, Bengaluru", places[0].area)
    }

    @Test
    fun parsesPhoton() {
        val json = """{"type":"FeatureCollection","features":[
          {"type":"Feature","geometry":{"type":"Point","coordinates":[77.6812,12.9280]},
           "properties":{"name":"Ecospace","locality":"Bellandur","city":"Bengaluru"}},
          {"type":"Feature","geometry":{"type":"Point","coordinates":[77.6900,12.9300]},
           "properties":{"street":"RMZ Eco World Road","city":"Bengaluru"}}
        ]}"""
        val places = Geocoder.parsePhoton(json)
        assertEquals(listOf("Ecospace", "RMZ Eco World Road"), places.map { it.name })
        assertEquals("Bellandur", places[0].area)
    }
}
