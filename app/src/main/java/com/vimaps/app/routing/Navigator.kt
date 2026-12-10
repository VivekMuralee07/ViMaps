package com.vimaps.app.routing

import com.vimaps.app.data.LatLon

/** Live progress along a [RoutePlan]: which instruction is next and how far away it is. */
class Navigator(private val plan: RoutePlan) {
    private var lastIndex = 0
    private val announced = HashMap<Int, Int>() // guidance index -> stage spoken (1 = early, 2 = now)

    data class Progress(
        val travelled: Double,
        val remaining: Double,
        val offRouteBy: Double,
        val nextIndex: Int,
        val distanceToNext: Double,
        val onFlyover: Boolean,
        /** Something to say right now, if any. */
        val speak: String?,
        /** Direction of travel along the route at the snapped point, degrees from north. */
        val routeBearing: Double? = null,
        /** The nearest point on the route: where the arrow is drawn while you're on it. */
        val snapped: LatLon? = null,
        /** The "turn now" moment for a maneuver (for a vibration). */
        val turnNow: Boolean = false,
    )

    /** Metres from [p] to the route near where you are now (not to a later part that passes close by). */
    fun distanceNear(p: LatLon): Double {
        val g = plan.route.geometry
        if (g.size < 2) return 0.0
        return Geo.snap(p, g, (lastIndex - 10).coerceAtLeast(0), (lastIndex + 60).coerceAtMost(g.size - 1)).distance
    }

    /** [speedKmh]: current speed, so prompts come at a set time before the turn, not a set distance. */
    fun update(p: LatLon, speedKmh: Double? = null): Progress {
        val route = plan.route
        val cum = route.cumulative
        // Search near the last known position first so loops and flyover twins don't confuse us.
        val windowFrom = (lastIndex - 5).coerceAtLeast(0)
        val windowTo = (lastIndex + 400).coerceAtMost(route.geometry.size - 1)
        var snap = Geo.snap(p, route.geometry, windowFrom, windowTo)
        if (snap.distance > 60) snap = Geo.snap(p, route.geometry)
        lastIndex = snap.index
        val travelled = cum[snap.index] + (cum[(snap.index + 1).coerceAtMost(cum.size - 1)] - cum[snap.index]) * snap.fraction

        val items = plan.guidance
        val next = items.indexOfFirst { it.atDistance > travelled + 5 }.let { if (it == -1) items.lastIndex else it }
        val dist = (items[next].atDistance - travelled).coerceAtLeast(0.0)
        val item = items[next]

        // On foot, turns are announced 120 m ahead and again at about 25 m. Driving, by time:
        // about 25 s ahead (35 s for flyover ramps: you need to change lanes) and again about
        // 6 s before, so prompts aren't too late at 60 km/h or too early in a jam.
        val (early, now) = promptDistances(plan.walking, item.kind, speedKmh)
        val stage = when {
            dist < now -> 2
            dist < early -> 1
            else -> 0
        }
        var speak: String? = null
        if (stage > (announced[next] ?: 0)) {
            announced[next] = stage
            speak = if (stage == 1) "In ${spokenDistance(dist)}, ${item.spoken.replaceFirstChar { it.lowercase() }}" else item.spoken
        }
        val onFly = plan.flyovers.any { it.onRoute && travelled in it.startDistance..it.endDistance }
        val g = route.geometry
        val bearing = if (g.size > 1) { val i = snap.index.coerceAtMost(g.size - 2); Geo.bearing(g[i], g[i + 1]) } else null
        val turnNow = speak != null && stage == 2 && item.kind != GuidanceKind.ARRIVE && item.kind != GuidanceKind.DEPART
        return Progress(travelled, (route.distance - travelled).coerceAtLeast(0.0), snap.distance, next, dist, onFly, speak, bearing, snap.point, turnNow)
    }

    /** The two announcement distances (early, now) in metres at [speedKmh]. */
    fun promptDistances(walking: Boolean, kind: GuidanceKind, speedKmh: Double?): Pair<Double, Double> {
        if (walking) return 120.0 to 25.0
        val ms = (speedKmh ?: 30.0).coerceAtLeast(10.0) / 3.6
        val ramp = kind == GuidanceKind.FLYOVER_UP || kind == GuidanceKind.STAY_BELOW
        val early = (ms * if (ramp) 35 else 25).coerceIn(if (ramp) 350.0 else 200.0, if (ramp) 1_200.0 else 900.0)
        val now = (ms * 6).coerceIn(50.0, 200.0)
        return early to now
    }

    private fun spokenDistance(m: Double) = when {
        m >= 1000 -> String.format(java.util.Locale.US, "%.1f kilometres", m / 1000)
        else -> "${(m / 50).toInt() * 50} metres"
    }
}
