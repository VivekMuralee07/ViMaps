package com.vimaps.app.routing

/**
 * Time left on a drive that learns from how you're actually moving.
 *
 * The plan's own times (per step, traffic estimate included) say how long each stretch should
 * take. Over the last 3 minutes, this compares how long you really took with what the plan
 * expected for the same stretch: crawling in a jam gives a pace factor above 1, a clear road
 * below 1. The factor is applied in full to the next 3 km (the jam you're in is likely to go on
 * for a bit) and only partly to the rest of the trip.
 */
class EtaEstimator(private val route: Route, initialPace: Double = 1.0) {
    private val startAt = DoubleArray(route.steps.size)
    private val totalPlanned: Double

    init {
        var t = 0.0
        route.steps.forEachIndexed { i, s -> startAt[i] = t; t += s.duration }
        totalPlanned = if (route.steps.isEmpty()) route.duration else t
    }

    private data class Sample(val timeMs: Long, val travelled: Double)
    private val samples = ArrayDeque<Sample>()

    /** Current pace: 1 = as planned, 2 = twice as slow. */
    var pace = initialPace.coerceIn(0.5, 3.0)
        private set

    /** Planned seconds from the start to [d] metres along the route. */
    fun plannedAt(d: Double): Double {
        val steps = route.steps
        if (steps.isEmpty()) return route.duration * (d / route.distance.coerceAtLeast(1.0)).coerceIn(0.0, 1.0)
        var i = steps.indexOfLast { it.startDistance <= d }.coerceAtLeast(0)
        val s = steps[i]
        val f = if (s.distance > 0) ((d - s.startDistance) / s.distance).coerceIn(0.0, 1.0) else 1.0
        return startAt[i] + s.duration * f
    }

    /** Record where you are ([travelled] metres along) at [nowMs]; returns seconds left. */
    fun update(travelled: Double, nowMs: Long): Double {
        samples.addLast(Sample(nowMs, travelled))
        while (samples.size > 2 && nowMs - samples.first().timeMs > WINDOW_MS) samples.removeFirst()
        val first = samples.first()
        val actual = (nowMs - first.timeMs) / 1000.0
        if (actual >= 45) {
            val planned = plannedAt(travelled) - plannedAt(first.travelled)
            val raw = (actual / planned.coerceAtLeast(1.0)).coerceIn(0.5, 3.0)
            pace += (raw - pace) * 0.25 // ease toward the new pace
        }
        return remaining(travelled)
    }

    fun remaining(travelled: Double): Double {
        val nearEnd = (travelled + NEAR_M).coerceAtMost(route.distance)
        val near = plannedAt(nearEnd) - plannedAt(travelled)
        val far = totalPlanned - plannedAt(nearEnd)
        return (near * pace + far * (1 + (pace - 1) * FAR_WEIGHT)).coerceAtLeast(0.0)
    }

    companion object {
        const val WINDOW_MS = 180_000L
        const val NEAR_M = 3_000.0
        const val FAR_WEIGHT = 0.35
    }
}
