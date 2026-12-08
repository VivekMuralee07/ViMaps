package com.vimaps.app.routing

import com.vimaps.app.data.LatLon
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Small, dependency-free geodesy helpers (accurate enough at city scale). */
object Geo {
    private const val R = 6_371_008.8

    fun distance(a: LatLon, b: LatLon): Double {
        val dLat = Math.toRadians(b.lat - a.lat)
        val dLon = Math.toRadians(b.lon - a.lon)
        val h = sin(dLat / 2).let { it * it } +
            cos(Math.toRadians(a.lat)) * cos(Math.toRadians(b.lat)) * sin(dLon / 2).let { it * it }
        return 2 * R * atan2(sqrt(h), sqrt(1 - h))
    }

    /** Initial bearing a→b in degrees, 0..360. */
    fun bearing(a: LatLon, b: LatLon): Double {
        val p1 = Math.toRadians(a.lat)
        val p2 = Math.toRadians(b.lat)
        val dl = Math.toRadians(b.lon - a.lon)
        val y = sin(dl) * cos(p2)
        val x = cos(p1) * sin(p2) - sin(p1) * cos(p2) * cos(dl)
        return (Math.toDegrees(atan2(y, x)) + 360) % 360
    }

    /** Cumulative distance (m) at each vertex of [line]. */
    fun cumulative(line: List<LatLon>): DoubleArray {
        val out = DoubleArray(line.size)
        for (i in 1 until line.size) out[i] = out[i - 1] + distance(line[i - 1], line[i])
        return out
    }

    /** Local equirectangular projection to metres around [origin]. */
    private fun project(p: LatLon, origin: LatLon): Pair<Double, Double> {
        val x = Math.toRadians(p.lon - origin.lon) * R * cos(Math.toRadians(origin.lat))
        val y = Math.toRadians(p.lat - origin.lat) * R
        return x to y
    }

    data class Snap(val index: Int, val fraction: Double, val point: LatLon, val distance: Double)

    /** Nearest point on [line] to [p]: segment index, fraction along it and distance in metres. */
    fun snap(p: LatLon, line: List<LatLon>, from: Int = 0, to: Int = line.size - 1): Snap {
        var best = Snap(from, 0.0, line[from], Double.MAX_VALUE)
        for (i in from until to.coerceAtMost(line.size - 1)) {
            val a = line[i]
            val b = line[i + 1]
            val (bx, by) = project(b, a)
            val (px, py) = project(p, a)
            val len2 = bx * bx + by * by
            val t = if (len2 == 0.0) 0.0 else ((px * bx + py * by) / len2).coerceIn(0.0, 1.0)
            val dx = px - t * bx
            val dy = py - t * by
            val d = sqrt(dx * dx + dy * dy)
            if (d < best.distance) {
                best = Snap(i, t, LatLon(a.lat + (b.lat - a.lat) * t, a.lon + (b.lon - a.lon) * t), d)
            }
        }
        return best
    }

    /** Point at [meters] along [line] given its [cum]ulative distances. */
    fun along(line: List<LatLon>, cum: DoubleArray, meters: Double): LatLon {
        if (meters <= 0) return line.first()
        if (meters >= cum.last()) return line.last()
        var lo = 0
        var hi = cum.size - 1
        while (hi - lo > 1) {
            val mid = (lo + hi) / 2
            if (cum[mid] <= meters) lo = mid else hi = mid
        }
        val seg = cum[hi] - cum[lo]
        val t = if (seg == 0.0) 0.0 else (meters - cum[lo]) / seg
        val a = line[lo]
        val b = line[hi]
        return LatLon(a.lat + (b.lat - a.lat) * t, a.lon + (b.lon - a.lon) * t)
    }

    /** Sub-line between two distances along [line]. */
    fun slice(line: List<LatLon>, cum: DoubleArray, start: Double, end: Double): List<LatLon> {
        val out = ArrayList<LatLon>()
        out += along(line, cum, start)
        for (i in line.indices) if (cum[i] > start && cum[i] < end) out += line[i]
        out += along(line, cum, end)
        return out
    }

    /**
     * Offsets [line] sideways by ±[halfWidth] metres and returns a closed polygon ring:
     * used to turn a flyover centre-line into a ribbon that can be extruded in 3D.
     */
    fun buffer(line: List<LatLon>, halfWidth: Double): List<LatLon> {
        if (line.size < 2) return emptyList()
        val origin = line.first()
        val pts = line.map { project(it, origin) }
        val left = ArrayList<Pair<Double, Double>>()
        val right = ArrayList<Pair<Double, Double>>()
        for (i in pts.indices) {
            val prev = pts[maxOf(0, i - 1)]
            val next = pts[minOf(pts.size - 1, i + 1)]
            var dx = next.first - prev.first
            var dy = next.second - prev.second
            val len = sqrt(dx * dx + dy * dy).takeIf { it > 0 } ?: 1.0
            dx /= len; dy /= len
            val nx = -dy * halfWidth
            val ny = dx * halfWidth
            left += pts[i].first + nx to pts[i].second + ny
            right += pts[i].first - nx to pts[i].second - ny
        }
        val ring = left + right.reversed() + listOf(left.first())
        return ring.map { (x, y) ->
            LatLon(
                origin.lat + Math.toDegrees(y / R),
                origin.lon + Math.toDegrees(x / (R * cos(Math.toRadians(origin.lat)))),
            )
        }
    }

    fun formatDistance(m: Double): String = when {
        m < 50 -> "${(m / 5).toInt() * 5} m"
        m < 1000 -> "${(m / 10).toInt() * 10} m"
        m < 10_000 -> String.format(java.util.Locale.US, "%.1f km", m / 1000)
        else -> "${(m / 1000).toInt()} km"
    }

    fun formatDuration(seconds: Double): String {
        val min = (seconds / 60).toInt()
        return when {
            min < 1 -> "< 1 min"
            min < 60 -> "$min min"
            else -> "${min / 60} h ${min % 60} min"
        }
    }
}
