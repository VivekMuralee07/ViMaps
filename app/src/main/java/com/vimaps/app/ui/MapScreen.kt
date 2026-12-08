package com.vimaps.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Park
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Train
import androidx.compose.material.icons.filled.TripOrigin
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material.icons.filled.AltRoute
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.runtime.remember
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vimaps.app.data.Bengaluru
import com.vimaps.app.data.Place
import com.vimaps.app.map.MapMode
import com.vimaps.app.routing.Geo
import com.vimaps.app.routing.GuidanceItem
import com.vimaps.app.routing.GuidanceKind
import com.vimaps.app.ui.components.Glass
import com.vimaps.app.ui.components.LaneStrip
import com.vimaps.app.ui.components.ManeuverIcon
import com.vimaps.app.ui.components.Pill
import com.vimaps.app.ui.components.RoundGlassButton
import com.vimaps.app.ui.components.pulse
import com.vimaps.app.ui.theme.VM

/**
 * The whole ViMaps screen. The map itself is passed in as [mapContent], which keeps this
 * composable free of GL code (and lets screenshot tests render it with a map image).
 */
@Composable
fun MapScreen(
    state: UiState,
    actions: MapActions,
    mapContent: @Composable () -> Unit,
    animateSplash: Boolean = true,
) {
    Box(Modifier.fillMaxSize().background(VM.Night)) {
        mapContent()

        // Gentle vignettes keep floating UI readable over bright aerial imagery.
        Box(
            Modifier.fillMaxWidth().height(220.dp)
                .background(Brush.verticalGradient(listOf(Color(0xB3070B1A), Color.Transparent))),
        )
        Box(
            Modifier.fillMaxWidth().height(260.dp).align(Alignment.BottomCenter)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC070B1A)))),
        )

        // ---------------------------------------------------------------- top
        Column(Modifier.statusBarsPadding().padding(top = 10.dp)) {
            AnimatedContent(
                targetState = when {
                    state.sheet == Sheet.NAVIGATING -> 2
                    state.flyThroughAt != null -> 1
                    else -> 0
                },
                transitionSpec = { (slideInVertically { -it } + fadeIn()) togetherWith (slideOutVertically { -it } + fadeOut()) },
                label = "top",
            ) { top ->
                when (top) {
                    2 -> NavBanner(state)
                    1 -> FlyThroughHud(state, actions)
                    else -> Column {
                        if (state.sheet == Sheet.ROUTE || state.searchTarget == SearchTarget.ORIGIN) RouteFields(state, actions)
                        else SearchBar(state, actions)
                        AnimatedVisibility(state.searchActive && (state.suggestions.isNotEmpty() || state.query.isNotBlank() || state.searchTarget == SearchTarget.ORIGIN)) {
                            Suggestions(state, actions)
                        }
                        AnimatedVisibility(
                            !state.searchActive && !state.showAbout && state.sheet == Sheet.NONE &&
                                state.update.phase == UpdatePhase.AVAILABLE && !state.update.bannerDismissed,
                        ) { UpdateBanner(state.update, actions) }
                        AnimatedVisibility(!state.searchActive && state.sheet == Sheet.NONE) {
                            Column {
                                ModeSwitcher(state.mode, actions)
                                QuickChips(actions)
                            }
                        }
                    }
                }
            }
        }

        // ------------------------------------------------------- right rail
        if (!state.searchActive) {
            Column(
                Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(end = 14.dp, top = 196.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                RoundGlassButton(Icons.Filled.ViewInAr, "Toggle 3D", active = state.tilted, onClick = actions::onToggleTilt)
                RoundGlassButton(Icons.Filled.MyLocation, "My location", onClick = actions::onRecenter)
                if (state.sheet == Sheet.NAVIGATING || state.sheet == Sheet.ROUTE) {
                    RoundGlassButton(
                        if (state.voiceOn) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                        "Voice", active = state.voiceOn, onClick = actions::onToggleVoice,
                    )
                }
            }
        }

        // ------------------------------------------------------------ bottom
        Box(Modifier.align(Alignment.BottomCenter).navigationBarsPadding()) {
            AnimatedContent(
                targetState = state.sheet,
                transitionSpec = {
                    (slideInVertically(tween(420)) { it } + fadeIn(tween(300))) togetherWith
                        (slideOutVertically(tween(300)) { it } + fadeOut(tween(200)))
                },
                label = "sheet",
            ) { sheet ->
                when (sheet) {
                    Sheet.NONE -> if (!state.searchActive && !state.showAbout) ExploreDeck(actions) else Spacer(Modifier.height(1.dp))
                    Sheet.PLACE -> state.selectedPlace?.let { PlaceCard(it, state, actions) }
                    Sheet.ROUTE -> RouteSheet(state, actions)
                    Sheet.NAVIGATING -> NavBottom(state, actions)
                }
            }
        }

        AnimatedVisibility(
            state.showAbout,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
        ) {
            Box(Modifier.navigationBarsPadding()) { AboutSheet(state.update, actions) }
        }

        state.error?.let { msg ->
            Glass(
                Modifier.align(Alignment.Center).padding(24.dp).clickable { actions.onDismissError() },
                brush = Brush.linearGradient(listOf(Color(0xF0401026), Color(0xF0261040))),
            ) {
                Text(msg, color = VM.Text, modifier = Modifier.padding(18.dp), style = MaterialTheme.typography.bodyMedium)
            }
        }

        AnimatedVisibility(state.showSplash, enter = fadeIn(), exit = fadeOut(tween(500))) {
            Splash(onFinished = actions::onSplashFinished, frozen = !animateSplash)
        }
    }
}

