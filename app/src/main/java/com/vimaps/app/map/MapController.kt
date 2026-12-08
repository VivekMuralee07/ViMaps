package com.vimaps.app.map

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.location.Location
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.LinearInterpolator
import com.vimaps.app.data.CameraSpec
import com.vimaps.app.data.LatLon
import com.vimaps.app.routing.BridgeLine
import com.vimaps.app.routing.Geo
import com.vimaps.app.routing.GuidanceItem
import com.vimaps.app.routing.GuidanceKind
import com.vimaps.app.routing.RoutePlan
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.location.LocationComponentActivationOptions
import org.maplibre.android.location.LocationComponentOptions
import org.maplibre.android.location.modes.CameraMode
import org.maplibre.android.location.modes.RenderMode
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.expressions.Expression.get
import org.maplibre.android.style.expressions.Expression.literal
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.FillExtrusionLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory.circleColor
import org.maplibre.android.style.layers.PropertyFactory.circleOpacity
import org.maplibre.android.style.layers.PropertyFactory.circlePitchAlignment
import org.maplibre.android.style.layers.PropertyFactory.circleRadius
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeColor
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeWidth
import org.maplibre.android.style.layers.PropertyFactory.fillExtrusionBase
import org.maplibre.android.style.layers.PropertyFactory.fillExtrusionColor
import org.maplibre.android.style.layers.PropertyFactory.fillExtrusionHeight
import org.maplibre.android.style.layers.PropertyFactory.fillExtrusionOpacity
import org.maplibre.android.style.layers.PropertyFactory.iconAllowOverlap
import org.maplibre.android.style.layers.PropertyFactory.iconAnchor
import org.maplibre.android.style.layers.PropertyFactory.iconIgnorePlacement
import org.maplibre.android.style.layers.PropertyFactory.iconImage
import org.maplibre.android.style.layers.PropertyFactory.iconSize
import org.maplibre.android.style.layers.PropertyFactory.lineBlur
import org.maplibre.android.style.layers.PropertyFactory.lineCap
import org.maplibre.android.style.layers.PropertyFactory.lineColor
import org.maplibre.android.style.layers.PropertyFactory.lineDasharray
import org.maplibre.android.style.layers.PropertyFactory.lineGradient
import org.maplibre.android.style.layers.PropertyFactory.lineJoin
import org.maplibre.android.style.layers.PropertyFactory.lineOpacity
import org.maplibre.android.style.layers.PropertyFactory.lineWidth
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonOptions
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.android.style.sources.VectorSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point
import org.maplibre.geojson.Polygon
import kotlin.math.abs
import kotlin.math.min

/**
 * Everything that touches the MapLibre map: styles, camera choreography,
 * the animated route, 3D flyover ribbons, the drive-through preview and the user puck.
 */
class MapController(private val context: Context, val map: MapLibreMap) {

    private var orbit: ValueAnimator? = null
    private var routeAnim: ValueAnimator? = null
    private var flyAnim: ValueAnimator? = null
    private var pulseAnim: ValueAnimator? = null
    private var currentPlan: RoutePlan? = null
    private var styleReady = false
    var onUserGesture: (() -> Unit)? = null

    init {
        map.uiSettings.apply {
            isCompassEnabled = true
            setCompassMargins(0, 260, 36, 0)
            // Keep the (required) MapLibre logo and data attribution visible above the bottom cards.
            val px = context.resources.displayMetrics.density
            isLogoEnabled = true
            isAttributionEnabled = true
            logoGravity = android.view.Gravity.TOP or android.view.Gravity.START
            attributionGravity = android.view.Gravity.TOP or android.view.Gravity.START
            setLogoMargins((16 * px).toInt(), (200 * px).toInt(), 0, 0)
            setAttributionMargins((110 * px).toInt(), (200 * px).toInt(), 0, 0)
            isRotateGesturesEnabled = true
            isTiltGesturesEnabled = true
        }
        map.setMinZoomPreference(3.0)
        map.setMaxZoomPreference(19.5)
        map.addOnCameraMoveStartedListener { reason ->
            if (reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) {
                stopOrbit()
                onUserGesture?.invoke()
            }
        }
    }

