package com.kn.explorer.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object KnColors {
    // Surfaces
    val Background = Color(0xFF131C1E)
    val TopBar = Color(0xFF0F1719)
    val Card = Color(0xFF182325)
    val CardHigh = Color(0xFF1E2B2E)
    val Border = Color(0xFF2B3B3E)
    val Divider = Color(0xFF223033)
    val Track = Color(0xFF263437)

    // Brand
    val Turquoise = Color(0xFF40E0D0)
    val TurquoiseDim = Color(0xFF173A3B)
    val TurquoiseBorder = Color(0xFF2E8C84)

    // Text
    val Text = Color(0xFFE6EEEE)
    val Muted = Color(0xFF8A9A9C)

    // Category / file-type colors
    val Blue = Color(0xFF4FA3E0)
    val Purple = Color(0xFFA070E6)
    val Indigo = Color(0xFF7D88EA)
    val Green = Color(0xFF5CC87A)
    val Amber = Color(0xFFE5A93C)
    val Lime = Color(0xFF8CC456)
    val Red = Color(0xFFE5534B)

    // Storage bar segments
    val SegApps = Color(0xFF2EC4B6)
    val SegMedia = Color(0xFF4AA8E8)
    val SegDocs = Color(0xFFA66BE0)
    val SegOther = Color(0xFFE8A838)

    // Kept for older screens
    val Pdf = Red
    val Archive = Amber
    val Apk = Lime
    val Danger = Color(0xFFEF6B63)
}

/** Translucent square behind a colored icon. */
fun Color.tint(): Color = copy(alpha = 0.18f)

/** Bordered card used across the app (matches the design). */
fun Modifier.knCard(selected: Boolean = false, radius: Dp = 16.dp, color: Color = KnColors.Card): Modifier =
    this
        .clip(RoundedCornerShape(radius))
        .background(if (selected) KnColors.TurquoiseDim else color)
        .border(1.dp, if (selected) KnColors.TurquoiseBorder else KnColors.Border, RoundedCornerShape(radius))

private val KnColorScheme = darkColorScheme(
    primary = KnColors.Turquoise,
    onPrimary = KnColors.Background,
    primaryContainer = KnColors.TurquoiseDim,
    onPrimaryContainer = KnColors.Turquoise,
    secondaryContainer = KnColors.TurquoiseDim,
    onSecondaryContainer = KnColors.Turquoise,
    background = KnColors.Background,
    onBackground = KnColors.Text,
    surface = KnColors.Background,
    onSurface = KnColors.Text,
    surfaceVariant = KnColors.Card,
    onSurfaceVariant = KnColors.Muted,
    surfaceContainer = KnColors.Card,
    surfaceContainerHigh = KnColors.CardHigh,
    surfaceContainerHighest = KnColors.CardHigh,
    surfaceContainerLow = KnColors.Card,
    outline = KnColors.Divider,
    outlineVariant = KnColors.Divider,
    error = KnColors.Danger,
)

private val KnTypography = Typography(
    titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Medium),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Medium),
    bodyLarge = TextStyle(fontSize = 15.sp),
    bodyMedium = TextStyle(fontSize = 14.sp),
    bodySmall = TextStyle(fontSize = 12.sp),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 11.sp),
)

@Composable
fun KnExplorerTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = KnColorScheme, typography = KnTypography, content = content)
}
