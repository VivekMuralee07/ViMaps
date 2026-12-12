package com.vimaps.app.routing

import com.vimaps.app.data.LatLon
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.ZoneId

/** How much longer a drive is likely to take because of typical traffic at that hour. */
data class TrafficInfo(
    /** Extra seconds over the free-flow time the router gave. */
    val extraSec: Double,
    /** "6 pm" style label of the hour the estimate is for. */
    val hourLabel: String,
    /** The worst known jam spot on the route, if any (e.g. "Silk Board"). */
    val worstSpot: String?,
    /** Correction learnt from your own drives at this hour (1 = none yet). */
    val personal: Double = 1.0,
    /** Metres of the route timed from your own past drives on those roads. */
    val ownMeters: Double = 0.0,
) {
    val label: String get() = buildString {
        if (extraSec >= 60) append("Includes typical $hourLabel traffic (+${Geo.formatDuration(extraSec)})")
        else append("Typical $hourLabel traffic")
        worstSpot?.let { append(" · slowest near $it") }
        if (ownMeters >= 500) append(" · ${Geo.formatDistance(ownMeters)} timed from your drives")
        else if (personal != 1.0) append(" · tuned to your drives")
    }
}

/**
 * A time-of-day traffic estimate for Bengaluru. There is no free live-traffic feed, and the free
 * router assumes empty roads, which made evening drive times far too optimistic. This scales each
 * step's time by a typical-hour factor for the city, and by more where the route passes one of
 * the city's well-known jam spots. It is an estimate, labelled as such on the route sheet.
 */
object Traffic {
    data class Spot(val name: String, val at: LatLon, val radius: Double)

    val SPOTS = listOf(
        Spot("Silk Board", LatLon(12.9172, 77.6229), 900.0),
        Spot("Hebbal", LatLon(13.0358, 77.5970), 900.0),
        Spot("KR Puram", LatLon(12.9975, 77.6730), 900.0),
        Spot("Marathahalli", LatLon(12.9569, 77.7011), 800.0),
        Spot("Bellandur", LatLon(12.9260, 77.6762), 1200.0),
        Spot("Bommanahalli", LatLon(12.9010, 77.6230), 800.0),
        Spot("Goraguntepalya", LatLon(13.0280, 77.5400), 700.0),
        Spot("Sirsi Circle", LatLon(12.9570, 77.5590), 600.0),
        Spot("Majestic", LatLon(12.9770, 77.5720), 700.0),
        Spot("Domlur", LatLon(12.9610, 77.6390), 600.0),
        Spot("Whitefield", LatLon(12.9850, 77.7280), 800.0),
        Spot("Electronic City", LatLon(12.8450, 77.6600), 900.0),
        Spot("Tin Factory", LatLon(12.9960, 77.6640), 600.0),
        Spot("Mekhri Circle", LatLon(13.0140, 77.5830), 600.0),
    )

    /** City-wide slowdown by hour of day (IST) on a weekday: 1.0 = empty roads. */
    private val WEEKDAY = doubleArrayOf(
        1.0, 1.0, 1.0, 1.0, 1.0, 1.05, 1.1, 1.2, 1.4, 1.55, 1.5, 1.35,
        1.3, 1.3, 1.3, 1.35, 1.45, 1.6, 1.7, 1.65, 1.45, 1.25, 1.1, 1.05,
    )

    fun hourFactor(t: LocalDateTime): Double {
        val f = WEEKDAY[t.hour] + (WEEKDAY[(t.hour + 1) % 24] - WEEKDAY[t.hour]) * t.minute / 60.0
        val weekend = when (t.dayOfWeek) { DayOfWeek.SATURDAY -> 0.75; DayOfWeek.SUNDAY -> 0.5; else -> 1.0 }
        return 1 + (f - 1) * weekend
    }

    /** Jam spots slow down a lot more than the rest of the city at the same hour. */
    fun spotFactor(hour: Double) = 1 + 1.6 * (hour - 1)

    fun now(): LocalDateTime = LocalDateTime.now(ZoneId.of("Asia/Kolkata"))

    /** "6 pm", "noon"… */
    fun hourLabel(t: LocalDateTime): String =
        when (val h = t.hour % 12) { 0 -> if (t.hour < 12) "midnight" else "noon"; else -> "$h ${if (t.hour < 12) "am" else "pm"}" }

    /** [route] with traffic-scaled step and total times, and what was added (null if under 2 minutes). */
    fun apply(route: Route, t: LocalDateTime = now(), personal: Double = 1.0): Pair<Route, TrafficInfo?> {
        val hour = hourFactor(t)
        if (route.steps.isEmpty() || route.geometry.size < 2 || (hour <= 1.001 && personal == 1.0)) return route to null
        val cum = route.cumulative
        val spotMeters = HashMap<String, Double>()
        val steps = route.steps.map { s ->
            if (s.distance <= 0 || s.duration <= 0) return@map s
            // Share of this step inside a jam spot, sampled every 50 m.
            var inside = 0; var n = 0
            var d = s.startDistance + 25
            while (d < s.startDistance + s.distance) {
                val p = Geo.along(route.geometry, cum, d)
                SPOTS.firstOrNull { Geo.distance(p, it.at) <= it.radius }?.let { inside++; spotMeters[it.name] = (spotMeters[it.name] ?: 0.0) + 50 }
                n++; d += 50
            }
            val share = if (n == 0) 0.0 else inside.toDouble() / n
            s.copy(duration = s.duration * hour * (1 + share * (spotFactor(hour) - 1)) * personal)
        }
        val total = steps.sumOf { it.duration }
        val before = route.steps.sumOf { it.duration }.coerceAtLeast(1.0)
        val newDuration = route.duration * total / before
        val extra = newDuration - route.duration
        if (extra < 120 && personal == 1.0) return route to null
        val label = hourLabel(t)
        val worst = spotMeters.maxByOrNull { it.value }?.key?.takeIf { hour >= 1.3 }
        return route.copy(steps = steps, duration = newDuration) to TrafficInfo(extra, label, worst, personal)
    }
}
