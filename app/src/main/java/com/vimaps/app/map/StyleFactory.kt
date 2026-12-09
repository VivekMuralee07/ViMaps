package com.vimaps.app.map

import org.json.JSONArray
import org.json.JSONObject

/** The three looks ViMaps offers. */
enum class MapMode(val label: String) {
    PHOTO_3D("Photo 3D"),
    CITY_3D("City 3D"),
    NIGHT_3D("Night 3D"),
}

/**
 * Builds ViMaps' map styles from the free OpenFreeMap "Liberty" style (OpenStreetMap
 * vector tiles, no API key) by re-theming every layer.
 *
 * PHOTO_3D drapes free aerial imagery under 3D-extruded buildings, so the city looks
 * like a photorealistic 3D model. Every mode also outlines all flyovers/bridges in amber,
 * so elevated roads stand out at a glance.
 *
 * Pure JSON → JSON so it can be unit-tested and shared with the screenshot renderer.
 */
object StyleFactory {
    const val BASE_STYLE_URL = "https://tiles.openfreemap.org/styles/liberty"
    const val SATELLITE_TILES = "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}"
    const val SATELLITE_ATTRIBUTION = "Imagery © Esri, Maxar, Earthstar Geographics"

    const val FLYOVER_AMBER = "#FFB020"

    fun build(baseStyleJson: String, mode: MapMode, kannada: Boolean = false): String {
        val style = JSONObject(baseStyleJson)
        style.put("name", "ViMaps ${mode.label}")
        val sources = style.getJSONObject("sources")
        val inLayers = style.getJSONArray("layers")
        val out = JSONArray()

        if (mode == MapMode.PHOTO_3D) {
            sources.put(
                "satellite",
                JSONObject()
                    .put("type", "raster")
                    .put("tiles", JSONArray().put(SATELLITE_TILES))
                    .put("tileSize", 256)
                    .put("maxzoom", 19)
                    .put("attribution", SATELLITE_ATTRIBUTION),
            )
        }

        for (i in 0 until inLayers.length()) {
            val layer = inLayers.getJSONObject(i)
            val id = layer.getString("id")
            val keep = when (mode) {
                MapMode.PHOTO_3D -> photo(layer, id)
                MapMode.CITY_3D -> city(layer, id)
                MapMode.NIGHT_3D -> night(layer, id)
            }
            if (keep && kannada) kannadaLabels(layer)
            if (keep) out.put(layer)
            if (id == "background" && mode == MapMode.PHOTO_3D) {
                out.put(
                    JSONObject()
                        .put("id", "satellite")
                        .put("type", "raster")
                        .put("source", "satellite")
                        .put(
                            "paint",
                            JSONObject()
                                .put("raster-saturation", -0.12)
                                .put("raster-contrast", 0.06)
                                .put("raster-brightness-max", 0.9)
                                .put("raster-fade-duration", 350),
                        ),
                )
            }
        }
        style.put("layers", out)
        if (kannada) style.put("font-faces", kannadaFontFaces())
        style.put("light", light(mode))
        return style.toString()
    }

    // ---------------------------------------------------------------- PHOTO 3D

