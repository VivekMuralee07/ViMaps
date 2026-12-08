package com.vimaps.app

import com.vimaps.app.data.Bengaluru
import com.vimaps.app.map.MapMode
import com.vimaps.app.map.StyleFactory
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Builds every ViMaps style from the OpenFreeMap base style and writes them to
 * build/vimaps-preview/, where the screenshot renderer (tools/screenshots) picks them up.
 */
class StyleFactoryTest {
    private val base = javaClass.classLoader!!.getResource("liberty_style.json")!!.readText()

    @Test
    fun buildsAllModes() {
        val out = File("build/vimaps-preview").apply { mkdirs() }
        for (mode in MapMode.entries) {
            val json = JSONObject(StyleFactory.build(base, mode))
            val layers = json.getJSONArray("layers")
            val ids = (0 until layers.length()).map { layers.getJSONObject(it).getString("id") }
            assertTrue("$mode keeps 3D buildings", "building-3d" in ids)
            assertTrue("$mode has lighting", json.has("light"))
            if (mode == MapMode.PHOTO_3D) {
                assertEquals("satellite sits right above background", "satellite", ids[1])
                assertTrue(json.getJSONObject("sources").has("satellite"))
            }
            out.resolve("style_${mode.name.lowercase()}.json").writeText(json.toString(2))
        }
        val home = Bengaluru.home
        out.resolve("camera.json").writeText(
            JSONObject()
                .put("center", org.json.JSONArray().put(home.center.lon).put(home.center.lat))
                .put("zoom", home.zoom).put("pitch", home.pitch).put("bearing", home.bearing)
                .toString(2),
        )
    }
}
