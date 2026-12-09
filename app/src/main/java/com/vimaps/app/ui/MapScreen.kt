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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DirectionsSubway
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Work
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import com.vimaps.app.data.LabelLanguage
import com.vimaps.app.data.RoutePreference
import com.vimaps.app.map.OfflinePhase
import com.vimaps.app.map.OfflineStatus
import com.vimaps.app.routing.RoutePlan
import com.vimaps.app.routing.TravelMode
import com.vimaps.app.routing.TripLeg
import com.vimaps.app.routing.TripLegKind
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.LocalTaxi
import androidx.compose.material.icons.filled.SyncAlt
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.Warning
import com.vimaps.app.routing.PoiKind
import com.vimaps.app.routing.MetroInfo
import com.vimaps.app.data.TransitMode
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.vimaps.app.routing.flyoverCount
import com.vimaps.app.routing.flyoverMeters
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
    // Keep the screen on while driving.
    val view = LocalView.current
    val navigating = state.sheet == Sheet.NAVIGATING
    DisposableEffect(navigating) {
        view.keepScreenOn = navigating
        onDispose { view.keepScreenOn = false }
    }
    // The 3D preview plays full screen: status and navigation bars are hidden while it runs.
    val previewing = state.flyThroughAt != null
    DisposableEffect(previewing) {
        val window = (view.context as? android.app.Activity)?.window
        val bars = window?.let { WindowCompat.getInsetsController(it, view) }
        if (previewing) {
            bars?.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            bars?.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose { bars?.show(WindowInsetsCompat.Type.systemBars()) }
    }
    Box(Modifier.fillMaxSize().background(VM.Night)) {
        mapContent()

        // Gentle vignettes keep floating UI readable over bright aerial imagery.
        if (!previewing) Box(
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
                    2 -> if (state.travelMode == TravelMode.METRO) MetroNavBanner(state) else NavBanner(state)
                    1 -> Spacer(Modifier.height(1.dp))
                    else -> Column {
                        if (state.sheet == Sheet.ROUTE || state.searchTarget == SearchTarget.ORIGIN) RouteFields(state, actions)
                        else SearchBar(state, actions)
                        AnimatedVisibility(state.searchActive) {
                            Suggestions(state, actions)
                        }
                        AnimatedVisibility(
                            !state.searchActive && !state.showAbout && state.sheet == Sheet.NONE &&
                                state.update.phase == UpdatePhase.AVAILABLE && !state.update.bannerDismissed,
                        ) { UpdateBanner(state.update, actions) }
                        AnimatedVisibility(!state.searchActive && state.sheet == Sheet.NONE) {
                            Column {
                                ModeSwitcher(state.mode, actions)
                                QuickChips(state, actions)
                                NearbyChips(actions)
                            }
                        }
                    }
                }
            }
        }

        // ------------------------------------------------------- right rail
        if (!state.searchActive && !previewing) {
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
                targetState = if (previewing) "preview" else if (state.eats != null) "eats" else state.sheet,
                transitionSpec = {
                    (slideInVertically(tween(420)) { it } + fadeIn(tween(300))) togetherWith
                        (slideOutVertically(tween(300)) { it } + fadeOut(tween(200)))
                },
                label = "sheet",
            ) { sheet ->
                when (sheet) {
                    "preview" -> FlyThroughHud(state, actions)
                    "eats" -> EatsPanel(state, actions)
                    Sheet.NONE -> if (!state.searchActive && !state.showAbout) ExploreDeck(actions) else Spacer(Modifier.height(1.dp))
                    Sheet.PLACE -> state.selectedPlace?.let { PlaceCard(it, state, actions) }
                    Sheet.ROUTE -> RouteSheet(state, actions)
                    Sheet.NAVIGATING -> when {
                        state.arrivedAt != null -> ArrivalCard(state.arrivedAt, actions)
                        state.travelMode == TravelMode.METRO -> MetroNavBottom(state, actions)
                        else -> NavBottom(state, actions)
                    }
                }
            }
        }

        AnimatedVisibility(
            state.showAbout,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
        ) {
            Box(Modifier.navigationBarsPadding()) { AboutSheet(state, actions) }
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
private fun QuickChips(state: UiState, actions: MapActions) {
    val picks = listOf(
        "Airport" to "Kempegowda International Airport",
        "Hebbal Flyover" to "Hebbal Flyover",
        "MG Road" to "MG Road Metro",
        "Electronic City" to "Electronic City",
        "Lalbagh" to "Lalbagh Botanical Garden",
        "Whitefield" to "Whitefield",
    )
    LazyRow(
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { Chip(Icons.Filled.Home, if (state.saved.home != null) "Home" else "Set Home", VM.Teal) { actions.onGoSaved(true) } }
        item { Chip(Icons.Filled.Work, if (state.saved.work != null) "Work" else "Set Work", VM.Sky) { actions.onGoSaved(false) } }
        item {
            Chip(Icons.Filled.DirectionsSubway, "Metro", Color(0xFFB18CFF), active = state.settings.showMetro, onClick = actions::onToggleMetro)
        }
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

/** Petrol pumps, EV charging, toilets, food… around you, or the area on screen. */
@Composable
private fun NearbyChips(actions: MapActions) {
    LazyRow(
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        items(listOf(com.vimaps.app.data.NearbyCategory.PETROL, com.vimaps.app.data.NearbyCategory.EV, com.vimaps.app.data.NearbyCategory.FOOD,
            com.vimaps.app.data.NearbyCategory.TOILETS, com.vimaps.app.data.NearbyCategory.ATM, com.vimaps.app.data.NearbyCategory.HOSPITAL,
            com.vimaps.app.data.NearbyCategory.PHARMACY, com.vimaps.app.data.NearbyCategory.PARKING)) { c ->
            Glass(shape = RoundedCornerShape(16.dp), elevation = 6.dp) {
                Row(
                    Modifier.clickable { actions.onShowNearby(c) }.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(c.emoji, fontSize = 13.sp)
                    Spacer(Modifier.width(5.dp))
                    Text(c.label, style = MaterialTheme.typography.labelMedium, color = VM.Text)
                }
            }
        }
    }
}

@Composable
private fun Chip(icon: ImageVector, label: String, tint: Color, active: Boolean = false, onClick: () -> Unit) {
    Glass(shape = RoundedCornerShape(18.dp), elevation = 8.dp) {
        Row(
            Modifier.clickable(onClick = onClick)
                .then(if (active) Modifier.background(tint.copy(alpha = 0.22f)) else Modifier)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, color = VM.Text)
        }
    }
}

@Composable
private fun SuggestionRow(icon: ImageVector, tint: Color, title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(36.dp).clip(CircleShape).background(tint.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column {
            Text(title, color = VM.Text, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, color = VM.TextDim, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun SectionLabel(text: String, action: String? = null, onAction: () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, color = VM.TextFaint, style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
        if (action != null) Text(action, color = VM.Teal, style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onAction).padding(8.dp))
    }
}

@Composable
private fun Suggestions(state: UiState, actions: MapActions) {
    val saved = state.saved
    val showSaved = state.query.isBlank()
    Glass(Modifier.padding(14.dp).fillMaxWidth()) {
        LazyColumn(Modifier.heightIn(max = 440.dp), contentPadding = PaddingValues(vertical = 6.dp)) {
            if (showSaved) {
                // Empty box: Home, Work, starred places, recent searches, then popular places.
                saved.home?.let { h -> item { SuggestionRow(Icons.Filled.Home, VM.Teal, "Home", h.name) { actions.onPlaceChosen(h.copy(name = "Home", area = h.name)) } } }
                saved.work?.let { w -> item { SuggestionRow(Icons.Filled.Work, VM.Sky, "Work", w.name) { actions.onPlaceChosen(w.copy(name = "Work", area = w.name)) } } }
                if (saved.favorites.isNotEmpty()) {
                    item { SectionLabel("SAVED") }
                    items(saved.favorites) { p -> SuggestionRow(Icons.Filled.Star, VM.Amber, p.name, p.area) { actions.onPlaceChosen(p) } }
                }
                if (saved.recents.isNotEmpty()) {
                    item { SectionLabel("RECENT", "Clear", actions::onClearRecents) }
                    items(saved.recents) { p -> SuggestionRow(Icons.Filled.History, VM.TextDim, p.name, p.area) { actions.onPlaceChosen(p) } }
                }
            }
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
            if (showSaved && state.suggestions.isEmpty()) {
                item { SectionLabel("POPULAR IN BENGALURU") }
                items(Bengaluru.search("", 5)) { p -> SuggestionRow(categoryIcon(p.category), categoryColor(p.category), p.name, p.area) { actions.onPlaceChosen(p) } }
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
        Column(Modifier.heightIn(max = 640.dp).verticalScroll(rememberScrollState()).padding(20.dp)) {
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
            Spacer(Modifier.height(10.dp))
            val fav = state.saved.isFavorite(p)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SmallAction(if (fav) Icons.Filled.Star else Icons.Filled.StarBorder, if (fav) "Saved" else "Save", if (fav) VM.Amber else VM.Text) { actions.onToggleFavorite(p) }
                SmallAction(Icons.Filled.Home, "Set as Home", VM.Text) { actions.onSetHome(p) }
                SmallAction(Icons.Filled.Work, "Set as Work", VM.Text) { actions.onSetWork(p) }
            }
            Spacer(Modifier.height(8.dp))
            SmallAction(Icons.Filled.Restaurant, "Food nearby", VM.Amber) { actions.onShowEats(p) }
            state.stationBoard?.let { b ->
                Spacer(Modifier.height(12.dp))
                StationBoardSection(b, state.metroAlerts)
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
            TravelModeTabs(state.travelMode, actions)
            Spacer(Modifier.height(10.dp))
            if (state.travelMode == TravelMode.METRO) {
                MetroTripContent(state, actions)
                return@Column
            }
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
            if (state.plans.size > 1) {
                Spacer(Modifier.height(10.dp))
                RouteOptions(state, actions)
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val up = plan.flyovers.count { it.onRoute }
                val below = plan.flyovers.count { !it.onRoute }
                if (up > 0) Pill("$up FLYOVER${if (up > 1) "S" else ""} TO TAKE", VM.FlyoverBrush)
                if (below > 0) Pill("$below TO STAY BELOW", VM.BelowBrush, VM.Text)
                if (up == 0 && below == 0) Pill("NO FLYOVERS", Brush.linearGradient(listOf(VM.GlassLight, VM.GlassLight)), VM.TextDim)
                Pill("${plan.guidance.size} STEPS", Brush.linearGradient(listOf(VM.GlassLight, VM.GlassLight)), VM.TextDim)
            }
            state.extras?.let { ex ->
                val parts = PoiKind.entries.filter { ex.count(it) > 0 }.map { "${it.emoji} ${ex.count(it)}" } +
                    listOfNotNull(ex.cameras.size.takeIf { it > 0 }?.let { "📷 $it" }) +
                    listOfNotNull(ex.speedZones.map { it.kmh }.distinct().sorted().takeIf { it.isNotEmpty() }?.let { "limits ${it.joinToString("/")} km/h" })
                if (parts.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text("Along the route: " + parts.joinToString(" · "), color = VM.TextDim, style = MaterialTheme.typography.labelMedium)
                }
            }
            Spacer(Modifier.height(8.dp))
            SmallAction(Icons.Filled.Restaurant, "Food near ${plan.destinationName.take(28)}", VM.Amber) { actions.onShowEats(null) }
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
private fun TravelModeTabs(mode: TravelMode, actions: MapActions) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(VM.GlassLight).padding(3.dp)) {
        TravelMode.entries.forEach { m ->
            val on = m == mode
            Row(
                Modifier.weight(1f).clip(RoundedCornerShape(15.dp)).then(if (on) Modifier.background(VM.Accent) else Modifier)
                    .clickable { actions.onTravelMode(m) }.padding(vertical = 9.dp),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(if (m == TravelMode.DRIVE) Icons.Filled.DirectionsCar else Icons.Filled.DirectionsSubway, null,
                    tint = if (on) VM.Night else VM.TextDim, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(m.label, color = if (on) VM.Night else VM.TextDim, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

/** Metro option: walk → ride → change → ride → walk, with approximate times. */
@Composable
private fun MetroTripContent(state: UiState, actions: MapActions) {
    val trip = state.trip
    if (trip == null) {
        val p = pulse(900)
        Text(
            state.tripMessage ?: "Planning the metro route…",
            color = if (state.tripMessage?.startsWith("Loading") != false) VM.Text.copy(alpha = 0.5f + 0.5f * p) else VM.TextDim,
            style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 18.dp),
        )
        return
    }
    Row(verticalAlignment = Alignment.Bottom) {
        Text("≈ " + Geo.formatDuration(trip.minutes * 60), style = MaterialTheme.typography.displaySmall.copy(brush = VM.Accent))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.padding(bottom = 6.dp)) {
            trip.arriveMinute?.let { Text("arrive ≈ ${MetroInfo.format(it)}", color = VM.TextDim, style = MaterialTheme.typography.labelMedium) }
            trip.fare?.let { f -> Text("₹$f token · ₹${trip.cardFare} card (approx.)", color = VM.TextDim, style = MaterialTheme.typography.labelMedium) }
        }
    }
    Text(trip.summary, color = VM.TextDim, style = MaterialTheme.typography.bodySmall)
    val rideLines = trip.legs.filter { it.kind == TripLegKind.RIDE && it.mode == TransitMode.METRO }.mapNotNull { it.lineName }
    state.metroAlerts.filter { a -> rideLines.any { a.concerns(it) } }.take(2).forEach { a ->
        Spacer(Modifier.height(6.dp)); AlertBanner(a)
    }
    trip.warnings.forEach { w ->
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0x33FFB020)).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Warning, null, tint = VM.Amber, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(8.dp))
            Text(w, color = VM.Text, style = MaterialTheme.typography.bodySmall)
        }
    }
    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (trip.usesMetro) PrimaryButton("Start", Icons.Filled.Navigation, Modifier.weight(1f), onClick = actions::onStartNavigation)
        SmallAction(
            Icons.Filled.DirectionsBus,
            when { state.busesLoading -> "Loading buses…"; state.settings.includeBuses -> "Buses on"; else -> "Buses off" },
            if (state.settings.includeBuses) VM.Sky else VM.TextDim, onClick = actions::onToggleBuses,
        )
        SmallAction(Icons.Filled.Restaurant, "Food", VM.Amber) { actions.onShowEats(null) }
    }
    Spacer(Modifier.height(8.dp))
    // Coloured strip: one segment per leg, sized by time.
    Row(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape)) {
        trip.legs.forEach { leg ->
            Box(Modifier.weight(leg.minutes.coerceAtLeast(0.5).toFloat()).height(8.dp).background(legColor(leg)))
        }
    }
    Spacer(Modifier.height(10.dp))
    val listState = rememberLazyListState()
    LazyColumn(
        Modifier.heightIn(max = if (state.stepsExpanded) 430.dp else 300.dp),
        state = listState, verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 4.dp),
    ) {
        itemsIndexed(trip.legs) { i, leg -> TripLegCard(leg, i == state.selectedLeg) { actions.onTripLegTap(i) } }
        item {
            Text(
                if (trip.timetabled) "Train times are from BMRCL's published timetable (community bmrcl-gtfs feed), not live: trains can run a few minutes off. Walks and buses are estimates; fares from BMRCL's slabs. Map data © OpenStreetMap contributors."
                else "Times are estimates from BMRCL's typical train frequency and speeds; fares from BMRCL's published slabs. Check the BMRCL app for exact times. Metro and bus data © OpenStreetMap contributors.",
                color = VM.TextFaint, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

private fun legColor(leg: TripLeg): Color = when (leg.kind) {
    TripLegKind.RIDE -> runCatching { Color(android.graphics.Color.parseColor(leg.lineColour)) }.getOrDefault(VM.Violet)
    TripLegKind.AUTO -> VM.Amber
    TripLegKind.CHANGE -> Color(0xFF9FB0D0)
    TripLegKind.WALK -> Color(0xFFE8F0FF)
}

@Composable
private fun TripLegCard(leg: TripLeg, selected: Boolean, onClick: () -> Unit) {
    val c = legColor(leg)
    val shape = RoundedCornerShape(18.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape)
            .background(Brush.linearGradient(listOf(c.copy(alpha = if (selected) 0.30f else 0.16f), Color(0x08FFFFFF))))
            .border(if (selected) 1.5.dp else 1.dp, if (selected) c else c.copy(alpha = 0.35f), shape)
            .clickable(onClick = onClick).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(42.dp).clip(RoundedCornerShape(13.dp)).background(c), contentAlignment = Alignment.Center) {
            Icon(
                when (leg.kind) {
                    TripLegKind.WALK -> Icons.AutoMirrored.Filled.DirectionsWalk
                    TripLegKind.AUTO -> Icons.Filled.LocalTaxi
                    TripLegKind.RIDE -> if (leg.mode == TransitMode.BUS) Icons.Filled.DirectionsBus else Icons.Filled.DirectionsSubway
                    TripLegKind.CHANGE -> Icons.Filled.SyncAlt
                },
                null, tint = VM.Night, modifier = Modifier.size(22.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            if (leg.kind == TripLegKind.RIDE && leg.lineName != null) Pill(leg.lineName.uppercase(), Brush.linearGradient(listOf(c, c)), VM.Night)
            if (leg.kind == TripLegKind.RIDE) Spacer(Modifier.height(4.dp))
            Text(leg.title, color = VM.Text, style = MaterialTheme.typography.titleSmall)
            Text(leg.detail, color = VM.TextDim, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 2.dp))
        }
        Spacer(Modifier.width(8.dp))
        Text("${kotlin.math.ceil(leg.minutes).toInt()} min", color = VM.TextDim, style = MaterialTheme.typography.labelMedium)
    }
}

/** Preference chips plus one card per alternative: time, distance, flyovers. */
@Composable
private fun RouteOptions(state: UiState, actions: MapActions) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        RoutePreference.entries.forEach { pref ->
            val on = state.settings.routePreference == pref
            Box(
                Modifier.clip(RoundedCornerShape(14.dp))
                    .background(if (on) VM.Accent else Brush.linearGradient(listOf(VM.GlassLight, VM.GlassLight)))
                    .clickable { actions.onRoutePreference(pref) }.padding(horizontal = 10.dp, vertical = 6.dp),
            ) { Text(pref.label, color = if (on) VM.Night else VM.TextDim, style = MaterialTheme.typography.labelSmall) }
        }
    }
    Spacer(Modifier.height(8.dp))
    val fastest = state.plans.minOf { it.route.duration }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        itemsIndexed(state.plans) { i, p -> RouteOptionCard(p, i == state.planIndex, p.route.duration == fastest) { actions.onSelectAlternative(i) } }
    }
}

@Composable
private fun RouteOptionCard(p: RoutePlan, selected: Boolean, fastest: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        Modifier.width(132.dp).clip(shape)
            .background(if (selected) Brush.linearGradient(listOf(Color(0x332EE6C5), Color(0x143BA7FF))) else Brush.linearGradient(listOf(Color(0x14FFFFFF), Color(0x08FFFFFF))))
            .border(if (selected) 1.5.dp else 1.dp, if (selected) VM.Accent else Brush.linearGradient(listOf(Color(0x1FFFFFFF), Color(0x0AFFFFFF))), shape)
            .clickable(onClick = onClick).padding(10.dp),
    ) {
        Text(Geo.formatDuration(p.route.duration), color = VM.Text, style = MaterialTheme.typography.titleSmall)
        Text(Geo.formatDistance(p.route.distance) + if (fastest) " · fastest" else "", color = VM.TextDim, style = MaterialTheme.typography.bodySmall, maxLines = 1)
        Spacer(Modifier.height(4.dp))
        val n = p.flyoverCount
        Text(
            if (n == 0) "No flyovers" else "$n flyover${if (n > 1) "s" else ""} · ${Geo.formatDistance(p.flyoverMeters)}",
            color = if (n > 0) VM.Amber else VM.TextDim, style = MaterialTheme.typography.labelSmall, maxLines = 1,
        )
        val via = p.route.steps.filter { it.distance > 600 }.maxByOrNull { it.distance }?.roadLabel
        if (via != null) Text("via $via", color = VM.TextFaint, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
    Glass(Modifier.padding(horizontal = 14.dp).padding(bottom = 14.dp).fillMaxWidth(), brush = VM.SheetBrush) {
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
        if (g.lanes.size >= 2) {
            Spacer(Modifier.height(8.dp))
            // Close to the junction: a big picture of the lanes; further away: the compact strip.
            if (nav.distanceToNext < 800) JunctionView(g.lanes, g.direction, Modifier.padding(end = 62.dp).fillMaxWidth().height(110.dp))
            else LaneStrip(g.lanes)
        }
        if (nav.speedLimit != null || nav.speedKmh != null || nav.cameraIn != null) {
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                SpeedSign(nav.speedLimit, nav.speedKmh)
                nav.cameraIn?.let {
                    Spacer(Modifier.width(8.dp))
                    Pill("📷 SPEED CAMERA IN ${Geo.formatDistance(it).uppercase()}", Brush.linearGradient(listOf(Color(0xF2C0392B), Color(0xF2802020))), VM.Text)
                }
            }
        }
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
    Column {
    if (!state.following) {
        Row(
            Modifier.padding(start = 14.dp).clip(RoundedCornerShape(22.dp)).background(VM.Accent)
                .clickable(onClick = actions::onRecenter).padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.Navigation, null, tint = VM.Night, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Re-centre", color = VM.Night, style = MaterialTheme.typography.labelLarge)
        }
    }
    Glass(Modifier.padding(12.dp).fillMaxWidth(), brush = VM.SheetBrush, shape = RoundedCornerShape(28.dp)) {
        Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(Geo.formatDuration(remainingTime), style = MaterialTheme.typography.headlineSmall.copy(brush = VM.Accent))
                Text("${Geo.formatDistance(nav.remaining)} · to ${plan.destinationName}", color = VM.TextDim, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                if (nav.poisAhead.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        nav.poisAhead.joinToString("   ") { (k, d) -> "${k.emoji} ${Geo.formatDistance(d)}" },
                        color = VM.Text, style = MaterialTheme.typography.labelMedium, maxLines = 1,
                    )
                }
            }
            Box(
                Modifier.clip(RoundedCornerShape(20.dp)).background(VM.BelowBrush).clickable(onClick = actions::onStopNavigation)
                    .padding(horizontal = 20.dp, vertical = 12.dp),
            ) { Text("Exit", color = VM.Text, style = MaterialTheme.typography.labelLarge) }
        }
    }
    }
}

@Composable
private fun MetroNavBanner(state: UiState) {
    val trip = state.trip ?: return
    val mn = state.metroNav ?: return
    val leg = trip.legs.getOrNull(mn.legIndex) ?: return
    val c = legColor(leg)
    Column(Modifier.padding(horizontal = 12.dp)) {
        Glass(Modifier.fillMaxWidth(), brush = Brush.linearGradient(listOf(c.copy(alpha = 0.92f), Color(0xF20D1838))), shape = RoundedCornerShape(26.dp)) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(58.dp).clip(RoundedCornerShape(16.dp)).background(Color(0x33FFFFFF)), contentAlignment = Alignment.Center) {
                    Icon(
                        when (leg.kind) {
                            TripLegKind.RIDE -> if (leg.mode == TransitMode.BUS) Icons.Filled.DirectionsBus else Icons.Filled.DirectionsSubway
                            TripLegKind.AUTO -> Icons.Filled.LocalTaxi
                            TripLegKind.CHANGE -> Icons.Filled.SyncAlt
                            TripLegKind.WALK -> Icons.AutoMirrored.Filled.DirectionsWalk
                        }, null, tint = VM.Text, modifier = Modifier.size(34.dp),
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    if (leg.kind == TripLegKind.RIDE && mn.nextStop != null) {
                        Text(if (mn.stopsLeft == 1) "Get off at the next station" else "Next station", color = VM.Text.copy(alpha = 0.85f), style = MaterialTheme.typography.labelLarge)
                        Text(mn.nextStop, color = VM.Text, fontWeight = FontWeight.Black, fontSize = 24.sp, maxLines = 2)
                        Text("${mn.stopsLeft} stop${if (mn.stopsLeft == 1) "" else "s"} to ${leg.stopNames.lastOrNull()}", color = VM.Text.copy(alpha = 0.85f), style = MaterialTheme.typography.bodySmall)
                    } else {
                        Text(Geo.formatDistance(mn.metersLeftInLeg), color = VM.Text, fontWeight = FontWeight.Black, fontSize = 26.sp)
                        Text(leg.title, color = VM.Text, style = MaterialTheme.typography.titleMedium, maxLines = 2)
                        Text(leg.detail, color = VM.Text.copy(alpha = 0.85f), style = MaterialTheme.typography.bodySmall, maxLines = 2)
                    }
                }
            }
        }
        if (mn.offTrip) { Spacer(Modifier.height(8.dp)); Pill("YOU SEEM TO BE OFF THE PLANNED ROUTE", VM.BelowBrush, VM.Text) }
    }
}

@Composable
private fun MetroNavBottom(state: UiState, actions: MapActions) {
    val mn = state.metroNav ?: return
    Glass(Modifier.padding(12.dp).fillMaxWidth(), brush = VM.SheetBrush, shape = RoundedCornerShape(28.dp)) {
        Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("≈ " + Geo.formatDuration(mn.minutesLeft * 60), style = MaterialTheme.typography.headlineSmall.copy(brush = VM.Accent))
                Text("to ${state.selectedPlace?.name ?: "destination"} · step ${mn.legIndex + 1} of ${state.trip?.legs?.size ?: 0}", color = VM.TextDim, style = MaterialTheme.typography.bodySmall, maxLines = 1)
            }
            Box(
                Modifier.clip(RoundedCornerShape(20.dp)).background(VM.BelowBrush).clickable(onClick = actions::onStopNavigation)
                    .padding(horizontal = 20.dp, vertical = 12.dp),
            ) { Text("Exit", color = VM.Text, style = MaterialTheme.typography.labelLarge) }
        }
    }
}