    private fun photo(layer: JSONObject, id: String): Boolean {
        val type = layer.getString("type")
        val paint = layer.paint()
        when {
            id == "background" -> paint.put("background-color", "#0B1020")
            // Imagery replaces all ground fills.
            type == "fill" && id != "building" -> return false
            type == "raster" -> return false
            id == "building" -> return false
            id.startsWith("park_outline") || id.startsWith("boundary") -> return false
            id.startsWith("tunnel_") -> return false
            id.contains("rail") -> return false
            id.startsWith("waterway") && type == "line" -> return false
            id.startsWith("aeroway") -> return false
            id.startsWith("bridge_") && type == "line" -> {
                styleBridge(layer, id, glowOpacity = 0.9)
            }
            type == "line" && id.startsWith("road_") -> {
                // Imagery already shows roads; keep a faint guide for major ones only.
                if (id.contains("casing") || id.contains("service") || id.contains("path") || id.contains("minor")) return false
                paint.put("line-color", "#FFFFFF")
                paint.put("line-opacity", zoomInterp(12.0, 0.45, 17.0, 0.18))
            }
            id == "building-3d" -> styleBuildings(
                layer,
                stops = listOf(0 to "#CFC6B8", 15 to "#DDD6CA", 40 to "#ECE6DC", 90 to "#F7F3EC", 160 to "#FFFFFF"),
                opacity = 0.8,
            )
            type == "symbol" -> styleLabels(layer, "#FFFFFF", "rgba(8,12,28,0.9)", 1.8)
        }
        return true
    }

    // ----------------------------------------------------------------- CITY 3D

    private fun city(layer: JSONObject, id: String): Boolean {
        val type = layer.getString("type")
        val paint = layer.paint()
        when {
            id == "background" -> paint.put("background-color", "#EEF1F5")
            id == "natural_earth" -> return false
            id == "park" -> { paint.put("fill-color", "#D3EBCD"); paint.put("fill-opacity", 0.9); paint.put("fill-outline-color", "#C2E2BA") }
            id.startsWith("landcover_wood") || id.startsWith("landcover_grass") -> paint.put("fill-color", "#D5EBCB")
            id == "landuse_residential" -> paint.put("fill-color", "rgba(226,230,238,0.6)")
            id == "water" -> paint.put("fill-color", "#A9D3F5")
            id.startsWith("waterway") && type == "line" -> paint.put("line-color", "#A9D3F5")
            id.startsWith("bridge_") && type == "line" -> styleBridge(layer, id, glowOpacity = 1.0)
            id.contains("casing") && type == "line" -> paint.put("line-color", "#D5DAE3")
            id == "road_motorway" || id == "road_trunk_primary" || id.endsWith("motorway_link") ->
                paint.put("line-color", "#F4DDA8")
            id == "road_secondary_tertiary" || id == "road_link" -> paint.put("line-color", "#FFFFFF")
            id == "building" -> paint.put("fill-color", "#DCE1EA")
            id == "building-3d" -> styleBuildings(
                layer,
                stops = listOf(0 to "#E9E7E2", 20 to "#DEDDD9", 50 to "#CFD1D6", 100 to "#BCC2CF", 180 to "#A7B1C5"),
                opacity = 0.95,
            )
            type == "symbol" && id.startsWith("label_") -> styleLabels(layer, "#1E2A44", "#FFFFFF", 1.4)
        }
        return true
    }

    // ---------------------------------------------------------------- NIGHT 3D

    private fun night(layer: JSONObject, id: String): Boolean {
        val type = layer.getString("type")
        val paint = layer.paint()
        when {
            id == "background" -> paint.put("background-color", "#070B1A")
            id == "natural_earth" -> return false
            id == "park" -> { paint.put("fill-color", "#0E2A26"); paint.put("fill-outline-color", "#0E2A26") }
            id == "park_outline" -> return false
            type == "fill" && (id.startsWith("landcover") || id.startsWith("landuse")) ->
                { paint.put("fill-color", "#0C1328"); paint.remove("fill-pattern") }
            id == "water" -> paint.put("fill-color", "#0B2347")
            id.startsWith("waterway") && type == "line" -> paint.put("line-color", "#12305C")
            id == "aeroway_fill" -> paint.put("fill-color", "#111A33")
            id.startsWith("aeroway") && type == "line" -> paint.put("line-color", "#24304F")
            id == "road_area_pattern" -> return false
            id.startsWith("bridge_") && type == "line" -> styleBridge(layer, id, glowOpacity = 1.0)
            id.contains("rail") -> paint.put("line-color", "#2A3352")
            id.contains("casing") && type == "line" -> paint.put("line-color", "#0F1730")
            id == "road_motorway" || id == "road_trunk_primary" || id.endsWith("motorway_link") ->
                paint.put("line-color", "#E8A43C")
            id.startsWith("road_") && type == "line" -> paint.put("line-color", "#26345C")
            id.startsWith("tunnel_") && type == "line" -> paint.put("line-color", "#1A2442")
            id.startsWith("boundary") -> paint.put("line-color", "#3B4670")
            id == "building" -> paint.put("fill-color", "#141D38")
            id == "building-3d" -> styleBuildings(
                layer,
                stops = listOf(0 to "#18213F", 20 to "#22305C", 50 to "#2F4382", 100 to "#4560B8", 180 to "#6C8CFF"),
                opacity = 0.93,
            )
            type == "symbol" -> styleLabels(layer, "#C9D4FF", "#070B1A", 1.4)
        }
        return true
    }

