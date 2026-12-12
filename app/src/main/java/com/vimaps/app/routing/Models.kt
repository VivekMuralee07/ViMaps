package com.vimaps.app.routing

import com.vimaps.app.data.LatLon

data class Lane(val indications: List<String>, val valid: Boolean)

/** One OSRM step: the maneuver at its start plus the road travelled until the next one. */
data class RouteStep(
    val maneuverType: String,
    val modifier: String?,
    val exitNumber: Int?,
    val location: LatLon,
    val bearingAfter: Int,
    val name: String,
    val ref: String?,
    val destinations: String?,
    val exits: String?,
    val rotaryName: String?,
    val distance: Double,
    val duration: Double,
    val lanes: List<Lane>,
    /** Distance from the route start to this step's maneuver (m). */
    val startDistance: Double,
) {
    /** "Hosur Road (NH44)" style label, or null for unnamed roads. */
    val roadLabel: String?
        get() = when {
            name.isNotBlank() && !ref.isNullOrBlank() && !name.contains(ref) -> "$name (${ref.replace(";", " /")})"
            name.isNotBlank() -> name
            !ref.isNullOrBlank() -> ref.replace(";", " /")
            else -> null
        }
}

data class Route(
    val geometry: List<LatLon>,
    /** OpenStreetMap node id for every vertex of [geometry] (may be empty). */
    val nodes: List<Long>,
    val distance: Double,
    val duration: Double,
    val steps: List<RouteStep>,
    /** The router's empty-road seconds for each piece of [geometry] (size - 1 values; may be empty). */
    val edgeDurations: List<Double> = emptyList(),
) {
    val cumulative: DoubleArray by lazy { Geo.cumulative(geometry) }
}

/**
 * An elevated road section relevant to the route.
 * [onRoute] = true: the route goes UP and over it.
 * [onRoute] = false: a flyover runs right above/beside the route, which stays on the road BELOW.
 */
data class Flyover(
    val name: String?,
    val startDistance: Double,
    val endDistance: Double,
    val onRoute: Boolean,
    val geometry: List<LatLon>,
    val source: String,
) {
    val length get() = endDistance - startDistance
}

enum class GuidanceKind { DEPART, TURN, KEEP, ROUNDABOUT, MERGE, RAMP, FLYOVER_UP, FLYOVER_DOWN, STAY_BELOW, CONTINUE, ARRIVE }

/** A fully narrated instruction, shown in the step list and spoken in drive mode. */
data class GuidanceItem(
    val kind: GuidanceKind,
    /** Maneuver direction used to pick an arrow icon: left, right, slight left, uturn... */
    val direction: String?,
    val title: String,
    val detail: String,
    /** Short sentence for text-to-speech. */
    val spoken: String,
    val atDistance: Double,
    /** Distance travelled after this instruction before the next one. */
    val legDistance: Double,
    val location: LatLon,
    val lanes: List<Lane> = emptyList(),
    val flyover: Flyover? = null,
)

data class RoutePlan(
    val origin: LatLon,
    val originName: String,
    val destination: LatLon,
    val destinationName: String,
    val route: Route,
    val flyovers: List<Flyover>,
    val guidance: List<GuidanceItem>,
    val summary: String,
    /** A walking route (no flyovers, lanes, speed limits or cameras). */
    val walking: Boolean = false,
    /** Shown on the route sheet, e.g. when the walking time is only an estimate. */
    val note: String? = null,
    /** Typical traffic already added to [route]'s times (null: none worth mentioning). */
    val traffic: TrafficInfo? = null,
    /** The router's empty-road route, before traffic: to re-time it for another departure. */
    val base: Route? = null,
    /** Planned departure (null: now). With "arrive by", worked out from the arrival time. */
    val leaveMillis: Long? = null,
    /** Name of the toll road this route uses, if any. */
    val toll: String? = null,
    /** Metres through the city's well-known jam spots. */
    val jamMeters: Double = 0.0,
    /** A departure soon that would save a fair bit of time. */
    val betterLeave: LeaveTime.Better? = null,
    /** Set when this option follows a way you usually take instead of the suggested one. */
    val usual: String? = null,
)

/** Metres of the route that run on top of flyovers. */
val RoutePlan.flyoverMeters: Double get() = flyovers.filter { it.onRoute }.sumOf { it.length }
val RoutePlan.flyoverCount: Int get() = flyovers.count { it.onRoute }

/** Picks which alternative to show first for a preference. */
object RouteChoice {
    /** Jam spots are avoided only by routes costing at most this much more time. */
    const val JAM_DETOUR_SEC = 300.0

    /** Your usual way is chosen over the quickest option if it costs at most this much more (or 15%). */
    const val USUAL_EXTRA_SEC = 300.0

    fun preferred(plans: List<RoutePlan>, pref: com.vimaps.app.data.RoutePreference, avoidTolls: Boolean = false, avoidJams: Boolean = false,
        preferUsual: Boolean = false): Int {
        if (plans.isEmpty()) return 0
        // Avoid tolls: only toll-free options, if there are any.
        var ok = plans.indices.filter { !avoidTolls || plans[it].toll == null }.ifEmpty { plans.indices.toList() }
        // Fewer jams: options within 5 minutes of the quickest, then the one through the fewest jam spots.
        if (avoidJams) {
            val quick = ok.minOf { plans[it].route.duration }
            val near = ok.filter { plans[it].route.duration <= quick + JAM_DETOUR_SEC }
            val least = near.minOf { plans[it].jamMeters }
            if (least < near.maxOf { plans[it].jamMeters } - 200) ok = near.filter { plans[it].jamMeters <= least + 200 }
        }
        val fastest = ok.minOf { plans[it].route.duration }
        if (preferUsual && pref == com.vimaps.app.data.RoutePreference.FASTEST) {
            ok.filter { plans[it].usual != null && plans[it].route.duration <= fastest + maxOf(USUAL_EXTRA_SEC, fastest * 0.15) }
                .minByOrNull { plans[it].route.duration }?.let { return it }
        }
        val idx = when (pref) {
            com.vimaps.app.data.RoutePreference.FASTEST -> ok.minByOrNull { plans[it].route.duration }
            // Only consider alternatives that cost at most 25% extra time, so a preference never picks a silly detour.
            com.vimaps.app.data.RoutePreference.MORE_FLYOVERS -> ok
                .filter { plans[it].route.duration <= fastest * 1.25 }
                .maxWithOrNull(compareBy<Int> { plans[it].flyoverMeters }.thenByDescending { plans[it].route.duration })
            com.vimaps.app.data.RoutePreference.FEWER_FLYOVERS -> ok
                .filter { plans[it].route.duration <= fastest * 1.25 }
                .minWithOrNull(compareBy<Int> { plans[it].flyoverMeters }.thenBy { plans[it].route.duration })
        }
        return idx ?: 0
    }
}
