package com.vimaps.app.routing

import com.vimaps.app.data.LatLon
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

val IST_ZONE: ZoneId = ZoneId.of("Asia/Kolkata")

fun istTime(millis: Long): LocalDateTime = LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), IST_ZONE)

/** Traffic on a straight hop (auto, bus): the hour's slowdown, more where it crosses a jam spot. */
object LegTraffic {
    /** Hour factor to use when the clock isn't known: a typical daytime value. */
    const val TYPICAL = 1.4

    fun factor(a: LatLon, b: LatLon, t: LocalDateTime?): Double {
        val hour = t?.let { Traffic.hourFactor(it) } ?: TYPICAL
        if (hour <= 1.001) return hour
        val d = Geo.distance(a, b)
        val n = (d / 100).toInt().coerceIn(1, 60)
        var inside = 0
        for (i in 0..n) {
            val f = i.toDouble() / n
            val p = LatLon(a.lat + (b.lat - a.lat) * f, a.lon + (b.lon - a.lon) * f)
            if (Traffic.SPOTS.any { Geo.distance(p, it.at) <= it.radius }) inside++
        }
        val share = inside.toDouble() / (n + 1)
        return hour * (1 + share * (Traffic.spotFactor(hour) - 1))
    }
}

/** Toll roads in and around Bengaluru, recognised by their OpenStreetMap road names. */
object Tolls {
    private val NAMES = listOf(
        Regex("electronic city (flyover|elevated)", RegexOption.IGNORE_CASE),
        Regex("elevated (expressway|tollway)", RegexOption.IGNORE_CASE),
        Regex("\\bnice\\b", RegexOption.IGNORE_CASE),
        Regex("peripheral ring road", RegexOption.IGNORE_CASE),
        Regex("(bengaluru|bangalore)\\s*[-–]\\s*(mysuru|mysore|chennai) expressway", RegexOption.IGNORE_CASE),
        Regex("satellite town ring road", RegexOption.IGNORE_CASE),
        Regex("\\btoll", RegexOption.IGNORE_CASE),
    )

    fun isToll(name: String): Boolean = name.isNotBlank() && NAMES.any { it.containsMatchIn(name) }

    /** The toll road the route uses (its name), if any. */
    fun onRoute(route: Route): String? =
        route.steps.firstOrNull { it.distance > 150 && (isToll(it.name) || isToll(it.ref.orEmpty())) }?.name?.ifBlank { null }
            ?: route.steps.firstOrNull { it.distance > 150 && isToll(it.ref.orEmpty()) }?.ref
}

/** Metres of the route inside the city's well-known jam spots. */
object JamSpots {
    fun meters(route: Route): Double {
        if (route.geometry.size < 2) return 0.0
        val cum = route.cumulative
        var m = 0.0
        var d = 25.0
        while (d < route.distance) {
            val p = Geo.along(route.geometry, cum, d)
            if (Traffic.SPOTS.any { Geo.distance(p, it.at) <= it.radius }) m += 50
            d += 50
        }
        return m
    }
}

/** When to leave: for "arrive by", and to suggest a quieter time to set off. */
object LeaveTime {
    /** Seconds for [base] (free-flow) leaving at [millis], with typical traffic and your own correction. */
    fun durationAt(base: Route, millis: Long, personal: (Int) -> Double = { 1.0 }): Double {
        val t = istTime(millis)
        return Traffic.apply(base, t, personal(t.hour)).first.duration
    }

    /** Departure time to arrive by [arriveMillis] (a couple of rounds, since the traffic depends on the hour). */
    fun leaveFor(base: Route, arriveMillis: Long, personal: (Int) -> Double = { 1.0 }): Long {
        var leave = arriveMillis - (base.duration * 1.3 * 1000).toLong()
        repeat(3) { leave = arriveMillis - (durationAt(base, leave, personal) * 1000).toLong() }
        return leave
    }

    data class Better(val leaveMillis: Long, val savedSec: Double)

    /**
     * A departure in the next [withinMin] minutes (15-minute steps) that saves at least
     * [minSavingSec] over leaving at [fromMillis], or null.
     */
    fun better(base: Route, fromMillis: Long, personal: (Int) -> Double = { 1.0 }, withinMin: Int = 120, minSavingSec: Double = 300.0): Better? {
        val now = durationAt(base, fromMillis, personal)
        var best: Better? = null
        for (k in 1..withinMin / 15) {
            val at = fromMillis + k * 15 * 60_000L
            val saved = now - durationAt(base, at, personal)
            if (saved >= minSavingSec && (best == null || saved > best.savedSec + 60)) best = Better(at, saved)
        }
        return best
    }
}

/**
 * Smooths GPS: moves the last estimate forward at your speed and heading, blends in each fix by
 * how accurate it is (a simple Kalman filter), drops single wild jumps, and holds the heading
 * when you're nearly stopped so the arrow doesn't spin at a signal.
 */
