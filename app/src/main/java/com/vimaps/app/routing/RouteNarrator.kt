package com.vimaps.app.routing

import com.vimaps.app.data.Bengaluru
import com.vimaps.app.data.LatLon
import com.vimaps.app.data.Place

/**
 * Turns raw router steps + detected flyovers into rich, human directions.
 *
 * The goal is "explain it like a local friend in the passenger seat": which road,
 * how long, which lane, what you'll see, and very explicit flyover instructions
 * (go UP vs. stay BELOW), since that is the most common mistake on Bengaluru roads.
 */
class RouteNarrator(private val landmarks: List<Place> = Bengaluru.places) {

    fun narrate(
        route: Route,
        flyovers: List<Flyover>,
        originName: String,
        destinationName: String,
        walking: Boolean = false,
    ): List<GuidanceItem> {
        val items = ArrayList<GuidanceItem>()
        val steps = route.steps.filterIndexed { i, s ->
            // Drop zero-length noise and the "exit roundabout" echo step.
            !(s.maneuverType == "exit roundabout" || s.maneuverType == "exit rotary") &&
                !(s.distance < 1.0 && s.maneuverType !in setOf("arrive", "depart") && i != route.steps.lastIndex)
        }

        for ((i, s) in steps.withIndex()) {
            val next = steps.getOrNull(i + 1)
            items += narrateStep(s, next, route, flyovers, originName, destinationName)
        }
        for (f in flyovers) items += narrateFlyover(f, route, steps)

        items.sortWith(compareBy<GuidanceItem> { it.atDistance }.thenBy { if (it.kind == GuidanceKind.ARRIVE) 1 else 0 })
        // Recompute leg distances after merging flyover callouts into the step list.
        return items.mapIndexed { i, it ->
            val nextAt = items.getOrNull(i + 1)?.atDistance ?: route.distance
            val detail = if (walking) it.detail.replace(" Look for a safe spot to stop.", "").replace("Then stay on this road", "Then keep walking")
                else it.detail
            it.copy(legDistance = (nextAt - it.atDistance).coerceAtLeast(0.0), detail = detail)
        }
    }

    fun summary(route: Route, flyovers: List<Flyover>): String {
        val via = route.steps.filter { it.roadLabel != null }.maxByOrNull { it.distance }?.roadLabel
        val up = flyovers.count { it.onRoute }
        val parts = mutableListOf(Geo.formatDistance(route.distance), Geo.formatDuration(route.duration))
        if (up > 0) parts += "$up flyover" + if (up > 1) "s" else ""
        return parts.joinToString(" · ") + (via?.let { "\nvia $it" } ?: "")
    }

    // ------------------------------------------------------------------ steps