/** Road sign with the posted limit, plus your GPS speed (red when you're over the limit). */
@Composable
private fun SpeedSign(limit: Int?, speed: Int?) {
    Glass(shape = RoundedCornerShape(20.dp), elevation = 8.dp) {
        Row(Modifier.padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
            if (limit != null) {
                Box(Modifier.size(46.dp).clip(CircleShape).background(Color.White).border(5.dp, Color(0xFFD32F2F), CircleShape), contentAlignment = Alignment.Center) {
                    Text("$limit", color = Color.Black, fontWeight = FontWeight.Black, fontSize = 18.sp)
                }
            }
            if (speed != null) {
                val over = limit != null && speed > limit + 3
                Column(Modifier.padding(horizontal = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("$speed", color = if (over) Color(0xFFFF6B6B) else VM.Text, fontWeight = FontWeight.Black, fontSize = 20.sp)
                    Text("km/h", color = VM.TextDim, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

/**
 * A picture of the junction ahead: the road widens towards you in perspective, each lane has
 * its arrow, and the lanes to use glow teal.
 */
@Composable
private fun JunctionView(lanes: List<com.vimaps.app.routing.Lane>, direction: String?, modifier: Modifier = Modifier) {
    val p = pulse(900)
    androidx.compose.foundation.Canvas(modifier.clip(RoundedCornerShape(20.dp)).background(Brush.verticalGradient(listOf(Color(0xFF1B2A4A), Color(0xFF0B1226))))) {
        val w = size.width; val h = size.height
        val n = lanes.size
        val topW = w * 0.34f; val botW = w * 0.94f
        val topY = h * 0.08f; val botY = h * 0.98f
        fun xAt(frac: Float, y: Float): Float {
            val t = (y - topY) / (botY - topY)
            val half = (topW + (botW - topW) * t) / 2
            return w / 2 - half + 2 * half * frac
        }
        // Road surface.
        val road = androidx.compose.ui.graphics.Path().apply {
            moveTo(xAt(0f, topY), topY); lineTo(xAt(1f, topY), topY); lineTo(xAt(1f, botY), botY); lineTo(xAt(0f, botY), botY); close()
        }
        drawPath(road, Color(0xFF2B3550))
        lanes.forEachIndexed { i, lane ->
            val f0 = i.toFloat() / n; val f1 = (i + 1f) / n
            if (lane.valid) {
                val lp = androidx.compose.ui.graphics.Path().apply {
                    moveTo(xAt(f0, topY), topY); lineTo(xAt(f1, topY), topY); lineTo(xAt(f1, botY), botY); lineTo(xAt(f0, botY), botY); close()
                }
                drawPath(lp, Brush.verticalGradient(listOf(Color(0x332EE6C5), Color(0xAA2EE6C5).copy(alpha = 0.45f + 0.35f * p))))
            }
            // Lane divider (dashed white).
            if (i > 0) {
                var y = topY
                while (y < botY) {
                    val y2 = minOf(botY, y + h * 0.09f)
                    drawLine(Color.White.copy(alpha = 0.75f), androidx.compose.ui.geometry.Offset(xAt(f0, y), y), androidx.compose.ui.geometry.Offset(xAt(f0, y2), y2), strokeWidth = 3f)
                    y += h * 0.16f
                }
            }
            // Arrow painted on the lane.
            val ind = lane.indications.firstOrNull() ?: "straight"
            val cx = xAt((f0 + f1) / 2, h * 0.68f); val cy = h * 0.68f
            val s = (botW / n) * 0.22f
            val col = if (lane.valid) Color.White else Color.White.copy(alpha = 0.35f)
            val dx = when {
                ind.contains("slight") && ind.contains("left") -> -0.6f
                ind.contains("slight") && ind.contains("right") -> 0.6f
                ind.contains("left") -> -1f
                ind.contains("right") -> 1f
                else -> 0f
            }
            val shaft = androidx.compose.ui.graphics.Path().apply {
                moveTo(cx, cy + s * 1.4f); lineTo(cx, cy - s * 0.2f)
                quadraticTo(cx, cy - s * 0.9f, cx + dx * s * 0.9f, cy - s * (if (dx == 0f) 1.2f else 0.9f))
            }
            drawPath(shaft, col, style = androidx.compose.ui.graphics.drawscope.Stroke(width = s * 0.32f, cap = androidx.compose.ui.graphics.StrokeCap.Round))
            val tipX = cx + dx * s * 0.9f; val tipY = cy - s * (if (dx == 0f) 1.2f else 0.9f)
            val head = androidx.compose.ui.graphics.Path().apply {
                if (dx == 0f) { moveTo(tipX, tipY - s * 0.45f); lineTo(tipX - s * 0.45f, tipY + s * 0.1f); lineTo(tipX + s * 0.45f, tipY + s * 0.1f) }
                else { val d = if (dx > 0) 1 else -1; moveTo(tipX + d * s * 0.5f, tipY); lineTo(tipX - d * s * 0.05f, tipY - s * 0.42f); lineTo(tipX - d * s * 0.05f, tipY + s * 0.42f) }
                close()
            }
            drawPath(head, col)
        }
    }
}

@Composable
private fun ArrivalCard(name: String, actions: MapActions) {
    Glass(Modifier.padding(12.dp).fillMaxWidth(), brush = VM.SheetBrush, shape = RoundedCornerShape(28.dp)) {
        Column(Modifier.padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            val p = pulse(1200)
            Box(
                Modifier.size(64.dp).graphicsLayer { scaleX = 1f + 0.06f * p; scaleY = 1f + 0.06f * p }
                    .clip(CircleShape).background(VM.Accent),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Filled.CheckCircle, null, tint = VM.Night, modifier = Modifier.size(36.dp)) }
            Spacer(Modifier.height(12.dp))
            Text("You have arrived", color = VM.TextDim, style = MaterialTheme.typography.labelLarge)
            Text(name, color = VM.Text, style = MaterialTheme.typography.headlineSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PrimaryButton("Done", Icons.Filled.CheckCircle, Modifier.weight(1f), onClick = actions::onArrivalDone)
                SecondaryButton("Food nearby", Icons.Filled.Restaurant) { actions.onShowEats(null) }
            }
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
private fun AboutSheet(state: UiState, actions: MapActions) {
    val u = state.update
    Glass(Modifier.padding(12.dp).fillMaxWidth(), brush = VM.SheetBrush, shape = RoundedCornerShape(28.dp)) {
        Column(Modifier.heightIn(max = 620.dp).verticalScroll(rememberScrollState()).padding(20.dp)) {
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

            Spacer(Modifier.height(20.dp))
            Text("MAP", color = VM.TextFaint, style = MaterialTheme.typography.labelSmall)
            SettingRow("Night 3D after sunset", "Switches the map to Night 3D at sunset and back at sunrise", state.settings.autoNight) {
                actions.onAutoNight(!state.settings.autoNight)
            }
            SettingRow("Namma Metro", "Metro lines and stations on the map", state.settings.showMetro, actions::onToggleMetro)
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Map labels", color = VM.Text, style = MaterialTheme.typography.titleSmall)
                    Text("Kannada uses names mapped in Kannada; others stay as they are", color = VM.TextDim, style = MaterialTheme.typography.bodySmall)
                }
                Row(Modifier.clip(RoundedCornerShape(16.dp)).background(VM.GlassLight).padding(3.dp)) {
                    LabelLanguage.entries.forEach { l ->
                        val on = state.settings.labels == l
                        Box(
                            Modifier.clip(RoundedCornerShape(13.dp)).then(if (on) Modifier.background(VM.Accent) else Modifier)
                                .clickable { actions.onLabelLanguage(l) }.padding(horizontal = 10.dp, vertical = 6.dp),
                        ) { Text(l.label, color = if (on) VM.Night else VM.TextDim, style = MaterialTheme.typography.labelMedium) }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            TripHistory(state, actions)
            Spacer(Modifier.height(14.dp))
            Text("OFFLINE MAP", color = VM.TextFaint, style = MaterialTheme.typography.labelSmall)
            Spacer(Modifier.height(6.dp))
            OfflineSection(state.offline, actions)
            Spacer(Modifier.height(14.dp))
            Text(
                "Free map data © OpenStreetMap contributors · OpenFreeMap · Imagery © Esri, Maxar, Earthstar Geographics · Routing OSRM · Search Photon & Nominatim",
                color = VM.TextFaint, style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun TripHistory(state: UiState, actions: MapActions) {
    val h = state.history
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("TRIP HISTORY", color = VM.TextFaint, style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
        if (h.isNotEmpty()) Text("Clear", color = VM.Teal, style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = actions::onClearHistory).padding(6.dp))
    }
    if (h.isEmpty()) {
        Text("Drives you navigate with ViMaps appear here, with time, distance and top speed.", color = VM.TextDim, style = MaterialTheme.typography.bodySmall)
        return
    }
    val month = h.filter { System.currentTimeMillis() - it.startMillis < 30L * 24 * 3600_000 }
    Text(
        "Last 30 days: ${month.size} drive${if (month.size == 1) "" else "s"} · ${Geo.formatDistance(month.sumOf { it.distanceM })} · ${Geo.formatDuration(month.sumOf { it.durationSec }.toDouble())}",
        color = VM.Teal, style = MaterialTheme.typography.bodySmall,
    )
    val fmt = java.text.SimpleDateFormat("d MMM, h:mm a", java.util.Locale.US).apply { timeZone = MetroInfo.IST }
    h.take(8).forEach { t ->
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("${t.from} → ${t.to}", color = VM.Text, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(fmt.format(java.util.Date(t.startMillis)) + (if (t.arrived) "" else " · stopped early"), color = VM.TextDim, style = MaterialTheme.typography.bodySmall)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("${Geo.formatDistance(t.distanceM)} · ${Geo.formatDuration(t.durationSec.toDouble())}", color = VM.Text, style = MaterialTheme.typography.labelMedium)
                if (t.maxKmh > 0) Text("top ${t.maxKmh} km/h", color = VM.TextDim, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun OfflineSection(o: OfflineStatus, actions: MapActions) {
    val mb = String.format(java.util.Locale.US, "%.0f MB", o.bytes / 1_048_576.0)
    val (text, color) = when (o.phase) {
        OfflinePhase.UNKNOWN -> "Checking…" to VM.TextDim
        OfflinePhase.NONE -> (o.message ?: "Download Bengaluru's street map (about 60–120 MB) to see the map without internet. Satellite photos, search and directions still need a connection.") to VM.TextDim
        OfflinePhase.DOWNLOADING -> "Downloading… ${(o.progress * 100).toInt()}% · $mb" + (o.message?.let { "\n$it" } ?: "") to VM.Teal
        OfflinePhase.READY -> "Bengaluru map saved on this phone ($mb). City 3D and Night 3D work offline." to VM.Teal
        OfflinePhase.ERROR -> "Offline download failed: ${o.message ?: "unknown error"}" to VM.Rose
    }
    Text(text, color = color, style = MaterialTheme.typography.bodyMedium)
    if (o.phase == OfflinePhase.DOWNLOADING) {
        Spacer(Modifier.height(8.dp))
        Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(VM.GlassLight)) {
            Box(Modifier.fillMaxWidth(o.progress).height(6.dp).clip(CircleShape).background(VM.Accent))
        }
    }
    Spacer(Modifier.height(10.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        when (o.phase) {
            OfflinePhase.NONE, OfflinePhase.ERROR ->
                PrimaryButton(if (o.progress > 0f) "Resume download" else "Download Bengaluru", Icons.Filled.CloudDownload, Modifier.weight(1f), onClick = actions::onOfflineDownload)
            OfflinePhase.DOWNLOADING -> SecondaryButton("Pause", Icons.Filled.Stop, onClick = actions::onOfflinePause)
            OfflinePhase.READY -> SecondaryButton("Delete", Icons.Filled.Close, onClick = actions::onOfflineDelete)
            OfflinePhase.UNKNOWN -> Unit
        }
        if (o.phase == OfflinePhase.NONE && o.progress > 0f) SecondaryButton("Delete", Icons.Filled.Close, onClick = actions::onOfflineDelete)
    }
}

@Composable
private fun SettingRow(title: String, subtitle: String, on: Boolean, onToggle: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onToggle).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = VM.Text, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, color = VM.TextDim, style = MaterialTheme.typography.bodySmall)
        }
        Spacer(Modifier.width(10.dp))
        // Small custom switch matching the glass theme.
        val x by animateFloatAsState(if (on) 1f else 0f, tween(220), label = "sw")
        Box(Modifier.width(46.dp).height(26.dp).clip(CircleShape).background(if (on) VM.Teal.copy(alpha = 0.55f) else VM.GlassLight).padding(3.dp)) {
            Box(Modifier.padding(start = (20 * x).dp).size(20.dp).clip(CircleShape).background(if (on) VM.Teal else VM.TextDim))
        }
    }
}

@Composable
internal fun SmallAction(icon: ImageVector, text: String, tint: Color, onClick: () -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(14.dp)).background(VM.GlassLight).clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(text, color = VM.Text, style = MaterialTheme.typography.labelMedium)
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
internal fun CloseButton(onClick: () -> Unit) {
    Box(Modifier.size(36.dp).clip(CircleShape).background(VM.GlassLight).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(Icons.Filled.Close, "Close", tint = VM.Text, modifier = Modifier.size(18.dp))
    }
}

@Composable
internal fun PrimaryButton(text: String, icon: ImageVector, modifier: Modifier = Modifier, onClick: () -> Unit) {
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
internal fun SecondaryButton(text: String, icon: ImageVector, onClick: () -> Unit) {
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