    // ------------------------------------------------------------------ style

    fun applyStyle(styleJson: String, onReady: () -> Unit = {}) {
        styleReady = false
        map.setStyle(Style.Builder().fromJson(styleJson)) { style ->
            addRuntimeLayers(style)
            styleReady = true
            currentPlan?.let { showRoute(it, animate = false) }
            onReady()
        }
    }

    private fun addRuntimeLayers(style: Style) {
        style.addImage(IMG_DEST, destinationPin())
        style.addImage(IMG_ORIGIN, originDot())
        style.addImage(IMG_FLYOVER, flyoverBadge())

        style.addSource(GeoJsonSource(SRC_ROUTE, GeoJsonOptions().withLineMetrics(true)))
        style.addSource(GeoJsonSource(SRC_FLYOVER_LINE))
        style.addSource(GeoJsonSource(SRC_FLYOVER_3D))
        style.addSource(GeoJsonSource(SRC_BELOW))
        style.addSource(GeoJsonSource(SRC_POINTS))
        style.addSource(GeoJsonSource(SRC_FOCUS))
        style.addSource(GeoJsonSource(SRC_DEST_PREVIEW))

        val labelsAbove = style.layers.firstOrNull { it is SymbolLayer }?.id

        val glow = LineLayer(L_ROUTE_GLOW, SRC_ROUTE).withProperties(
            lineColor("#2EE6C5"), lineWidth(Expression.interpolate(Expression.linear(), Expression.zoom(), Expression.stop(10, 10f), Expression.stop(18, 34f))),
            lineBlur(14f), lineOpacity(0.45f), lineCap(Property.LINE_CAP_ROUND), lineJoin(Property.LINE_JOIN_ROUND),
        )
        val casing = LineLayer(L_ROUTE_CASING, SRC_ROUTE).withProperties(
            lineColor("#06172B"), lineWidth(Expression.interpolate(Expression.linear(), Expression.zoom(), Expression.stop(10, 6f), Expression.stop(18, 20f))),
            lineCap(Property.LINE_CAP_ROUND), lineJoin(Property.LINE_JOIN_ROUND), lineOpacity(0.85f),
        )
        val line = LineLayer(L_ROUTE, SRC_ROUTE).withProperties(
            lineWidth(Expression.interpolate(Expression.linear(), Expression.zoom(), Expression.stop(10, 3.5f), Expression.stop(18, 13f))),
            lineCap(Property.LINE_CAP_ROUND), lineJoin(Property.LINE_JOIN_ROUND),
            lineGradient(
                Expression.interpolate(
                    Expression.linear(), Expression.lineProgress(),
                    Expression.stop(0f, Expression.color(Color.parseColor("#2EE6C5"))),
                    Expression.stop(0.5f, Expression.color(Color.parseColor("#3BA7FF"))),
                    Expression.stop(1f, Expression.color(Color.parseColor("#8F6BFF"))),
                ),
            ),
        )
        val below = LineLayer(L_BELOW, SRC_BELOW).withProperties(
            lineColor("#FF5C8A"), lineWidth(5f), lineDasharray(arrayOf(1.2f, 1.2f)), lineOpacity(0.95f),
        )
        val flyLine = LineLayer(L_FLYOVER_LINE, SRC_FLYOVER_LINE).withProperties(
            lineColor(StyleFactory.FLYOVER_AMBER), lineCap(Property.LINE_CAP_ROUND),
            lineWidth(Expression.interpolate(Expression.linear(), Expression.zoom(), Expression.stop(10, 5f), Expression.stop(18, 16f))),
        )
        // A raised amber deck: the route literally rises above the city on flyovers.
        val fly3d = FillExtrusionLayer(L_FLYOVER_3D, SRC_FLYOVER_3D).withProperties(
            fillExtrusionColor(StyleFactory.FLYOVER_AMBER), fillExtrusionBase(7f), fillExtrusionHeight(9.5f), fillExtrusionOpacity(0.85f),
        )
        val focus = CircleLayer(L_FOCUS, SRC_FOCUS).withProperties(
            circleColor("#2EE6C5"), circleOpacity(0.25f), circleRadius(18f), circleStrokeColor("#FFFFFF"), circleStrokeWidth(2f),
            circlePitchAlignment(Property.CIRCLE_PITCH_ALIGNMENT_MAP),
        )
        val points = SymbolLayer(L_POINTS, SRC_POINTS).withProperties(
            iconImage(get("icon")), iconAllowOverlap(true), iconIgnorePlacement(true),
            iconAnchor(Expression.match(get("icon"), literal(Property.ICON_ANCHOR_CENTER), Expression.stop(IMG_DEST, Property.ICON_ANCHOR_BOTTOM))),
            iconSize(Expression.interpolate(Expression.linear(), Expression.zoom(), Expression.stop(10, 0.7f), Expression.stop(16, 1f))),
        )
        val destPreview = SymbolLayer(L_DEST_PREVIEW, SRC_DEST_PREVIEW).withProperties(
            iconImage(IMG_DEST), iconAllowOverlap(true), iconIgnorePlacement(true), iconAnchor(Property.ICON_ANCHOR_BOTTOM),
        )

        if (labelsAbove != null) {
            style.addLayerBelow(glow, labelsAbove)
            style.addLayerAbove(casing, L_ROUTE_GLOW)
            style.addLayerAbove(line, L_ROUTE_CASING)
        } else {
            style.addLayer(glow); style.addLayer(casing); style.addLayer(line)
        }
        style.addLayerAbove(below, L_ROUTE)
        style.addLayerAbove(flyLine, L_BELOW)
        style.addLayer(fly3d)
        style.addLayer(focus)
        style.addLayer(points)
        style.addLayer(destPreview)
    }

