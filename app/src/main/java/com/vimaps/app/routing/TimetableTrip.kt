package com.vimaps.app.routing

import com.vimaps.app.data.MetroTimetable
import com.vimaps.app.data.TransitMode
import java.time.LocalDate
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * Walks through a [MetroTrip] with a clock and puts real scheduled trains on its metro rides:
 * when you'd reach the platform, which train you'd catch, the wait, and when it arrives.
 * Warns about the last train of the day and when there's no train left.
 */
object TimetableTrip {
    private const val BUS_WAIT_SEC = 8 * 60
    private const val TYPICAL_METRO_WAIT_SEC = 4 * 60

    fun apply(trip: MetroTrip, tt: MetroTimetable, date: LocalDate, startSec: Int): MetroTrip {
        var t = startSec.toDouble()
        var timed = 0
        val warnings = ArrayList<String>()
        val legs = trip.legs.map { leg ->
            if (leg.kind != TripLegKind.RIDE) { t += leg.minutes * 60; return@map leg }
            if (leg.mode == TransitMode.BUS) { t += BUS_WAIT_SEC + leg.minutes * 60; return@map leg }
            val a = tt.nearestStation(leg.from)
            val b = tt.nearestStation(leg.to)
            val ride = if (a != null && b != null && a != b) tt.nextRide(a, b, date, ceil(t).toInt()) else null
            if (ride == null) {
                if (a != null && b != null && a != b) {
                    warnings += "No more ${leg.lineName ?: "metro"} trains from ${tt.stations[a].name} today, according to the timetable."
                }
                t += TYPICAL_METRO_WAIT_SEC + leg.minutes * 60
                return@map leg
            }
            timed++
            val wait = ((ride.departSec - t) / 60).roundToInt().coerceAtLeast(0)
            if (wait > 45) warnings += "The metro isn't running now: the next ${ride.line} train from ${tt.stations[a!!].name} is at ${clock(ride.departSec)}."
            if (!ride.laterTrain) warnings += "That's the last ${ride.line} train from ${tt.stations[a!!].name} today (${clock(ride.departSec)})."
            else tt.lastDeparture(a!!, b!!, date)?.let { last ->
                // The last train is close: say how long is left to catch it.
                val spare = (last - t) / 60
                if (spare in 0.0..45.0 && wait <= 45) warnings += "Last ${ride.line} train from ${tt.stations[a].name} leaves at ${clock(last)}: " +
                    "you'd reach the platform with about ${spare.toInt()} min to spare."
            }
            val newLeg = leg.copy(
                title = leg.title.replace(Regex(" towards .*$"), " towards ${ride.headsign}"),
                minutes = (ride.arriveSec - ride.departSec) / 60.0,
                departAt = ride.departSec, arriveAt = ride.arriveSec,
                detail = "Train at ${clock(ride.departSec)}" + (if (wait > 0) " (about $wait min wait)" else "") +
                    ", arrives ${clock(ride.arriveSec)}. " + leg.detail,
            )
            t = ride.arriveSec.toDouble()
            newLeg
        }
        if (timed == 0 && warnings.isEmpty()) return trip
        // The timetable replaces the rough service-hours warnings; keep the others (e.g. buses).
        val kept = trip.warnings.filterNot { it.startsWith("Metro isn't running") || it.startsWith("Late trip") }
        return trip.copy(
            legs = legs, minutes = (t - startSec) / 60, warnings = warnings + kept,
            departMinute = startSec / 60, timetabled = timed > 0,
        )
    }

    fun clock(sec: Int): String = MetroInfo.format(Math.floorDiv(sec, 60))
}