class PositionFilter {
    data class Fix(val at: LatLon, val accuracy: Double, val speed: Double?, val bearing: Double?, val timeMs: Long)

    private var est: LatLon? = null
    private var variance = 0.0
    private var lastMs = 0L
    private var heading: Double? = null
    private var speed: Double? = null
    private var rejected = 0

    fun reset() { est = null; heading = null; speed = null; rejected = 0 }

    /** The smoothed fix, or null to skip a fix that jumped implausibly far. */
    fun update(f: Fix): Fix? {
        val acc = f.accuracy.coerceIn(3.0, 100.0)
        val e = est
        if (e == null || f.timeMs - lastMs > 30_000) {
            est = f.at; variance = acc * acc; lastMs = f.timeMs; heading = f.bearing?.takeIf { (f.speed ?: 0.0) >= MOVING }; speed = f.speed
            return f.copy(bearing = heading ?: f.bearing)
        }
        val dt = (f.timeMs - lastMs) / 1000.0
        if (dt <= 0) return Fix(e, sqrt(variance), speed, heading, lastMs)
        // Predict: carry on at the last speed and heading.
        val v = speed ?: 0.0
        val h = heading
        val predicted = if (v >= MOVING && h != null) move(e, h, v * dt) else e
        val q = max(1.5, v)
        val pv = variance + dt * q * q
        // A fix much further away than the speed allows is most likely a reflection: skip it (twice at most).
        val jump = Geo.distance(predicted, f.at)
        val allowed = max(60.0, 3 * sqrt(pv + acc * acc) + (f.speed ?: v) * dt)
        if (jump > allowed && rejected < 2) { rejected++; return null }
        rejected = 0
        val k = pv / (pv + acc * acc)
        val at = LatLon(predicted.lat + k * (f.at.lat - predicted.lat), predicted.lon + k * (f.at.lon - predicted.lon))
        est = at; variance = (1 - k) * pv; lastMs = f.timeMs; speed = f.speed ?: v
        val s = f.speed ?: 0.0
        if (f.bearing != null && s >= MOVING) {
            heading = heading?.let { blend(it, f.bearing, if (s > 8) 0.7 else 0.45) } ?: f.bearing
        }
        return Fix(at, sqrt(variance), f.speed, heading ?: f.bearing.takeIf { s >= MOVING }, f.timeMs)
    }

    companion object {
        /** Below about 7 km/h, GPS headings are mostly noise. */
        const val MOVING = 2.0

        fun blend(a: Double, b: Double, w: Double): Double {
            val x = (1 - w) * cos(Math.toRadians(a)) + w * cos(Math.toRadians(b))
            val y = (1 - w) * sin(Math.toRadians(a)) + w * sin(Math.toRadians(b))
            return (Math.toDegrees(atan2(y, x)) + 360) % 360
        }

        fun move(p: LatLon, bearing: Double, meters: Double): LatLon {
            val r = Math.toRadians(bearing)
            val dLat = meters * cos(r) / 111_320.0
            val dLon = meters * sin(r) / (111_320.0 * cos(Math.toRadians(p.lat)))
            return LatLon(p.lat + dLat, p.lon + dLon)
        }
    }
}

/** A soft beep when you're well over the limit: once when it starts, then at most every 30 s. */
class SpeedAlert(private val marginKmh: Int = 10, private val repeatMs: Long = 30_000) {
    private var over = false
    private var lastAt = 0L

    fun isOver(speedKmh: Int?, limit: Int?) = speedKmh != null && limit != null && speedKmh > limit + marginKmh

    /** True when a beep should sound now. */
    fun update(speedKmh: Int?, limit: Int?, nowMs: Long): Boolean {
        val now = isOver(speedKmh, limit)
        // Back under the limit (with a little slack) ends the episode.
        if (!now) { if (speedKmh == null || limit == null || speedKmh <= limit + marginKmh - 3) over = false; return false }
        if (!over || nowMs - lastAt >= repeatMs) { over = true; lastAt = nowMs; return true }
        return false
    }
}

/** Typical time for a trip you've made before, from your trip history. */
object UsualTime {
    /** Median seconds of past arrived trips to [name] (at least 2), or null. */
    fun seconds(history: List<com.vimaps.app.data.TripRecord>, name: String): Double? {
        val d = history.filter { it.arrived && it.to.equals(name, true) && it.durationSec > 60 }.map { it.durationSec.toDouble() }.sorted()
        if (d.size < 2) return null
        return if (d.size % 2 == 1) d[d.size / 2] else (d[d.size / 2 - 1] + d[d.size / 2]) / 2
    }
}

fun angleDiff(a: Double, b: Double) = abs(((a - b) % 360 + 540) % 360 - 180)