    private fun narrateStep(
        s: RouteStep,
        next: RouteStep?,
        route: Route,
        flyovers: List<Flyover>,
        originName: String,
        destinationName: String,
    ): GuidanceItem {
        val road = s.roadLabel
        val onto = road?.let { " onto $it" } ?: ""
        val on = road?.let { " on $it" } ?: ""
        val mod = s.modifier
        val dirWord = mod?.let(::modifierWords) ?: "straight"

        val (kind, title) = when (s.maneuverType) {
            "depart" -> GuidanceKind.DEPART to "Head ${cardinal(s.bearingAfter.toDouble())}$on"
            "arrive" -> GuidanceKind.ARRIVE to "Arrive at $destinationName"
            "turn" -> if (mod == "uturn") GuidanceKind.TURN to "Make a U-turn$on"
                else if (mod == "straight") GuidanceKind.CONTINUE to "Go straight$onto"
                else GuidanceKind.TURN to "Turn $dirWord$onto"
            "end of road" -> GuidanceKind.TURN to "At the end of the road, turn $dirWord$onto"
            "new name" -> GuidanceKind.CONTINUE to (road?.let { "Continue onto $it" } ?: "Continue straight")
            "continue" -> if (mod == "uturn") GuidanceKind.TURN to "Make a U-turn$on"
                else GuidanceKind.CONTINUE to "Continue ${if (mod == null || mod == "straight") "straight" else dirWord}$on"
            "merge" -> GuidanceKind.MERGE to "Merge ${mod?.let(::sideWord) ?: ""}$onto".replace("  ", " ")
            "on ramp" -> GuidanceKind.RAMP to "Take the ramp on the ${mod?.let(::sideWord) ?: "right"}$onto"
            "off ramp" -> GuidanceKind.RAMP to "Take the exit on the ${mod?.let(::sideWord) ?: "left"}" +
                (s.exits?.let { " (exit $it)" } ?: "") + (road?.let { " towards $it" } ?: "")
            "fork" -> GuidanceKind.KEEP to "Keep ${mod?.let(::sideWord) ?: "straight"} at the fork$onto"
            "roundabout", "rotary", "roundabout turn" -> GuidanceKind.ROUNDABOUT to
                "At the ${s.rotaryName ?: "roundabout"}, take the ${ordinal(s.exitNumber ?: 1)} exit$onto"
            "notification" -> GuidanceKind.CONTINUE to "Continue$on"
            else -> GuidanceKind.CONTINUE to "Continue$on"
        }

        val detail = buildList {
            if (s.maneuverType == "depart") {
                add("Start from $originName and head ${cardinal(s.bearingAfter.toDouble())}${road?.let { " along $it" } ?: ""}.")
            }
            laneAdvice(s)?.let(::add)
            nearestLandmark(s.location, 350.0)?.let { (p, d) ->
                if (s.maneuverType != "depart" && s.maneuverType != "arrive") add(
                    if (d < 120) "This is at ${p.name}." else "This is about ${Geo.formatDistance(d)} from ${p.name}."
                )
            }
            s.destinations?.let { add("Follow the signboards for ${it.replace(",", ", ").replace(":", " –")}.") }
            if (s.maneuverType == "arrive") {
                val side = when (mod) { "left" -> " on your left"; "right" -> " on your right"; else -> " ahead" }
                add("Your destination, $destinationName, is$side. Look for a safe spot to stop.")
            } else if (s.distance >= 1) {
                val t = if (s.duration < 60) "under a minute" else "about ${Geo.formatDuration(s.duration)}"
                add(
                    "Then stay${road?.let { " on $it" } ?: " on this road"} for ${Geo.formatDistance(s.distance)} " +
                        "($t)" + (next?.let { n -> ", until you ${upcomingVerb(n)}." } ?: ".")
                )
                // Heads-up about flyovers that begin during this leg.
                flyovers.filter { it.startDistance > s.startDistance + 30 && it.startDistance < s.startDistance + s.distance }
                    .forEach { f ->
                        val inM = Geo.formatDistance(f.startDistance - s.startDistance)
                        add(
                            if (f.onRoute) "Heads-up: after $inM you will go UP onto ${flyoverName(f)}."
                            else "Heads-up: after $inM a flyover starts. Your route stays BELOW it, at ground level."
                        )
                    }
                passingLandmarks(route, s)?.let(::add)
            }
        }.joinToString(" ")

        val spoken = when (s.maneuverType) {
            "arrive" -> "You have arrived at $destinationName"
            else -> title
        }
        return GuidanceItem(
            kind = kind,
            direction = mod,
            title = title,
            detail = detail,
            spoken = spoken,
            atDistance = s.startDistance,
            legDistance = s.distance,
            location = s.location,
            lanes = s.lanes,
        )
    }

    // --------------------------------------------------------------- flyovers

    private fun narrateFlyover(f: Flyover, route: Route, steps: List<RouteStep>): List<GuidanceItem> {
        val start = Geo.along(route.geometry, route.cumulative, f.startDistance)
        val end = Geo.along(route.geometry, route.cumulative, f.endDistance)
        val roadHere = steps.lastOrNull { it.startDistance <= f.startDistance + 30 }?.roadLabel
        val name = if (f.name == null && roadHere != null) "the flyover on $roadHere" else flyoverName(f)
        val len = Geo.formatDistance(f.length)
        val near = nearestLandmark(start, 500.0)?.first?.name
        val nearEnd = nearestLandmark(end, 500.0)?.first?.name
        // A maneuver close to the flyover start tells us which side the ramp is on.
        val rampStep = steps.firstOrNull { kotlin.math.abs(it.startDistance - f.startDistance) < 120 && it.modifier != null }
        val rampSide = rampStep?.modifier?.let {
            when {
                it.contains("left") -> "left"
                it.contains("right") -> "right"
                else -> null
            }
        }

        return if (f.onRoute) {
            val laneHint = when (rampSide) {
                "left" -> "Keep LEFT and take the ramp that climbs up."
                "right" -> "Keep RIGHT and take the ramp that climbs up."
                else -> "Stay in the middle lanes and follow the road that rises; do not drift into the side lanes."
            }
            val roadBelow = route.steps.lastOrNull { it.startDistance <= f.endDistance }?.roadLabel
            listOf(
                GuidanceItem(
                    kind = GuidanceKind.FLYOVER_UP,
                    direction = rampSide,
                    title = "Take $name",
                    detail = buildString {
                        append("FLYOVER: go UP. ")
                        near?.let { append("Near $it, ") }
                        append(laneHint.replaceFirstChar { if (near != null) it.lowercaseChar() else it })
                        append(" The side service road stays at ground level. Do not take it. ")
                        append("You'll be on the flyover for $len")
                        nearEnd?.let { append(" and come down near $it") }
                        append(". Avoid changing lanes on the flyover.")
                    },
                    spoken = "Flyover ahead. ${laneHint.substringBefore(".")}, and go up the flyover.",
                    atDistance = f.startDistance,
                    legDistance = f.length,
                    location = start,
                    flyover = f,
                ),
                GuidanceItem(
                    kind = GuidanceKind.FLYOVER_DOWN,
                    direction = null,
                    title = "Come down from the flyover",
                    detail = buildString {
                        append("The flyover ends here")
                        roadBelow?.let { append(" and you're back at ground level on $it") }
                        nearEnd?.let { append(", near $it") }
                        append(". Watch for vehicles merging in from the service road on your left.")
                    },
                    spoken = "Coming down from the flyover. Watch for merging traffic.",
                    atDistance = f.endDistance,
                    legDistance = 0.0,
                    location = end,
                    flyover = f,
                ),
            )
        } else {
            val after = steps.firstOrNull { it.startDistance in f.startDistance..(f.endDistance + 300) && it.modifier != null }
            val sideAdvice = when {
                after?.modifier?.contains("left") == true ->
                    "keep to the LEFT lanes, because you'll turn left under or after the flyover."
                after?.modifier?.contains("right") == true || after?.modifier == "uturn" ->
                    "use the ground-level lanes. Your right turn or U-turn is under the flyover, so do not climb the ramp."
                else -> "keep to the ground-level lanes beside the ramp."
            }
            listOf(
                GuidanceItem(
                    kind = GuidanceKind.STAY_BELOW,
                    direction = null,
                    title = "Stay BELOW. Don't take the flyover",
                    detail = "A flyover${(f.name ?: roadHere)?.let { " ($it)" } ?: ""} starts here" +
                        (near?.let { " near $it" } ?: "") +
                        " and runs above the road for $len. Your route does NOT go up: " + sideAdvice,
                    spoken = "Do not take the flyover. Stay below at ground level.",
                    atDistance = f.startDistance,
                    legDistance = f.length,
                    location = start,
                    flyover = f,
                ),
            )
        }
    }

