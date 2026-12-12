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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.LocalParking
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Work
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Share
import com.vimaps.app.ui.components.SheetFrame
import com.vimaps.app.ui.components.SheetLevel
import com.vimaps.app.ui.components.LocalSheetLevel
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
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.Hotel
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.LocalPharmacy
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.LocalCafe
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Traffic
import androidx.compose.material.icons.filled.TwoWheeler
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.graphics.luminance
import androidx.compose.foundation.layout.ColumnScope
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
    initialLayers: Boolean = false,
    initialMetroOpen: Boolean = false,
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
    // Panels follow the map: light over City 3D; dark over photos, at night, while driving.
    VM.light = state.mode == MapMode.CITY_3D && !navigating && !previewing && !state.showSplash
    VM.night = state.mode == MapMode.NIGHT_3D
    var showLayers by remember { mutableStateOf(initialLayers) }
    var metroOpen by remember { mutableStateOf(initialMetroOpen) }
    Box(Modifier.fillMaxSize().background(VM.Night)) {
        mapContent()

        // Gentle vignettes keep floating UI readable over bright aerial imagery.
        val shade = if (VM.light) Color(0x80F3F5FA) else Color(0x99070B1A)
        if (!previewing) Box(
            Modifier.fillMaxWidth().height(170.dp)
                .background(Brush.verticalGradient(listOf(shade, Color.Transparent))),
        )
        if (!VM.light) Box(
            Modifier.fillMaxWidth().height(200.dp).align(Alignment.BottomCenter)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0x99070B1A)))),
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
                        else SearchBar(state, actions, onLayers = { showLayers = !showLayers })
                        AnimatedVisibility(showLayers && !state.searchActive && state.sheet == Sheet.NONE) {
                            LayersPanel(state.mode, onPick = { actions.onModeChange(it); showLayers = false }, onClose = { showLayers = false })
                        }
                        AnimatedVisibility(state.searchActive) {
                            Suggestions(state, actions)
                        }
                        AnimatedVisibility(
                            !state.searchActive && !state.showAbout && state.sheet == Sheet.NONE &&
                                state.update.phase == UpdatePhase.AVAILABLE && !state.update.bannerDismissed,
                        ) { UpdateBanner(state.update, actions) }
                        AnimatedVisibility(!state.searchActive && state.sheet == Sheet.NONE && !showLayers) {
                            NearbyChips(state, actions)
                        }
                    }
                }
            }
        }

        // ------------------------------------------------------- right rail
        if (!state.searchActive && !previewing) {
            Column(
                // While driving the banner and junction view own the top, so the buttons sit above the bottom bar.
                if (navigating) Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(end = 14.dp, bottom = 150.dp)
                else Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(end = 14.dp, top = if (state.sheet == Sheet.ROUTE) 170.dp else 136.dp),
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
                    Sheet.NONE -> if (!state.searchActive && !state.showAbout && (state.nearbyMetro != null || state.commute != null)) Column {
                        state.commute?.let { CommuteCard(it, actions) }
                        if (state.nearbyMetro != null) NearbyMetroButton(state, actions, metroOpen) { metroOpen = it }
                    }
                        else Spacer(Modifier.height(1.dp))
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
                Text(msg, color = Color(0xFFF2F5FF), modifier = Modifier.padding(18.dp), style = MaterialTheme.typography.bodyMedium)
            }
        }

        AnimatedVisibility(state.showSplash, enter = fadeIn(), exit = fadeOut(tween(500))) {
            Splash(onFinished = actions::onSplashFinished, frozen = !animateSplash)
        }
    }
}

// ========================================================================= top

