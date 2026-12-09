package com.vimaps.app.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vimaps.app.data.Eatery
import com.vimaps.app.data.MetroAlert
import com.vimaps.app.data.MetroTimetable
import com.vimaps.app.data.Veg
import com.vimaps.app.routing.Geo
import com.vimaps.app.routing.MetroRouter
import com.vimaps.app.routing.TimetableTrip
import com.vimaps.app.ui.components.Glass
import com.vimaps.app.ui.components.Pill
import com.vimaps.app.ui.components.pulse
import com.vimaps.app.ui.theme.VM

private fun radiusLabel(m: Int) = if (m >= 1000) "${m / 1000}${if (m % 1000 != 0) "." + (m % 1000) / 100 else ""} km" else "$m m"

private fun lineColor(hex: String): Color = runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(VM.Violet)

// ==================================================================== station board

/** "Next trains" inside the place card of a metro station. */
@Composable
internal fun StationBoardSection(board: StationBoardUi, alerts: List<MetroAlert>) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(VM.GlassLight).padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Schedule, null, tint = VM.Teal, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("NEXT TRAINS · ${board.station.uppercase()}", color = VM.TextFaint, style = MaterialTheme.typography.labelSmall,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (board.groups.isEmpty()) {
            Text("No trains in the timetable for this station today.", color = VM.TextDim, style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 6.dp))
        }
        board.groups.forEach { g -> BoardRow(g, board.nowSec) }
        val lines = board.groups.map { it.line }.distinct()
        alerts.filter { a -> lines.any { a.concerns(it) } }.take(2).forEach { a ->
            Spacer(Modifier.height(8.dp)); AlertBanner(a)
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "Scheduled times from BMRCL's published timetable (via the community bmrcl-gtfs feed), not live positions. Trains can run a few minutes off.",
            color = VM.TextFaint, style = MaterialTheme.typography.labelSmall,
        )
    }
}

