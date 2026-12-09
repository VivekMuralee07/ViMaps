package com.vimaps.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * ViMaps colours. Panels follow the map: light frosted glass over the light City 3D map, dark
 * glass over Photo 3D and Night 3D (dimmer at night). One accent (teal); amber is kept for
 * flyovers, rose for warnings and line colours for the metro.
 */
object VM {
    /** Light panels (City 3D). Set by the screen from the map mode. */
    var light by mutableStateOf(false)
    /** Night 3D: slightly dimmer text, easier on the eyes in the dark. */
    var night by mutableStateOf(false)

    val Night = Color(0xFF070B1A)
    val Ink get() = if (light) Color(0xFFFFFFFF) else Color(0xFF0B1230)
    val Glass get() = if (light) Color(0xEBFFFFFF) else Color(0xE00D1530)
    val GlassLight get() = if (light) Color(0x12101828) else Color(0x1FFFFFFF)
    val Stroke get() = if (light) Color(0x1F101828) else Color(0x2EFFFFFF)
    val Teal get() = if (light) Color(0xFF0FB49A) else Color(0xFF2EE6C5)
    val TealDeep get() = if (light) Color(0xFF0A9A84) else Color(0xFF1FC9AC)
    val Sky get() = if (light) Color(0xFF1E88E5) else Color(0xFF3BA7FF)
    val Violet = Color(0xFF8F6BFF)
    val Amber get() = if (light) Color(0xFFE59400) else Color(0xFFFFB020)
    val AmberDeep = Color(0xFFFF7A00)
    val Rose get() = if (light) Color(0xFFE5245A) else Color(0xFFFF5C8A)
    val Text get() = when { light -> Color(0xFF111827); night -> Color(0xFFDCE2F2); else -> Color(0xFFF2F5FF) }
    val TextDim get() = when { light -> Color(0xFF4B5675); night -> Color(0xFF8E98B8); else -> Color(0xFFA5B0D0) }
    val TextFaint get() = if (light) Color(0xFF7D879F) else Color(0xFF6E7AA0)
    /** Text and icons on top of the accent colour. */
    val OnAccent = Color(0xFF051A16)

    val Accent get() = Brush.linearGradient(listOf(Teal, TealDeep))
    val FlyoverBrush = Brush.linearGradient(listOf(Color(0xFFFFB020), AmberDeep))
    val BelowBrush = Brush.linearGradient(listOf(Color(0xFFFF5C8A), Color(0xFFB04BFF)))
    val SheetBrush get() = if (light) Brush.verticalGradient(listOf(Color(0xF7FFFFFF), Color(0xFAF3F5FA)))
        else Brush.verticalGradient(listOf(Color(0xF2111A3A), Color(0xFA080D20)))
    /** Border of glass panels. */
    val Edge get() = if (light) Brush.verticalGradient(listOf(Color(0x1A101828), Color(0x0D101828)))
        else Brush.verticalGradient(listOf(Color(0x40FFFFFF), Color(0x0FFFFFFF)))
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