@Composable
private fun SearchBar(state: UiState, actions: MapActions, onLayers: () -> Unit = {}) {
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
                Icon(Icons.Filled.Search, null, tint = VM.TextDim, modifier = Modifier.padding(end = 4.dp))
                Box(Modifier.padding(horizontal = 6.dp).width(1.dp).height(26.dp).background(VM.Stroke))
                Icon(
                    Icons.Filled.Layers, "Map style", tint = VM.Teal,
                    modifier = Modifier.size(42.dp).clip(CircleShape).clickable(onClick = onLayers).padding(9.dp),
                )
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

/** Map style picker: Photo 3D, City 3D, Night 3D with a preview of each. */
@Composable
private fun LayersPanel(mode: MapMode, onPick: (MapMode) -> Unit, onClose: () -> Unit) {
    Glass(Modifier.padding(start = 14.dp, end = 14.dp, top = 10.dp).fillMaxWidth(), shape = RoundedCornerShape(24.dp)) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("MAP STYLE", color = VM.TextFaint, style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
                CloseButton(onClose)
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MapMode.entries.forEach { m ->
                    val on = m == mode
                    val shape = RoundedCornerShape(16.dp)
                    Column(
                        Modifier.weight(1f).clip(shape).clickable { onPick(m) }
                            .border(if (on) 2.5.dp else 1.dp, if (on) VM.Teal else VM.Stroke, shape).padding(4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        androidx.compose.foundation.Image(
                            androidx.compose.ui.res.painterResource(
                                when (m) { MapMode.PHOTO_3D -> com.vimaps.app.R.drawable.mode_photo; MapMode.CITY_3D -> com.vimaps.app.R.drawable.mode_city; else -> com.vimaps.app.R.drawable.mode_night },
                            ),
                            m.label, contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                            modifier = Modifier.fillMaxWidth().height(70.dp).clip(RoundedCornerShape(12.dp)),
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(m.label, color = if (on) VM.Teal else VM.Text, style = MaterialTheme.typography.labelLarge)
                        Spacer(Modifier.height(4.dp))
                    }
                }
            }
        }
    }
}


/** One top-row chip: every chip has the same height, shape, padding and text style. */
@Composable
private fun TopChip(label: String, onClick: () -> Unit, leading: @Composable () -> Unit) {
    val tap = rememberTap(onClick)
    val src = rememberPress()
    Glass(Modifier.pressScale(src), shape = RoundedCornerShape(20.dp), elevation = 6.dp) {
        Row(
            Modifier.height(40.dp).clickable(interactionSource = src, indication = androidx.compose.foundation.LocalIndication.current, onClick = tap)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(18.dp), contentAlignment = Alignment.Center) { leading() }
            Spacer(Modifier.width(7.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, color = VM.Text, maxLines = 1)
        }
    }
}

@Composable
private fun SmallChip(icon: ImageVector, label: String, tint: Color, onClick: () -> Unit) =
    TopChip(label, onClick) { Icon(icon, null, tint = tint, modifier = Modifier.size(18.dp)) }

/** Home, Work, then petrol pumps, EV charging, food, toilets… around you, or the area on screen. */
@Composable
private fun NearbyChips(state: UiState, actions: MapActions) {
    LazyRow(
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        item { SmallChip(Icons.Filled.Home, if (state.saved.home != null) "Home" else "Set Home", VM.Teal) { actions.onGoSaved(true) } }
        item { SmallChip(Icons.Filled.Work, if (state.saved.work != null) "Work" else "Set Work", VM.Sky) { actions.onGoSaved(false) } }
        items(listOf(com.vimaps.app.data.NearbyCategory.PETROL, com.vimaps.app.data.NearbyCategory.EV, com.vimaps.app.data.NearbyCategory.FOOD,
            com.vimaps.app.data.NearbyCategory.TOILETS, com.vimaps.app.data.NearbyCategory.ATM, com.vimaps.app.data.NearbyCategory.HOSPITAL,
            com.vimaps.app.data.NearbyCategory.PHARMACY, com.vimaps.app.data.NearbyCategory.PARKING)) { c ->
            TopChip(c.label, { actions.onShowNearby(c) }) { Text(c.emoji, fontSize = 14.sp, lineHeight = 16.sp) }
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
            // Typing: your own places that match come first (Home, Work, starred).
            if (!showSaved) {
                val q = state.query.trim().lowercase()
                fun hit(label: String, p: Place) = label.lowercase().startsWith(q) || p.name.lowercase().contains(q)
                saved.home?.takeIf { hit("home", it) }?.let { h -> item { SuggestionRow(Icons.Filled.Home, VM.Teal, "Home", h.name) { actions.onPlaceChosen(h.copy(name = "Home", area = h.name)) } } }
                saved.work?.takeIf { hit("work", it) }?.let { w -> item { SuggestionRow(Icons.Filled.Work, VM.Sky, "Work", w.name) { actions.onPlaceChosen(w.copy(name = "Work", area = w.name)) } } }
                items(saved.favorites.filter { it.name.lowercase().contains(q) }.take(3)) { p ->
                    SuggestionRow(Icons.Filled.Star, VM.Amber, p.name, p.area) { actions.onPlaceChosen(p) }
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
                val (icon, tint) = placeTypeIcon(p)
                // How far it is from you, unless the subtitle already says ("Cafe · 450 m").
                val far = state.myLocation?.let { me -> Geo.formatDistance(Geo.distance(me, p.location)) }
                    ?.takeIf { !Regex("""\d+(\.\d+)? k?m\b""").containsMatchIn(p.area) }
                Row(
                    Modifier.fillMaxWidth().clickable { actions.onPlaceChosen(p) }.padding(horizontal = 16.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(36.dp).clip(CircleShape).background(tint.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
                        Icon(icon, null, tint = tint, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(p.name, color = VM.Text, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(p.area, color = VM.TextDim, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    far?.let {
                        Spacer(Modifier.width(8.dp))
                        Text(it, color = VM.TextFaint, style = MaterialTheme.typography.labelMedium)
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

/** Home panel: Explore landmarks; pull up for saved places and recent searches. */
/**
 * Home screen: no bottom sheet, just the map. When a metro station is within walking distance,
 * a small button at the bottom left shows it and the next train; tap it for the departures.
 */
@Composable
private fun NearbyMetroButton(state: UiState, actions: MapActions, open: Boolean, onOpen: (Boolean) -> Unit) {
    val m = state.nearbyMetro ?: return
    val openStation = { onOpen(false); actions.onPlaceChosen(Place(m.board.station, "Namma Metro station", m.location, Place.Category.TRANSIT)) }
    Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
        AnimatedContent(
            targetState = open,
            transitionSpec = { (fadeIn(tween(220)) + androidx.compose.animation.scaleIn(tween(220), initialScale = 0.92f)) togetherWith fadeOut(tween(150)) },
            contentAlignment = Alignment.BottomStart,
            label = "metroButton",
        ) { expanded ->
            if (expanded) {
                Glass(Modifier.fillMaxWidth(), brush = VM.SheetBrush, shape = RoundedCornerShape(24.dp)) {
                    Column(Modifier.padding(10.dp)) {
                        NearbyMetroCard(m, openStation)
                        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            SmallAction(Icons.Filled.Schedule, "All departures", VM.Teal, openStation)
                            Spacer(Modifier.weight(1f))
                            CloseButton { onOpen(false) }
                        }
                    }
                }
            } else {
                val g = m.board.groups.firstOrNull()
                val next = g?.next?.firstOrNull()?.let { val min = (it.sec - m.board.nowSec + 59) / 60; if (min <= 0) "now" else "$min min" }
                val c = g?.let { runCatching { Color(android.graphics.Color.parseColor(it.colour)) }.getOrNull() } ?: VM.Violet
                val src = rememberPress()
                val tap = rememberTap { onOpen(true) }
                Glass(Modifier.pressScale(src), shape = RoundedCornerShape(22.dp), elevation = 8.dp) {
                    Row(
                        Modifier.height(44.dp).clickable(interactionSource = src, indication = androidx.compose.foundation.LocalIndication.current, onClick = tap)
                            .padding(start = 6.dp, end = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(32.dp).clip(CircleShape).background(Color(0xFF8E3FBF)), contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.DirectionsSubway, "Nearest metro", tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(m.board.station.substringBefore(",").substringBefore(" ("), color = VM.Text, style = MaterialTheme.typography.labelLarge,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 170.dp))
                        if (next != null) {
                            Spacer(Modifier.width(8.dp))
                            Text(next, color = if (g.colour.equals("#FFDF00", true)) VM.Amber else c, fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
    }
}

/** Home screen: the drive Home (or to Work) right now, against your usual time; tap to go. */
@Composable
private fun CommuteCard(c: CommuteUi, actions: MapActions) {
    val src = rememberPress()
    val tap = rememberTap(actions::onCommuteGo)
    Box(Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp)) {
        Glass(Modifier.pressScale(src), shape = RoundedCornerShape(22.dp), elevation = 8.dp) {
            Row(
                Modifier.clickable(interactionSource = src, indication = androidx.compose.foundation.LocalIndication.current, onClick = tap)
                    .padding(start = 6.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(32.dp).clip(CircleShape).background(if (c.home) VM.Teal else VM.Sky), contentAlignment = Alignment.Center) {
                    Icon(if (c.home) Icons.Filled.Home else Icons.Filled.Work, null, tint = VM.Night, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.width(8.dp))
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(if (c.home) "Home" else "Work", color = VM.Text, style = MaterialTheme.typography.labelLarge)
                        Text(" · ${Geo.formatDuration(c.seconds)} now", color = VM.Teal, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                    }
                    val usual = c.usualSeconds
                    val sub = when {
                        usual != null && c.seconds > usual * 1.15 -> "usually ${Geo.formatDuration(usual)} · slower than usual"
                        usual != null -> "usually ${Geo.formatDuration(usual)}"
                        else -> c.via?.let { "via $it" }
                    }
                    sub?.let {
                        Text(it, color = if (usual != null && c.seconds > usual * 1.15) VM.Amber else VM.TextDim,
                            style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 220.dp))
                    }
                }
                Spacer(Modifier.width(10.dp))
                Icon(Icons.Filled.Navigation, "Go", tint = VM.Teal, modifier = Modifier.size(18.dp))
            }
        }
    }
}

/** Nearest Namma Metro station: how far, and the next train each way, in line colours. */
@Composable
private fun NearbyMetroCard(m: NearbyMetroUi, onClick: () -> Unit) {
    val src = rememberPress()
    val tap = rememberTap(onClick)
    val walkMin = kotlin.math.ceil(m.meters * 1.3 / 80.0).toInt().coerceAtLeast(1)
    Column(
        Modifier.fillMaxWidth().pressScale(src).clip(RoundedCornerShape(20.dp)).background(VM.GlassLight)
            .clickable(interactionSource = src, indication = androidx.compose.foundation.LocalIndication.current, onClick = tap).padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(34.dp).clip(RoundedCornerShape(11.dp)).background(Color(0xFF8E3FBF)), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.DirectionsSubway, null, tint = Color.White, modifier = Modifier.size(19.dp))
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("NEAREST METRO", color = VM.TextFaint, style = MaterialTheme.typography.labelSmall)
                Text(m.board.station, color = VM.Text, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text("${Geo.formatDistance(m.meters)} · $walkMin min walk", color = VM.TextDim, style = MaterialTheme.typography.labelMedium)
        }
        if (m.board.groups.isEmpty()) {
            Text("No more trains today.", color = VM.TextDim, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
        }
        m.board.groups.take(4).forEach { g ->
            val c = runCatching { Color(android.graphics.Color.parseColor(g.colour)) }.getOrDefault(VM.Violet)
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(4.dp).height(22.dp).clip(CircleShape).background(c))
                Spacer(Modifier.width(10.dp))
                Text("→ ${g.towards}", color = VM.Text, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f))
                val next = g.next.firstOrNull()
                Text(
                    next?.let { val min = (it.sec - m.board.nowSec + 59) / 60; if (min <= 0) "now" else "$min min" } ?: "—",
                    color = if (g.colour.equals("#FFDF00", true)) VM.Amber else c, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall,
                )
            }
        }
    }
}

@Composable
private fun HomeRow(icon: ImageVector, tint: Color, title: String, subtitle: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(36.dp).clip(CircleShape).background(tint.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column {
            Text(title, color = VM.Text, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle.isNotBlank()) Text(subtitle, color = VM.TextDim, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun LandmarkCard(p: Place, onClick: () -> Unit) {
    val c = categoryColor(p.category)
    Box(Modifier.width(150.dp).height(104.dp).clip(RoundedCornerShape(20.dp)).background(VM.GlassLight).clickable(onClick = onClick)) {
        Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(c.copy(alpha = 0.26f), Color.Transparent))))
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
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val info = state.placeInfo?.takeIf { it.placeName == p.name }
    SheetFrame(key = p) {
        // Photo (landmarks, from Wikipedia) with the close button on top.
        if (info?.photo != null) {
            Box(Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(20.dp))) {
                androidx.compose.foundation.Image(info.photo, p.name, contentScale = androidx.compose.ui.layout.ContentScale.Crop, modifier = Modifier.fillMaxSize())
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0x66000000)))))
                Text("Photo: Wikipedia", color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.align(Alignment.BottomStart).padding(10.dp))
            }
            Spacer(Modifier.height(12.dp))
        }
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(p.name, color = VM.Text, style = MaterialTheme.typography.headlineSmall)
                Text("${p.area.ifBlank { Bengaluru.NAME }}${if (p.area.isNotBlank()) " · ${Bengaluru.NAME}" else ""}", color = VM.TextDim, style = MaterialTheme.typography.bodyMedium)
                state.myLocation?.let { me ->
                    Text("${Geo.formatDistance(Geo.distance(me, p.location))} away (straight line)", color = VM.Teal, style = MaterialTheme.typography.bodySmall)
                }
            }
            CloseButton(actions::onCloseSheet)
        }
        Spacer(Modifier.height(14.dp))
        // The same four actions on every place.
        val fav = state.saved.isFavorite(p)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ActionTile(Icons.Filled.Directions, "Directions", primary = true, modifier = Modifier.weight(1f), onClick = actions::onDirections)
            ActionTile(if (fav) Icons.Filled.Star else Icons.Filled.StarBorder, if (fav) "Saved" else "Save", tint = if (fav) VM.Amber else VM.Text,
                modifier = Modifier.weight(1f)) { actions.onToggleFavorite(p) }
            ActionTile(Icons.Filled.Share, "Share", modifier = Modifier.weight(1f)) { sharePlace(ctx, p) }
            ActionTile(Icons.Filled.Restaurant, "Nearby", tint = VM.Amber, modifier = Modifier.weight(1f)) { actions.onShowEats(p) }
        }
        info?.summary?.let {
            Spacer(Modifier.height(12.dp))
            Text(it, color = VM.TextDim, style = MaterialTheme.typography.bodySmall, maxLines = if (LocalSheetLevel.current == SheetLevel.FULL) 12 else 3,
                overflow = TextOverflow.Ellipsis)
            Text("From Wikipedia · CC BY-SA", color = VM.TextFaint, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 4.dp))
        }
        state.stationBoard?.let { b ->
            Spacer(Modifier.height(12.dp))
            StationBoardSection(b, state.metroAlerts)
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
                Text("DIRECTIONS FROM", color = VM.TextFaint, style = MaterialTheme.typography.labelSmall)
                Text(state.originLabel, color = VM.Text, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text("Change", color = VM.Teal, style = MaterialTheme.typography.labelMedium)
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SmallAction(Icons.Filled.TripOrigin, "Start here", VM.Text) { actions.onChooseOrigin(p) }
            SmallAction(Icons.Filled.Home, "Set as Home", VM.Text) { actions.onSetHome(p) }
            SmallAction(Icons.Filled.Work, "Set as Work", VM.Text) { actions.onSetWork(p) }
        }
    }
}

/** "On my way" message with the arrival time, sent with any app (WhatsApp, SMS…). */
private fun shareEta(ctx: android.content.Context, dest: String, arriveMinute: Int, metersLeft: Double) {
    val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(android.content.Intent.EXTRA_TEXT,
            "On my way to $dest. Reaching around ${MetroInfo.format(arriveMinute)} (${Geo.formatDistance(metersLeft)} to go).")
    }
    runCatching { ctx.startActivity(android.content.Intent.createChooser(send, "Share arrival time")) }
}

private fun sharePlace(ctx: android.content.Context, p: Place) {
    val url = String.format(java.util.Locale.US, "https://www.openstreetmap.org/?mlat=%.6f&mlon=%.6f#map=17/%.6f/%.6f",
        p.location.lat, p.location.lon, p.location.lat, p.location.lon)
    val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(android.content.Intent.EXTRA_TEXT, "${p.name}${if (p.area.isNotBlank()) ", ${p.area}" else ""}\n$url")
    }
    runCatching { ctx.startActivity(android.content.Intent.createChooser(send, "Share place")) }
}

/** "Book a ride": hands the destination (and a chosen start) to Uber or Rapido. */
@Composable
private fun RideRow(plan: com.vimaps.app.routing.RoutePlan, dest: Place?) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val drop = RideEnd(dest?.name ?: plan.destinationName, dest?.area.orEmpty(), dest?.location ?: plan.destination)
    val pickup = if (plan.originName == "Your location") null else RideEnd(plan.originName, "", plan.origin)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Book a ride", color = VM.TextDim, style = MaterialTheme.typography.labelMedium)
        SmallAction(Icons.Filled.LocalTaxi, "Uber", VM.Text) { RideHail.book(ctx, RideApp.UBER, pickup, drop) }
        SmallAction(Icons.Filled.TwoWheeler, "Rapido", VM.Amber) { RideHail.book(ctx, RideApp.RAPIDO, pickup, drop) }
    }
}

/** Square-ish action button: icon over a label. */
@Composable
internal fun ActionTile(icon: ImageVector, label: String, modifier: Modifier = Modifier, primary: Boolean = false, tint: Color = VM.Text, onClick: () -> Unit) {
    val tap = rememberTap(onClick)
    val src = rememberPress()
    Column(
        modifier.height(64.dp).pressScale(src).clip(RoundedCornerShape(18.dp))
            .background(if (primary) VM.Accent else Brush.linearGradient(listOf(VM.GlassLight, VM.GlassLight)))
            .clickable(interactionSource = src, indication = androidx.compose.foundation.LocalIndication.current, onClick = tap),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, null, tint = if (primary) VM.OnAccent else tint, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(4.dp))
        Text(label, color = if (primary) VM.OnAccent else VM.Text, style = MaterialTheme.typography.labelMedium, maxLines = 1)
    }
}

