package com.vimaps.app

import com.vimaps.app.data.LatLon
import com.vimaps.app.routing.DeckBlock
import com.vimaps.app.routing.DeckLine
import com.vimaps.app.routing.Flyover3D
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Flyover3DTest {
    // ~550 m east-west line near Hebbal.
    private val a = LatLon(13.0350, 77.5900)
    private val mid = LatLon(13.0350, 77.5925)
    private val b = LatLon(13.0350, 77.5951)

    @Test fun deckRisesToFullHeightInTheMiddle() {
        val blocks = Flyover3D.build(listOf(DeckLine("primary", listOf(a, b))))
        val decks = blocks.filter { it.kind == DeckBlock.Kind.DECK }
        assertTrue(decks.size > 40)
        assertEquals(6.5, decks.maxOf { it.top }, 0.01)
        assertTrue(decks.first().top < 3.5 && decks.last().top < 3.5)
        decks.forEach { assertEquals(Flyover3D.DECK_THICKNESS, it.top - it.base, 0.01) }
        assertTrue(blocks.any { it.kind == DeckBlock.Kind.PIER })
    }

    @Test fun tilePiecesAreJoinedAndDuplicatesDropped() {
        val pieces = listOf(DeckLine("primary", listOf(a, mid)), DeckLine("primary", listOf(mid, b)), DeckLine("primary", listOf(mid, b)))
        val chains = Flyover3D.chains(pieces)
        assertEquals(1, chains.size)
        assertEquals(3, chains[0].geometry.size)
    }

    @Test fun shortCulvertsPathsAndServiceRoadsStayFlat() {
        val short = LatLon(13.0350, 77.5904) // ~43 m
        assertTrue(Flyover3D.build(listOf(DeckLine("primary", listOf(a, short)))).isEmpty())
        assertTrue(Flyover3D.build(listOf(DeckLine("path", listOf(a, b)), DeckLine("service", listOf(a, b)))).isEmpty())
    }

    @Test fun upperLevelsAndMetroSitHigher() {
        val l2 = Flyover3D.build(listOf(DeckLine("primary", listOf(a, b), layer = 2)))
        val metro = Flyover3D.build(listOf(DeckLine("transit", listOf(a, b))))
        assertEquals(11.0, l2.maxOf { it.top }, 0.01)
        assertEquals(12.0, metro.maxOf { it.top }, 0.01)
    }

    @Test fun ribbonFollowsTheDeck() {
        val decks = Flyover3D.build(listOf(DeckLine("trunk", listOf(a, b), layer = 2)))
        val ribbon = Flyover3D.ribbon(listOf(a, b), decks)
        assertTrue(ribbon.isNotEmpty())
        assertEquals(11.0, ribbon.maxOf { it.base }, 0.01)
        ribbon.forEach { assertTrue(it.top > it.base) }
    }
}
