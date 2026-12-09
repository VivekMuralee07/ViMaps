package com.vimaps.app.routing

import com.vimaps.app.data.LatLon

/** Turns a foot route into a [RoutePlan] for walking navigation. */
object WalkPlanner {
    /** Typical walking pace, about 4.7 km/h. */
    const val SPEED = 1.3

    /** Walks longer than this get a hint that metro or an auto may be quicker. */
    const val LONG_WALK = 4_000.0

    /**
     * [estimated]: the route came from the car router because the walking router was unavailable,
     * so times are recomputed at walking pace and the sheet says it's approximate.
     */
    fun plan(
        route: Route,
        origin: LatLon,
        originName: String,
        destination: LatLon,
        destinationName: String,
        narrator: RouteNarrator,
        estimated: Boolean = false,
    ): RoutePlan {
        val r = if (estimated) {
            route.copy(duration = route.distance / SPEED, steps = route.steps.map { it.copy(duration = it.distance / SPEED) })
        } else route
        val note = buildList {
            if (estimated) add("The walking route server didn't answer, so this follows roads for cars, timed at walking pace. Footpaths and shortcuts may be missing.")
            if (r.distance > LONG_WALK) add("That's a long walk (about ${Geo.formatDuration(r.duration)}). The metro or an auto may be quicker.")
        }.joinToString(" ").ifEmpty { null }
        return RoutePlan(
            origin, originName, destination, destinationName, r,
            flyovers = emptyList(),
            guidance = narrator.narrate(r, emptyList(), originName, destinationName, walking = true),
            summary = narrator.summary(r, emptyList()),
            walking = true,
            note = note,
        )
    }
}
