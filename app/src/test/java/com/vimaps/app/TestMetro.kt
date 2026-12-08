package com.vimaps.app

import com.vimaps.app.data.LatLon
import com.vimaps.app.data.MetroLine
import com.vimaps.app.data.MetroNetwork
import com.vimaps.app.data.MetroStation

/**
 * Part of Namma Metro with approximate station positions, for tests and screenshots only.
 * The app itself downloads the real network from OpenStreetMap.
 */
object TestMetro {
    private fun line(name: String, colour: String, vararg st: Pair<String, Pair<Double, Double>>): MetroLine {
        val stops = st.map { MetroStation(it.first, LatLon(it.second.first, it.second.second)) }
        return MetroLine(name, colour, listOf(stops.map { it.location }), stops)
    }

    const val MAJESTIC = "Nadaprabhu Kempegowda Station, Majestic"

    val purple = line(
        "Purple Line", "#8E44AD",
        "Krantivira Sangolli Rayanna Railway Station" to (12.9758 to 77.5665),
        MAJESTIC to (12.9757 to 77.5728),
        "Sir M. Visvesvaraya Station, Central College" to (12.9744 to 77.5843),
        "Dr. B. R. Ambedkar Station, Vidhana Soudha" to (12.9798 to 77.5928),
        "Cubbon Park" to (12.9810 to 77.5975),
        "Mahatma Gandhi Road" to (12.9755 to 77.6067),
        "Trinity" to (12.9730 to 77.6170),
        "Halasuru" to (12.9758 to 77.6267),
        "Indiranagar" to (12.9783 to 77.6387),
    )
    val green = line(
        "Green Line", "#22A852",
        "Mantri Square Sampige Road" to (12.9925 to 77.5720),
        MAJESTIC to (12.9757 to 77.5727),
        "Chickpete" to (12.9668 to 77.5747),
        "Krishna Rajendra Market" to (12.9615 to 77.5745),
        "National College" to (12.9505 to 77.5737),
        "Lalbagh" to (12.9465 to 77.5800),
        "South End Circle" to (12.9383 to 77.5800),
        "Jayanagar" to (12.9295 to 77.5801),
        "Rashtreeya Vidyalaya Road" to (12.9215 to 77.5803),
    )
    val yellow = line(
        "Yellow Line", "#F2C200",
        "Rashtreeya Vidyalaya Road" to (12.9216 to 77.5805),
        "Jayadeva Hospital" to (12.9180 to 77.5995),
        "BTM Layout" to (12.9165 to 77.6105),
        "Central Silk Board" to (12.9175 to 77.6232),
        "Bommanahalli" to (12.9035 to 77.6270),
        "Kudlu Gate" to (12.8925 to 77.6395),
        "Singasandra" to (12.8800 to 77.6440),
        "Hosa Road" to (12.8730 to 77.6510),
        "Electronic City" to (12.8456 to 77.6606),
    )
    /** A made-up bus route from Manyata Tech Park towards the city centre (tests only). */
    val bus = MetroLine(
        "Bus 290T", "#2F80ED", emptyList(),
        listOf(
            "Manyata Tech Park" to (13.0452 to 77.6198),
            "Nagawara" to (13.0405 to 77.6180),
            "Hebbal Ring Road" to (13.0300 to 77.6100),
            "Cantonment" to (12.9930 to 77.6010),
            "Queens Road" to (12.9850 to 77.6000),
            "Cubbon Road" to (12.9790 to 77.6040),
        ).map { MetroStation(it.first, LatLon(it.second.first, it.second.second)) },
        com.vimaps.app.data.TransitMode.BUS, "290T",
    )

    val network = MetroNetwork(listOf(purple, green, yellow), (purple.stops + green.stops + yellow.stops).distinctBy { it.name })
}
