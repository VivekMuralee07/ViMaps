package com.vimaps.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object VM {
    val Night = Color(0xFF070B1A)
    val Ink = Color(0xFF0B1230)
    val Glass = Color(0xD90D1530)
    val GlassLight = Color(0x26FFFFFF)
    val Stroke = Color(0x2EFFFFFF)
    val Teal = Color(0xFF2EE6C5)
    val Sky = Color(0xFF3BA7FF)
    val Violet = Color(0xFF8F6BFF)
    val Amber = Color(0xFFFFB020)
    val AmberDeep = Color(0xFFFF7A00)
    val Rose = Color(0xFFFF5C8A)
    val Text = Color(0xFFF2F5FF)
    val TextDim = Color(0xFFA5B0D0)
    val TextFaint = Color(0xFF6E7AA0)

    val Accent = Brush.linearGradient(listOf(Teal, Sky, Violet))
    val FlyoverBrush = Brush.linearGradient(listOf(Amber, AmberDeep))
    val BelowBrush = Brush.linearGradient(listOf(Rose, Color(0xFFB04BFF)))
    val SheetBrush = Brush.verticalGradient(listOf(Color(0xF2111A3A), Color(0xFA080D20)))
}

private val Sans = FontFamily.SansSerif

private val typography = Typography(
    displaySmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Black, fontSize = 34.sp, letterSpacing = (-0.5).sp),
    headlineSmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 22.sp, letterSpacing = (-0.2).sp),
    titleLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 19.sp),
    titleMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 16.sp),
    titleSmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 14.sp),
    bodyLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Normal, fontSize = 16.sp),
    bodyMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 14.sp, letterSpacing = 0.2.sp),
    labelMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, letterSpacing = 0.3.sp),
    labelSmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 10.sp, letterSpacing = 0.8.sp),
)

@Composable
fun ViMapsTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = VM.Teal,
            onPrimary = VM.Night,
            secondary = VM.Violet,
            tertiary = VM.Amber,
            background = VM.Night,
            surface = VM.Ink,
            onSurface = VM.Text,
            onBackground = VM.Text,
            error = VM.Rose,
        ),
        typography = typography,
        content = content,
    )
}
