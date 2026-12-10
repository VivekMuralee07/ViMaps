package com.vimaps.app.routing

import java.util.Calendar
import java.util.TimeZone

/**
 * Namma Metro service hours, train frequency and fares as published by BMRCL (fares from the
 * February 2025 revision). These change from time to time, so the app labels them "approx."
 * and they live here in one place to update.
 */
object MetroInfo {
    val IST: TimeZone = TimeZone.getTimeZone("Asia/Kolkata")

    /** First and last departures, minutes after midnight. */
    const val FIRST_WEEKDAY = 5 * 60
    const val FIRST_SUNDAY = 7 * 60
    const val LAST = 23 * 60

    data class Clock(val minuteOfDay: Int, val sunday: Boolean)

    fun clock(millis: Long): Clock {
        val c = Calendar.getInstance(IST).apply { timeInMillis = millis }
        return Clock(c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE), c.get(Calendar.DAY_OF_WEEK) == Calendar.SUNDAY)
    }

    fun isRunning(c: Clock): Boolean = c.minuteOfDay in (if (c.sunday) FIRST_SUNDAY else FIRST_WEEKDAY) until LAST

    /**
     * Minutes to change lines at a station (walk between platforms not included): Majestic
     * (Nadaprabhu Kempegowda) has the lines on two levels and big crowds, so it takes longer.
     */
    fun interchangeMinutes(station: String): Double = when {
        station.contains("Majestic", true) || station.contains("Kempegowda", true) -> 6.0
        station.contains("Rashtreeya Vidyalaya", true) || station.contains("RV Road", true) || station.contains("R.V. Road", true) -> 4.0
        else -> 3.0
    }

    /** A note when trains are usually packed at [c] (weekday rush hours), else null. */
    fun crowding(c: Clock): String? {
        val m = c.minuteOfDay
        if (c.sunday) return null
        return when (m) {
            in 8 * 60 until 10 * 60 + 30 -> "Rush hour: trains are usually packed now, especially through Majestic and MG Road. You may have to let one go."
            in 17 * 60 + 30 until 20 * 60 + 30 -> "Evening rush: trains are usually packed now, especially through Majestic. You may have to let one go."
            else -> null
        }
    }

    /** Typical minutes between trains on [lineName] at [c]. */
    fun headway(lineName: String, c: Clock): Double {
        val m = c.minuteOfDay
        val peak = !c.sunday && (m in 8 * 60 until 11 * 60 || m in 17 * 60 until 20 * 60)
        val late = m < 7 * 60 || m >= 21 * 60
        val busy = lineName.contains("Purple", true) || lineName.contains("Green", true)
        return when {
            busy && peak -> 4.0
            busy && late -> 10.0
            busy -> 6.0
            peak -> 10.0
            late -> 15.0
            else -> 12.0
        }
    }

    /** Token fare in rupees for a metro journey of [km] (BMRCL slabs). */
    fun fare(km: Double): Int = when {
        km <= 2 -> 10
        km <= 4 -> 20
        km <= 6 -> 30
        km <= 8 -> 40
        km <= 10 -> 50
        km <= 12 -> 60
        km <= 15 -> 70
        km <= 20 -> 80
        else -> 90
    }

    /** Smart card / QR ticket: 5% off. */
    fun cardFare(km: Double): Int = Math.round(fare(km) * 0.95).toInt()

    fun format(minuteOfDay: Int): String {
        val m = ((minuteOfDay % 1440) + 1440) % 1440
        val h = m / 60; val mm = m % 60
        val h12 = if (h % 12 == 0) 12 else h % 12
        return String.format(java.util.Locale.US, "%d:%02d %s", h12, mm, if (h < 12) "am" else "pm")
    }
}