    // ----------------------------------------------------------------- camera

    /** Opening sequence: sweep in from above the Deccan plateau, then slowly orbit. */
    fun playIntro(start: CameraSpec, end: CameraSpec, onDone: () -> Unit = {}) {
        map.moveCamera(CameraUpdateFactory.newCameraPosition(start.toPosition()))
        map.animateCamera(
            CameraUpdateFactory.newCameraPosition(end.toPosition()), 5200,
            object : MapLibreMap.CancelableCallback {
                override fun onFinish() { startOrbit(); onDone() }
                override fun onCancel() { onDone() }
            },
        )
    }

    fun flyTo(spec: CameraSpec, durationMs: Int = 2200) {
        stopOrbit()
        map.animateCamera(CameraUpdateFactory.newCameraPosition(spec.toPosition()), durationMs)
    }

    fun startOrbit() {
        stopOrbit()
        val startBearing = map.cameraPosition.bearing
        orbit = ValueAnimator.ofFloat(0f, 360f).apply {
            duration = 240_000
            interpolator = LinearInterpolator()
            repeatCount = ValueAnimator.INFINITE
            addUpdateListener {
                val cp = map.cameraPosition
                map.moveCamera(CameraUpdateFactory.newCameraPosition(
                    CameraPosition.Builder(cp).bearing(startBearing + it.animatedValue as Float).build(),
                ))
            }
            start()
        }
    }

    fun stopOrbit() { orbit?.cancel(); orbit = null }

    fun setPitch(pitch: Double) {
        stopOrbit()
        val cp = map.cameraPosition
        map.animateCamera(CameraUpdateFactory.newCameraPosition(CameraPosition.Builder(cp).tilt(pitch).build()), 900)
    }

    fun resetNorth() {
        val cp = map.cameraPosition
        map.animateCamera(CameraUpdateFactory.newCameraPosition(CameraPosition.Builder(cp).bearing(0.0).build()), 700)
    }

    // ------------------------------------------------------------------ route