    // ----------------------------------------------------------------- helpers

    private fun flyoverName(f: Flyover): String {
        val n = f.name ?: return "the flyover"
        val lower = n.lowercase()
        return when {
            lower.contains("flyover") || lower.contains("elevated") || lower.contains("bridge") -> "the $n"
            else -> "the flyover on $n"
        }
    }

    private fun laneAdvice(s: RouteStep): String? {
        val lanes = s.lanes
        if (lanes.size < 2) return null
        val validIdx = lanes.indices.filter { lanes[it].valid }
        if (validIdx.isEmpty() || validIdx.size == lanes.size) return null
        val n = lanes.size
        val which = when {
            validIdx.all { it < n / 2.0 } -> "left"
            validIdx.all { it >= n / 2.0 } -> "right"
            else -> "middle"
        }
        val count = validIdx.size
        return "Use the $which ${if (count == 1) "lane" else "$count lanes"} (of $n)."
    }

    private fun upcomingVerb(n: RouteStep): String = if (n.modifier == "uturn") "make a U-turn" else when (n.maneuverType) {
        "arrive" -> "reach your destination"
        "turn", "end of road" -> when (n.modifier) {
            "uturn" -> "make a U-turn"
            "straight" -> "go straight through the junction"
            else -> "turn ${n.modifier?.let(::modifierWords) ?: ""}${n.roadLabel?.let { " onto $it" } ?: ""}"
        }
        "roundabout", "rotary" -> "reach the ${n.rotaryName ?: "roundabout"}"
        "fork" -> "reach a fork"
        "off ramp" -> "take the exit"
        "on ramp" -> "take the ramp"
        "merge" -> "merge"
        else -> n.roadLabel?.let { "join $it" } ?: "reach the next junction"
    }

    private fun passingLandmarks(route: Route, s: RouteStep): String? {
        if (s.distance < 800) return null
        val line = Geo.slice(route.geometry, route.cumulative, s.startDistance + 200, s.startDistance + s.distance - 200)
        if (line.size < 2) return null
        val passed = landmarks
            .filter { Geo.distance(it.location, s.location) > 400 }
            .map { it to Geo.snap(it.location, line).distance }
            .filter { it.second < 250 }
            .sortedBy { it.second }
            .take(2)
            .map { it.first.name }
        return if (passed.isEmpty()) null else "On the way you'll pass ${passed.joinToString(" and ")}."
    }

    private fun nearestLandmark(p: LatLon, within: Double): Pair<Place, Double>? =
        landmarks.map { it to Geo.distance(it.location, p) }.filter { it.second <= within }.minByOrNull { it.second }

    companion object {
        fun modifierWords(m: String) = when (m) {
            "sharp left" -> "sharp left"
            "sharp right" -> "sharp right"
            "slight left" -> "slightly left"
            "slight right" -> "slightly right"
            "uturn" -> "around"
            else -> m
        }

        fun sideWord(m: String) = when {
            m.contains("left") -> "left"
            m.contains("right") -> "right"
            else -> "straight"
        }

        fun cardinal(b: Double): String =
            listOf("north", "northeast", "east", "southeast", "south", "southwest", "west", "northwest")[(((b + 22.5) % 360) / 45).toInt()]

        fun ordinal(n: Int) = when (n) {
            1 -> "1st"; 2 -> "2nd"; 3 -> "3rd"; else -> "${n}th"
        }
    }
}
