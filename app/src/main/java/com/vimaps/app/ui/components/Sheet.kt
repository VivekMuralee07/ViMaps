package com.vimaps.app.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.vimaps.app.ui.theme.VM

/** How far the bottom panel is pulled up: just its header, its normal size, or nearly full screen. */
enum class SheetLevel { PEEK, HALF, FULL }

/** Lets content inside the panel use more room when it's pulled up to full. */
val LocalSheetLevel = compositionLocalOf { SheetLevel.HALF }

/**
 * The one bottom panel every screen uses (Explore, a place, directions, Nearby). Drag the handle
 * (or anywhere that isn't a scrolling list) to move between [SheetLevel]s; tap the handle to
 * cycle. [half] caps the normal height; content shorter than that keeps its own height.
 */
@Composable
fun SheetFrame(
    modifier: Modifier = Modifier,
    initial: SheetLevel = SheetLevel.HALF,
    peek: Dp = 76.dp,
    half: Dp? = null,
    key: Any? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val screen = LocalConfiguration.current.screenHeightDp.dp
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val halfMax = half ?: (screen * 0.56f)
    val fullMax = screen * 0.86f
    var level by remember(key) { mutableIntStateOf(initial.ordinal) }
    var drag by remember { mutableFloatStateOf(0f) }
    val target = when (SheetLevel.entries[level]) { SheetLevel.PEEK -> peek; SheetLevel.HALF -> halfMax; SheetLevel.FULL -> fullMax }
    val animated by animateDpAsState(target, spring(dampingRatio = 0.85f, stiffness = 420f), label = "sheet")
    val maxH = (animated - with(density) { drag.toDp() }).coerceIn(peek, fullMax)

    val currentMax by rememberUpdatedState(maxH)
    fun settle(velocity: Float) {
        val now = currentMax
        val levels = listOf(peek, halfMax, fullMax)
        var pick = levels.indices.minBy { kotlin.math.abs((levels[it] - now).value) }
        // A flick moves one level in its direction.
        if (velocity < -900 && pick <= level) pick = (level + 1).coerceAtMost(2)
        if (velocity > 900 && pick >= level) pick = (level - 1).coerceAtLeast(0)
        if (pick != level) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        level = pick
        drag = 0f
    }

    Glass(
        modifier.padding(horizontal = 10.dp).padding(bottom = 10.dp).fillMaxWidth(),
        brush = VM.SheetBrush, shape = RoundedCornerShape(30.dp),
    ) {
        Column(Modifier.heightIn(max = maxH)) {
            Box(
                Modifier.fillMaxWidth().clickable(remember { MutableInteractionSource() }, null) {
                    level = (level + 1) % 3
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }.pointerInput(key) {
                    var lastT = 0L
                    var v = 0f
                    detectVerticalDragGestures(
                        onDragStart = { v = 0f; lastT = System.nanoTime() },
                        onVerticalDrag = { change, dy ->
                            change.consume()
                            drag += dy
                            val t = System.nanoTime()
                            val dt = ((t - lastT) / 1e9f).coerceAtLeast(0.001f)
                            v = (dy / dt) / density.density * 0.6f + v * 0.4f
                            lastT = t
                        },
                        onDragEnd = { settle(v) },
                        onDragCancel = { settle(0f) },
                    )
                }.padding(top = 12.dp, bottom = 10.dp),
                contentAlignment = Alignment.Center,
            ) { Box(Modifier.width(42.dp).height(4.dp).clip(CircleShape).background(VM.Stroke)) }
            CompositionLocalProvider(LocalSheetLevel provides SheetLevel.entries[level]) {
                Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 18.dp, end = 18.dp, bottom = 14.dp), content = content)
            }
        }
    }
}