// ========================================================================= top

@Composable
private fun SearchBar(state: UiState, actions: MapActions) {
    val focus = LocalFocusManager.current
    // Drop keyboard focus whenever search closes (place picked, ✕, sheet opened), so the
    // next tap on the box reliably opens search again.
    LaunchedEffect(state.searchActive) { if (!state.searchActive) focus.clearFocus() }
    Glass(Modifier.padding(horizontal = 14.dp).fillMaxWidth().height(58.dp), shape = RoundedCornerShape(29.dp)) {
        Row(Modifier.fillMaxSize().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            // The ViMaps logo opens About & updates; a dot means an update is waiting.
            Box {
                Box(
                    Modifier.size(42.dp).clip(CircleShape).background(VM.Accent).clickable(onClick = actions::onOpenAbout),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Filled.Place, "About ViMaps and updates", tint = VM.Night, modifier = Modifier.size(22.dp))
                }
                if (state.update.phase == UpdatePhase.AVAILABLE) {
                    Box(Modifier.align(Alignment.TopEnd).size(12.dp).clip(CircleShape).background(VM.Amber).border(2.dp, VM.Ink, CircleShape))
                }
            }
            Spacer(Modifier.width(12.dp))
            Box(Modifier.weight(1f)) {
                if (state.query.isEmpty()) {
                    Text("Search Bengaluru", color = VM.TextDim, style = MaterialTheme.typography.bodyLarge)
                }
                BasicTextField(
                    value = state.query,
                    onValueChange = actions::onQueryChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = VM.Text),
                    cursorBrush = SolidColor(VM.Teal),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { actions.onSearchSubmit() }),
                    modifier = Modifier.fillMaxWidth().onFocusChanged { if (it.isFocused) actions.onSearchActive(true) },
                )
            }
            if (state.query.isNotEmpty() || state.searchActive) {
                Icon(
                    Icons.Filled.Close, "Clear", tint = VM.TextDim,
                    modifier = Modifier.size(40.dp).clip(CircleShape).clickable {
                        actions.onQueryChange(""); actions.onSearchActive(false)
                    }.padding(8.dp),
                )
            } else {
                Icon(Icons.Filled.Search, null, tint = VM.TextDim, modifier = Modifier.padding(end = 10.dp))
            }
        }
    }
}

/**
 * Two-field From / To panel shown while planning a route. Tap a field to search for it;
 * the arrows swap start and destination.
 */
@Composable
private fun RouteFields(state: UiState, actions: MapActions) {
    val focus = LocalFocusManager.current
    LaunchedEffect(state.searchActive) { if (!state.searchActive) focus.clearFocus() }
    Glass(Modifier.padding(horizontal = 14.dp).fillMaxWidth(), shape = RoundedCornerShape(26.dp)) {
        Row(Modifier.padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                RouteField(
                    label = "FROM", color = VM.Teal, value = state.originLabel, placeholder = "Search starting point",
                    editing = state.searchActive && state.searchTarget == SearchTarget.ORIGIN, state = state, actions = actions,
                ) { actions.onEditField(SearchTarget.ORIGIN) }
                Box(Modifier.padding(start = 22.dp).fillMaxWidth().height(1.dp).background(VM.Stroke))
                RouteField(
                    label = "TO", color = VM.Rose, value = state.selectedPlace?.name.orEmpty(), placeholder = "Search destination",
                    editing = state.searchActive && state.searchTarget == SearchTarget.DESTINATION, state = state, actions = actions,
                ) { actions.onEditField(SearchTarget.DESTINATION) }
            }
            if (state.searchActive) {
                Icon(
                    Icons.Filled.Close, "Cancel", tint = VM.TextDim,
                    modifier = Modifier.size(44.dp).clip(CircleShape).clickable { actions.onSearchActive(false) }.padding(11.dp),
                )
            } else {
                Icon(
                    Icons.Filled.SwapVert, "Swap start and destination", tint = VM.Text,
                    modifier = Modifier.size(44.dp).clip(CircleShape).background(VM.GlassLight).clickable(onClick = actions::onSwapEnds).padding(10.dp),
                )
            }
        }
    }
}