@Composable
private fun RouteSheet(state: UiState, actions: MapActions) {
    val plan = state.plan
    SheetFrame(key = state.selectedPlace) {
        run {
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
            if (state.travelMode != TravelMode.WALK) {
                WhenRow(state, actions)
                Spacer(Modifier.height(8.dp))
            }
            if (state.travelMode == TravelMode.METRO) {
                MetroTripContent(state, actions)
                return@run
            }
            if (state.routing || plan == null) {
                val p = pulse(900)
                Text(
                    if (state.travelMode == TravelMode.WALK) "Finding a walking route…" else "Finding the clearest route and scanning for flyovers…",
                    color = VM.Text.copy(alpha = 0.5f + 0.5f * p), style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(vertical = 18.dp),
                )
                return@run
            }
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    Geo.formatDuration(plan.route.duration),
                    style = MaterialTheme.typography.displaySmall.copy(brush = VM.Accent),
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.padding(bottom = 6.dp)) {
                    val leave = plan.leaveMillis ?: state.clockMillis ?: System.currentTimeMillis()
                    val arrive = clockText(leave + (plan.route.duration * 1000).toLong(), state.clockMillis)
                    Text(if (plan.leaveMillis != null) "leave ${clockText(leave, state.clockMillis)} · arrive $arrive" else "arrive $arrive",
                        color = VM.TextDim, style = MaterialTheme.typography.labelMedium)
                    Text(Geo.formatDistance(plan.route.distance), color = VM.TextDim, style = MaterialTheme.typography.titleMedium)
                }
            }
            Text(plan.summary.substringAfter("\n", ""), color = VM.TextDim, style = MaterialTheme.typography.bodySmall)
            plan.traffic?.let { t ->
                Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Traffic, null, tint = VM.Amber, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("${t.label} (estimate, not live)", color = VM.Amber, style = MaterialTheme.typography.labelSmall)
                }
            }
            plan.betterLeave?.takeIf { state.departure?.arriveBy != true }?.let { b ->
                Row(
                    Modifier.padding(top = 6.dp).clip(RoundedCornerShape(12.dp)).background(VM.Teal.copy(alpha = 0.16f))
                        .clickable { actions.onUseBetterLeave(b.leaveMillis) }.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.Schedule, null, tint = VM.Teal, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Leave at ${clockText(b.leaveMillis, state.clockMillis)} to save about ${Geo.formatDuration(b.savedSec)}",
                        color = VM.Text, style = MaterialTheme.typography.labelMedium)
                }
            }
            plan.usual?.let { u ->
                Text(u.replaceFirstChar { it.uppercase() } + ", learnt from your drives", color = VM.Teal,
                    style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 4.dp))
            }
            plan.toll?.let { toll ->
                Text(
                    "Uses a toll road: $toll" + if (state.settings.avoidTolls) " (no toll-free option found)" else "",
                    color = VM.Amber, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 4.dp),
                )
            }
            if (state.plans.size > 1) {
                Spacer(Modifier.height(10.dp))
                RouteOptions(state, actions)
            }
            Spacer(Modifier.height(8.dp))
            plan.note?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, color = VM.Amber, style = MaterialTheme.typography.labelMedium)
            }
            if (!plan.walking) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val up = plan.flyovers.count { it.onRoute }
                val below = plan.flyovers.count { !it.onRoute }
                if (up > 0) Pill("$up FLYOVER${if (up > 1) "S" else ""} TO TAKE", VM.FlyoverBrush)
                if (below > 0) Pill("$below TO STAY BELOW", VM.BelowBrush, Color.White)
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
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SmallAction(Icons.Filled.Restaurant, "Food near ${plan.destinationName.take(20)}", VM.Amber) { actions.onShowEats(null) }
                SmallAction(Icons.Filled.LocalParking, "Parking", VM.Sky) {
                    actions.onShowNearby(com.vimaps.app.data.NearbyCategory.PARKING, null)
                }
            }
            Spacer(Modifier.height(8.dp))
            RideRow(plan, state.selectedPlace)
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
                Icon(when (m) {
                    TravelMode.DRIVE -> Icons.Filled.DirectionsCar
                    TravelMode.WALK -> Icons.AutoMirrored.Filled.DirectionsWalk
                    TravelMode.METRO -> Icons.Filled.DirectionsSubway
                }, null,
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
            if (state.departure != null) trip.departMinute?.let { Text("leave ≈ ${MetroInfo.format(it % (24 * 60))}", color = VM.TextDim, style = MaterialTheme.typography.labelMedium) }
            trip.arriveMinute?.let { Text("arrive ≈ ${MetroInfo.format(it % (24 * 60))}", color = VM.TextDim, style = MaterialTheme.typography.labelMedium) }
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
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(VM.Amber.copy(alpha = 0.2f)).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(if (w.contains("rush", true)) Icons.Filled.Groups else Icons.Filled.Warning, null, tint = VM.Amber, modifier = Modifier.size(16.dp))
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
        itemsIndexed(trip.legs) { i, leg -> TripLegCard(leg, i == state.selectedLeg, state.departure?.takeIf { !it.arriveBy }?.millis ?: state.clockMillis ?: System.currentTimeMillis()) { actions.onTripLegTap(i) } }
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
    TripLegKind.CHANGE -> if (VM.light) Color(0xFF7C8AA5) else Color(0xFF9FB0D0)
    TripLegKind.WALK -> if (VM.light) Color(0xFF64748B) else Color(0xFFE8F0FF)
}

