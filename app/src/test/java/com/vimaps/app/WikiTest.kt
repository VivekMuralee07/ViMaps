package com.vimaps.app

import com.vimaps.app.data.WikiClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WikiTest {
    private val json = """
        {"batchcomplete":true,"query":{"redirects":[{"from":"Lalbagh","to":"Lal Bagh"}],"pages":[
          {"pageid":1,"ns":0,"title":"Lal Bagh","thumbnail":{"source":"https://upload.wikimedia.org/x/800px-Lalbagh.jpg","width":800,"height":600},
           "extract":"Lalbagh Botanical Garden is a well known botanical garden in southern Bengaluru.","coordinates":[{"lat":12.95,"lon":77.585,"primary":true}]},
          {"ns":0,"title":"Nowhere Place","missing":true}
        ]}}
    """.trimIndent()

    @Test fun parsesPagesAndSkipsMissing() {
        val pages = WikiClient.pages(json)
        assertEquals(1, pages.size)
        val p = pages[0]
        assertEquals("Lal Bagh", p.title)
        assertEquals("https://upload.wikimedia.org/x/800px-Lalbagh.jpg", p.imageUrl)
        assertTrue(p.extract!!.startsWith("Lalbagh Botanical"))
        assertEquals(12.95, p.location!!.lat, 1e-9)
    }

    @Test fun pageWithoutThumbnailOrCoordinates() {
        val p = WikiClient.pages("""{"query":{"pages":[{"title":"Some Temple","extract":"x"}]}}""").single()
        assertNull(p.imageUrl); assertNull(p.location); assertNull(p.extract)
        assertTrue(WikiClient.pages("""{"batchcomplete":true}""").isEmpty())
    }

    @Test fun matchesOnlyArticlesAboutThePlace() {
        assertTrue(WikiClient.matches("ISKCON Temple Bangalore", "ISKCON Temple Bangalore"))
        assertTrue(WikiClient.matches("Bangalore Palace", "Bangalore Palace"))
        assertTrue(WikiClient.matches("Cubbon Park Metro Station", "Cubbon Park metro station"))
        assertFalse(WikiClient.matches("Naturals Salon", "Koramangala"))
        assertFalse(WikiClient.matches("MG Road", "Mahatma Gandhi"))
        assertFalse(WikiClient.matches("Indiranagar 100 Feet Road", "Indiranagar"))
    }
}