    fun showDestinationPreview(p: LatLon?, fly: Boolean = true) {
        val src = map.style?.getSourceAs<GeoJsonSource>(SRC_DEST_PREVIEW) ?: return
        src.setGeoJson(if (p == null) FeatureCollection.fromFeatures(emptyList()) else
            FeatureCollection.fromFeature(Feature.fromGeometry(Point.fromLngLat(p.lon, p.lat))))
        if (p == null) return
        if (fly) {
            flyTo(CameraSpec(p, 16.4, 58.0, map.cameraPosition.bearing), 1800)
        } else {
            // Tapped on the map: just glide the pin into view, keep the user's zoom and tilt.
            stopOrbit()
            map.animateCamera(CameraUpdateFactory.newLatLng(LatLng(p.lat, p.lon)), 700)
        }
    }

    // ----------------------------------------------------------- tap & find

    /**
     * The named map feature under a tap (shop, bus stop, park, road, building...), searched
     * in a finger-sized box around [screen]. Labels/icons win over areas, which win over roads.
     */
    fun placeAt(screen: android.graphics.PointF, tapped: LatLon): com.vimaps.app.data.Place? {
        val r = 22f * context.resources.displayMetrics.density
        val box = android.graphics.RectF(screen.x - r, screen.y - r, screen.x + r, screen.y + r)
        val features = try { map.queryRenderedFeatures(box) } catch (e: Exception) { return null }
        val ranked = features.mapNotNull { f ->
            val name = featureName(f) ?: return@mapNotNull null
            val rank = when (f.geometry()) {
                is Point -> 0 // POI icons and labels
                is Polygon, is org.maplibre.geojson.MultiPolygon -> 1 // parks, campuses, named buildings
                else -> 2 // roads
            }
            Triple(rank, name, f)
        }.sortedBy { it.first }
        val best = ranked.firstOrNull() ?: return null
        val f = best.third
        val where = (f.geometry() as? Point)?.let { LatLon(it.latitude(), it.longitude()) } ?: tapped
        return com.vimaps.app.data.Place(best.second, describe(f), where, categoryOf(f))
    }

    /** Instant, offline search over everything named in the map tiles already loaded on the phone. */
    fun searchLoaded(query: String, limit: Int = 5): List<com.vimaps.app.data.Place> {
        val q = query.trim().lowercase()
        if (q.length < 2) return emptyList()
        val src = map.style?.getSourceAs<VectorSource>("openmaptiles") ?: return emptyList()
        val center = map.cameraPosition.target?.let { LatLon(it.latitude, it.longitude) }
        val features = try {
            src.querySourceFeatures(arrayOf("poi", "transportation_name", "place", "aerodrome_label", "water_name", "park"), null)
        } catch (e: Exception) { return emptyList() }
        return features.mapNotNull { f ->
            val name = featureName(f) ?: return@mapNotNull null
            val n = name.lowercase()
            val score = when {
                n.startsWith(q) -> 0
                n.split(' ', '-', '.').any { it.startsWith(q) } -> 1
                n.contains(q) -> 2
                else -> return@mapNotNull null
            }
            val at = when (val g = f.geometry()) {
                is Point -> LatLon(g.latitude(), g.longitude())
                is LineString -> g.coordinates()[g.coordinates().size / 2].let { LatLon(it.latitude(), it.longitude()) }
                is org.maplibre.geojson.MultiLineString -> g.coordinates().first().let { it[it.size / 2] }.let { LatLon(it.latitude(), it.longitude()) }
                else -> return@mapNotNull null
            }
            Triple(score, center?.let { Geo.distance(it, at) } ?: 0.0, com.vimaps.app.data.Place(name, describe(f), at, categoryOf(f)))
        }
            .sortedWith(compareBy({ it.first }, { it.second }))
            .map { it.third }
            .distinctBy { it.name.lowercase() }
            .take(limit)
    }