@Composable
private fun TripLegCard(leg: TripLeg, selected: Boolean, atMillis: Long, onClick: () -> Unit) {
    val c = legColor(leg)
    val shape = RoundedCornerShape(18.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape)
            .background(Brush.linearGradient(listOf(c.copy(alpha = if (selected) 0.30f else 0.16f), VM.GlassLight)))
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
                null, tint = onColour(c), modifier = Modifier.size(22.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            if (leg.kind == TripLegKind.RIDE && leg.lineName != null) Pill(leg.lineName.uppercase(), Brush.linearGradient(listOf(c, c)), onColour(c))
            if (leg.kind == TripLegKind.RIDE) Spacer(Modifier.height(4.dp))
            Text(leg.title, color = VM.Text, style = MaterialTheme.typography.titleSmall)
            Text(leg.detail, color = VM.TextDim, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 2.dp))
            if (leg.kind == TripLegKind.RIDE && leg.stopNames.size > 2) StopList(leg, c)
            if (leg.autoWorthIt) AutoOption(leg, atMillis)
        }
        Spacer(Modifier.width(8.dp))
        Text("${kotlin.math.ceil(leg.minutes).toInt()} min", color = VM.TextDim, style = MaterialTheme.typography.labelMedium)
    }
}

/** For a long walk to or from the metro (or an auto leg): the fare, and Uber/Rapido with the drop filled in. */
@Composable
private fun AutoOption(leg: TripLeg, atMillis: Long) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val hour = com.vimaps.app.routing.istTime(atMillis).hour
    val (lo, hi) = com.vimaps.app.routing.AutoFare.range(leg.distance, hour)
    val night = com.vimaps.app.routing.AutoFare.isNight(hour)
    val mins = kotlin.math.ceil(com.vimaps.app.routing.AutoFare.minutes(leg.distance,
        com.vimaps.app.routing.LegTraffic.factor(leg.from, leg.to, com.vimaps.app.routing.istTime(atMillis)))).toInt()
    Column(Modifier.padding(top = 8.dp)) {
        Text(
            (if (leg.kind == TripLegKind.WALK) "Or take an auto: " else "Auto: ") + "about ₹$lo–$hi · ~$mins min" + (if (night) " · night fare" else ""),
            color = VM.Amber, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val drop = RideEnd(leg.toName, "", leg.to)
            val pickup = RideEnd("Pickup", "", leg.from)
            SmallAction(Icons.Filled.LocalTaxi, "Uber", VM.Text) { RideHail.book(ctx, RideApp.UBER, pickup, drop) }
            SmallAction(Icons.Filled.TwoWheeler, "Rapido", VM.Amber) { RideHail.book(ctx, RideApp.RAPIDO, pickup, drop) }
        }
    }
}

/** "N stops" toggle; open, the stations of the ride on a line in the line's colour. */
/** Whether stop lists start expanded (screenshots show them open). */
internal val LocalStopsOpen = androidx.compose.runtime.staticCompositionLocalOf { false }

