package com.vimaps.app.routing

import com.vimaps.app.data.LatLon

/**
 * Live progress along a [MetroTrip] from GPS: which leg you're on, the next station on a ride,
 * and what to say ("Next station: Chickpete", "Get off at the next station, Lalbagh").
 *
 * Works on the whole trip as one line (walk paths + stops of each ride). Underground stretches
 * can lose GPS; progress then simply resumes when a fix comes back.
 */
class MetroNavigator(private val trip: MetroTrip) {

    data class Progress(
        val legIndex: Int,
        /** Next stop name on the current ride (null when not riding). */
        val nextStop: String?,
        /** Stops left until you get off (rides only). */
        val stopsLeft: Int,
        val metersLeftInLeg: Double,
        val minutesLeft: Double,
        val offTrip: Double,
        val arrived: Boolean,
        val speak: String?,
    )

    private val line = ArrayList<LatLon>()
    /** Index in [line] where each leg starts. */
    private val legStart = IntArray(trip.legs.size)
    /** For ride stops: position in [line] → (leg, stop index). */
    private val stopAt = HashMap<Int, Pair<Int, Int>>()

    init {
        trip.legs.forEachIndexed { li, leg ->
            legStart[li] = line.size
            leg.path.forEachIndexed { k, p ->
                if (leg.kind == TripLegKind.RIDE) stopAt[line.size] = li to k
                line += p
            }
        }
    }

    private val cum = Geo.cumulative(line)
    private var lastIndex = 0
    private var lastLeg = -1
    private val said = HashSet<String>()

    fun update(p: LatLon): Progress {
        val from = (lastIndex - 3).coerceAtLeast(0)
        val to = (lastIndex + 60).coerceAtMost(line.size - 1)
        var snap = Geo.snap(p, line, from, to)
        if (snap.distance > 250) snap = Geo.snap(p, line).takeIf { it.index >= lastIndex || it.distance < 80 } ?: snap
        lastIndex = maxOf(lastIndex, snap.index)
        val travelled = cum[snap.index] + (cum[(snap.index + 1).coerceAtMost(cum.size - 1)] - cum[snap.index]) * snap.fraction
        val total = cum.last()

        val leg = legStart.indices.last { legStart[it] <= lastIndex.coerceAtLeast(0) }.let { li ->
            // At the very end of a leg, you're really starting the next one.
            val endIdx = if (li + 1 < legStart.size) legStart[li + 1] - 1 else line.size - 1
            if (li + 1 < legStart.size && cum[endIdx] - travelled < 25) li + 1 else li
        }
        val l = trip.legs[leg]
        val legEnd = if (leg + 1 < legStart.size) cum[legStart[leg + 1] - 1] else total
        val metersLeft = (legEnd - travelled).coerceAtLeast(0.0)
        val minutesLeft = trip.legs.drop(leg + 1).sumOf { it.minutes } + l.minutes * (metersLeft / l.distance.coerceAtLeast(1.0)).coerceIn(0.0, 1.0)

        var nextStop: String? = null
        var stopsLeft = 0
        var speak: String? = null
        if (leg != lastLeg) {
            lastLeg = leg
            speak = when (l.kind) {
                TripLegKind.RIDE -> "Take the ${l.lineName} towards ${l.title.substringAfter("towards ")}. Get off at ${l.stopNames.lastOrNull()}, ${l.stops} stops."
                else -> l.title
            }
        }
        if (l.kind == TripLegKind.RIDE) {
            val firstStop = legStart[leg]
            val passed = (firstStop until firstStop + l.path.size).lastOrNull { cum[it] <= travelled + 60 } ?: firstStop
            val k = stopAt[passed]?.second ?: 0
            val nextK = (k + 1).coerceAtMost(l.stopNames.lastIndex)
            nextStop = l.stopNames.getOrNull(nextK)
            stopsLeft = (l.stopNames.lastIndex - k).coerceAtLeast(0)
            if (speak == null && stopsLeft > 0) {
                val key = "$leg:$nextK"
                if (key !in said) {
                    said += key
                    speak = if (stopsLeft == 1) "Get off at the next station, $nextStop." else "Next station: $nextStop."
                }
            }
        } else if (speak == null && metersLeft < 120 && leg + 1 < trip.legs.size) {
            val key = "near:$leg"
            if (key !in said) {
                said += key
                val next = trip.legs[leg + 1]
                speak = when (next.kind) {
                    TripLegKind.RIDE -> "The ${if (next.mode == com.vimaps.app.data.TransitMode.BUS) "bus stop" else "station"} is just ahead."
                    else -> null
                }
            }
        }
        val arrived = total - travelled < 30 && leg == trip.legs.lastIndex
        if (arrived && "arrived" !in said) { said += "arrived"; speak = "You have arrived." }
        return Progress(leg, nextStop, stopsLeft, metersLeft, minutesLeft, snap.distance, arrived, speak)
    }
}