    // ----------------------------------------------------------------- shared

    /**
     * Kannada map labels: the OSM `name:kn` tag where mappers added one, else the local name.
     * Road shields (route numbers) are left alone.
     */
    /**
     * Kannada is a complex script: MapLibre shapes it with HarfBuzz from real font files,
     * bundled in the app (the glyph server only has pre-rendered Latin glyphs).
     */
    fun kannadaFontFaces(): JSONObject {
        fun face(file: String) = JSONArray().put(
            JSONObject().put("url", "asset://fonts/$file").put("unicode-range", JSONArray().put("U+0C80-0CFF")),
        )
        return JSONObject()
            .put("Noto Sans Regular", face("NotoSansKannada-Regular.ttf"))
            .put("Noto Sans Italic", face("NotoSansKannada-Regular.ttf"))
            .put("Noto Sans Bold", face("NotoSansKannada-Bold.ttf"))
    }

    private fun kannadaLabels(layer: JSONObject) {
        val layout = layer.optJSONObject("layout") ?: return
        val tf = layout.opt("text-field")?.toString() ?: return
        if (!tf.contains("name")) return
        layout.put(
            "text-field",
            JSONArray().put("coalesce")
                .put(JSONArray().put("get").put("name:kn"))
                .put(JSONArray().put("get").put("name"))
                .put(JSONArray().put("get").put("name:latin")),
        )
    }

    /** Flyovers/bridges: amber with a warm glow so every elevated road is obvious. */
    private fun styleBridge(layer: JSONObject, id: String, glowOpacity: Double) {
        val paint = layer.paint()
        if (id.contains("rail") || id.contains("path") || id.contains("service")) return
        if (id.contains("casing")) {
            paint.put("line-color", "#7A4A00")
            paint.put("line-opacity", 0.55 * glowOpacity)
            paint.put("line-blur", 2.0)
        } else {
            paint.put("line-color", FLYOVER_AMBER)
            // Close in, the 3D deck takes over; the line underneath fades to a shadow.
            paint.put("line-opacity", zoomInterp(14.5, glowOpacity, 16.0, 0.35 * glowOpacity))
        }
    }

    private fun styleBuildings(layer: JSONObject, stops: List<Pair<Int, String>>, opacity: Double) {
        val paint = layer.paint()
        val color = JSONArray().put("interpolate").put(JSONArray().put("linear"))
            .put(JSONArray().put("coalesce").put(JSONArray().put("get").put("render_height")).put(0))
        stops.forEach { (h, c) -> color.put(h).put(c) }
        paint.put("fill-extrusion-color", color)
        paint.put("fill-extrusion-opacity", opacity)
        paint.put("fill-extrusion-vertical-gradient", true)
        // Real shapes: OSM "building:part" pieces (towers, podiums, stepped floors) are drawn
        // each with its own height and base, and the plain outline they sit in is hidden
        // (hide_3d), so a tower on a podium looks like one instead of a single box.
        layer.put("filter", JSONArray().put("!").put(JSONArray().put("has").put("hide_3d")))
        // Buildings rise out of the ground as you zoom in, reaching true height by zoom 14.6.
        fun grow(prop: String) = JSONArray().put("interpolate").put(JSONArray().put("linear")).put(JSONArray().put("zoom"))
            .put(13.5).put(0)
            .put(14.6).put(JSONArray().put("coalesce").put(JSONArray().put("get").put(prop)).put(0))
        paint.put("fill-extrusion-height", grow("render_height"))
        paint.put("fill-extrusion-base", grow("render_min_height"))
        layer.put("minzoom", 13.5)
    }

