package com.vimaps.app.util

import java.util.Calendar
import java.util.TimeZone
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

/** Sunrise and sunset (NOAA approximation, about ±2 minutes) for the auto Night 3D mode. */
object SunTimes {
    private fun rad(d: Double) = d * PI / 180
    private fun deg(r: Double) = r * 180 / PI

    /** Sunrise and sunset in UTC minutes after midnight for [dayOfYear], or null in polar day/night. */
    fun utcMinutes(dayOfYear: Int, lat: Double, lon: Double): Pair<Double, Double>? {
        val g = 2 * PI / 365 * (dayOfYear - 1)
        val eqTime = 229.18 * (0.000075 + 0.001868 * cos(g) - 0.032077 * sin(g) - 0.014615 * cos(2 * g) - 0.040849 * sin(2 * g))
        val decl = 0.006918 - 0.399912 * cos(g) + 0.070257 * sin(g) - 0.006758 * cos(2 * g) +
            0.000907 * sin(2 * g) - 0.002697 * cos(3 * g) + 0.00148 * sin(3 * g)
        val cosHa = cos(rad(90.833)) / (cos(rad(lat)) * cos(decl)) - tan(rad(lat)) * tan(decl)
        if (cosHa < -1 || cosHa > 1) return null
        val ha = deg(acos(cosHa))
        val noon = 720 - 4 * lon - eqTime
        return (noon - 4 * ha) to (noon + 4 * ha)
    }

    /**
     * Where the sun is at [millis]: azimuth (degrees clockwise from north) and altitude
     * (degrees above the horizon, negative at night).
     */
    fun position(millis: Long, lat: Double, lon: Double): Pair<Double, Double> {
        val c = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = millis }
        val doy = c.get(Calendar.DAY_OF_YEAR)
        val minutes = c.get(Calendar.HOUR_OF_DAY) * 60.0 + c.get(Calendar.MINUTE) + c.get(Calendar.SECOND) / 60.0
        val g = 2 * PI / 365 * (doy - 1 + (minutes / 60 - 12) / 24)
        val eqTime = 229.18 * (0.000075 + 0.001868 * cos(g) - 0.032077 * sin(g) - 0.014615 * cos(2 * g) - 0.040849 * sin(2 * g))
        val decl = 0.006918 - 0.399912 * cos(g) + 0.070257 * sin(g) - 0.006758 * cos(2 * g) +
            0.000907 * sin(2 * g) - 0.002697 * cos(3 * g) + 0.00148 * sin(3 * g)
        val tst = minutes + eqTime + 4 * lon
        val ha = rad(tst / 4 - 180)
        val phi = rad(lat)
        val cosZ = (sin(phi) * sin(decl) + cos(phi) * cos(decl) * cos(ha)).coerceIn(-1.0, 1.0)
        val zenith = acos(cosZ)
        val az = deg(kotlin.math.atan2(sin(ha), cos(ha) * sin(phi) - tan(decl) * cos(phi))) + 180
        return ((az + 360) % 360) to (90 - deg(zenith))
    }

    /** True between sunset and sunrise at [lat],[lon] for the instant [millis]. */
    fun isNight(millis: Long, lat: Double, lon: Double): Boolean {
        val c = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = millis }
        val (rise, set) = utcMinutes(c.get(Calendar.DAY_OF_YEAR), lat, lon) ?: return false
        val now = c.get(Calendar.HOUR_OF_DAY) * 60.0 + c.get(Calendar.MINUTE)
        // Normalise everything into [0, 1440) since Bengaluru's sunrise is the previous UTC day.
        fun n(m: Double) = ((m % 1440) + 1440) % 1440
        val r = n(rise); val s = n(set)
        return if (r < s) now < r || now >= s else now >= s && now < r
    }

}
