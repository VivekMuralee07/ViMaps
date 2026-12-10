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
import com.vimaps.app.routing.DeckBlock
import com.vimaps.app.routing.DeckLine
import com.vimaps.app.routing.Flyover3D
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
import org.maplibre.android.style.layers.PropertyFactory.fillExtrusionVerticalGradient
import org.maplibre.android.style.layers.PropertyFactory.iconAllowOverlap
import org.maplibre.android.style.layers.PropertyFactory.iconAnchor
import org.maplibre.android.style.layers.PropertyFactory.iconIgnorePlacement
import org.maplibre.android.style.layers.PropertyFactory.iconImage
import org.maplibre.android.style.layers.PropertyFactory.iconSize
import org.maplibre.android.style.layers.PropertyFactory.lineBlur
import org.maplibre.android.style.layers.PropertyFactory.lineCap
import org.maplibre.android.style.layers.PropertyFactory.lineColor
import org.maplibre.android.style.layers.PropertyFactory.iconRotate
import org.maplibre.android.style.layers.PropertyFactory.iconRotationAlignment
import org.maplibre.android.style.layers.PropertyFactory.iconPitchAlignment
import org.maplibre.android.style.layers.PropertyFactory.lineDasharray
import org.maplibre.android.style.layers.PropertyFactory.lineGradient
import org.maplibre.android.style.layers.PropertyFactory.lineJoin
import org.maplibre.android.style.layers.PropertyFactory.lineOpacity
import org.maplibre.android.style.layers.PropertyFactory.lineWidth
import org.maplibre.android.style.layers.PropertyFactory.textAnchor
import org.maplibre.android.style.layers.PropertyFactory.textIgnorePlacement
import org.maplibre.android.style.layers.PropertyFactory.textAllowOverlap
import org.maplibre.android.style.layers.PropertyFactory.textColor
import org.maplibre.android.style.layers.PropertyFactory.textField
import org.maplibre.android.style.layers.PropertyFactory.textFont
import org.maplibre.android.style.layers.PropertyFactory.textHaloColor
import org.maplibre.android.style.layers.PropertyFactory.textHaloWidth
import org.maplibre.android.style.layers.PropertyFactory.textMaxWidth
import org.maplibre.android.style.layers.PropertyFactory.textOffset
import org.maplibre.android.style.layers.PropertyFactory.textOpacity
import org.maplibre.android.style.layers.PropertyFactory.textOptional
import org.maplibre.android.style.layers.PropertyFactory.textSize
import org.maplibre.android.style.layers.PropertyFactory.visibility
import com.vimaps.app.data.Bengaluru
import com.vimaps.app.data.MetroNetwork
import com.vimaps.app.data.Place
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
    private var altPlans: List<RoutePlan> = emptyList()
    private var metro: MetroNetwork? = null
    private var metroVisible = true
    private var currentTrip: com.vimaps.app.routing.MetroTrip? = null
    private var currentExtras: com.vimaps.app.routing.RouteExtras? = null
    private var sun: Triple<Double, Double, MapMode>? = null
    private var landmarks: List<com.vimaps.app.data.LandmarkShape>? = null
    private var styleReady = false
    /** 3D flyover decks built from the tiles in view (see [refreshDecks]). */
    private var decks: List<DeckBlock> = emptyList()
    private var deckSignature: String? = null
    private val deckWorker = java.util.concurrent.Executors.newSingleThreadExecutor()
    private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private val deckRetry = Runnable { refreshDecks() }
    var onUserGesture: (() -> Unit)? = null

    init {
        map.uiSettings.apply {
            isCompassEnabled = true
            setCompassMargins(0, 260, 36, 0)
            // Keep the (required) MapLibre logo and data attribution visible above the bottom cards.
            val px = context.resources.displayMetrics.density
            // The MapLibre logo is optional (BSD licence) and sat in the middle of the map, under the
            // chips. The OpenStreetMap / imagery attribution stays: a small (i) on the right edge,
            // below the map buttons, and in full in About.
            isLogoEnabled = false
            isAttributionEnabled = true
            attributionGravity = android.view.Gravity.TOP or android.view.Gravity.END
            setAttributionMargins(0, (410 * px).toInt(), (24 * px).toInt(), 0)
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
        // Raise the flyovers in view once the camera settles, and again a moment later for
        // tiles that were still loading.
        map.addOnCameraIdleListener {
            refreshDecks()
            mainHandler.removeCallbacks(deckRetry)
            mainHandler.postDelayed(deckRetry, 1500)
        }
    }

    // ------------------------------------------------------------------ style

    fun applyStyle(styleJson: String, onReady: () -> Unit = {}) {
        styleReady = false
        map.setStyle(Style.Builder().fromJson(styleJson)) { style ->
            addRuntimeLayers(style)
            styleReady = true
            deckSignature = null
            decks = emptyList()
            mainHandler.postDelayed(deckRetry, 800)
            currentPlan?.let { showRoute(it, altPlans, animate = false) }
            showMetro(metro, metroVisible)
            currentTrip?.let { showTrip(it, fit = false) }
            currentExtras?.let { showExtras(it) }
            if (currentEats.first.isNotEmpty()) showEats(currentEats.first, currentEats.second)
            sun?.let { (az, alt, mode) -> applySun(az, alt, mode) }
            landmarks?.let { showLandmarks(it) }
            onReady()
        }
    }

    private fun addRuntimeLayers(style: Style) {
        style.addImage(IMG_DEST, destinationPin())
        style.addImage(IMG_ORIGIN, originDot())
        style.addImage(IMG_FLYOVER, flyoverBadge())
        style.addImage(IMG_LANDMARK, landmarkStar())
        com.vimaps.app.routing.PoiKind.entries.forEach { style.addImage("vm-poi-${it.name}", emojiBadge(it.emoji, "#FFFFFF")) }
        style.addImage(IMG_CAMERA, emojiBadge("📷", "#FFE1E1"))
        com.vimaps.app.data.EatKind.entries.forEach { style.addImage("vm-eat-${it.name}", emojiBadge(it.emoji, "#FFF4E8")) }
        style.addSource(GeoJsonSource(SRC_EXTRAS))
        // Nearby results cluster into a count bubble when zoomed out; the selected one never does.
        style.addSource(GeoJsonSource(SRC_EATS, org.maplibre.android.style.sources.GeoJsonOptions()
            .withCluster(true).withClusterRadius(44).withClusterMaxZoom(16)))
        style.addSource(GeoJsonSource(SRC_EATS_SEL))
        style.addSource(GeoJsonSource(SRC_LANDMARKS_3D))
        style.addSource(GeoJsonSource(SRC_ALTS))
        style.addSource(GeoJsonSource(SRC_TRIP))
        style.addSource(GeoJsonSource(SRC_TRIP_POINTS))
        style.addSource(GeoJsonSource(SRC_METRO_LINES))
        style.addSource(GeoJsonSource(SRC_METRO_STATIONS))
        style.addSource(GeoJsonSource(SRC_LANDMARKS, FeatureCollection.fromFeatures(
            Bengaluru.places.filter { it.category == Place.Category.LANDMARK || it.category == Place.Category.PARK }.map {
                Feature.fromGeometry(Point.fromLngLat(it.location.lon, it.location.lat)).also { f -> f.addStringProperty("name", it.name) }
            },
        )))

        style.addSource(GeoJsonSource(SRC_ROUTE, GeoJsonOptions().withLineMetrics(true)))
        style.addSource(GeoJsonSource(SRC_ROUTE_DONE))
        style.addSource(GeoJsonSource(SRC_MANEUVER))
        style.addSource(GeoJsonSource(SRC_MANEUVER_HEAD))
        style.addImage(IMG_ARROWHEAD, arrowHead())
        style.addSource(GeoJsonSource(SRC_FLYOVER_LINE))
        style.addSource(GeoJsonSource(SRC_FLYOVER_3D))
        style.addSource(GeoJsonSource(SRC_DECKS))
        style.addSource(GeoJsonSource(SRC_BELOW))
        style.addSource(GeoJsonSource(SRC_POINTS))
        style.addSource(GeoJsonSource(SRC_FOCUS))
        style.addSource(GeoJsonSource(SRC_DEST_PREVIEW))

        val labelsAbove = style.layers.firstOrNull { it is SymbolLayer }?.id

        val glow = LineLayer(L_ROUTE_GLOW, SRC_ROUTE).withProperties(
            lineColor("#2EE6C5"), lineWidth(Expression.interpolate(Expression.linear(), Expression.zoom(), Expression.stop(10, 10f), Expression.stop(18, 22f))),
            lineBlur(14f), lineOpacity(0.45f), lineCap(Property.LINE_CAP_ROUND), lineJoin(Property.LINE_JOIN_ROUND),
        )
        val casing = LineLayer(L_ROUTE_CASING, SRC_ROUTE).withProperties(
            lineColor("#06172B"), lineWidth(Expression.interpolate(Expression.linear(), Expression.zoom(), Expression.stop(10, 6f), Expression.stop(18, 15f))),
            lineCap(Property.LINE_CAP_ROUND), lineJoin(Property.LINE_JOIN_ROUND), lineOpacity(0.85f),
        )
        // Already-driven part of the route while navigating: thin and faded.
        val routeDone = LineLayer(L_ROUTE_DONE, SRC_ROUTE_DONE).withProperties(
            lineColor("#8A94A8"), lineOpacity(0.55f), lineCap(Property.LINE_CAP_ROUND), lineJoin(Property.LINE_JOIN_ROUND),
            lineWidth(Expression.interpolate(Expression.linear(), Expression.zoom(), Expression.stop(10, 2.5f), Expression.stop(18, 6.5f))),
        )
        val arrowWidth = Expression.interpolate(Expression.linear(), Expression.zoom(), Expression.stop(14, 4f), Expression.stop(18, 10f))
        val maneuverCasing = LineLayer(L_MANEUVER_CASING, SRC_MANEUVER).withProperties(
            lineColor("#0B3D33"), lineCap(Property.LINE_CAP_ROUND), lineJoin(Property.LINE_JOIN_ROUND),
            lineWidth(Expression.interpolate(Expression.linear(), Expression.zoom(), Expression.stop(14, 7f), Expression.stop(18, 15f))),
        ).also { it.minZoom = 14f }
        val maneuverLine = LineLayer(L_MANEUVER, SRC_MANEUVER).withProperties(
            lineColor("#FFFFFF"), lineCap(Property.LINE_CAP_ROUND), lineJoin(Property.LINE_JOIN_ROUND), lineWidth(arrowWidth),
        ).also { it.minZoom = 14f }
        val maneuverHead = SymbolLayer(L_MANEUVER_HEAD, SRC_MANEUVER_HEAD).withProperties(
            iconImage(IMG_ARROWHEAD), iconRotate(get("bearing")), iconAllowOverlap(true), iconIgnorePlacement(true),
            iconRotationAlignment(Property.ICON_ROTATION_ALIGNMENT_MAP), iconPitchAlignment(Property.ICON_PITCH_ALIGNMENT_MAP),
            iconSize(Expression.interpolate(Expression.linear(), Expression.zoom(), Expression.stop(14, 0.35f), Expression.stop(18, 1.1f))),
        ).also { it.minZoom = 14f }
        val line = LineLayer(L_ROUTE, SRC_ROUTE).withProperties(
            lineWidth(Expression.interpolate(Expression.linear(), Expression.zoom(), Expression.stop(10, 3.5f), Expression.stop(18, 10f))),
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
            fillExtrusionColor(StyleFactory.FLYOVER_AMBER), fillExtrusionBase(get("base")), fillExtrusionHeight(get("top")), fillExtrusionOpacity(1f),
        )
        // Every flyover in view, raised in 3D: concrete deck on piers.
        val deckLayer = FillExtrusionLayer(L_DECKS, SRC_DECKS).withProperties(
            fillExtrusionColor(deckColour(sun?.third ?: MapMode.CITY_3D)), fillExtrusionBase(get("base")), fillExtrusionHeight(get("top")),
            fillExtrusionOpacity(1f), fillExtrusionVerticalGradient(true),
        )
        deckLayer.minZoom = 14.5f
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

        // Namma Metro: each line in its own colour, white-ringed stations with names from zoom 13.
        val metroCasing = LineLayer(L_METRO_CASING, SRC_METRO_LINES).withProperties(
            lineColor("#FFFFFF"), lineOpacity(0.55f), lineCap(Property.LINE_CAP_ROUND), lineJoin(Property.LINE_JOIN_ROUND),
            lineWidth(Expression.interpolate(Expression.linear(), Expression.zoom(), Expression.stop(10, 3.5f), Expression.stop(16, 9f))),
        )
        val metroLine = LineLayer(L_METRO, SRC_METRO_LINES).withProperties(
            lineColor(Expression.toColor(get("colour"))), lineCap(Property.LINE_CAP_ROUND), lineJoin(Property.LINE_JOIN_ROUND),
            lineWidth(Expression.interpolate(Expression.linear(), Expression.zoom(), Expression.stop(10, 2f), Expression.stop(16, 5.5f))),
        )
        val metroStations = CircleLayer(L_METRO_STATIONS, SRC_METRO_STATIONS).withProperties(
            circleColor("#FFFFFF"), circleStrokeColor("#5B3FD6"), circleStrokeWidth(2.2f),
            circleRadius(Expression.interpolate(Expression.linear(), Expression.zoom(), Expression.stop(11, 2.5f), Expression.stop(16, 6f))),
        ).withProperties(circlePitchAlignment(Property.CIRCLE_PITCH_ALIGNMENT_MAP))
        metroStations.minZoom = 11.5f
        val metroLabels = SymbolLayer(L_METRO_LABELS, SRC_METRO_STATIONS).withProperties(
            textField(get("name")), textFont(arrayOf("Noto Sans Bold")), textSize(11.5f), textColor("#3A2A9C"),
            textHaloColor("#FFFFFF"), textHaloWidth(1.6f), textAnchor(Property.TEXT_ANCHOR_TOP), textOffset(arrayOf(0f, 0.9f)), textOptional(true),
        )
        metroLabels.minZoom = 13.2f
        // Alternative routes: dimmed, tappable lines under the chosen one.
        val alts = LineLayer(L_ALTS, SRC_ALTS).withProperties(
            lineColor("#9FB0D0"), lineOpacity(0.75f), lineCap(Property.LINE_CAP_ROUND), lineJoin(Property.LINE_JOIN_ROUND),
            lineWidth(Expression.interpolate(Expression.linear(), Expression.zoom(), Expression.stop(10, 4f), Expression.stop(18, 12f))),
        )
        val altsCasing = LineLayer(L_ALTS_CASING, SRC_ALTS).withProperties(
            lineColor("#1A2440"), lineOpacity(0.6f), lineCap(Property.LINE_CAP_ROUND), lineJoin(Property.LINE_JOIN_ROUND),
            lineWidth(Expression.interpolate(Expression.linear(), Expression.zoom(), Expression.stop(10, 6.5f), Expression.stop(18, 17f))),
        )
        // Famous Bengaluru landmarks: a gold star with its name, on top of the 3D city.
        val landmarks = SymbolLayer(L_LANDMARKS, SRC_LANDMARKS).withProperties(
            iconImage(IMG_LANDMARK), iconAllowOverlap(true), iconSize(Expression.interpolate(Expression.linear(), Expression.zoom(), Expression.stop(11, 0.55f), Expression.stop(16, 1f))),
            textField(get("name")), textFont(arrayOf("Noto Sans Bold")), textSize(12.5f), textColor("#FFD37A"),
            textHaloColor("#2A1A00"), textHaloWidth(1.8f), textAnchor(Property.TEXT_ANCHOR_TOP), textOffset(arrayOf(0f, 1.1f)), textOptional(true),
        )
        landmarks.minZoom = 11f

        if (labelsAbove != null) {
            style.addLayerBelow(metroCasing, labelsAbove)
            style.addLayerAbove(metroLine, L_METRO_CASING)
            style.addLayerAbove(altsCasing, L_METRO)
            style.addLayerAbove(alts, L_ALTS_CASING)
            style.addLayerBelow(glow, labelsAbove)
            style.addLayerAbove(casing, L_ROUTE_GLOW)
            style.addLayerAbove(line, L_ROUTE_CASING)
            style.addLayerBelow(routeDone, L_ROUTE_GLOW)
        } else {
            style.addLayer(metroCasing); style.addLayer(metroLine); style.addLayer(altsCasing); style.addLayer(alts)
            style.addLayer(routeDone); style.addLayer(glow); style.addLayer(casing); style.addLayer(line)
        }
        // The next turn as a white arrow painted on the road (driving and walking navigation).
        style.addLayerAbove(maneuverCasing, L_ROUTE)
        style.addLayerAbove(maneuverLine, L_MANEUVER_CASING)
        style.addLayerAbove(maneuverHead, L_MANEUVER)
        style.addLayer(metroStations)
        style.addLayer(metroLabels)
        style.addLayer(landmarks)

        // Metro trip: rides in the line's colour, walks dotted, auto/cab legs dashed amber.
        val tripRideCasing = LineLayer(L_TRIP_RIDE_CASING, SRC_TRIP).withProperties(
            lineColor("#FFFFFF"), lineCap(Property.LINE_CAP_ROUND), lineJoin(Property.LINE_JOIN_ROUND),
            lineWidth(Expression.interpolate(Expression.linear(), Expression.zoom(), Expression.stop(10, 8f), Expression.stop(16, 16f))),
        ).withFilter(Expression.eq(get("kind"), literal("RIDE")))
        val tripRide = LineLayer(L_TRIP_RIDE, SRC_TRIP).withProperties(
            lineColor(Expression.toColor(get("colour"))), lineCap(Property.LINE_CAP_ROUND), lineJoin(Property.LINE_JOIN_ROUND),
            lineWidth(Expression.interpolate(Expression.linear(), Expression.zoom(), Expression.stop(10, 5f), Expression.stop(16, 11f))),
        ).withFilter(Expression.eq(get("kind"), literal("RIDE")))
        val tripWalk = LineLayer(L_TRIP_WALK, SRC_TRIP).withProperties(
            lineColor("#E8F0FF"), lineCap(Property.LINE_CAP_ROUND), lineWidth(4.5f), lineDasharray(arrayOf(0.1f, 1.8f)),
        ).withFilter(Expression.any(Expression.eq(get("kind"), literal("WALK")), Expression.eq(get("kind"), literal("CHANGE"))))
        val tripAuto = LineLayer(L_TRIP_AUTO, SRC_TRIP).withProperties(
            lineColor(StyleFactory.FLYOVER_AMBER), lineWidth(4.5f), lineDasharray(arrayOf(2f, 1.4f)), lineOpacity(0.95f),
        ).withFilter(Expression.eq(get("kind"), literal("AUTO")))
        val isEnd = Expression.eq(get("end"), literal(true))
        val tripStops = CircleLayer(L_TRIP_STOPS, SRC_TRIP_POINTS).withProperties(
            circleColor("#FFFFFF"), circleStrokeColor(Expression.toColor(get("colour"))),
            circleStrokeWidth(Expression.switchCase(isEnd, literal(3f), literal(2f))),
            circleRadius(Expression.interpolate(Expression.linear(), Expression.zoom(),
                Expression.stop(10, Expression.switchCase(isEnd, literal(3.5f), literal(2f))),
                Expression.stop(16, Expression.switchCase(isEnd, literal(7f), literal(4.5f))))),
            circlePitchAlignment(Property.CIRCLE_PITCH_ALIGNMENT_MAP),
        )
        val tripStopNames = SymbolLayer(L_TRIP_STOP_NAMES, SRC_TRIP_POINTS).withProperties(
            textField(get("name")), textFont(arrayOf("Noto Sans Regular")), textAnchor(Property.TEXT_ANCHOR_LEFT), textOffset(arrayOf(0.9f, 0f)),
            textSize(Expression.switchCase(isEnd, literal(12.5f), literal(10.5f))), textColor("#FFFFFF"), textHaloColor("#CC101828"), textHaloWidth(1.5f),
            textOptional(true), textMaxWidth(9f),
            // Board/alight names from zoom 11; the stops in between from zoom 13.
            textOpacity(Expression.step(Expression.zoom(), Expression.switchCase(isEnd, literal(1f), literal(0f)), Expression.stop(13, 1f))),
        )
        // Places along the route (petrol, EV, toilets) and speed cameras.
        style.addLayer(SymbolLayer(L_EXTRAS, SRC_EXTRAS).withProperties(
            iconImage(get("icon")), iconAllowOverlap(true), iconIgnorePlacement(true),
            iconSize(Expression.interpolate(Expression.linear(), Expression.zoom(), Expression.stop(11, 0.55f), Expression.stop(16, 0.9f))),
        ).also { it.minZoom = 11.5f })
        // Nearby places around a destination, with names; groups of close ones as a count bubble.
        val hasCount = Expression.has("point_count")
        style.addLayer(CircleLayer(L_EATS_CLUSTER, SRC_EATS).withProperties(
            circleColor("#0FB49A"), circleOpacity(0.92f), circleStrokeColor("#FFFFFF"), circleStrokeWidth(2.5f),
            circleRadius(Expression.step(get("point_count"), literal(15f), Expression.stop(10, 19f), Expression.stop(30, 23f))),
        ).withFilter(hasCount))
        style.addLayer(SymbolLayer(L_EATS_COUNT, SRC_EATS).withProperties(
            textField(Expression.toString(get("point_count"))), textSize(13f), textFont(arrayOf("Noto Sans Bold")),
            textColor("#FFFFFF"), textAllowOverlap(true), textIgnorePlacement(true),
        ).withFilter(hasCount))
        val eatLabels = arrayOf(
            iconImage(get("icon")), iconAllowOverlap(true),
            textField(get("name")), textSize(11f), textOffset(arrayOf(0f, 1.6f)), textFont(arrayOf("Noto Sans Regular")), textAnchor(Property.TEXT_ANCHOR_TOP),
            textColor("#FFFFFF"), textHaloColor("#B0101828"), textHaloWidth(1.4f), textOptional(true), textMaxWidth(8f),
        )
        style.addLayer(SymbolLayer(L_EATS, SRC_EATS).withProperties(*eatLabels, iconSize(0.85f)).withFilter(Expression.not(hasCount)))
        style.addLayer(SymbolLayer(L_EATS_SEL, SRC_EATS_SEL).withProperties(*eatLabels, iconSize(1.25f), textAllowOverlap(true)))

        // Landmarks: their real OpenStreetMap outlines in warm sandstone, drawn slightly larger
        // than the plain grey building so they cover it, and Vidhana Soudha's dome on top.
        val lm = FillExtrusionLayer(L_LANDMARK_BUILDINGS, SRC_LANDMARKS_3D).withProperties(
            fillExtrusionColor(get("colour")), fillExtrusionHeight(get("top")), fillExtrusionBase(get("base")), fillExtrusionOpacity(1f),
        )
        lm.minZoom = 13.5f
        style.addLayer(lm)
        style.addLayer(deckLayer)

        style.addLayer(tripAuto)
        style.addLayer(tripWalk)
        style.addLayer(tripRideCasing)
        style.addLayer(tripRide)
        style.addLayer(tripStops)
        style.addLayer(tripStopNames)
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
        // A slow quarter turn, then the map holds still: an endless orbit kept the phone
        // redrawing the 3D map at full frame rate while it sat on the home screen.
        val saver = (context.getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager)?.isPowerSaveMode == true
        if (saver) return
        orbit = ValueAnimator.ofFloat(0f, 90f).apply {
            duration = 60_000
            interpolator = android.view.animation.DecelerateInterpolator()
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

    /**
     * An instant "Near 80 Feet Road, Koramangala" for a tapped spot, from the map tiles already on
     * the phone: the nearest named road (within 150 m) and the nearest neighbourhood name. The
     * full street address from the search service replaces it when that answers.
     */
    fun describeSpot(p: LatLon): String? {
        val src = map.style?.getSourceAs<VectorSource>("openmaptiles") ?: return null
        val road = try {
            src.querySourceFeatures(arrayOf("transportation_name"), null).mapNotNull { f ->
                val name = featureName(f) ?: return@mapNotNull null
                val lines = when (val g = f.geometry()) {
                    is LineString -> listOf(g.coordinates())
                    is org.maplibre.geojson.MultiLineString -> g.coordinates()
                    else -> return@mapNotNull null
                }
                val d = lines.filter { it.size >= 2 }.minOfOrNull { l ->
                    // Cheap reject: lines whose box is well away from the tap.
                    if (l.none { kotlin.math.abs(it.latitude() - p.lat) < 0.004 && kotlin.math.abs(it.longitude() - p.lon) < 0.004 }) Double.MAX_VALUE
                    else Geo.snap(p, l.map { LatLon(it.latitude(), it.longitude()) }).distance
                } ?: return@mapNotNull null
                name to d
            }.filter { it.second < 150 }.minByOrNull { it.second }?.first
        } catch (e: Exception) { null }
        val area = try {
            src.querySourceFeatures(arrayOf("place"), null).mapNotNull { f ->
                val cls = runCatching { f.getStringProperty("class") }.getOrNull()
                if (cls !in setOf("suburb", "neighbourhood", "quarter", "village", "hamlet")) return@mapNotNull null
                val g = f.geometry() as? Point ?: return@mapNotNull null
                val name = featureName(f) ?: return@mapNotNull null
                name to Geo.distance(p, LatLon(g.latitude(), g.longitude()))
            }.filter { it.second < 2_500 }.minByOrNull { it.second }?.first
        } catch (e: Exception) { null }
        return when {
            road != null && area != null && !road.contains(area) -> "Near $road, $area"
            road != null -> "Near $road"
            area != null -> area
            else -> null
        }
    }

    /** Where the map is looking. */
    fun center(): LatLon? = map.cameraPosition.target?.let { LatLon(it.latitude, it.longitude) }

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

    /** Namma Metro overlay (lines + stations); hidden when [visible] is false. */
    fun showMetro(net: MetroNetwork?, visible: Boolean) {
        metro = net; metroVisible = visible
        val style = map.style ?: return
        if (!styleReady) return
        style.getSourceAs<GeoJsonSource>(SRC_METRO_LINES)?.setGeoJson(FeatureCollection.fromFeatures(
            net?.lines.orEmpty().flatMap { line ->
                line.segments.map { seg ->
                    Feature.fromGeometry(seg.toLineString()).also { it.addStringProperty("colour", line.colour); it.addStringProperty("name", line.name) }
                }
            },
        ))
        style.getSourceAs<GeoJsonSource>(SRC_METRO_STATIONS)?.setGeoJson(FeatureCollection.fromFeatures(
            net?.stations.orEmpty().map { st ->
                Feature.fromGeometry(Point.fromLngLat(st.location.lon, st.location.lat)).also { it.addStringProperty("name", st.name) }
            },
        ))
        val v = if (visible) Property.VISIBLE else Property.NONE
        listOf(L_METRO_CASING, L_METRO, L_METRO_STATIONS, L_METRO_LABELS).forEach { style.getLayer(it)?.setProperties(visibility(v)) }
    }

    /** Sun-driven lighting: the light comes from where the sun is, warmer when it's low. */
    fun applySun(azimuth: Double, altitude: Double, mode: MapMode) {
        sun = Triple(azimuth, altitude, mode)
        (map.style?.getLayer(L_DECKS) as? FillExtrusionLayer)?.setProperties(fillExtrusionColor(deckColour(mode)))
        val light = map.style?.light ?: return
        val l = StyleFactory.sunLight(mode, azimuth, altitude)
        runCatching {
            light.setAnchor("map")
            val pos = l.getJSONArray("position")
            light.setPosition(org.maplibre.android.style.light.Position(pos.getDouble(0).toFloat(), pos.getDouble(1).toFloat(), pos.getDouble(2).toFloat()))
            light.setColor(l.getString("color"))
            light.setIntensity(l.getDouble("intensity").toFloat())
        }
    }

    /** Petrol pumps, EV chargers, toilets and speed cameras along the shown route. */
    fun showExtras(extras: com.vimaps.app.routing.RouteExtras?) {
        currentExtras = extras
        val style = map.style ?: return
        if (!styleReady) return
        val plan = currentPlan
        val feats = ArrayList<Feature>()
        extras?.pois?.forEach { p ->
            feats += Feature.fromGeometry(Point.fromLngLat(p.location.lon, p.location.lat)).also { it.addStringProperty("icon", "vm-poi-${p.kind.name}") }
        }
        if (plan != null) extras?.cameras?.forEach { d ->
            val at = Geo.along(plan.route.geometry, plan.route.cumulative, d)
            feats += Feature.fromGeometry(Point.fromLngLat(at.lon, at.lat)).also { it.addStringProperty("icon", IMG_CAMERA) }
        }
        style.getSourceAs<GeoJsonSource>(SRC_EXTRAS)?.setGeoJson(FeatureCollection.fromFeatures(feats))
    }

    private var currentEats: Pair<List<com.vimaps.app.data.Eatery>, String?> = emptyList<com.vimaps.app.data.Eatery>() to null

    /** Food place markers; an empty list clears them. */
    fun showEats(eats: List<com.vimaps.app.data.Eatery>, selected: String?) {
        currentEats = eats to selected
        val style = map.style ?: return
        if (!styleReady) return
        fun feature(e: com.vimaps.app.data.Eatery) = Feature.fromGeometry(Point.fromLngLat(e.location.lon, e.location.lat)).also {
            it.addStringProperty("icon", "vm-eat-${e.kind.name}"); it.addStringProperty("name", e.name)
        }
        val (sel, rest) = eats.partition { it.id == selected }
        style.getSourceAs<GeoJsonSource>(SRC_EATS)?.setGeoJson(FeatureCollection.fromFeatures(rest.map(::feature)))
        style.getSourceAs<GeoJsonSource>(SRC_EATS_SEL)?.setGeoJson(FeatureCollection.fromFeatures(sel.map(::feature)))
    }

    /** If a tap hit a group of nearby places, zoom in on it and return true. */
    fun zoomIntoCluster(screen: android.graphics.PointF): Boolean {
        val r = 20f * context.resources.displayMetrics.density
        val box = android.graphics.RectF(screen.x - r, screen.y - r, screen.x + r, screen.y + r)
        val f = runCatching { map.queryRenderedFeatures(box, L_EATS_CLUSTER) }.getOrNull()?.firstOrNull() ?: return false
        val pt = f.geometry() as? Point ?: return false
        val zoom = runCatching {
            map.style?.getSourceAs<GeoJsonSource>(SRC_EATS)?.getClusterExpansionZoom(f)?.toDouble()
        }.getOrNull() ?: (map.cameraPosition.zoom + 2)
        map.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(pt.latitude(), pt.longitude()), zoom.coerceAtMost(18.0) + 0.3), 450)
        return true
    }

    private fun isNightStyle(style: Style) = runCatching { style.json.contains("ViMaps Night") }.getOrDefault(false)

    /** Landmark buildings in sandstone (gold at night), with stacked-ring domes. */
    fun showLandmarks(shapes: List<com.vimaps.app.data.LandmarkShape>) {
        landmarks = shapes
        val style = map.style ?: return
        if (!styleReady) return
        val night = isNightStyle(style)
        val stone = if (night) "#FFC85A" else "#F1D3A0"
        val light = if (night) "#FFE3A6" else "#F7E6C8"
        val feats = ArrayList<Feature>()
        fun add(ring: List<LatLon>, base: Double, top: Double, colour: String) {
            feats += Feature.fromGeometry(Polygon.fromLngLats(listOf(ring.map { Point.fromLngLat(it.lon, it.lat) }))).also {
                it.addNumberProperty("base", base); it.addNumberProperty("top", top); it.addStringProperty("colour", colour)
            }
        }
        fun circle(c: LatLon, r: Double) = (0..32).map { i ->
            val a = Math.toRadians(i * 360.0 / 32)
            LatLon(c.lat + r * Math.cos(a) / 111_320.0, c.lon + r * Math.sin(a) / (111_320.0 * Math.cos(Math.toRadians(c.lat))))
        }
        for (sh in shapes) {
            add(grow(sh.outline, 0.6), sh.minHeight, sh.height + 0.6, stone)
            val d = sh.dome ?: continue
            val roof = sh.height + 0.6
            val r = d.radius
            val drumTop = roof + 4
            add(circle(d.centre, r * 0.85), roof, drumTop, stone)
            val domeH = (d.top - 7 - drumTop).coerceAtLeast(6.0)
            val steps = 8
            for (k in 0 until steps) {
                val t0 = Math.PI / 2 * k / steps; val t1 = Math.PI / 2 * (k + 1) / steps
                add(circle(d.centre, r * Math.cos(t0)), drumTop + domeH * Math.sin(t0), drumTop + domeH * Math.sin(t1), light)
            }
            add(circle(d.centre, 1.8), drumTop + domeH, drumTop + domeH + 3.5, stone)
            add(circle(d.centre, 0.5), drumTop + domeH + 3.5, d.top, "#C9A24A")
        }
        style.getSourceAs<GeoJsonSource>(SRC_LANDMARKS_3D)?.setGeoJson(FeatureCollection.fromFeatures(feats))
    }

    /** Pushes each vertex [m] metres away from the outline's centre. */
    private fun grow(ring: List<LatLon>, m: Double): List<LatLon> {
        val c = LatLon(ring.map { it.lat }.average(), ring.map { it.lon }.average())
        return ring.map { p ->
            val d = Geo.distance(c, p).coerceAtLeast(1.0)
            val k = (d + m) / d
            LatLon(c.lat + (p.lat - c.lat) * k, c.lon + (p.lon - c.lon) * k)
        }
    }

    private fun emojiBadge(emoji: String, bg: String): Bitmap {
        val s = dp(30f).toInt()
        val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp); val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = Color.argb(90, 0, 0, 0); c.drawCircle(s / 2f, s / 2f + dp(1f), s / 2f - dp(1f), p)
        p.color = Color.parseColor(bg); c.drawCircle(s / 2f, s / 2f, s / 2f - dp(2f), p)
        p.textSize = s * 0.5f; p.textAlign = Paint.Align.CENTER
        val fm = p.fontMetrics
        c.drawText(emoji, s / 2f, s / 2f - (fm.ascent + fm.descent) / 2, p)
        return bmp
    }

    /** Draws a metro trip; null clears it. */
    fun showTrip(trip: com.vimaps.app.routing.MetroTrip?, fit: Boolean = true) {
        currentTrip = trip
        val style = map.style ?: return
        if (!styleReady) return
        val legs = trip?.legs.orEmpty()
        style.getSourceAs<GeoJsonSource>(SRC_TRIP)?.setGeoJson(FeatureCollection.fromFeatures(
            legs.filter { it.path.size >= 2 }.map { leg ->
                Feature.fromGeometry(leg.path.toLineString()).also {
                    it.addStringProperty("kind", leg.kind.name)
                    it.addStringProperty("colour", leg.lineColour ?: "#8F6BFF")
                }
            },
        ))
        val pts = ArrayList<Feature>()
        // Every station along each ride: boarding and alighting larger and always labelled,
        // the stops in between smaller, labelled when zoomed in.
        legs.filter { it.kind == com.vimaps.app.routing.TripLegKind.RIDE }.forEach { leg ->
            val locs = leg.stopLocations.ifEmpty { listOf(leg.from, leg.to) }
            locs.forEachIndexed { k, p ->
                val end = k == 0 || k == locs.lastIndex
                pts += Feature.fromGeometry(Point.fromLngLat(p.lon, p.lat)).also {
                    it.addStringProperty("colour", leg.lineColour ?: "#8F6BFF")
                    it.addBooleanProperty("end", end)
                    leg.stopNames.getOrNull(k)?.let { n -> it.addStringProperty("name", n.substringBefore(",").substringBefore(" (")) }
                }
            }
        }
        style.getSourceAs<GeoJsonSource>(SRC_TRIP_POINTS)?.setGeoJson(FeatureCollection.fromFeatures(pts))
        // Start and destination markers.
        val ends = if (trip == null || legs.isEmpty()) emptyList() else listOf(
            Feature.fromGeometry(Point.fromLngLat(legs.first().from.lon, legs.first().from.lat)).also { it.addStringProperty("icon", IMG_ORIGIN) },
            Feature.fromGeometry(Point.fromLngLat(legs.last().to.lon, legs.last().to.lat)).also { it.addStringProperty("icon", IMG_DEST) },
        )
        if (trip != null) style.getSourceAs<GeoJsonSource>(SRC_POINTS)?.setGeoJson(FeatureCollection.fromFeatures(ends))
        if (trip != null && fit) {
            stopOrbit()
            showDestinationPreview(null)
            val b = LatLngBounds.Builder()
            legs.flatMap { it.path }.forEach { b.include(LatLng(it.lat, it.lon)) }
            runCatching { b.build() }.getOrNull()?.let { bounds ->
                val pos = map.getCameraForLatLngBounds(bounds, intArrayOf(120, 420, 120, 900)) ?: return@let
                map.animateCamera(CameraUpdateFactory.newCameraPosition(CameraPosition.Builder(pos).tilt(35.0).bearing(0.0).build()), 1800)
            }
        }
    }

    /** The alternative route under a tap, if any. */
    fun alternativeAt(screen: android.graphics.PointF): RoutePlan? {
        if (altPlans.isEmpty()) return null
        val r = 18f * context.resources.displayMetrics.density
        val box = android.graphics.RectF(screen.x - r, screen.y - r, screen.x + r, screen.y + r)
        val f = runCatching { map.queryRenderedFeatures(box, L_ALTS) }.getOrNull()?.firstOrNull() ?: return null
        val i = runCatching { f.getNumberProperty("i").toInt() }.getOrNull() ?: return null
        return altPlans.getOrNull(i)
    }

    fun showRoute(plan: RoutePlan, alternatives: List<RoutePlan> = emptyList(), animate: Boolean = true, fit: Boolean = animate) {
        currentPlan = plan
        altPlans = alternatives
        val style = map.style ?: return
        if (!styleReady) return
        stopOrbit()
        showDestinationPreview(null)
        val route = plan.route
        style.getSourceAs<GeoJsonSource>(SRC_ALTS)?.setGeoJson(FeatureCollection.fromFeatures(
            alternatives.mapIndexed { i, alt -> Feature.fromGeometry(alt.route.geometry.toLineString()).also { it.addNumberProperty("i", i) } },
        ))

        style.getSourceAs<GeoJsonSource>(SRC_FLYOVER_LINE)?.setGeoJson(FeatureCollection.fromFeatures(
            plan.flyovers.filter { it.onRoute }.map { Feature.fromGeometry(it.geometry.toLineString()) },
        ))
        showRibbons()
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

        listOf(SRC_ROUTE_DONE, SRC_MANEUVER, SRC_MANEUVER_HEAD).forEach {
            style.getSourceAs<GeoJsonSource>(it)?.setGeoJson(FeatureCollection.fromFeatures(emptyList()))
        }
        val routeSrc = style.getSourceAs<GeoJsonSource>(SRC_ROUTE) ?: return
        routeAnim?.cancel()
        if (fit) fitRoute(plan, alternatives)
        if (!animate) {
            routeSrc.setGeoJson(Feature.fromGeometry(route.geometry.toLineString()))
            return
        }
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

    /**
     * Navigation progress: the route ahead stays coloured, the part already covered fades, and
     * the next turn (when it's a real turn within 600 m) gets an arrow painted on the road.
     */
    fun showProgress(travelled: Double, turnAt: Double?) {
        val plan = currentPlan ?: return
        val style = map.style ?: return
        if (!styleReady) return
        routeAnim?.cancel()
        val g = plan.route.geometry
        val cum = plan.route.cumulative
        val total = cum.last()
        val t = travelled.coerceIn(0.0, total)
        style.getSourceAs<GeoJsonSource>(SRC_ROUTE)?.setGeoJson(Feature.fromGeometry(Geo.slice(g, cum, t, total + 1).toLineString()))
        style.getSourceAs<GeoJsonSource>(SRC_ROUTE_DONE)?.setGeoJson(
            if (t < 5) FeatureCollection.fromFeatures(emptyList()) else FeatureCollection.fromFeature(Feature.fromGeometry(Geo.slice(g, cum, 0.0, t).toLineString())),
        )
        val arrow = turnAt?.takeIf { it - t in 0.0..600.0 }?.let { at ->
            Geo.slice(g, cum, (at - 30).coerceAtLeast(t), (at + 22).coerceAtMost(total)).takeIf { it.size >= 2 }
        }
        if (arrow == null) {
            style.getSourceAs<GeoJsonSource>(SRC_MANEUVER)?.setGeoJson(FeatureCollection.fromFeatures(emptyList()))
            style.getSourceAs<GeoJsonSource>(SRC_MANEUVER_HEAD)?.setGeoJson(FeatureCollection.fromFeatures(emptyList()))
            return
        }
        val tip = arrow.last()
        val back = arrow.lastOrNull { Geo.distance(it, tip) > 3 } ?: arrow.first()
        style.getSourceAs<GeoJsonSource>(SRC_MANEUVER)?.setGeoJson(Feature.fromGeometry(arrow.toLineString()))
        style.getSourceAs<GeoJsonSource>(SRC_MANEUVER_HEAD)?.setGeoJson(
            Feature.fromGeometry(Point.fromLngLat(tip.lon, tip.lat)).also { it.addNumberProperty("bearing", Geo.bearing(back, tip)) },
        )
    }

    fun clearRoute() {
        currentPlan = null
        altPlans = emptyList()
        routeAnim?.cancel(); flyAnim?.cancel(); pulseAnim?.cancel()
        val style = map.style ?: return
        currentExtras = null
        listOf(SRC_ROUTE, SRC_ROUTE_DONE, SRC_MANEUVER, SRC_MANEUVER_HEAD, SRC_ALTS, SRC_EXTRAS, SRC_FLYOVER_LINE, SRC_FLYOVER_3D, SRC_BELOW, SRC_POINTS, SRC_FOCUS).forEach {
            style.getSourceAs<GeoJsonSource>(it)?.setGeoJson(FeatureCollection.fromFeatures(emptyList()))
        }
    }

    /** Navigation overview: the part of the route still ahead, between the banner and the bottom bar. */
    fun overview(plan: RoutePlan, travelled: Double) {
        val cum = plan.route.cumulative
        val rest = Geo.slice(plan.route.geometry, cum, travelled, cum.last())
        if (rest.size < 2) return
        val b = LatLngBounds.Builder()
        rest.forEach { b.include(LatLng(it.lat, it.lon)) }
        val px = context.resources.displayMetrics.density
        val pos = map.getCameraForLatLngBounds(b.build(), intArrayOf((40 * px).toInt(), (230 * px).toInt(), (40 * px).toInt(), (150 * px).toInt())) ?: return
        map.animateCamera(CameraUpdateFactory.newCameraPosition(CameraPosition.Builder(pos).tilt(0.0).bearing(0.0).build()), 1200)
    }

    fun fitRoute(plan: RoutePlan, alternatives: List<RoutePlan> = emptyList(), bottomPaddingPx: Int = 900) {
        val b = LatLngBounds.Builder()
        (listOf(plan) + alternatives).forEach { p -> p.route.geometry.forEach { b.include(LatLng(it.lat, it.lon)) } }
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
        var zoom = map.cameraPosition.zoom.coerceIn(15.5, 17.2)
        var tilt = map.cameraPosition.tilt
        var lastProgress = -1.0
        flyAnim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = (total / 1000.0 * 4200).toLong().coerceIn(18_000, 75_000)
            // Ease in and out of the drive, constant speed in between.
            interpolator = android.view.animation.PathInterpolator(0.35f, 0f, 0.65f, 1f)
            addUpdateListener {
                val d = total * (it.animatedValue as Float)
                // The camera looks at a point slightly ahead, so turns are anticipated, not chased.
                val p = Geo.along(route.geometry, cum, min(total, d + 25))
                val behind = Geo.along(route.geometry, cum, (d - 40).coerceAtLeast(0.0))
                val ahead = Geo.along(route.geometry, cum, min(total, d + 260))
                if (behind != ahead) {
                    val target = Geo.bearing(behind, ahead)
                    val delta = ((target - bearing + 540) % 360) - 180
                    bearing = (bearing + delta * 0.05 + 360) % 360
                }
                val onFly = plan.flyovers.any { f -> f.onRoute && d + 80 in f.startDistance..f.endDistance }
                // Rise up and tilt further while on a flyover, glide back down after it.
                zoom += ((if (onFly) 16.4 else 17.0) - zoom) * 0.04
                tilt += ((if (onFly) 72.0 else 64.0) - tilt) * 0.05
                map.moveCamera(CameraUpdateFactory.newCameraPosition(
                    CameraPosition.Builder().target(LatLng(p.lat, p.lon)).zoom(zoom).tilt(tilt).bearing(bearing).build(),
                ))
                // Step highlight updates a few times a second, not every frame.
                if (abs(d - lastProgress) > 15) { lastProgress = d; onProgress(d) }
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
                            // A real navigation arrow while following (GPS mode); a dot with a
                            // heading notch otherwise; both over a soft teal halo.
                            .gpsDrawable(com.vimaps.app.R.drawable.vm_puck_nav)
                            .foregroundDrawable(com.vimaps.app.R.drawable.vm_puck_dot)
                            .foregroundDrawableStale(com.vimaps.app.R.drawable.vm_puck_dot)
                            .bearingDrawable(com.vimaps.app.R.drawable.vm_puck_heading)
                            .backgroundDrawable(com.vimaps.app.R.drawable.vm_puck_halo)
                            .backgroundDrawableStale(com.vimaps.app.R.drawable.vm_puck_halo)
                            .elevation(0f)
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

    /** Walking: a closer, less steep follow camera than driving. */
    var walking = false

    private var trackZoom = 0.0

    /**
     * Moves your arrow and, while following, the camera: heading-up, your arrow in the lower part
     * of the screen so more of the road ahead shows, closer in at low speed and further out on
     * fast roads (eased, so it doesn't pump in and out at every speed change).
     */
    fun updateUserLocation(location: Location, follow: Boolean, speedKmh: Double? = null) {
        val lc = map.locationComponent
        if (!lc.isLocationComponentActivated) enableLocationPuck()
        if (!lc.isLocationComponentActivated) return
        lc.forceLocationUpdate(location)
        if (follow) {
            if (lc.renderMode != RenderMode.GPS) lc.renderMode = RenderMode.GPS
            if (lc.cameraMode != CameraMode.TRACKING_GPS) { lc.cameraMode = CameraMode.TRACKING_GPS; trackZoom = 0.0 }
            val v = speedKmh ?: 0.0
            val zoom = when {
                walking -> 18.2
                v < 15 -> 17.6
                v < 40 -> 17.1
                v < 70 -> 16.6
                else -> 16.1
            }
            if (kotlin.math.abs(zoom - trackZoom) > 0.2) {
                trackZoom = zoom
                lc.zoomWhileTracking(zoom, 1200)
                lc.tiltWhileTracking(if (walking) 50.0 else 58.0, 1200)
                // Push the arrow down to about two thirds of the way down the map.
                val h = map.height.toDouble().takeIf { it > 0 } ?: (context.resources.displayMetrics.heightPixels.toDouble())
                lc.paddingWhileTracking(doubleArrayOf(0.0, h * 0.38, 0.0, 0.0), 1200)
            }
        }
    }

    /** Start following straight away from the last position, not at the next GPS fix. */
    fun followNow() {
        val lc = map.locationComponent
        if (!lc.isLocationComponentActivated) return
        lc.lastKnownLocation?.let { updateUserLocation(it, true, if (it.hasSpeed()) it.speed * 3.6 else null) }
    }

    fun stopFollowing() {
        val lc = map.locationComponent
        if (lc.isLocationComponentActivated) { lc.cameraMode = CameraMode.NONE; lc.renderMode = RenderMode.COMPASS }
        trackZoom = 0.0
    }

    /**
     * Reads the bridges in the loaded tiles and turns them into 3D decks on a worker thread.
     * Skipped below zoom 14 and when nothing new has loaded since the last build.
     */
    fun refreshDecks() {
        val style = map.style ?: return
        if (!styleReady || map.cameraPosition.zoom < 14.0) return
        val src = style.getSourceAs<VectorSource>("openmaptiles") ?: return
        val raw = try {
            src.querySourceFeatures(arrayOf("transportation"), Expression.eq(get("brunnel"), literal("bridge")))
        } catch (e: Exception) { return }
        val lines = raw.mapNotNull { f ->
            val cls = runCatching { f.getStringProperty("class") }.getOrNull() ?: return@mapNotNull null
            val layer = runCatching { f.getNumberProperty("layer")?.toInt() }.getOrNull() ?: 1
            val coords = when (val g = f.geometry()) {
                is LineString -> listOf(g.coordinates())
                is org.maplibre.geojson.MultiLineString -> g.coordinates()
                else -> return@mapNotNull null
            }
            coords.map { c -> DeckLine(cls, c.map { LatLon(it.latitude(), it.longitude()) }, layer) }
        }.flatten()
        val sig = "${lines.size}:${lines.sumOf { it.geometry.size }}"
        if (sig == deckSignature) return
        deckSignature = sig
        deckWorker.execute {
            val built = runCatching { Flyover3D.build(lines) }.getOrDefault(emptyList())
            mainHandler.post {
                decks = built
                if (!styleReady) return@post
                map.style?.getSourceAs<GeoJsonSource>(SRC_DECKS)?.setGeoJson(FeatureCollection.fromFeatures(built.map { it.toFeature() }))
                showRibbons()
            }
        }
    }

    /** The route's flyovers as amber ribbons on top of the concrete decks. */
    private fun showRibbons() {
        val style = map.style ?: return
        val plan = currentPlan
        val feats = plan?.flyovers?.filter { it.onRoute }?.flatMap { Flyover3D.ribbon(it.geometry, decks) }?.map { it.toFeature() }.orEmpty()
        style.getSourceAs<GeoJsonSource>(SRC_FLYOVER_3D)?.setGeoJson(FeatureCollection.fromFeatures(feats))
    }

    private fun DeckBlock.toFeature(): Feature =
        Feature.fromGeometry(Polygon.fromLngLats(listOf(ring.map { Point.fromLngLat(it.lon, it.lat) }))).also {
            it.addNumberProperty("base", base)
            it.addNumberProperty("top", top)
            it.addStringProperty("kind", kind.name)
        }

    private fun deckColour(mode: MapMode): Expression {
        val (deck, pier) = when (mode) {
            MapMode.NIGHT_3D -> "#3A4566" to "#2A3350"
            MapMode.PHOTO_3D -> "#D9D6CF" to "#B5B1A8"
            else -> "#CDD1D8" to "#A9AFBA"
        }
        return Expression.match(get("kind"), Expression.color(Color.parseColor(deck)), Expression.stop("PIER", Expression.color(Color.parseColor(pier))))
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
        mainHandler.removeCallbacks(deckRetry); deckWorker.shutdownNow()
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

    /** White arrowhead pointing north (rotated per turn), with a dark-teal outline. */
    private fun arrowHead(): Bitmap {
        val s = dp(36f).toInt()
        val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp); val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val tri = Path().apply { moveTo(s * 0.5f, s * 0.08f); lineTo(s * 0.92f, s * 0.86f); lineTo(s * 0.08f, s * 0.86f); close() }
        p.color = Color.parseColor("#0B3D33"); p.style = Paint.Style.STROKE; p.strokeWidth = dp(3f); p.strokeJoin = Paint.Join.ROUND
        c.drawPath(tri, p)
        p.style = Paint.Style.FILL; p.color = Color.WHITE
        c.drawPath(tri, p)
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

    private fun landmarkStar(): Bitmap {
        val s = dp(30f).toInt()
        val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp); val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val cx = s / 2f; val cy = s / 2f
        p.shader = RadialGradient(cx, cy, s / 2f, Color.argb(150, 255, 196, 64), Color.TRANSPARENT, Shader.TileMode.CLAMP)
        c.drawCircle(cx, cy, s / 2f, p)
        p.shader = null
        val star = Path()
        val outer = s * 0.30f; val inner = s * 0.13f
        for (i in 0 until 10) {
            val r = if (i % 2 == 0) outer else inner
            val a = Math.toRadians((i * 36 - 90).toDouble())
            val x = cx + (r * Math.cos(a)).toFloat(); val y = cy + (r * Math.sin(a)).toFloat()
            if (i == 0) star.moveTo(x, y) else star.lineTo(x, y)
        }
        star.close()
        p.color = Color.parseColor("#FFC940"); c.drawPath(star, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = dp(1.4f); p.color = Color.parseColor("#7A4A00"); c.drawPath(star, p)
        return bmp
    }

    private fun List<LatLon>.toLineString(): LineString = LineString.fromLngLats(map { Point.fromLngLat(it.lon, it.lat) })

    private fun CameraSpec.toPosition() = CameraPosition.Builder()
        .target(LatLng(center.lat, center.lon)).zoom(zoom).tilt(pitch).bearing(bearing).build()

    companion object {
        private const val SRC_ROUTE = "vm-route"
        private const val SRC_ROUTE_DONE = "vm-route-done"
        private const val L_ROUTE_DONE = "vm-route-done"
        private const val SRC_MANEUVER = "vm-maneuver"
        private const val L_MANEUVER = "vm-maneuver"
        private const val L_MANEUVER_CASING = "vm-maneuver-casing"
        private const val SRC_MANEUVER_HEAD = "vm-maneuver-head"
        private const val L_MANEUVER_HEAD = "vm-maneuver-head"
        private const val IMG_ARROWHEAD = "vm-arrowhead"
        private const val SRC_FLYOVER_LINE = "vm-flyover-line"
        private const val SRC_FLYOVER_3D = "vm-flyover-3d"
        private const val SRC_DECKS = "vm-decks"
        private const val L_DECKS = "vm-decks"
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
        private const val IMG_LANDMARK = "vm-landmark"
        private const val SRC_ALTS = "vm-alts"
        private const val SRC_METRO_LINES = "vm-metro-lines"
        private const val SRC_METRO_STATIONS = "vm-metro-stations"
        private const val SRC_LANDMARKS = "vm-landmarks"
        private const val L_ALTS = "vm-alts"
        private const val L_ALTS_CASING = "vm-alts-casing"
        private const val L_METRO = "vm-metro"
        private const val L_METRO_CASING = "vm-metro-casing"
        private const val L_METRO_STATIONS = "vm-metro-stations"
        private const val L_METRO_LABELS = "vm-metro-labels"
        private const val L_LANDMARKS = "vm-landmarks"
        private const val SRC_TRIP = "vm-trip"
        private const val SRC_EXTRAS = "vm-extras"
        private const val SRC_EATS = "vm-eats"
        private const val L_EATS = "vm-eats"
        private const val SRC_EATS_SEL = "vm-eats-sel"
        private const val L_EATS_SEL = "vm-eats-sel"
        private const val L_EATS_CLUSTER = "vm-eats-cluster"
        private const val L_EATS_COUNT = "vm-eats-count"
        private const val SRC_LANDMARKS_3D = "vm-landmarks-3d"
        private const val L_EXTRAS = "vm-extras"
        private const val L_LANDMARK_BUILDINGS = "vm-landmark-buildings"
        private const val IMG_CAMERA = "vm-camera"

        private const val SRC_TRIP_POINTS = "vm-trip-points"
        private const val L_TRIP_STOP_NAMES = "vm-trip-stop-names"
        private const val L_TRIP_RIDE = "vm-trip-ride"
        private const val L_TRIP_RIDE_CASING = "vm-trip-ride-casing"
        private const val L_TRIP_WALK = "vm-trip-walk"
        private const val L_TRIP_AUTO = "vm-trip-auto"
        private const val L_TRIP_STOPS = "vm-trip-stops"
    }
}