    private fun featureName(f: Feature): String? =
        listOf("name:en", "name_en", "name", "name_int").firstNotNullOfOrNull { k ->
            runCatching { f.getStringProperty(k) }.getOrNull()?.takeIf { it.isNotBlank() }
        }

    private fun describe(f: Feature): String {
        val cls = runCatching { f.getStringProperty("class") }.getOrNull()?.replace('_', ' ')
        val sub = runCatching { f.getStringProperty("subclass") }.getOrNull()?.replace('_', ' ')
        val kind = (sub ?: cls)?.replaceFirstChar { it.uppercase() }
        return kind ?: "Place"
    }

    private fun categoryOf(f: Feature): com.vimaps.app.data.Place.Category {
        val c = (runCatching { f.getStringProperty("class") }.getOrNull() ?: "") + " " +
            (runCatching { f.getStringProperty("subclass") }.getOrNull() ?: "")
        return when {
            listOf("bus", "railway", "rail", "station", "aerodrome", "airport", "transit").any { c.contains(it) } -> com.vimaps.app.data.Place.Category.TRANSIT
            listOf("park", "garden", "grass", "zoo").any { c.contains(it) } -> com.vimaps.app.data.Place.Category.PARK
            listOf("shop", "mall", "grocery", "clothing", "fast food", "restaurant", "cafe").any { c.contains(it) } -> com.vimaps.app.data.Place.Category.SHOPPING
            listOf("office", "commercial", "college", "school").any { c.contains(it) } -> com.vimaps.app.data.Place.Category.TECH
            listOf("motorway", "trunk", "primary", "secondary", "tertiary", "minor", "service").any { c.contains(it) } -> com.vimaps.app.data.Place.Category.JUNCTION
            listOf("attraction", "monument", "place of worship", "museum", "town hall").any { c.contains(it) } -> com.vimaps.app.data.Place.Category.LANDMARK
            else -> com.vimaps.app.data.Place.Category.CUSTOM
        }
    }