@Composable
private fun RouteField(
    label: String, color: Color, value: String, placeholder: String, editing: Boolean,
    state: UiState, actions: MapActions, onEdit: () -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(editing) { if (editing) runCatching { focusRequester.requestFocus() } }
    Row(
        Modifier.fillMaxWidth().height(48.dp).clickable(enabled = !editing, onClick = onEdit),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(label, color = VM.TextFaint, style = MaterialTheme.typography.labelSmall)
            if (editing) {
                Box {
                    if (state.query.isEmpty()) Text(placeholder, color = VM.TextDim, style = MaterialTheme.typography.bodyLarge)
                    BasicTextField(
                        value = state.query,
                        onValueChange = actions::onQueryChange,
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = VM.Text),
                        cursorBrush = SolidColor(color),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { actions.onSearchSubmit() }),
                        modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                    )
                }
            } else {
                Text(value.ifBlank { placeholder }, color = if (value.isBlank()) VM.TextDim else VM.Text,
                    style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun ModeSwitcher(mode: MapMode, actions: MapActions) {
    Row(Modifier.padding(start = 14.dp, top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Glass(shape = RoundedCornerShape(22.dp), elevation = 10.dp) {
            Row(Modifier.padding(4.dp)) {
                MapMode.entries.forEach { m ->
                    val selected = m == mode
                    val a by animateFloatAsState(if (selected) 1f else 0f, tween(350), label = "m")
                    Box(
                        Modifier.clip(RoundedCornerShape(18.dp))
                            .background(Brush.linearGradient(listOf(VM.Teal.copy(alpha = a), VM.Sky.copy(alpha = a))))
                            .clickable { actions.onModeChange(m) }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        Text(
                            m.label, style = MaterialTheme.typography.labelMedium,
                            color = if (selected) VM.Night else VM.Text,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickChips(actions: MapActions) {
    val picks = listOf(
        "Airport" to "Kempegowda International Airport",
        "Hebbal Flyover" to "Hebbal Flyover",
        "MG Road" to "MG Road Metro",
        "Electronic City" to "Electronic City",
        "Lalbagh" to "Lalbagh Botanical Garden",
        "Whitefield" to "Whitefield",
    )
    LazyRow(
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(picks) { (label, name) ->
            val place = Bengaluru.places.first { it.name == name }
            Glass(shape = RoundedCornerShape(18.dp), elevation = 8.dp) {
                Row(
                    Modifier.clickable { actions.onPlaceChosen(place) }.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(categoryIcon(place.category), null, tint = categoryColor(place.category), modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(label, style = MaterialTheme.typography.labelMedium, color = VM.Text)
                }
            }
        }
    }
}

@Composable
private fun Suggestions(state: UiState, actions: MapActions) {
    Glass(Modifier.padding(14.dp).fillMaxWidth()) {
        LazyColumn(Modifier.heightIn(max = 440.dp), contentPadding = PaddingValues(vertical = 6.dp)) {
            if (state.searchTarget == SearchTarget.ORIGIN) item {
                Row(
                    Modifier.fillMaxWidth().clickable { actions.onUseMyLocation() }.padding(horizontal = 16.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(36.dp).clip(CircleShape).background(VM.Teal.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.MyLocation, null, tint = VM.Teal, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("Your location", color = VM.Text, style = MaterialTheme.typography.titleSmall)
                        Text(if (state.myLocation != null) "Start from where you are (GPS)" else "Waiting for GPS…", color = VM.TextDim, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            items(state.suggestions) { p ->
                Row(
                    Modifier.fillMaxWidth().clickable { actions.onPlaceChosen(p) }.padding(horizontal = 16.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(36.dp).clip(CircleShape).background(categoryColor(p.category).copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
                        Icon(categoryIcon(p.category), null, tint = categoryColor(p.category), modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(p.name, color = VM.Text, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(p.area, color = VM.TextDim, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            if (state.query.isNotBlank()) item { SearchStatusRow(state, actions) }
        }
    }
}

@Composable
private fun SearchStatusRow(state: UiState, actions: MapActions) {
    val (text, color) = when (state.searchStatus) {
        SearchStatus.SEARCHING -> "Searching Bengaluru…" to VM.Teal.copy(alpha = 0.6f + 0.4f * pulse(700))
        SearchStatus.NO_RESULTS -> "No places found for \"${state.query.trim()}\". Try another spelling, or long-press the map to drop a pin." to VM.TextDim
        SearchStatus.UNREACHABLE -> "Can't reach the search service. Check your internet connection, then tap to retry." to VM.Rose
        SearchStatus.IDLE -> "Search all of Bengaluru for \"${state.query.trim()}\"" to VM.Teal
    }
    Row(
        Modifier.fillMaxWidth().clickable(enabled = state.searchStatus != SearchStatus.SEARCHING) { actions.onSearchSubmit() }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(36.dp).clip(CircleShape).background(color.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Search, null, tint = color, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(12.dp))
        Text(text, color = color, style = MaterialTheme.typography.bodyMedium)
    }
}

// ===================================================================== bottom

@Composable
private fun ExploreDeck(actions: MapActions) {
    val featured = listOf("Vidhana Soudha", "Cubbon Park", "Lalbagh Botanical Garden", "Bangalore Palace", "UB City", "M. Chinnaswamy Stadium")
        .map { n -> Bengaluru.places.first { it.name == n } }
    Column(Modifier.fillMaxWidth().padding(bottom = 26.dp)) {
        Row(Modifier.padding(horizontal = 18.dp), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Text("Namaskara", color = VM.TextDim, style = MaterialTheme.typography.labelMedium)
                Text("Explore Bengaluru in 3D", color = VM.Text, style = MaterialTheme.typography.titleLarge)
            }
            Pill("TAP ANY PLACE", Brush.linearGradient(listOf(Color(0xCC0D1530), Color(0xCC0D1530))), VM.TextDim)
        }
        Spacer(Modifier.height(12.dp))
        LazyRow(contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(featured) { p -> LandmarkCard(p) { actions.onPlaceChosen(p) } }
        }
    }
}

@Composable
private fun LandmarkCard(p: Place, onClick: () -> Unit) {
    val c = categoryColor(p.category)
    Glass(Modifier.width(158.dp).height(118.dp).clickable(onClick = onClick), shape = RoundedCornerShape(22.dp)) {
        Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(c.copy(alpha = 0.30f), Color.Transparent))))
        Column(Modifier.padding(14.dp)) {
            Box(Modifier.size(34.dp).clip(RoundedCornerShape(11.dp)).background(c), contentAlignment = Alignment.Center) {
                Icon(categoryIcon(p.category), null, tint = VM.Night, modifier = Modifier.size(19.dp))
            }
            Spacer(Modifier.weight(1f))
            Text(p.name, color = VM.Text, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(p.area, color = VM.TextDim, style = MaterialTheme.typography.bodySmall, maxLines = 1)
        }
    }
}

@Composable
private fun PlaceCard(p: Place, state: UiState, actions: MapActions) {
    Glass(Modifier.padding(12.dp).fillMaxWidth(), brush = VM.SheetBrush, shape = RoundedCornerShape(28.dp)) {
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Text(p.name, color = VM.Text, style = MaterialTheme.typography.headlineSmall)
                    Text("${p.area} · ${Bengaluru.NAME}", color = VM.TextDim, style = MaterialTheme.typography.bodyMedium)
                    state.myLocation?.let { me ->
                        Text("${Geo.formatDistance(Geo.distance(me, p.location))} from you (straight line)", color = VM.Teal, style = MaterialTheme.typography.bodySmall)
                    }
                }
                CloseButton(actions::onCloseSheet)
            }
            Spacer(Modifier.height(12.dp))
            // Starting point: tap to search for a different one.
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(VM.GlassLight)
                    .clickable { actions.onEditField(SearchTarget.ORIGIN) }.padding(horizontal = 14.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(VM.Teal))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("FROM", color = VM.TextFaint, style = MaterialTheme.typography.labelSmall)
                    Text(state.originLabel, color = VM.Text, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text("Change", color = VM.Teal, style = MaterialTheme.typography.labelMedium)
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PrimaryButton("Directions", Icons.Filled.Directions, Modifier.weight(1f), onClick = actions::onDirections)
                SecondaryButton("From here", Icons.Filled.TripOrigin) { actions.onChooseOrigin(p) }
            }
        }
    }
}

@Composable
private fun RouteSheet(state: UiState, actions: MapActions) {
    val plan = state.plan
    Glass(
        Modifier.padding(horizontal = 10.dp).padding(bottom = 10.dp).fillMaxWidth().animateContentSize(),
        brush = VM.SheetBrush, shape = RoundedCornerShape(30.dp),
    ) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 16.dp)) {
            Box(Modifier.align(Alignment.CenterHorizontally).width(42.dp).height(4.dp).clip(CircleShape).background(VM.Stroke))
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                // From / To are edited in the panel at the top of the screen.
                Column(Modifier.weight(1f)) {
                    Text("ROUTE TO", color = VM.TextFaint, style = MaterialTheme.typography.labelSmall)
                    Text(plan?.destinationName ?: state.selectedPlace?.name.orEmpty(), color = VM.Text,
                        style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                CloseButton(actions::onCloseSheet)
            }
            Spacer(Modifier.height(10.dp))
            if (state.routing || plan == null) {
                val p = pulse(900)
                Text(
                    "Finding the clearest route and scanning for flyovers…",
                    color = VM.Text.copy(alpha = 0.5f + 0.5f * p), style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(vertical = 18.dp),
                )
                return@Column
            }
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    Geo.formatDuration(plan.route.duration),
                    style = MaterialTheme.typography.displaySmall.copy(brush = VM.Accent),
                )
                Spacer(Modifier.width(10.dp))
                Text(Geo.formatDistance(plan.route.distance), color = VM.TextDim, style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(bottom = 6.dp))
            }
            Text(plan.summary.substringAfter("\n", ""), color = VM.TextDim, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val up = plan.flyovers.count { it.onRoute }
                val below = plan.flyovers.count { !it.onRoute }
                if (up > 0) Pill("$up FLYOVER${if (up > 1) "S" else ""} TO TAKE", VM.FlyoverBrush)
                if (below > 0) Pill("$below TO STAY BELOW", VM.BelowBrush, VM.Text)
                if (up == 0 && below == 0) Pill("NO FLYOVERS", Brush.linearGradient(listOf(VM.GlassLight, VM.GlassLight)), VM.TextDim)
                Pill("${plan.guidance.size} STEPS", Brush.linearGradient(listOf(VM.GlassLight, VM.GlassLight)), VM.TextDim)
            }
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PrimaryButton("Start", Icons.Filled.Navigation, Modifier.weight(1f), onClick = actions::onStartNavigation)
                SecondaryButton(if (state.flyThroughAt != null) "Stop" else "3D preview",
                    if (state.flyThroughAt != null) Icons.Filled.Stop else Icons.Filled.PlayArrow, onClick = actions::onFlyThrough)
            }
            Spacer(Modifier.height(12.dp))
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = actions::onToggleSteps).padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.AltRoute, null, tint = VM.Teal, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Detailed directions", color = VM.Text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                Icon(if (state.stepsExpanded) Icons.Filled.ExpandMore else Icons.Filled.ExpandLess, null, tint = VM.TextDim)
            }
            val listState = rememberLazyListState(initialFirstVisibleItemIndex = state.selectedGuidance ?: 0)
            LaunchedEffect(state.selectedGuidance) { state.selectedGuidance?.let { listState.animateScrollToItem(it) } }
            LazyColumn(
                Modifier.heightIn(max = if (state.stepsExpanded) 430.dp else 220.dp),
                state = listState,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 6.dp),
            ) {
                itemsIndexed(plan.guidance) { i, g ->
                    StepCard(g, selected = i == state.selectedGuidance, expanded = state.stepsExpanded || i == state.selectedGuidance) {
                        actions.onGuidanceTap(i)
                    }
                }
            }
        }
    }
}

@Composable
fun StepCard(g: GuidanceItem, selected: Boolean, expanded: Boolean, onClick: () -> Unit) {
    val fly = g.kind == GuidanceKind.FLYOVER_UP || g.kind == GuidanceKind.FLYOVER_DOWN
    val below = g.kind == GuidanceKind.STAY_BELOW
    val border = when {
        fly -> VM.FlyoverBrush
        below -> VM.BelowBrush
        selected -> VM.Accent
        else -> Brush.linearGradient(listOf(Color(0x1FFFFFFF), Color(0x0AFFFFFF)))
    }
    val bg = when {
        fly -> Brush.linearGradient(listOf(Color(0x40FFB020), Color(0x14FF7A00)))
        below -> Brush.linearGradient(listOf(Color(0x38FF5C8A), Color(0x14B04BFF)))
        selected -> Brush.linearGradient(listOf(Color(0x332EE6C5), Color(0x143BA7FF)))
        else -> Brush.linearGradient(listOf(Color(0x14FFFFFF), Color(0x08FFFFFF)))
    }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(bg)
            .border(if (fly || below || selected) 1.5.dp else 1.dp, border, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick).padding(12.dp),
    ) {
        ManeuverIcon(g.kind, g.direction, size = 42.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            if (fly) Pill(if (g.kind == GuidanceKind.FLYOVER_UP) "FLYOVER ▲ GO UP" else "FLYOVER ▼ END", VM.FlyoverBrush)
            if (below) Pill("STAY BELOW ▼", VM.BelowBrush, VM.Text)
            if (fly || below) Spacer(Modifier.height(4.dp))
            Text(g.title, color = VM.Text, style = MaterialTheme.typography.titleSmall)
            if (g.detail.isNotBlank()) {
                Text(
                    g.detail, color = VM.TextDim, style = MaterialTheme.typography.bodySmall,
                    maxLines = if (expanded || fly || below) 12 else 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            if (g.lanes.size >= 2 && (expanded || selected)) {
                Spacer(Modifier.height(6.dp)); LaneStrip(g.lanes)
            }
        }
        if (g.legDistance >= 5) {
            Spacer(Modifier.width(8.dp))
            Text(Geo.formatDistance(g.legDistance), color = VM.TextDim, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun FlyThroughHud(state: UiState, actions: MapActions) {
    val plan = state.plan ?: return
    val at = state.flyThroughAt ?: 0.0
    val g = plan.guidance.getOrNull(state.selectedGuidance ?: 0)
    Glass(Modifier.padding(horizontal = 14.dp).fillMaxWidth(), brush = VM.SheetBrush) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Pill("3D ROUTE PREVIEW", VM.Accent)
                Spacer(Modifier.weight(1f))
                Text("${Geo.formatDistance(at)} / ${Geo.formatDistance(plan.route.distance)}", color = VM.TextDim, style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.width(8.dp))
                CloseButton(actions::onFlyThrough)
            }
            Spacer(Modifier.height(8.dp))
            Box(Modifier.fillMaxWidth().height(5.dp).clip(CircleShape).background(VM.GlassLight)) {
                Box(Modifier.fillMaxWidth((at / plan.route.distance).toFloat().coerceIn(0f, 1f)).height(5.dp).clip(CircleShape).background(VM.Accent))
            }
            g?.let {
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ManeuverIcon(it.kind, it.direction, size = 38.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(it.title, color = VM.Text, style = MaterialTheme.typography.titleSmall, maxLines = 2)
                }
            }
        }
    }
}

@Composable
private fun NavBanner(state: UiState) {
    val plan = state.plan ?: return
    val nav = state.nav ?: return
    val g = plan.guidance.getOrNull(nav.nextIndex) ?: return
    val fly = g.kind == GuidanceKind.FLYOVER_UP || g.kind == GuidanceKind.FLYOVER_DOWN
    val below = g.kind == GuidanceKind.STAY_BELOW
    val p = pulse(700)
    val brush = when {
        fly -> Brush.linearGradient(listOf(Color(0xF2B06A00), Color(0xF2402200)))
        below -> Brush.linearGradient(listOf(Color(0xF28A1F45), Color(0xF2301040)))
        else -> Brush.linearGradient(listOf(Color(0xF2093A3A), Color(0xF20D1838)))
    }
    Column(Modifier.padding(horizontal = 12.dp)) {
        Glass(Modifier.fillMaxWidth().graphicsLayer { if (fly || below) { scaleX = 1f + 0.01f * p; scaleY = 1f + 0.01f * p } }, brush = brush, shape = RoundedCornerShape(26.dp)) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                ManeuverIcon(g.kind, g.direction, size = 64.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(Geo.formatDistance(nav.distanceToNext), color = VM.Text, fontWeight = FontWeight.Black, fontSize = 30.sp)
                    Text(g.title, color = VM.Text, style = MaterialTheme.typography.titleMedium, maxLines = 2)
                    if (fly || below) Text(g.detail, color = VM.Text.copy(alpha = 0.85f), style = MaterialTheme.typography.bodySmall, maxLines = 4)
                }
            }
        }
        if (g.lanes.size >= 2) { Spacer(Modifier.height(8.dp)); LaneStrip(g.lanes) }
        if (nav.onFlyover) {
            Spacer(Modifier.height(8.dp))
            Pill("ON FLYOVER · STAY IN LANE", VM.FlyoverBrush)
        }
        if (nav.offRoute) {
            Spacer(Modifier.height(8.dp))
            Pill("OFF ROUTE · RECALCULATING", VM.BelowBrush, VM.Text)
        }
    }
}

@Composable
private fun NavBottom(state: UiState, actions: MapActions) {
    val plan = state.plan ?: return
    val nav = state.nav ?: return
    val remainingTime = plan.route.duration * (nav.remaining / plan.route.distance.coerceAtLeast(1.0))
    Glass(Modifier.padding(12.dp).fillMaxWidth(), brush = VM.SheetBrush, shape = RoundedCornerShape(28.dp)) {
        Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(Geo.formatDuration(remainingTime), style = MaterialTheme.typography.headlineSmall.copy(brush = VM.Accent))
                Text("${Geo.formatDistance(nav.remaining)} · to ${plan.destinationName}", color = VM.TextDim, style = MaterialTheme.typography.bodySmall, maxLines = 1)
            }
            Box(
                Modifier.clip(RoundedCornerShape(20.dp)).background(VM.BelowBrush).clickable(onClick = actions::onStopNavigation)
                    .padding(horizontal = 20.dp, vertical = 12.dp),
            ) { Text("Exit", color = VM.Text, style = MaterialTheme.typography.labelLarge) }
        }
    }
}

// ==================================================================== updates

@Composable
private fun UpdateBanner(u: UpdateUi, actions: MapActions) {
    Glass(Modifier.padding(start = 14.dp, end = 14.dp, top = 10.dp).fillMaxWidth(), brush = Brush.linearGradient(listOf(Color(0xF2402A00), Color(0xF2141A38))), shape = RoundedCornerShape(20.dp)) {
        Row(Modifier.padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.SystemUpdate, null, tint = VM.Amber, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Text("ViMaps ${u.newVersion} is available", color = VM.Text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Box(
                Modifier.clip(RoundedCornerShape(16.dp)).background(VM.FlyoverBrush).clickable(onClick = actions::onUpdateAction)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            ) { Text("Update", color = VM.Night, style = MaterialTheme.typography.labelLarge) }
            Icon(
                Icons.Filled.Close, "Later", tint = VM.TextDim,
                modifier = Modifier.size(36.dp).clip(CircleShape).clickable(onClick = actions::onDismissUpdateBanner).padding(8.dp),
            )
        }
    }
}

@Composable
private fun AboutSheet(u: UpdateUi, actions: MapActions) {
    Glass(Modifier.padding(12.dp).fillMaxWidth(), brush = VM.SheetBrush, shape = RoundedCornerShape(28.dp)) {
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(48.dp).clip(RoundedCornerShape(16.dp)).background(VM.Accent), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Place, null, tint = VM.Night, modifier = Modifier.size(26.dp))
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text("ViMaps", style = MaterialTheme.typography.headlineSmall.copy(brush = VM.Accent))
                    Text("Version ${u.currentVersion} · Bengaluru in 3D", color = VM.TextDim, style = MaterialTheme.typography.bodySmall)
                }
                CloseButton(actions::onCloseAbout)
            }
            Spacer(Modifier.height(18.dp))
            Text("APP UPDATES", color = VM.TextFaint, style = MaterialTheme.typography.labelSmall)
            Spacer(Modifier.height(6.dp))
            val sizeMb = if (u.sizeBytes > 0) String.format(java.util.Locale.US, " (%.1f MB)", u.sizeBytes / 1_048_576.0) else ""
            val (status, color) = when (u.phase) {
                UpdatePhase.IDLE -> "Tap below to check for a new version." to VM.TextDim
                UpdatePhase.CHECKING -> "Checking for updates…" to VM.Teal
                UpdatePhase.UP_TO_DATE -> "You're on the latest version." to VM.Teal
                UpdatePhase.AVAILABLE -> "Version ${u.newVersion} is available$sizeMb." to VM.Amber
                UpdatePhase.DOWNLOADING -> "Downloading version ${u.newVersion}… ${(u.progress * 100).toInt()}%" to VM.Teal
                UpdatePhase.READY -> "Downloaded. Confirm the install in Android's prompt." to VM.Teal
                UpdatePhase.NEEDS_PERMISSION -> "Allow ViMaps to install updates (\"Allow from this source\"), then come back and tap Install." to VM.Amber
                UpdatePhase.ERROR -> (u.message ?: "Something went wrong.") to VM.Rose
            }
            Text(status, color = color, style = MaterialTheme.typography.bodyMedium)
            if (u.phase == UpdatePhase.DOWNLOADING) {
                Spacer(Modifier.height(10.dp))
                Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(VM.GlassLight)) {
                    Box(Modifier.fillMaxWidth(u.progress).height(6.dp).clip(CircleShape).background(VM.Accent))
                }
            }
            if (u.notes.isNotBlank() && u.phase in setOf(UpdatePhase.AVAILABLE, UpdatePhase.DOWNLOADING, UpdatePhase.READY, UpdatePhase.NEEDS_PERMISSION)) {
                Spacer(Modifier.height(12.dp))
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(VM.GlassLight).padding(12.dp)) {
                    Text("What's new\n" + u.notes, color = VM.Text, style = MaterialTheme.typography.bodySmall, maxLines = 10, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.height(16.dp))
            val label = when (u.phase) {
                UpdatePhase.AVAILABLE -> "Download & install"
                UpdatePhase.NEEDS_PERMISSION, UpdatePhase.READY -> "Install"
                UpdatePhase.ERROR -> "Try again"
                UpdatePhase.CHECKING, UpdatePhase.DOWNLOADING -> null
                else -> "Check for updates"
            }
            if (label != null) PrimaryButton(label, Icons.Filled.SystemUpdate, Modifier.fillMaxWidth(), onClick = actions::onUpdateAction)
            Spacer(Modifier.height(14.dp))
            Text(
                "Free map data © OpenStreetMap contributors · OpenFreeMap · Imagery © Esri, Maxar, Earthstar Geographics · Routing OSRM · Search Photon & Nominatim",
                color = VM.TextFaint, style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

// ===================================================================== bits

@Composable
private fun Endpoint(color: Color, text: String, onClick: () -> Unit = {}) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick).padding(vertical = 2.dp)) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(10.dp))
        Text(text, color = VM.Text, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun CloseButton(onClick: () -> Unit) {
    Box(Modifier.size(36.dp).clip(CircleShape).background(VM.GlassLight).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(Icons.Filled.Close, "Close", tint = VM.Text, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun PrimaryButton(text: String, icon: ImageVector, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(
        modifier.height(52.dp).clip(RoundedCornerShape(26.dp)).background(VM.Accent).clickable(onClick = onClick).padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        Icon(icon, null, tint = VM.Night, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, color = VM.Night, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun SecondaryButton(text: String, icon: ImageVector, onClick: () -> Unit) {
    Row(
        Modifier.height(52.dp).widthIn(min = 120.dp).clip(RoundedCornerShape(26.dp)).background(VM.GlassLight)
            .border(1.dp, VM.Stroke, RoundedCornerShape(26.dp)).clickable(onClick = onClick).padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        Icon(icon, null, tint = VM.Text, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, color = VM.Text, style = MaterialTheme.typography.labelLarge)
    }
}

fun categoryIcon(c: Place.Category): ImageVector = when (c) {
    Place.Category.LANDMARK -> Icons.Filled.AccountBalance
    Place.Category.JUNCTION -> Icons.Filled.AltRoute
    Place.Category.TRANSIT -> Icons.Filled.Train
    Place.Category.PARK -> Icons.Filled.Park
    Place.Category.SHOPPING -> Icons.Filled.ShoppingBag
    Place.Category.TECH -> Icons.Filled.Computer
    Place.Category.CUSTOM -> Icons.Filled.Place
}

fun categoryColor(c: Place.Category): Color = when (c) {
    Place.Category.LANDMARK -> Color(0xFFFFC56B)
    Place.Category.JUNCTION -> VM.Amber
    Place.Category.TRANSIT -> VM.Sky
    Place.Category.PARK -> Color(0xFF5BE38C)
    Place.Category.SHOPPING -> Color(0xFFFF7EB3)
    Place.Category.TECH -> VM.Violet
    Place.Category.CUSTOM -> VM.Teal
}
