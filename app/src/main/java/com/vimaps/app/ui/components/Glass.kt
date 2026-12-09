package com.vimaps.app.ui.components

import com.vimaps.app.ui.pressScale

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.vimaps.app.routing.GuidanceKind
import com.vimaps.app.ui.theme.VM

/** Frosted-glass panel used for every floating control. */
@Composable
fun Glass(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    brush: Brush? = null,
    elevation: Dp = 18.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier
            .shadow(elevation, shape, ambientColor = Color.Black, spotColor = Color.Black)
            .clip(shape)
            .then(if (brush != null) Modifier.background(brush) else Modifier.background(VM.Glass))
            .border(1.dp, VM.Edge, shape),
        content = content,
    )
}

@Composable
fun RoundGlassButton(
    icon: ImageVector,
    contentDescription: String,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    onClick: () -> Unit,
) {
    val src = com.vimaps.app.ui.rememberPress()
    val tap = com.vimaps.app.ui.rememberTap(onClick)
    Glass(modifier.size(52.dp).pressScale(src), shape = CircleShape, brush = if (active) VM.Accent else null) {
        Box(Modifier.size(52.dp).clickable(interactionSource = src, indication = androidx.compose.foundation.LocalIndication.current, onClick = tap),
            contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription, tint = if (active) VM.OnAccent else VM.Text, modifier = Modifier.size(24.dp))
        }
    }
}

@Composable
fun Pill(text: String, brush: Brush, textColor: Color = VM.Night, modifier: Modifier = Modifier) {
    Box(modifier.clip(RoundedCornerShape(50)).background(brush).padding(horizontal = 9.dp, vertical = 3.dp)) {
        Text(text, style = MaterialTheme.typography.labelSmall, color = textColor)
    }
}