    private fun styleLabels(layer: JSONObject, color: String, halo: String, haloWidth: Double) {
        val paint = layer.paint()
        if (!layer.optJSONObject("layout").let { it != null && it.has("text-field") }) return
        paint.put("text-color", color)
        paint.put("text-halo-color", halo)
        paint.put("text-halo-width", haloWidth)
        paint.put("text-halo-blur", 0.5)
    }

    /**
     * Light from the real sun position: [azimuth] degrees clockwise from north, [altitude]
     * degrees above the horizon. Warm and low at sunrise/sunset, neutral at noon. Night mode
     * keeps its cool moonlight.
     */
    fun sunLight(mode: MapMode, azimuth: Double, altitude: Double): JSONObject {
        if (mode == MapMode.NIGHT_3D || altitude < -2) return light(MapMode.NIGHT_3D).put("anchor", "map")
        val alt = altitude.coerceIn(5.0, 85.0)
        val polar = (90 - alt).coerceIn(10.0, 80.0)
        // Only a hint of warmth near sunrise/sunset: a strong orange light multiplies the pale
        // building colours into a muddy brown, which looked wrong on phones in the evening.
        val warm = ((25 - alt) / 20).coerceIn(0.0, 1.0)
        val color = mix("#FFFFFF", "#FFE2BF", warm * if (mode == MapMode.CITY_3D) 0.6 else 0.8)
        val intensity = if (mode == MapMode.PHOTO_3D) 0.28 + 0.12 * (1 - warm) else 0.34 + 0.10 * (1 - warm)
        return JSONObject().put("anchor", "map").put("color", color).put("intensity", intensity)
            .put("position", JSONArray().put(1.25).put(azimuth).put(polar))
    }

    private fun mix(a: String, b: String, t: Double): String {
        fun ch(h: String, i: Int) = Integer.parseInt(h.substring(1 + i * 2, 3 + i * 2), 16)
        val c = (0..2).map { (ch(a, it) * (1 - t) + ch(b, it) * t).toInt().coerceIn(0, 255) }
        return String.format("#%02X%02X%02X", c[0], c[1], c[2])
    }

    private fun light(mode: MapMode): JSONObject = when (mode) {
        MapMode.PHOTO_3D -> JSONObject().put("anchor", "viewport").put("color", "#FFF4E0").put("intensity", 0.30)
            .put("position", JSONArray().put(1.25).put(200).put(40))
        MapMode.CITY_3D -> JSONObject().put("anchor", "viewport").put("color", "#FFFFFF").put("intensity", 0.38)
            .put("position", JSONArray().put(1.3).put(210).put(35))
        MapMode.NIGHT_3D -> JSONObject().put("anchor", "viewport").put("color", "#A9BCFF").put("intensity", 0.55)
            .put("position", JSONArray().put(1.2).put(160).put(50))
    }

    private fun zoomInterp(z1: Double, v1: Double, z2: Double, v2: Double): JSONArray =
        JSONArray().put("interpolate").put(JSONArray().put("linear")).put(JSONArray().put("zoom"))
            .put(z1).put(v1).put(z2).put(v2)

    private fun JSONObject.paint(): JSONObject =
        optJSONObject("paint") ?: JSONObject().also { put("paint", it) }
}