@Composable
private fun StopList(leg: TripLeg, c: Color) {
    val startOpen = LocalStopsOpen.current
    var open by androidx.compose.runtime.saveable.rememberSaveable(leg.stopNames) { mutableStateOf(startOpen) }
    val between = leg.stopNames.size - 2
    Row(
        Modifier.padding(top = 6.dp).clip(RoundedCornerShape(10.dp)).clickable { open = !open }.padding(vertical = 4.dp, horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(if (open) "Hide stops" else "$between stop${if (between == 1) "" else "s"} in between",
            color = if (c.luminance() > 0.6f) VM.Amber else c, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
        Icon(if (open) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, null, tint = VM.TextDim, modifier = Modifier.size(18.dp))
    }
    androidx.compose.animation.AnimatedVisibility(open, enter = androidx.compose.animation.expandVertically() + fadeIn(),
        exit = androidx.compose.animation.shrinkVertically() + fadeOut()) {
        Column(Modifier.padding(top = 2.dp)) {
            leg.stopNames.forEachIndexed { k, name ->
                val end = k == 0 || k == leg.stopNames.lastIndex
                Row(Modifier.height(if (end) 26.dp else 22.dp), verticalAlignment = Alignment.CenterVertically) {
                    // Timeline: the line runs through every stop; board and alight stops are bigger.
                    Box(Modifier.width(16.dp).fillMaxHeight(), contentAlignment = Alignment.Center) {
                        Box(Modifier.width(3.dp).fillMaxHeight().padding(top = if (k == 0) 11.dp else 0.dp, bottom = if (k == leg.stopNames.lastIndex) 11.dp else 0.dp)
                            .background(c))
                        Box(Modifier.size(if (end) 11.dp else 7.dp).clip(CircleShape).background(if (end) c else Color.White)
                            .border(2.dp, c, CircleShape))
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(name, color = if (end) VM.Text else VM.TextDim, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = if (end) MaterialTheme.typography.labelLarge else MaterialTheme.typography.bodySmall)
                }
            }
        }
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
    Spacer(Modifier.height(6.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        ToggleChip("Avoid tolls", state.settings.avoidTolls, actions::onToggleAvoidTolls)
        ToggleChip("Fewer jams", state.settings.avoidJams, actions::onToggleAvoidJams)
        ToggleChip("My usual roads", state.settings.preferUsual, actions::onTogglePreferUsual)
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
            .background(if (selected) Brush.linearGradient(listOf(VM.Teal.copy(alpha = 0.2f), VM.Teal.copy(alpha = 0.08f))) else Brush.linearGradient(listOf(VM.GlassLight, VM.GlassLight.copy(alpha = VM.GlassLight.alpha * 0.5f))))
            .border(if (selected) 1.5.dp else 1.dp, if (selected) VM.Accent else Brush.linearGradient(listOf(VM.Stroke, VM.Stroke.copy(alpha = VM.Stroke.alpha * 0.5f))), shape)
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
        if (p.toll != null) Text("₹ Toll road", color = VM.Amber, style = MaterialTheme.typography.labelSmall, maxLines = 1)
        if (p.usual != null) Text("★ Your usual way", color = VM.Teal, style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
}

@Composable
private fun ToggleChip(label: String, on: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(14.dp))
            .background(if (on) VM.Teal.copy(alpha = 0.28f) else VM.GlassLight)
            .border(1.dp, if (on) VM.Teal else Color.Transparent, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (on) { Icon(Icons.Filled.Check, null, tint = VM.Teal, modifier = Modifier.size(13.dp)); Spacer(Modifier.width(4.dp)) }
        Text(label, color = if (on) VM.Text else VM.TextDim, style = MaterialTheme.typography.labelSmall)
    }
}

/** "6:46 pm", or "tomorrow 8:15 am" for another day. */
internal fun clockText(millis: Long, nowMillis: Long? = null): String {
    val t = MetroInfo.clock(millis)
    val day = java.time.Instant.ofEpochMilli(millis).atZone(com.vimaps.app.routing.IST_ZONE).toLocalDate()
    val today = java.time.Instant.ofEpochMilli(nowMillis ?: System.currentTimeMillis()).atZone(com.vimaps.app.routing.IST_ZONE).toLocalDate()
    val prefix = when (day) { today -> ""; today.plusDays(1) -> "tomorrow "; else -> day.dayOfWeek.name.lowercase().replaceFirstChar { it.uppercase() }.take(3) + " " }
    return prefix + MetroInfo.format(t.minuteOfDay)
}

/** Leave now, or pick "Leave at" / "Arrive by" a time: traffic estimates use that time. */
@Composable
private fun WhenRow(state: UiState, actions: MapActions) {
    var open by remember { mutableStateOf(false) }
    val d = state.departure
    val label = when {
        d == null -> "Leave now"
        d.arriveBy -> "Arrive by ${clockText(d.millis, state.clockMillis)}"
        else -> "Leave at ${clockText(d.millis, state.clockMillis)}"
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            Modifier.clip(RoundedCornerShape(14.dp)).background(if (d != null) VM.Teal.copy(alpha = 0.25f) else VM.GlassLight)
                .clickable { open = true }.padding(start = 10.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.Schedule, null, tint = VM.Teal, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(6.dp))
            Text(label, color = VM.Text, style = MaterialTheme.typography.labelMedium)
            Icon(Icons.Filled.ExpandMore, null, tint = VM.TextDim, modifier = Modifier.size(16.dp))
        }
        if (d != null) Text("Now", color = VM.TextDim, style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable { actions.onDeparture(null) }.padding(horizontal = 8.dp, vertical = 6.dp))
    }
    if (open) DepartureDialog(d, onDismiss = { open = false }) { actions.onDeparture(it); open = false }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun DepartureDialog(current: Departure?, onDismiss: () -> Unit, onPick: (Departure) -> Unit) {
    val start = current?.millis ?: (System.currentTimeMillis() + 30 * 60_000L)
    val at = java.time.Instant.ofEpochMilli(start).atZone(com.vimaps.app.routing.IST_ZONE)
    var arriveBy by remember { mutableStateOf(current?.arriveBy ?: false) }
    val picker = androidx.compose.material3.rememberTimePickerState(at.hour, at.minute, is24Hour = false)
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = VM.Night,
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = {
                val now = java.time.ZonedDateTime.now(com.vimaps.app.routing.IST_ZONE)
                var t = now.withHour(picker.hour).withMinute(picker.minute).withSecond(0).withNano(0)
                // A time already gone means tomorrow.
                if (t.isBefore(now.minusMinutes(5))) t = t.plusDays(1)
                onPick(Departure(t.toInstant().toEpochMilli(), arriveBy))
            }) { Text("Done", color = VM.Teal) }
        },
        dismissButton = { androidx.compose.material3.TextButton(onClick = onDismiss) { Text("Cancel", color = VM.TextDim) } },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(VM.GlassLight).padding(3.dp)) {
                    listOf(false to "Leave at", true to "Arrive by").forEach { (v, l) ->
                        Box(
                            Modifier.weight(1f).clip(RoundedCornerShape(13.dp)).then(if (arriveBy == v) Modifier.background(VM.Accent) else Modifier)
                                .clickable { arriveBy = v }.padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) { Text(l, color = if (arriveBy == v) VM.Night else VM.TextDim, style = MaterialTheme.typography.labelLarge) }
                    }
                }
                Spacer(Modifier.height(14.dp))
                androidx.compose.material3.TimePicker(picker)
                Text("Drive times use typical traffic for that time; metro uses the timetable.", color = VM.TextFaint,
                    style = MaterialTheme.typography.labelSmall)
            }
        },
    )
}