/** Soft pulsing glow behind important elements (flyover warnings, the live banner). */
@Composable
fun pulse(periodMs: Int = 1400): Float {
    val t = rememberInfiniteTransition(label = "pulse")
    val v by t.animateFloat(0f, 1f, infiniteRepeatable(tween(periodMs, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "p")
    return v
}

/**
 * Hand-drawn maneuver glyphs (turn arrows, flyover ramp, stay-below, arrival flag)
 * so instructions read instantly, even at a glance while driving.
 */
@Composable
fun ManeuverIcon(kind: GuidanceKind, direction: String?, modifier: Modifier = Modifier, size: Dp = 44.dp, tint: Color = VM.Night, background: Brush? = null) {
    val bg: Brush = background ?: when (kind) {
        GuidanceKind.FLYOVER_UP, GuidanceKind.FLYOVER_DOWN -> VM.FlyoverBrush
        GuidanceKind.STAY_BELOW -> VM.BelowBrush
        GuidanceKind.ARRIVE -> Brush.linearGradient(listOf(VM.Rose, Color(0xFFE5245A)))
        else -> VM.Accent
    }
    Box(modifier.size(size).clip(RoundedCornerShape(size * 0.32f)).background(bg), contentAlignment = Alignment.Center) {
        val angle = when (direction) {
            "left" -> -90f; "right" -> 90f
            "slight left" -> -45f; "slight right" -> 45f
            "sharp left" -> -135f; "sharp right" -> 135f
            else -> 0f
        }
        Canvas(Modifier.size(size * 0.62f)) {
            val w = this.size.width
            val h = this.size.height
            val stroke = Stroke(width = w * 0.13f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            when (kind) {
                GuidanceKind.FLYOVER_UP, GuidanceKind.FLYOVER_DOWN -> {
                    // A deck on pillars, with an arrow climbing or descending.
                    val deck = Path().apply { moveTo(0f, h * 0.78f); quadraticTo(w * 0.5f, h * 0.05f, w, h * 0.78f) }
                    drawPath(deck, tint, style = stroke)
                    drawLine(tint, Offset(w * 0.32f, h * 0.48f), Offset(w * 0.32f, h), stroke.width * 0.7f, StrokeCap.Round)
                    drawLine(tint, Offset(w * 0.68f, h * 0.48f), Offset(w * 0.68f, h), stroke.width * 0.7f, StrokeCap.Round)
                    val up = kind == GuidanceKind.FLYOVER_UP
                    val tip = if (up) Offset(w * 0.5f, h * 0.18f) else Offset(w * 0.92f, h * 0.70f)
                    drawCircle(tint, w * 0.09f, tip)
                }
                GuidanceKind.STAY_BELOW -> {
                    val deck = Path().apply { moveTo(0f, h * 0.45f); quadraticTo(w * 0.5f, 0f, w, h * 0.45f) }
                    drawPath(deck, tint.copy(alpha = 0.45f), style = stroke)
                    drawLine(tint, Offset(0f, h * 0.88f), Offset(w, h * 0.88f), stroke.width, StrokeCap.Round)
                    drawLine(tint, Offset(w * 0.78f, h * 0.70f), Offset(w, h * 0.88f), stroke.width, StrokeCap.Round)
                    drawLine(tint, Offset(w * 0.78f, h * 1.0f), Offset(w, h * 0.88f), stroke.width, StrokeCap.Round)
                }
                GuidanceKind.ARRIVE -> {
                    drawLine(tint, Offset(w * 0.25f, h), Offset(w * 0.25f, 0f), stroke.width, StrokeCap.Round)
                    val flag = Path().apply { moveTo(w * 0.25f, 0f); lineTo(w * 0.9f, h * 0.22f); lineTo(w * 0.25f, h * 0.46f); close() }
                    drawPath(flag, tint)
                }
                GuidanceKind.DEPART -> {
                    drawCircle(tint, w * 0.18f, Offset(w / 2, h * 0.78f))
                    drawLine(tint, Offset(w / 2, h * 0.6f), Offset(w / 2, h * 0.08f), stroke.width, StrokeCap.Round)
                    arrowHead(tint, Offset(w / 2, h * 0.08f), 0f, w, stroke)
                }
                GuidanceKind.ROUNDABOUT -> {
                    drawCircle(tint, w * 0.24f, Offset(w / 2, h * 0.5f), style = stroke)
                    drawLine(tint, Offset(w / 2, h), Offset(w / 2, h * 0.74f), stroke.width, StrokeCap.Round)
                    val a = Math.toRadians((angle - 90).toDouble())
                    val ex = Offset(w / 2 + (w * 0.24f) * kotlin.math.cos(a).toFloat(), h * 0.5f + (w * 0.24f) * kotlin.math.sin(a).toFloat())
                    val ex2 = Offset(w / 2 + (w * 0.5f) * kotlin.math.cos(a).toFloat(), h * 0.5f + (w * 0.5f) * kotlin.math.sin(a).toFloat())
                    drawLine(tint, ex, ex2, stroke.width, StrokeCap.Round)
                }
                else -> {
                    if (direction == "uturn") {
                        val p = Path().apply {
                            moveTo(w * 0.7f, h); lineTo(w * 0.7f, h * 0.4f)
                            quadraticTo(w * 0.7f, h * 0.1f, w * 0.45f, h * 0.1f); quadraticTo(w * 0.2f, h * 0.1f, w * 0.2f, h * 0.4f); lineTo(w * 0.2f, h * 0.7f)
                        }
                        drawPath(p, tint, style = stroke)
                        arrowHead(tint, Offset(w * 0.2f, h * 0.78f), 180f, w, stroke)
                    } else {
                        // Stem from the bottom, bending into the maneuver direction.
                        val rad = Math.toRadians(angle.toDouble())
                        val mid = Offset(w * 0.5f, h * 0.5f)
                        val len = w * 0.42f
                        val end = Offset(mid.x + (len * kotlin.math.sin(rad)).toFloat(), mid.y - (len * kotlin.math.cos(rad)).toFloat())
                        val p = Path().apply { moveTo(w * 0.5f, h); lineTo(mid.x, mid.y); lineTo(end.x, end.y) }
                        drawPath(p, tint, style = stroke)
                        arrowHead(tint, end, angle, w, stroke)
                    }
                }
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.arrowHead(color: Color, tip: Offset, angleDeg: Float, w: Float, stroke: Stroke) {
    val s = w * 0.2f
    for (side in listOf(-1, 1)) {
        val a = Math.toRadians((angleDeg + 180 + side * 40).toDouble())
        drawLine(
            color, tip,
            Offset(tip.x + (s * kotlin.math.sin(a)).toFloat(), tip.y - (s * kotlin.math.cos(a)).toFloat()),
            stroke.width, StrokeCap.Round,
        )
    }
}

@Composable
fun LaneStrip(lanes: List<com.vimaps.app.routing.Lane>, modifier: Modifier = Modifier) {
    if (lanes.size < 2) return
    Row(modifier.clip(RoundedCornerShape(10.dp)).background(Color(0x33000000)).padding(horizontal = 6.dp, vertical = 4.dp)) {
        lanes.forEach { lane ->
            val ind = lane.indications.firstOrNull() ?: "straight"
            val dir = when {
                ind.contains("left") && ind.contains("slight") -> "slight left"
                ind.contains("right") && ind.contains("slight") -> "slight right"
                ind.contains("left") -> "left"
                ind.contains("right") -> "right"
                ind == "uturn" -> "uturn"
                else -> "straight"
            }
            ManeuverIcon(
                GuidanceKind.TURN, dir, Modifier.padding(horizontal = 2.dp), size = 26.dp,
                tint = if (lane.valid) VM.Night else VM.TextFaint,
                background = if (lane.valid) VM.Accent else Brush.linearGradient(listOf(Color(0x33FFFFFF), Color(0x22FFFFFF))),
            )
        }
    }
}

