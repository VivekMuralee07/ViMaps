package com.vimaps.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.vimaps.app.ui.theme.VM
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Animated launch: a skyline rises, the ViMaps pin drops in with a bounce,
 * a flyover arc draws itself, then the whole thing fades into the 3D city.
 */
@Composable
fun Splash(onFinished: () -> Unit, autoFinish: Boolean = true, frozen: Boolean = false) {
    val pinDrop = remember { Animatable(if (frozen) 1f else 0f) }
    val skyline = remember { Animatable(if (frozen) 1f else 0f) }
    val arc = remember { Animatable(if (frozen) 1f else 0f) }
    val text = remember { Animatable(if (frozen) 1f else 0f) }
    val exit = remember { Animatable(0f) }
    val shimmer = rememberInfiniteTransition(label = "sh")
    val glow by shimmer.animateFloat(0.4f, 1f, infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Reverse), label = "g")

    LaunchedEffect(Unit) {
        if (frozen) return@LaunchedEffect
        launch { skyline.animateTo(1f, tween(900, easing = FastOutSlowInEasing)) }
        delay(250)
        launch { pinDrop.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessLow)) }
        delay(450)
        launch { arc.animateTo(1f, tween(800, easing = FastOutSlowInEasing)) }
        delay(300)
        text.animateTo(1f, tween(700))
        delay(900)
        if (autoFinish) {
            exit.animateTo(1f, tween(650, easing = FastOutSlowInEasing))
            onFinished()
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = 1f - exit.value; scaleX = 1f + exit.value * 0.25f; scaleY = 1f + exit.value * 0.25f }
            .background(Brush.radialGradient(listOf(Color(0xFF0E3A40), Color(0xFF0A1A2C), VM.Night), radius = 1500f)),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Canvas(Modifier.size(220.dp)) {
                val w = size.width
                val h = size.height
                // Glow
                drawCircle(Brush.radialGradient(listOf(VM.Teal.copy(alpha = 0.28f * glow), Color.Transparent), center = Offset(w / 2, h * 0.45f), radius = w * 0.55f))
                // Skyline rising
                val base = h * 0.80f
                val towers = listOf(0.16f to 0.20f, 0.26f to 0.34f, 0.36f to 0.26f, 0.60f to 0.38f, 0.70f to 0.22f, 0.80f to 0.30f)
                towers.forEach { (x, th) ->
                    val top = base - h * th * skyline.value
                    drawRect(
                        Brush.verticalGradient(listOf(VM.Sky.copy(alpha = 0.55f), VM.Violet.copy(alpha = 0.15f)), startY = top, endY = base),
                        topLeft = Offset(w * x, top), size = androidx.compose.ui.geometry.Size(w * 0.075f, base - top),
                    )
                }
                // Flyover arc
                val arcPath = Path().apply { moveTo(w * 0.06f, h * 0.90f); quadraticTo(w * 0.5f, h * 0.62f, w * 0.94f, h * 0.90f) }
                val pm = androidx.compose.ui.graphics.PathMeasure().apply { setPath(arcPath, false) }
                val seg = Path(); pm.getSegment(0f, pm.length * arc.value, seg, true)
                drawPath(seg, VM.Amber, style = Stroke(w * 0.035f, cap = StrokeCap.Round))
                // Pin (drops from above)
                val pinY = -h * 0.5f * (1f - pinDrop.value)
                val cx = w / 2; val r = w * 0.17f; val cy = h * 0.40f + pinY
                val pin = Path().apply {
                    moveTo(cx, cy + r * 2.05f)
                    cubicTo(cx - r * 0.3f, cy + r * 1.4f, cx - r, cy + r * 0.75f, cx - r, cy)
                    arcTo(androidx.compose.ui.geometry.Rect(cx - r, cy - r, cx + r, cy + r), 180f, 180f, false)
                    cubicTo(cx + r, cy + r * 0.75f, cx + r * 0.3f, cy + r * 1.4f, cx, cy + r * 2.05f)
                    close()
                }
                // Same mark as the app icon: a white pin with the teal navigation arrow inside.
                drawPath(pin, Color.White)
                val ah = r * 0.95f
                val tip = Offset(cx, cy - ah * 0.55f)
                val notch = Offset(cx, cy + ah * 0.25f)
                drawPath(Path().apply { moveTo(tip.x, tip.y); lineTo(cx + r * 0.42f, cy + ah * 0.48f); lineTo(notch.x, notch.y); close() }, Color(0xFF0FB49A))
                drawPath(Path().apply { moveTo(tip.x, tip.y); lineTo(cx - r * 0.42f, cy + ah * 0.48f); lineTo(notch.x, notch.y); close() }, Color(0xFF2EE6C5))
            }
            Spacer(Modifier.height(8.dp))
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(color = VM.Text)) { append("Vi") }
                    withStyle(SpanStyle(brush = VM.Accent)) { append("Maps") }
                },
                style = MaterialTheme.typography.displaySmall,
                modifier = Modifier.graphicsLayer { alpha = text.value; translationY = (1 - text.value) * 30f },
            )
            Text(
                "BENGALURU  ·  IN  3D",
                style = MaterialTheme.typography.labelSmall,
                color = VM.TextDim,
                modifier = Modifier.graphicsLayer { alpha = text.value },
            )
        }
    }
}
