package com.vimaps.app.routing

import kotlin.math.abs

/**
 * Decides when the user has left the planned route, so navigation can reroute.
 *
 * Bengaluru's grid layouts have parallel cross roads only 60–80 m apart, so a large fixed
 * threshold misses a wrong turn onto the next street. Instead: a tight distance threshold
 * (loosened by poor GPS accuracy) or driving the wrong way along the route, held for a few
 * seconds so a single jumpy fix doesn't trigger it, or an immediate decision when clearly far off.
 */
class OffRouteDetector(private val walking: Boolean) {
    private var since: Long? = null

    /** Distance from the route beyond which a fix counts as off route. */
    fun threshold(accuracy: Double?): Double {
        // Parallel cross roads are ~60 m apart: stay under that with typical (10–20 m) accuracy.
        // Closer parallel roads (service roads) are caught by map matching (RoadMatcher).
        val base = if (walking) 25.0 else 30.0
        return base + ((accuracy ?: 15.0).coerceIn(0.0, 50.0) * 0.5)
    }

    /**
     * [offBy]: metres from the route; [accuracy]: GPS accuracy in metres; [heading] and
     * [routeBearing]: degrees; [speedKmh]: current speed. Returns true when it's time to reroute.
     */
    fun update(offBy: Double, accuracy: Double?, heading: Double?, routeBearing: Double?, speedKmh: Double?, now: Long): Boolean {
        if (offBy > (if (walking) 70.0 else 100.0) + (accuracy ?: 0.0).coerceAtMost(40.0)) { since = null; return true }
        val moving = (speedKmh ?: 0.0) >= (if (walking) 3.0 else 12.0)
        val wrongWay = moving && heading != null && routeBearing != null && angleBetween(heading, routeBearing) > 120
        val suspect = offBy > threshold(accuracy) || wrongWay
        if (!suspect) { since = null; return false }
        val start = since ?: now.also { since = it }
        val hold = if (walking) 8_000L else if (wrongWay && offBy <= threshold(accuracy)) 6_000L else 4_000L
        if (now - start >= hold) { since = null; return true }
        return false
    }

    fun reset() { since = null }

    companion object {
        fun angleBetween(a: Double, b: Double): Double {
            val d = abs(((a - b) % 360 + 360) % 360)
            return if (d > 180) 360 - d else d
        }
    }
}