    fun showRoute(plan: RoutePlan, animate: Boolean = true) {
        currentPlan = plan
        val style = map.style ?: return
        if (!styleReady) return
        stopOrbit()
        showDestinationPreview(null)
        val route = plan.route

        style.getSourceAs<GeoJsonSource>(SRC_FLYOVER_LINE)?.setGeoJson(FeatureCollection.fromFeatures(
            plan.flyovers.filter { it.onRoute }.map { Feature.fromGeometry(it.geometry.toLineString()) },
        ))
        style.getSourceAs<GeoJsonSource>(SRC_FLYOVER_3D)?.setGeoJson(FeatureCollection.fromFeatures(
            plan.flyovers.filter { it.onRoute }.mapNotNull { f ->
                val ring = Geo.buffer(f.geometry, 5.5)
                if (ring.size < 4) null else Feature.fromGeometry(Polygon.fromLngLats(listOf(ring.map { Point.fromLngLat(it.lon, it.lat) })))
            },
        ))
        style.getSourceAs<GeoJsonSource>(SRC_BELOW)?.setGeoJson(FeatureCollection.fromFeatures(
            plan.flyovers.filter { !it.onRoute }.map { Feature.fromGeometry(it.geometry.toLineString()) },
        ))
        val pts = ArrayList<Feature>()
        pts += Feature.fromGeometry(Point.fromLngLat(plan.origin.lon, plan.origin.lat)).also { it.addStringProperty("icon", IMG_ORIGIN) }
        plan.guidance.filter { it.kind == GuidanceKind.FLYOVER_UP }.forEach {
            pts += Feature.fromGeometry(Point.fromLngLat(it.location.lon, it.location.lat)).also { f -> f.addStringProperty("icon", IMG_FLYOVER) }
        }
        pts += Feature.fromGeometry(Point.fromLngLat(plan.destination.lon, plan.destination.lat)).also { it.addStringProperty("icon", IMG_DEST) }
        style.getSourceAs<GeoJsonSource>(SRC_POINTS)?.setGeoJson(FeatureCollection.fromFeatures(pts))

        val routeSrc = style.getSourceAs<GeoJsonSource>(SRC_ROUTE) ?: return
        routeAnim?.cancel()
        if (!animate) {
            routeSrc.setGeoJson(Feature.fromGeometry(route.geometry.toLineString()))
            return
        }
        fitRoute(plan)
        // Draw the route progressively from start to destination.
        val cum = route.cumulative
        routeAnim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 1800
            startDelay = 600
            interpolator = AccelerateDecelerateInterpolator()
            addUpdateListener {
                val f = it.animatedValue as Float
                val part = Geo.slice(route.geometry, cum, 0.0, cum.last() * f.coerceAtLeast(0.002f))
                routeSrc.setGeoJson(Feature.fromGeometry(part.toLineString()))
            }
            start()
        }
    }

    fun clearRoute() {
        currentPlan = null
        routeAnim?.cancel(); flyAnim?.cancel(); pulseAnim?.cancel()
        val style = map.style ?: return
        listOf(SRC_ROUTE, SRC_FLYOVER_LINE, SRC_FLYOVER_3D, SRC_BELOW, SRC_POINTS, SRC_FOCUS).forEach {
            style.getSourceAs<GeoJsonSource>(it)?.setGeoJson(FeatureCollection.fromFeatures(emptyList()))
        }
    }

    fun fitRoute(plan: RoutePlan, bottomPaddingPx: Int = 900) {
        val b = LatLngBounds.Builder()
        plan.route.geometry.forEach { b.include(LatLng(it.lat, it.lon)) }
        val bounds = b.build()
        val pos = map.getCameraForLatLngBounds(bounds, intArrayOf(120, 420, 120, bottomPaddingPx)) ?: return
        map.animateCamera(
            CameraUpdateFactory.newCameraPosition(CameraPosition.Builder(pos).tilt(40.0).bearing(0.0).build()), 2000,
        )
    }

    /** Fly the camera to a step and pulse a ring around it. */
    fun focusGuidance(item: GuidanceItem) {
        val plan = currentPlan ?: return
        stopOrbit(); flyAnim?.cancel()
        val cum = plan.route.cumulative
        val a = Geo.along(plan.route.geometry, cum, item.atDistance)
        val b = Geo.along(plan.route.geometry, cum, min(cum.last(), item.atDistance + 120))
        val bearing = if (a == b) map.cameraPosition.bearing else Geo.bearing(a, b)
        map.animateCamera(
            CameraUpdateFactory.newCameraPosition(
                CameraPosition.Builder().target(LatLng(a.lat, a.lon)).zoom(17.2).tilt(62.0).bearing(bearing).build(),
            ),
            1600,
        )
        map.style?.getSourceAs<GeoJsonSource>(SRC_FOCUS)?.setGeoJson(Feature.fromGeometry(Point.fromLngLat(a.lon, a.lat)))
        pulseAnim?.cancel()
        pulseAnim = ValueAnimator.ofFloat(10f, 34f).apply {
            duration = 1400; repeatCount = 4; repeatMode = ValueAnimator.RESTART
            addUpdateListener {
                val r = it.animatedValue as Float
                (map.style?.getLayer(L_FOCUS) as? CircleLayer)?.setProperties(circleRadius(r), circleOpacity(0.45f * (1 - (r - 10f) / 24f)))
            }
            start()
        }
    }

    /** Cinematic drive-through preview of the whole route, low and tilted like a chase cam. */
    fun playFlyThrough(onProgress: (Double) -> Unit, onEnd: () -> Unit) {
        val plan = currentPlan ?: return
        stopOrbit(); flyAnim?.cancel()
        val route = plan.route
        val cum = route.cumulative
        val total = cum.last()
        var bearing = map.cameraPosition.bearing
        flyAnim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = (total / 1000.0 * 4200).toLong().coerceIn(18_000, 75_000)
            interpolator = LinearInterpolator()
            addUpdateListener {
                val d = total * (it.animatedValue as Float)
                val p = Geo.along(route.geometry, cum, d)
                val ahead = Geo.along(route.geometry, cum, min(total, d + 160))
                if (p != ahead) {
                    val target = Geo.bearing(p, ahead)
                    var delta = ((target - bearing + 540) % 360) - 180
                    if (abs(delta) > 0.5) delta *= 0.08
                    bearing = (bearing + delta + 360) % 360
                }
                val onFly = plan.flyovers.any { f -> f.onRoute && d in f.startDistance..f.endDistance }
                map.moveCamera(CameraUpdateFactory.newCameraPosition(
                    CameraPosition.Builder().target(LatLng(p.lat, p.lon))
                        .zoom(if (onFly) 16.6 else 17.1).tilt(if (onFly) 70.0 else 64.0).bearing(bearing).build(),
                ))
                onProgress(d)
            }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) { onEnd() }
            })
            start()
        }
    }

    fun stopFlyThrough() { flyAnim?.cancel(); flyAnim = null }

    // ------------------------------------------------------------- location

    @SuppressLint("MissingPermission")
    fun enableLocationPuck() {
        val style = map.style ?: return
        val lc = map.locationComponent
        if (!lc.isLocationComponentActivated) {
            lc.activateLocationComponent(
                LocationComponentActivationOptions.builder(context, style)
                    .useDefaultLocationEngine(false)
                    .locationComponentOptions(
                        LocationComponentOptions.builder(context)
                            .foregroundTintColor(Color.parseColor("#2EE6C5"))
                            .accuracyColor(Color.parseColor("#2EE6C5"))
                            .accuracyAlpha(0.15f)
                            .pulseEnabled(true)
                            .pulseColor(Color.parseColor("#2EE6C5"))
                            .build(),
                    )
                    .build(),
            )
        }
        lc.isLocationComponentEnabled = true
        lc.renderMode = RenderMode.COMPASS
    }

    fun updateUserLocation(location: Location, follow: Boolean) {
        val lc = map.locationComponent
        if (!lc.isLocationComponentActivated) enableLocationPuck()
        if (!lc.isLocationComponentActivated) return
        lc.forceLocationUpdate(location)
        if (follow) {
            lc.renderMode = RenderMode.GPS
            lc.cameraMode = CameraMode.TRACKING_GPS
            lc.zoomWhileTracking(17.2); lc.tiltWhileTracking(62.0)
        }
    }

    fun stopFollowing() {
        val lc = map.locationComponent
        if (lc.isLocationComponentActivated) { lc.cameraMode = CameraMode.NONE; lc.renderMode = RenderMode.COMPASS }
    }

    /** Bridges from the loaded vector tiles: fallback input for flyover detection. */
    fun bridgesFromTiles(): List<BridgeLine> {
        val src = map.style?.getSourceAs<VectorSource>("openmaptiles") ?: return emptyList()
        return try {
            src.querySourceFeatures(arrayOf("transportation"), Expression.eq(get("brunnel"), literal("bridge")))
                .mapNotNull { f ->
                    val g = f.geometry() as? LineString ?: return@mapNotNull null
                    BridgeLine(null, g.coordinates().map { LatLon(it.latitude(), it.longitude()) })
                }
        } catch (e: Exception) { emptyList() }
    }

    fun onDestroy() {
        stopOrbit(); routeAnim?.cancel(); flyAnim?.cancel(); pulseAnim?.cancel()
    }

    // -------------------------------------------------------------- drawables

    private fun dp(v: Float) = v * context.resources.displayMetrics.density

    private fun destinationPin(): Bitmap {
        val w = dp(44f).toInt(); val h = dp(58f).toInt()
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val cx = w / 2f; val r = w * 0.42f; val cy = r + dp(2f)
        p.color = Color.argb(70, 0, 0, 0)
        c.drawOval(cx - r * 0.5f, h - dp(7f), cx + r * 0.5f, h.toFloat() - dp(1f), p)
        val path = Path().apply {
            moveTo(cx, h - dp(4f))
            cubicTo(cx - r * 0.35f, cy + r * 0.95f, cx - r, cy + r * 0.45f, cx - r, cy)
            arcTo(cx - r, cy - r, cx + r, cy + r, 180f, 180f, false)
            cubicTo(cx + r, cy + r * 0.45f, cx + r * 0.35f, cy + r * 0.95f, cx, h - dp(4f))
            close()
        }
        p.shader = android.graphics.LinearGradient(0f, 0f, 0f, h.toFloat(), Color.parseColor("#FF6B8B"), Color.parseColor("#E5245A"), Shader.TileMode.CLAMP)
        c.drawPath(path, p)
        p.shader = null; p.color = Color.WHITE
        c.drawCircle(cx, cy, r * 0.38f, p)
        return bmp
    }

    private fun originDot(): Bitmap {
        val s = dp(28f).toInt()
        val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp); val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = RadialGradient(s / 2f, s / 2f, s / 2f, Color.argb(120, 46, 230, 197), Color.TRANSPARENT, Shader.TileMode.CLAMP)
        c.drawCircle(s / 2f, s / 2f, s / 2f, p)
        p.shader = null; p.color = Color.WHITE; c.drawCircle(s / 2f, s / 2f, s * 0.26f, p)
        p.color = Color.parseColor("#2EE6C5"); c.drawCircle(s / 2f, s / 2f, s * 0.18f, p)
        return bmp
    }

    private fun flyoverBadge(): Bitmap {
        val s = dp(34f).toInt()
        val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp); val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = Color.parseColor("#1A1300"); c.drawCircle(s / 2f, s / 2f, s / 2f, p)
        p.color = Color.parseColor(StyleFactory.FLYOVER_AMBER); c.drawCircle(s / 2f, s / 2f, s / 2f - dp(2.5f), p)
        p.color = Color.parseColor("#1A1300"); p.style = Paint.Style.STROKE; p.strokeWidth = dp(2.6f); p.strokeCap = Paint.Cap.ROUND
        val arc = Path().apply { moveTo(s * 0.2f, s * 0.68f); quadTo(s * 0.5f, s * 0.18f, s * 0.8f, s * 0.68f) }
        c.drawPath(arc, p)
        c.drawLine(s * 0.36f, s * 0.47f, s * 0.36f, s * 0.75f, p)
        c.drawLine(s * 0.64f, s * 0.47f, s * 0.64f, s * 0.75f, p)
        return bmp
    }

    private fun List<LatLon>.toLineString(): LineString = LineString.fromLngLats(map { Point.fromLngLat(it.lon, it.lat) })

    private fun CameraSpec.toPosition() = CameraPosition.Builder()
        .target(LatLng(center.lat, center.lon)).zoom(zoom).tilt(pitch).bearing(bearing).build()

    companion object {
        private const val SRC_ROUTE = "vm-route"
        private const val SRC_FLYOVER_LINE = "vm-flyover-line"
        private const val SRC_FLYOVER_3D = "vm-flyover-3d"
        private const val SRC_BELOW = "vm-below"
        private const val SRC_POINTS = "vm-points"
        private const val SRC_FOCUS = "vm-focus"
        private const val SRC_DEST_PREVIEW = "vm-dest-preview"
        private const val L_ROUTE_GLOW = "vm-route-glow"
        private const val L_ROUTE_CASING = "vm-route-casing"
        private const val L_ROUTE = "vm-route"
        private const val L_BELOW = "vm-below"
        private const val L_FLYOVER_LINE = "vm-flyover-line"
        private const val L_FLYOVER_3D = "vm-flyover-3d"
        private const val L_FOCUS = "vm-focus"
        private const val L_POINTS = "vm-points"
        private const val L_DEST_PREVIEW = "vm-dest-preview"
        private const val IMG_DEST = "vm-dest"
        private const val IMG_ORIGIN = "vm-origin"
        private const val IMG_FLYOVER = "vm-flyover"
    }
}