@Composable
fun StepCard(g: GuidanceItem, selected: Boolean, expanded: Boolean, onClick: () -> Unit) {
    val fly = g.kind == GuidanceKind.FLYOVER_UP || g.kind == GuidanceKind.FLYOVER_DOWN
    val below = g.kind == GuidanceKind.STAY_BELOW
    val border = when {
        fly -> VM.FlyoverBrush
        below -> VM.BelowBrush
        selected -> VM.Accent
        else -> Brush.linearGradient(listOf(VM.Stroke, VM.Stroke.copy(alpha = VM.Stroke.alpha * 0.5f)))
    }
    val bg = when {
        fly -> Brush.linearGradient(listOf(VM.Amber.copy(alpha = 0.25f), VM.Amber.copy(alpha = 0.08f)))
        below -> Brush.linearGradient(listOf(VM.Rose.copy(alpha = 0.22f), VM.Rose.copy(alpha = 0.08f)))
        selected -> Brush.linearGradient(listOf(VM.Teal.copy(alpha = 0.2f), VM.Teal.copy(alpha = 0.08f)))
        else -> Brush.linearGradient(listOf(VM.GlassLight, VM.GlassLight.copy(alpha = VM.GlassLight.alpha * 0.5f)))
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
            if (below) Pill("STAY BELOW ▼", VM.BelowBrush, Color.White)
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
    // Solid colours read at a glance: green for turns, amber for flyovers, rose to stay below.
    val solid by androidx.compose.animation.animateColorAsState(
        when { fly -> Color(0xFFC27400); below -> Color(0xFF9E1F55); else -> Color(0xFF0B7A62) }, tween(500), label = "bannerColour")
    // Fills up as you get to the turn: over the whole stretch, so it always shows how far along you are.
    val approach by androidx.compose.animation.core.animateFloatAsState(
        (1f - (nav.distanceToNext / g.legDistance.coerceAtLeast(50.0)).toFloat()).coerceIn(0.02f, 1f),
        tween(900), label = "approach")
    val then = plan.guidance.getOrNull(nav.nextIndex + 1)?.takeIf { it.atDistance - g.atDistance < 400 && it.kind != GuidanceKind.ARRIVE }
    Column(Modifier.padding(horizontal = 12.dp)) {
        Glass(Modifier.fillMaxWidth().graphicsLayer { if (fly || below) { scaleX = 1f + 0.01f * p; scaleY = 1f + 0.01f * p } },
            brush = Brush.linearGradient(listOf(solid, solid)), shape = RoundedCornerShape(26.dp)) {
            Column(Modifier.animateContentSize(tween(300))) {
                // A new instruction slides up into place.
                AnimatedContent(
                    targetState = nav.nextIndex,
                    transitionSpec = {
                        (slideInVertically(tween(350)) { it / 2 } + fadeIn(tween(250))) togetherWith
                            (slideOutVertically(tween(250)) { -it / 2 } + fadeOut(tween(200)))
                    },
                    label = "instruction",
                ) { idx ->
                    val item = plan.guidance.getOrNull(idx) ?: g
                    val itemFly = item.kind == GuidanceKind.FLYOVER_UP || item.kind == GuidanceKind.FLYOVER_DOWN || item.kind == GuidanceKind.STAY_BELOW
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        ManeuverIcon(item.kind, item.direction, size = 68.dp, tint = solid, background = Brush.linearGradient(listOf(Color.White, Color.White)))
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(Geo.formatDistance(nav.distanceToNext), color = Color.White, fontWeight = FontWeight.Black, fontSize = 40.sp, lineHeight = 44.sp)
                            Text(item.title, color = Color.White, fontSize = 22.sp, lineHeight = 27.sp, fontWeight = FontWeight.SemiBold, maxLines = 2)
                            if (itemFly) Text(item.detail, color = Color.White.copy(alpha = 0.88f), style = MaterialTheme.typography.bodySmall, maxLines = 3,
                                overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                if (approach > 0f) {
                    Box(Modifier.padding(horizontal = 16.dp).padding(bottom = 10.dp).fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp))
                        .background(Color.White.copy(alpha = 0.25f))) {
                        Box(Modifier.fillMaxWidth(approach).fillMaxHeight().clip(RoundedCornerShape(2.dp)).background(Color.White))
                    }
                }
                then?.let { t ->
                    Row(Modifier.fillMaxWidth().background(Color(0x33000000)).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Then", color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.labelLarge)
                        Spacer(Modifier.width(8.dp))
                        ManeuverIcon(t.kind, t.direction, size = 22.dp, tint = solid, background = Brush.linearGradient(listOf(Color.White, Color.White)))
                        Spacer(Modifier.width(8.dp))
                        Text(t.title, color = Color.White, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        if (g.lanes.size >= 2) {
            Spacer(Modifier.height(8.dp))
            // Close to the junction: a big picture of the lanes; further away: the compact strip.
            if (nav.distanceToNext < 800) JunctionView(g.lanes, g.direction, Modifier.padding(end = 62.dp).fillMaxWidth().height(110.dp))
            else LaneStrip(g.lanes)
        }
        if (state.plan?.walking != true && (nav.speedLimit != null || nav.speedKmh != null || nav.cameraIn != null)) {
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                SpeedSign(nav.speedLimit, nav.speedKmh, nav.overLimit)
                nav.cameraIn?.let {
                    Spacer(Modifier.width(8.dp))
                    Pill("📷 SPEED CAMERA IN ${Geo.formatDistance(it).uppercase()}", Brush.linearGradient(listOf(Color(0xF2C0392B), Color(0xF2802020))), Color.White)
                }
            }
        }
        if (nav.onFlyover) {
            Spacer(Modifier.height(8.dp))
            Pill("ON FLYOVER · STAY IN LANE", VM.FlyoverBrush)
        }
        if (nav.offRoute || state.rerouting) {
            Spacer(Modifier.height(8.dp))
            Pill("OFF ROUTE · RECALCULATING", VM.BelowBrush, Color.White)
        }
    }
}

@Composable
private fun NavBottom(state: UiState, actions: MapActions) {
    val plan = state.plan ?: return
    val nav = state.nav ?: return
    // Learns from your actual pace (EtaEstimator); the plan's time until there's enough to go on.
    val remainingTime = nav.remainingSec ?: (plan.route.duration * (nav.remaining / plan.route.distance.coerceAtLeast(1.0)))
    val ctx = androidx.compose.ui.platform.LocalContext.current
    // Slim trip bar below: time left, arrival time and distance, then Exit.
    val now = state.clockMillis ?: System.currentTimeMillis()
    val arrive = MetroInfo.clock(now + (remainingTime * 1000).toLong()).minuteOfDay
    Column {
    Row(Modifier.padding(start = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (!state.following) {
            Row(
                Modifier.clip(RoundedCornerShape(22.dp)).background(VM.Accent)
                    .clickable(onClick = actions::onRecenter).padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Navigation, null, tint = VM.Night, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Re-centre", color = VM.Night, style = MaterialTheme.typography.labelLarge)
            }
        } else {
            Glass(shape = RoundedCornerShape(22.dp), elevation = 6.dp) {
                Row(
                    Modifier.clickable(onClick = actions::onRouteOverview).padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.Route, null, tint = VM.Teal, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Overview", color = VM.Text, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
        Glass(shape = RoundedCornerShape(22.dp), elevation = 6.dp) {
            Row(
                Modifier.clickable { shareEta(ctx, plan.destinationName, arrive, nav.remaining) }.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Share, null, tint = VM.Teal, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Share ETA", color = VM.Text, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
    state.parking?.let { pk ->
        Spacer(Modifier.height(8.dp))
        Glass(Modifier.padding(horizontal = 14.dp), shape = RoundedCornerShape(22.dp), elevation = 6.dp) {
            Row(
                Modifier.clickable { actions.onParkHere(pk) }.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(22.dp).clip(RoundedCornerShape(5.dp)).background(Color(0xFF2F6BFF)), contentAlignment = Alignment.Center) {
                    Text("P", color = Color.White, fontWeight = FontWeight.Black, fontSize = 14.sp)
                }
                Spacer(Modifier.width(8.dp))
                Text("${pk.name.ifBlank { "Parking" }} · ${Geo.formatDistance(pk.distance)} from destination",
                    color = VM.Text, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false))
                Spacer(Modifier.width(8.dp))
                Text("Go", color = VM.Teal, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
    Glass(Modifier.padding(horizontal = 12.dp, vertical = 10.dp).fillMaxWidth(), brush = VM.SheetBrush, shape = RoundedCornerShape(26.dp)) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(Geo.formatDuration(remainingTime), color = VM.Teal, fontWeight = FontWeight.Black, fontSize = 30.sp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Arrive ${MetroInfo.format(arrive)}", color = VM.Text, style = MaterialTheme.typography.titleMedium)
                        // Moving slower or faster than planned: say so, gently.
                        when {
                            nav.pace > 1.25 -> Text("  · heavy traffic", color = VM.Amber, style = MaterialTheme.typography.labelMedium)
                            nav.pace < 0.85 -> Text("  · clear roads", color = VM.Teal, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    Text("${Geo.formatDistance(nav.remaining)} · ${plan.destinationName}", color = VM.TextDim, style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Box(
                    Modifier.size(52.dp).clip(CircleShape).background(Color(0xFFE5245A)).clickable(onClick = actions::onStopNavigation),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Filled.Close, "Exit navigation", tint = Color.White, modifier = Modifier.size(24.dp)) }
            }
            if (nav.poisAhead.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    "Ahead: " + nav.poisAhead.joinToString("   ") { (k, d) -> "${k.emoji} ${Geo.formatDistance(d)}" },
                    color = VM.TextDim, style = MaterialTheme.typography.labelLarge, maxLines = 1,
                )
            }
        }
    }
    }
}

@Composable
private fun MetroNavBanner(state: UiState) {
    val trip = state.trip ?: return
    val mn = state.metroNav ?: return
    val leg = trip.legs.getOrNull(mn.legIndex) ?: return
    val c = legColor(leg).let { if (leg.kind == TripLegKind.WALK || leg.kind == TripLegKind.CHANGE) Color(0xFF0B7A62) else it }
    val solid by androidx.compose.animation.animateColorAsState(c, tween(500), label = "metroBanner")
    val on = onColour(solid)
    Column(Modifier.padding(horizontal = 12.dp)) {
        Glass(Modifier.fillMaxWidth(), brush = Brush.linearGradient(listOf(solid, solid)), shape = RoundedCornerShape(26.dp)) {
            AnimatedContent(
                targetState = mn.legIndex to mn.nextStop,
                transitionSpec = {
                    (slideInVertically(tween(350)) { it / 2 } + fadeIn(tween(250))) togetherWith (slideOutVertically(tween(250)) { -it / 2 } + fadeOut(tween(200)))
                },
                label = "metroStep",
            ) { _ ->
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(64.dp).clip(RoundedCornerShape(18.dp)).background(Color.White), contentAlignment = Alignment.Center) {
                    Icon(
                        when (leg.kind) {
                            TripLegKind.RIDE -> if (leg.mode == TransitMode.BUS) Icons.Filled.DirectionsBus else Icons.Filled.DirectionsSubway
                            TripLegKind.AUTO -> Icons.Filled.LocalTaxi
                            TripLegKind.CHANGE -> Icons.Filled.SyncAlt
                            TripLegKind.WALK -> Icons.AutoMirrored.Filled.DirectionsWalk
                        }, null, tint = if (solid.luminance() > 0.6f) Color(0xFF1B2333) else solid, modifier = Modifier.size(36.dp),
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    if (leg.kind == TripLegKind.RIDE && mn.nextStop != null) {
                        Text(if (mn.stopsLeft == 1) "Get off at the next station" else "Next station", color = on.copy(alpha = 0.85f), style = MaterialTheme.typography.labelLarge)
                        Text(mn.nextStop, color = on, fontWeight = FontWeight.Black, fontSize = 26.sp, lineHeight = 30.sp, maxLines = 2)
                        Text("${mn.stopsLeft} stop${if (mn.stopsLeft == 1) "" else "s"} to ${leg.stopNames.lastOrNull()}", color = on.copy(alpha = 0.85f), style = MaterialTheme.typography.bodyMedium)
                    } else {
                        Text(Geo.formatDistance(mn.metersLeftInLeg), color = on, fontWeight = FontWeight.Black, fontSize = 36.sp)
                        Text(leg.title, color = on, style = MaterialTheme.typography.titleLarge, maxLines = 2)
                        Text(leg.detail, color = on.copy(alpha = 0.85f), style = MaterialTheme.typography.bodySmall, maxLines = 2)
                    }
                }
            }
            }
        }
        if (mn.offTrip) { Spacer(Modifier.height(8.dp)); Pill("YOU SEEM TO BE OFF THE PLANNED ROUTE", VM.BelowBrush, Color.White) }
    }
}

@Composable
private fun MetroNavBottom(state: UiState, actions: MapActions) {
    val mn = state.metroNav ?: return
    val now = state.clockMillis ?: System.currentTimeMillis()
    val arrive = MetroInfo.clock(now + (mn.minutesLeft * 60_000).toLong()).minuteOfDay
    Glass(Modifier.padding(horizontal = 12.dp, vertical = 10.dp).fillMaxWidth(), brush = VM.SheetBrush, shape = RoundedCornerShape(26.dp)) {
        Row(Modifier.padding(horizontal = 18.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("≈ " + Geo.formatDuration(mn.minutesLeft * 60), color = VM.Teal, fontWeight = FontWeight.Black, fontSize = 28.sp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Arrive ≈ ${MetroInfo.format(arrive)}", color = VM.Text, style = MaterialTheme.typography.titleMedium)
                Text("${state.selectedPlace?.name ?: "Destination"} · step ${mn.legIndex + 1} of ${state.trip?.legs?.size ?: 0}", color = VM.TextDim,
                    style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Box(
                Modifier.size(52.dp).clip(CircleShape).background(Color(0xFFE5245A)).clickable(onClick = actions::onStopNavigation),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Filled.Close, "Exit navigation", tint = Color.White, modifier = Modifier.size(26.dp)) }
        }
    }
}

/** Readable text colour on a solid background (dark on yellow, white on the rest). */
internal fun onColour(bg: Color): Color = if (bg.luminance() > 0.6f) Color(0xFF1B2333) else Color.White

/** Road sign with the posted limit, plus your GPS speed (red when you're over the limit). */
@Composable
private fun SpeedSign(limit: Int?, speed: Int?, overLimit: Boolean = false) {
    Glass(shape = RoundedCornerShape(20.dp), elevation = 8.dp) {
        Row(Modifier.padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
            if (limit != null) {
                Box(Modifier.size(46.dp).clip(CircleShape).background(Color.White).border(5.dp, Color(0xFFD32F2F), CircleShape), contentAlignment = Alignment.Center) {
                    Text("$limit", color = Color.Black, fontWeight = FontWeight.Black, fontSize = 18.sp)
                }
            }
            if (speed != null) {
                val over = limit != null && speed > limit + 3
                // Well over the limit (10+ km/h): the whole readout turns red, with a soft beep.
                Column(
                    Modifier.padding(start = 6.dp).clip(RoundedCornerShape(14.dp))
                        .background(if (overLimit) Color(0xFFD32F2F) else Color.Transparent).padding(horizontal = 8.dp, vertical = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("$speed", color = if (overLimit) Color.White else if (over) Color(0xFFFF6B6B) else VM.Text, fontWeight = FontWeight.Black, fontSize = 20.sp)
                    Text(if (overLimit) "SLOW DOWN" else "km/h", color = if (overLimit) Color.White else VM.TextDim, style = MaterialTheme.typography.labelSmall)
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
            ) { Icon(Icons.Filled.CheckCircle, null, tint = VM.OnAccent, modifier = Modifier.size(36.dp)) }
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
    Glass(Modifier.padding(start = 14.dp, end = 14.dp, top = 10.dp).fillMaxWidth(), shape = RoundedCornerShape(22.dp)) {
        Row(Modifier.padding(start = 10.dp, end = 6.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(34.dp).clip(RoundedCornerShape(11.dp)).background(VM.Amber.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.SystemUpdate, null, tint = VM.Amber, modifier = Modifier.size(19.dp))
            }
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
    SheetFrame(initial = SheetLevel.FULL, peek = 84.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(48.dp).clip(RoundedCornerShape(16.dp)).background(VM.Accent), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Place, null, tint = VM.OnAccent, modifier = Modifier.size(26.dp))
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text("ViMaps", color = VM.Text, style = MaterialTheme.typography.headlineSmall)
                    Text("Version ${u.currentVersion} · Bengaluru in 3D", color = VM.TextDim, style = MaterialTheme.typography.bodySmall)
                }
                CloseButton(actions::onCloseAbout)
            }
            Spacer(Modifier.height(16.dp))
            SettingsCard(Icons.Filled.SystemUpdate, VM.Amber, "App updates") {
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
            }

            Spacer(Modifier.height(12.dp))
            SettingsCard(Icons.Filled.Route, VM.Sky, "Learning") {
            SettingRow(
                "Learn from all my drives",
                "Notices drives even without directions and learns how fast each road really goes for you. " +
                    "Uses GPS while you drive and shows a quiet notification. Stays on this phone." +
                    if (state.learntStretches > 0) " ${state.learntStretches} road stretches learnt so far." else "",
                state.settings.learnAllDrives, actions::onToggleLearnAllDrives,
            )
            }
            Spacer(Modifier.height(12.dp))
            SettingsCard(Icons.Filled.Layers, VM.Teal, "Map") {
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
                        ) { Text(l.label, color = if (on) VM.OnAccent else VM.TextDim, style = MaterialTheme.typography.labelMedium) }
                    }
                }
            }
            }

            Spacer(Modifier.height(12.dp))
            SettingsCard(Icons.Filled.History, VM.Sky, "Trip history") { TripHistory(state, actions) }
            Spacer(Modifier.height(12.dp))
            SettingsCard(Icons.Filled.CloudDownload, VM.Violet, "Offline map") { OfflineSection(state.offline, actions) }
            Spacer(Modifier.height(14.dp))
            Text(
                "Free map data © OpenStreetMap contributors · OpenFreeMap · Imagery © Esri, Maxar, Earthstar Geographics · Routing OSRM · " +
                    "Search Photon & Nominatim · Place photos and text from Wikipedia (CC BY-SA) · Metro timetable bmrcl-gtfs (ODbL)",
                color = VM.TextFaint, style = MaterialTheme.typography.bodySmall,
            )
    }
}

/** A settings group: icon tile and title, then its rows, on a soft card. */
@Composable
private fun SettingsCard(icon: ImageVector, tint: Color, title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(VM.GlassLight).padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(30.dp).clip(RoundedCornerShape(10.dp)).background(tint.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = tint, modifier = Modifier.size(17.dp))
            }
            Spacer(Modifier.width(10.dp))
            Text(title, color = VM.Text, style = MaterialTheme.typography.titleMedium)
        }
        Spacer(Modifier.height(8.dp))
        content()
    }
}

@Composable
private fun TripHistory(state: UiState, actions: MapActions) {
    val h = state.history
    if (h.isEmpty()) {
        Text("Drives you navigate with ViMaps appear here, with time, distance and top speed.", color = VM.TextDim, style = MaterialTheme.typography.bodySmall)
        return
    }
    val month = h.filter { System.currentTimeMillis() - it.startMillis < 30L * 24 * 3600_000 }
    Text("LAST 30 DAYS", color = VM.TextFaint, style = MaterialTheme.typography.labelSmall)
    Spacer(Modifier.height(6.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StatTile("${month.size}", if (month.size == 1) "drive" else "drives", Modifier.weight(1f))
        StatTile(Geo.formatDistance(month.sumOf { it.distanceM }), "driven", Modifier.weight(1f))
        StatTile(Geo.formatDuration(month.sumOf { it.durationSec }.toDouble()), "at the wheel", Modifier.weight(1f))
    }
    Spacer(Modifier.height(6.dp))
    val fmt = java.text.SimpleDateFormat("d MMM, h:mm a", java.util.Locale.US).apply { timeZone = MetroInfo.IST }
    h.take(8).forEach { t ->
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(34.dp).clip(CircleShape).background((if (t.arrived) VM.Teal else VM.Amber).copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                Icon(if (t.arrived) Icons.Filled.CheckCircle else Icons.Filled.DirectionsCar, null, tint = if (t.arrived) VM.Teal else VM.Amber,
                    modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(10.dp))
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
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Clear history", color = VM.Teal, style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = actions::onClearHistory).padding(vertical = 8.dp, horizontal = 4.dp))
        Text("Forget learnt roads", color = VM.Teal, style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = actions::onForgetLearning).padding(vertical = 8.dp, horizontal = 4.dp))
    }
    Text("ViMaps learns your own speeds on the roads you drive and the ways you prefer, on this phone only.",
        color = VM.TextFaint, style = MaterialTheme.typography.labelSmall)
}

@Composable
private fun StatTile(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier.clip(RoundedCornerShape(14.dp)).background(VM.GlassLight).padding(horizontal = 10.dp, vertical = 8.dp)) {
        Text(value, color = VM.Text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1)
        Text(label, color = VM.TextDim, style = MaterialTheme.typography.labelSmall, maxLines = 1)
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
    val tap = rememberTap(onClick)
    val src = rememberPress()
    Row(
        Modifier.heightIn(min = 40.dp).pressScale(src).clip(RoundedCornerShape(14.dp)).background(VM.GlassLight)
            .clickable(interactionSource = src, indication = androidx.compose.foundation.LocalIndication.current, onClick = tap).padding(horizontal = 12.dp, vertical = 8.dp),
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
    Box(Modifier.size(40.dp).clip(CircleShape).background(VM.GlassLight).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(Icons.Filled.Close, "Close", tint = VM.Text, modifier = Modifier.size(18.dp))
    }
}

@Composable
internal fun PrimaryButton(text: String, icon: ImageVector, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val tap = rememberTap(onClick)
    val src = rememberPress()
    Row(
        modifier.height(52.dp).pressScale(src).clip(RoundedCornerShape(26.dp)).background(VM.Accent)
            .clickable(interactionSource = src, indication = androidx.compose.foundation.LocalIndication.current, onClick = tap).padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        Icon(icon, null, tint = VM.OnAccent, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, color = VM.OnAccent, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
internal fun SecondaryButton(text: String, icon: ImageVector, onClick: () -> Unit) {
    val tap = rememberTap(onClick)
    val src = rememberPress()
    Row(
        Modifier.height(52.dp).widthIn(min = 120.dp).pressScale(src).clip(RoundedCornerShape(26.dp)).background(VM.GlassLight)
            .border(1.dp, VM.Stroke, RoundedCornerShape(26.dp)).clickable(interactionSource = src, indication = androidx.compose.foundation.LocalIndication.current, onClick = tap).padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        Icon(icon, null, tint = VM.Text, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, color = VM.Text, style = MaterialTheme.typography.labelLarge)
    }
}

/** Shrinks a little while pressed and springs back: put it before clip/background, and pass [src] to clickable. */
@Composable
internal fun Modifier.pressScale(src: androidx.compose.foundation.interaction.MutableInteractionSource): Modifier {
    val pressed by src.collectIsPressedAsState()
    val scale by androidx.compose.animation.core.animateFloatAsState(
        if (pressed) 0.94f else 1f,
        androidx.compose.animation.core.spring(dampingRatio = 0.55f, stiffness = 600f), label = "press")
    return graphicsLayer { scaleX = scale; scaleY = scale }
}

@Composable
internal fun rememberPress() = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }

/** A click handler that also gives a light haptic tick. */
@Composable
internal fun rememberTap(onClick: () -> Unit): () -> Unit {
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val latest by androidx.compose.runtime.rememberUpdatedState(onClick)
    return remember(haptic) { { haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove); latest() } }
}

/**
 * An icon for what a search result is, read from its type label or name ("Cafe · 450 m",
 * "Apollo Hospital", "Indiranagar metro station"…), falling back to its category.
 */
fun placeTypeIcon(p: Place): Pair<ImageVector, Color> {
    val t = (p.area + " " + p.name).lowercase()
    fun has(vararg w: String) = w.any { t.contains(it) }
    return when {
        has("restaurant", "food", "biryani", "dhaba", "darshini", "bhavan", "fast food", "food court") -> Icons.Filled.Restaurant to Color(0xFFFF8A3D)
        has("cafe", "café", "coffee", "bakery", "tea", "juice", "ice cream") -> Icons.Filled.LocalCafe to Color(0xFFB07A4F)
        has("hospital", "clinic", "doctors", "medical", "health") -> Icons.Filled.LocalHospital to Color(0xFFFF5C6C)
        has("pharmacy", "chemist", "medplus", "apollo pharmacy") -> Icons.Filled.LocalPharmacy to Color(0xFF5CD68A)
        has("fuel", "petrol", "indian oil", "bharat petroleum", "hp petrol", "charging") -> Icons.Filled.LocalGasStation to Color(0xFFFF7A45)
        has("metro", "railway", "station", "train") -> Icons.Filled.Train to Color(0xFF8E3FBF)
        has("bus stop", "bus station", "bus stand", "bmtc") -> Icons.Filled.DirectionsBus to Color(0xFF3BA7FF)
        has("school", "college", "university", "institute", "kindergarten") -> Icons.Filled.School to Color(0xFF7FA8FF)
        has("mall", "supermarket", "market", "shop", "store", "mart") -> Icons.Filled.ShoppingBag to Color(0xFFE8A0FF)
        has("hotel", "guest house", "hostel", "lodge", "residency") -> Icons.Filled.Hotel to Color(0xFF5AD1FF)
        has("park", "garden", "lake", "playground") -> Icons.Filled.Park to Color(0xFF5CD68A)
        has("bank", "atm") -> Icons.Filled.AccountBalance to Color(0xFF4FC3F7)
        has("temple", "church", "mosque", "masjid", "gurudwara") -> Icons.Filled.Place to Color(0xFFFFB020)
        has("office", "tech park", "it park", "company") -> Icons.Filled.Business to Color(0xFF9BAED6)
        else -> categoryIcon(p.category) to categoryColor(p.category)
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
    Place.Category.LANDMARK -> if (VM.light) Color(0xFFD08A00) else Color(0xFFFFC56B)
    Place.Category.JUNCTION -> VM.Amber
    Place.Category.TRANSIT -> VM.Sky
    Place.Category.PARK -> if (VM.light) Color(0xFF1E9E52) else Color(0xFF5BE38C)
    Place.Category.SHOPPING -> if (VM.light) Color(0xFFD63B7A) else Color(0xFFFF7EB3)
    Place.Category.TECH -> VM.Violet
    Place.Category.CUSTOM -> VM.Teal
}
