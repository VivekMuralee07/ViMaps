package com.vimaps.app.routing

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/**
 * Replaces the straight-line walking and auto legs of a [MetroTrip] with real street paths:
 * walking from the free FOSSGIS foot router (routing.openstreetmap.de, OpenStreetMap data),
 * auto/cab legs from the OSRM car router. Legs that can't be routed keep their estimate.
 */
class TripRefiner(
    private val foot: OsrmClient = OsrmClient(baseUrl = "https://routing.openstreetmap.de/routed-foot", profile = "foot"),
    private val car: OsrmClient = OsrmClient(),
) {
    suspend fun refine(trip: MetroTrip): MetroTrip = coroutineScope {
        val legs = trip.legs.map { leg ->
            async {
                if (leg.kind != TripLegKind.WALK && leg.kind != TripLegKind.AUTO) return@async leg
                if (leg.distance < 40) return@async leg
                runCatching {
                    val r = (if (leg.kind == TripLegKind.WALK) foot else car).route(leg.from, leg.to)
                    refined(leg, r)
                }.getOrDefault(leg)
            }
        }.awaitAll()
        withLegs(trip, legs)
    }

    companion object {
        fun refined(leg: TripLeg, r: Route): TripLeg {
            val minutes = if (leg.kind == TripLegKind.WALK) r.distance / MetroRouter.WALK_M_PER_MIN
            // City traffic: OSRM's free-flow car time is optimistic, so use at least 18 km/h + pickup.
            else maxOf(r.duration / 60, r.distance / 300.0) + 5
            val detail = if (leg.kind == TripLegKind.WALK) leg.detail.replace(Regex("About [^ ]+ [^ ]+ on foot"), "About ${Geo.formatDistance(r.distance)} on foot")
            else leg.detail.replace(Regex("It's [^ ]+ [^ ]+ from"), "It's ${Geo.formatDistance(r.distance)} from")
            return leg.copy(path = r.geometry, distance = r.distance, minutes = minutes, detail = detail, routed = true)
        }

        fun withLegs(trip: MetroTrip, legs: List<TripLeg>): MetroTrip {
            val delta = legs.zip(trip.legs).sumOf { (n, o) -> n.minutes - o.minutes }
            val walk = legs.filter { it.kind == TripLegKind.WALK }.sumOf { it.distance }
            return trip.copy(
                legs = legs, minutes = trip.minutes + delta, walkMeters = walk,
                summary = trip.summary.replace(Regex("[^·]+ walking$"), " ${Geo.formatDistance(walk)} walking"),
            )
        }
    }
}
