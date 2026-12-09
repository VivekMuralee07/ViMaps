package com.vimaps.app.routing

import com.vimaps.app.data.LatLon
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min

/** A bridge centre-line from the map tiles, with its road class and OSM layer (1 = first level up). */
data class DeckLine(val cls: String, val geometry: List<LatLon>, val layer: Int = 1)

/** One extruded piece: a polygon [ring] drawn from [base] to [top] metres above the ground. */
data class DeckBlock(val ring: List<LatLon>, val base: Double, val top: Double, val kind: Kind, val centre: LatLon) {
    enum class Kind { DECK, PIER, RIBBON }
}

/**
 * Builds raised 3D flyovers from the flat bridge lines in the map tiles: a concrete deck that
 * climbs off the ground at each end, stands on round-ish piers, and sits higher for each OSM
 * `layer` (Bengaluru's stacked flyovers and the metro viaduct ride above the road ones).
 *
 * OpenStreetMap has no deck heights, so heights are an estimate: 6.5 m for a flyover, 4.5 m
 * more for each level stacked above it, and at least 12 m for the metro, eased in over the first and last stretch of each bridge.
 * Pure Kotlin, so it can be tested and run off the main thread.
 */
object Flyover3D {
    const val PIECE_M = 10.0
    const val PIER_EVERY_M = 30.0
    const val DECK_THICKNESS = 1.2
    const val MIN_LENGTH_M = 60.0

    /** Road/rail classes that get a 3D deck; paths, tracks and service roads stay flat. */
    private val CLASSES = setOf("motorway", "trunk", "primary", "secondary", "tertiary", "minor", "transit")

    fun halfWidth(cls: String) = when (cls) {
        "motorway", "trunk" -> 6.0
        "primary" -> 5.0
        "transit" -> 4.5
        "minor" -> 3.5
        else -> 4.0
    }

    fun deckHeight(cls: String, layer: Int): Double {
        val road = 6.5 + 4.5 * (layer.coerceIn(1, 4) - 1)
        return if (cls == "transit") maxOf(12.0, road + 3) else road
    }

    /** Height of the deck top at [s] metres along a bridge of length [len] whose full height is [h]. */
    fun profile(s: Double, len: Double, h: Double): Double {
        val ramp = min(70.0, len / 3)
        val edge = min(s, len - s).coerceAtLeast(0.0)
        val t = (edge / ramp).coerceIn(0.0, 1.0)
        val smooth = t * t * (3 - 2 * t)
        val start = min(2.5, h)
        return start + (h - start) * smooth
    }

    fun build(lines: List<DeckLine>): List<DeckBlock> {
        val out = ArrayList<DeckBlock>()
        for (chain in chains(lines)) {
            val g = chain.geometry
            val cum = Geo.cumulative(g)
            val len = cum.last()
            if (len < MIN_LENGTH_M) continue
            val h = deckHeight(chain.cls, chain.layer)
            val hw = halfWidth(chain.cls)
            val n = max(1, (len / PIECE_M).toInt())
            val step = len / n
            for (i in 0 until n) {
                val a = i * step
                val b = a + step
                val piece = Geo.slice(g, cum, a, b)
                val ring = Geo.buffer(piece, hw)
                if (ring.size < 4) continue
                val top = profile(a + step / 2, len, h)
                out += DeckBlock(ring, max(0.0, top - DECK_THICKNESS), top, DeckBlock.Kind.DECK, Geo.along(g, cum, a + step / 2))
            }
            var s = PIER_EVERY_M / 2
            while (s < len) {
                val top = profile(s, len, h) - DECK_THICKNESS
                if (top > 3) {
                    val c = Geo.along(g, cum, s)
                    out += DeckBlock(square(c, if (chain.cls == "transit") 1.2 else 0.9), 0.0, top, DeckBlock.Kind.PIER, c)
                }
                s += PIER_EVERY_M
            }
        }
        return out
    }

    /**
     * The route's own flyover as an amber ribbon laid on the deck: each piece takes the height of
     * the nearest deck piece, so it follows the same climb (or its own estimate if no deck is near).
     */
    fun ribbon(line: List<LatLon>, decks: List<DeckBlock>, halfWidth: Double = 3.2): List<DeckBlock> {
        if (line.size < 2) return emptyList()
        val cum = Geo.cumulative(line)
        val len = cum.last()
        if (len < 1) return emptyList()
        val deckPieces = decks.filter { it.kind == DeckBlock.Kind.DECK }
        val n = max(1, (len / PIECE_M).toInt())
        val step = len / n
        val out = ArrayList<DeckBlock>()
        for (i in 0 until n) {
            val a = i * step
            val mid = Geo.along(line, cum, a + step / 2)
            var best = Double.MAX_VALUE
            var top = profile(a + step / 2, len, deckHeight("primary", 1))
            for (d in deckPieces) {
                val dist = quickDistance(mid, d.centre)
                if (dist < best && dist < 15) { best = dist; top = d.top }
            }
            val ring = Geo.buffer(Geo.slice(line, cum, a, a + step), halfWidth)
            if (ring.size < 4) continue
            out += DeckBlock(ring, top, top + 0.35, DeckBlock.Kind.RIBBON, mid)
        }
        return out
    }

    /**
     * Tiles cut long bridges at tile edges and repeat them in neighbouring tiles: drop duplicates,
     * then join pieces of the same class and level end to end.
     */
    fun chains(lines: List<DeckLine>): List<DeckLine> {
        val seen = HashSet<String>()
        val unique = lines.filter { it.cls in CLASSES && it.geometry.size >= 2 }.filter { l ->
            val a = key(l.geometry.first()); val b = key(l.geometry.last())
            seen.add(if (a < b) "$a|$b|${l.geometry.size}" else "$b|$a|${l.geometry.size}")
        }
        return unique.groupBy { it.cls to it.layer }.flatMap { (k, group) ->
            FlyoverDetector.stitch(group.map { BridgeLine(null, it.geometry) }).map { DeckLine(k.first, it.geometry, k.second) }
        }
    }

    private fun key(p: LatLon) = "%.5f,%.5f".format(java.util.Locale.ROOT, p.lat, p.lon)

    private fun square(c: LatLon, half: Double): List<LatLon> {
        val dLat = Math.toDegrees(half / 6_371_000.0)
        val dLon = dLat / cos(Math.toRadians(c.lat))
        return listOf(
            LatLon(c.lat - dLat, c.lon - dLon), LatLon(c.lat - dLat, c.lon + dLon),
            LatLon(c.lat + dLat, c.lon + dLon), LatLon(c.lat + dLat, c.lon - dLon), LatLon(c.lat - dLat, c.lon - dLon),
        )
    }

    private fun quickDistance(a: LatLon, b: LatLon): Double {
        val x = (b.lon - a.lon) * cos(Math.toRadians(a.lat)) * 111_320.0
        val y = (b.lat - a.lat) * 110_540.0
        return kotlin.math.sqrt(x * x + y * y)
    }
}