@Composable
private fun BoardRow(g: MetroTimetable.BoardGroup, nowSec: Int) {
    val c = lineColor(g.colour)
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(5.dp).height(38.dp).clip(CircleShape).background(c))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text("${g.line} → ${g.towards}", color = VM.Text, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val times = g.next.joinToString(" · ") { d ->
                TimetableTrip.clock(d.sec).removeSuffix(" am").removeSuffix(" pm") +
                    if (d.headsign != g.towards) " (${d.headsign.substringBefore(" (").substringBefore(',')})" else ""
            }
            Text(times.ifEmpty { "No more trains today" }, color = VM.TextDim, style = MaterialTheme.typography.bodySmall,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            val firstLast = listOfNotNull(g.first?.let { "First ${TimetableTrip.clock(it)}" }, g.last?.let { "last ${TimetableTrip.clock(it)}" }).joinToString(" · ")
            if (firstLast.isNotEmpty()) Text(firstLast, color = VM.TextFaint, style = MaterialTheme.typography.labelSmall)
        }
        g.next.firstOrNull()?.let { d ->
            val mins = (d.sec - nowSec + 59) / 60
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(if (mins <= 0) "now" else "$mins", color = c.takeIf { g.colour != "#FFDF00" } ?: VM.Amber,
                    fontWeight = FontWeight.Black, fontSize = 20.sp)
                if (mins > 0) Text("min", color = VM.TextDim, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

/** One unofficial service alert. */
@Composable
internal fun AlertBanner(a: MetroAlert) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0x33FF5C8A)).padding(8.dp), verticalAlignment = Alignment.Top) {
        Icon(Icons.Filled.Campaign, null, tint = VM.Rose, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(8.dp))
        Column {
            Text(a.header.ifBlank { a.description }, color = VM.Text, style = MaterialTheme.typography.bodySmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
            if (a.header.isNotBlank() && a.description.isNotBlank() && a.description != a.header) {
                Text(a.description, color = VM.TextDim, style = MaterialTheme.typography.labelSmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
            Text("Unofficial alert, from BMRCL's posts on X", color = VM.TextFaint, style = MaterialTheme.typography.labelSmall)
        }
    }
}

// ==================================================================== food nearby

@Composable
internal fun EatsPanel(state: UiState, actions: MapActions) {
    val e = state.eats ?: return
    com.vimaps.app.ui.components.SheetFrame(key = e.centre) {
        run {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("${e.category.title.uppercase()} NEARBY", color = VM.TextFaint, style = MaterialTheme.typography.labelSmall)
                    Text("Around ${e.placeName}", color = VM.Text, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                CloseButton(actions::onCloseEats)
            }
            Spacer(Modifier.height(10.dp))
            // What to look for
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                com.vimaps.app.data.NearbyCategory.entries.forEach { c ->
                    val on = c == e.category
                    Row(
                        Modifier.clip(RoundedCornerShape(14.dp))
                            .background(if (on) VM.Accent else Brush.linearGradient(listOf(VM.GlassLight, VM.GlassLight)))
                            .clickable { actions.onNearbyCategory(c) }.padding(horizontal = 11.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(c.emoji, fontSize = 13.sp)
                        Spacer(Modifier.width(5.dp))
                        Text(c.label, color = if (on) VM.Night else VM.TextDim, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            // Radius
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(VM.GlassLight).padding(3.dp)) {
                e.category.radii.map { it to "Within ${radiusLabel(it)}" }.forEach { (m, label) ->
                    val on = e.radius == m
                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(13.dp)).then(if (on) Modifier.background(VM.Accent) else Modifier)
                            .clickable { actions.onEatsRadius(m) }.padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text(label, color = if (on) VM.Night else VM.TextDim, style = MaterialTheme.typography.labelLarge) }
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                EatFilter.entries.filter { e.category == com.vimaps.app.data.NearbyCategory.FOOD || it == EatFilter.OPEN_NOW }.forEach { f ->
                    val on = f in e.filters
                    Box(
                        Modifier.clip(RoundedCornerShape(14.dp))
                            .background(if (on) VM.FlyoverBrush else Brush.linearGradient(listOf(VM.GlassLight, VM.GlassLight)))
                            .clickable { actions.onEatsFilter(f) }.padding(horizontal = 12.dp, vertical = 7.dp),
                    ) { Text(f.label, color = if (on) VM.Night else VM.TextDim, style = MaterialTheme.typography.labelMedium) }
                }
            }
            Spacer(Modifier.height(10.dp))
            val shown = e.shown
            when {
                e.loading && shown.isEmpty() -> {
                    val p = pulse(900)
                    Text(if (e.category == com.vimaps.app.data.NearbyCategory.FOOD) "Finding places to eat…" else "Finding ${e.category.title.lowercase()}…", color = VM.Text.copy(alpha = 0.5f + 0.5f * p), style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(vertical = 16.dp))
                }
                e.error != null -> Column(Modifier.padding(vertical = 8.dp)) {
                    Text(e.error, color = VM.Rose, style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(8.dp))
                    SmallAction(Icons.Filled.Refresh, "Try again", VM.Teal, onClick = actions::onNearbyRetry)
                }
                shown.isEmpty() -> Text(
                    if (e.all.isEmpty()) "No ${e.category.title.lowercase()} are mapped within ${radiusLabel(e.category.radii.last())} of here on OpenStreetMap."
                    else if (e.radius < e.category.radii.last() && e.all.any { it.distance > e.radius }) "Nothing matches within ${radiusLabel(e.radius)}. Try ${radiusLabel(e.category.radii.last())}${if (e.filters.isNotEmpty()) " or clear the filters" else ""}."
                    else "Nothing matches these filters.",
                    color = VM.TextDim, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 12.dp),
                )
                else -> {
                    Text("${shown.size} place${if (shown.size > 1) "s" else ""} · nearest first", color = VM.TextDim, style = MaterialTheme.typography.labelMedium)
                    Spacer(Modifier.height(6.dp))
                    val full = com.vimaps.app.ui.components.LocalSheetLevel.current == com.vimaps.app.ui.components.SheetLevel.FULL
                    LazyColumn(Modifier.heightIn(max = if (full) 560.dp else 360.dp), verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 4.dp)) {
                        items(shown, key = { it.id }) { it -> EateryCard(it, it.id == e.selectedId, e, actions) }
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Text("Places © OpenStreetMap contributors. No ratings or reviews; details and opening hours may be missing or out of date.",
                color = VM.TextFaint, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun EateryCard(x: Eatery, selected: Boolean, e: EatsUi, actions: MapActions) {
    val c = lineColor(x.kind.colour)
    val shape = RoundedCornerShape(18.dp)
    val ctx = LocalContext.current
    Column(
        Modifier.fillMaxWidth().clip(shape)
            .background(Brush.linearGradient(listOf(c.copy(alpha = if (selected) 0.26f else 0.12f), VM.GlassLight)))
            .border(if (selected) 1.5.dp else 1.dp, if (selected) c else c.copy(alpha = 0.30f), shape)
            .clickable { actions.onEaterySelect(x.id) }.padding(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).clip(RoundedCornerShape(13.dp)).background(c.copy(alpha = 0.9f)), contentAlignment = Alignment.Center) {
                Text(x.kind.emoji, fontSize = 20.sp)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(x.name, color = VM.Text, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text((listOf(x.kind.label, x.cuisineLabel) + x.details).filter { it.isNotEmpty() && !x.name.contains(it, ignoreCase = true) }.joinToString(" · "), color = VM.TextDim,
                    style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    when (x.openAt(e.at)) {
                        true -> Pill("OPEN NOW", Brush.linearGradient(listOf(VM.Teal, VM.Teal)))
                        false -> Pill("CLOSED", Brush.linearGradient(listOf(VM.GlassLight, VM.GlassLight)), VM.Rose)
                        null -> Unit
                    }
                    when (x.veg) {
                        Veg.PURE_VEG -> Pill("PURE VEG", Brush.linearGradient(listOf(Color(0xFF2E9E4F), Color(0xFF2E9E4F))), Color.White)
                        Veg.VEG_OPTIONS -> Pill("VEG OPTIONS", Brush.linearGradient(listOf(VM.GlassLight, VM.GlassLight)), if (VM.light) Color(0xFF1E8A45) else Color(0xFF7BE495))
                        else -> Unit
                    }
                }
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(Geo.formatDistance(x.distance), color = VM.Text, style = MaterialTheme.typography.labelLarge)
                val walk = kotlin.math.ceil(x.distance * MetroRouter.DETOUR / MetroRouter.WALK_M_PER_MIN).toInt().coerceAtLeast(1)
                val walkable = e.category !in setOf(com.vimaps.app.data.NearbyCategory.PETROL, com.vimaps.app.data.NearbyCategory.EV, com.vimaps.app.data.NearbyCategory.HOSPITAL)
                Text(if (walkable && walk <= 25) "~$walk min walk" else "~${kotlin.math.ceil(x.distance * MetroRouter.DETOUR / 300.0).toInt() + 1} min drive",
                    color = VM.TextDim, style = MaterialTheme.typography.labelSmall)
            }
        }
        if (selected) {
            Spacer(Modifier.height(8.dp))
            x.address?.let { Text(it, color = VM.TextDim, style = MaterialTheme.typography.bodySmall) }
            x.hours?.let { Text("Hours: $it", color = VM.TextDim, style = MaterialTheme.typography.bodySmall) }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SmallAction(Icons.Filled.Directions, "Directions", VM.Teal) { actions.onEateryDirections(x) }
                x.phone?.let { ph ->
                    SmallAction(Icons.Filled.Phone, "Call", VM.Text) {
                        runCatching { ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + ph.split(';').first().replace(" ", "")))) }
                    }
                }
                x.website?.let { w ->
                    SmallAction(Icons.Filled.Language, "Website", VM.Text) {
                        runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(if (w.startsWith("http")) w else "https://$w"))) }
                    }
                }
            }
        }
    }
}
