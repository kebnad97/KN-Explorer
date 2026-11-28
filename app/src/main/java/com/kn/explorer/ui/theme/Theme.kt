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
    // Flat, translucent surfaces: white washes over a deep background, hairline borders, no shadows
    val Background = Color(0xFF0D1315)
    val TopBar = Color(0xFF0D1315)
    val Card = Color(0x0DFFFFFF)
    val CardHigh = Color(0x17FFFFFF)
    val Border = Color(0x14FFFFFF)
    val Divider = Color(0x0FFFFFFF)
    val Track = Color(0x1FFFFFFF)

    // Opaque versions for anything that floats above content (dialogs, menus, sheets, bars)
    val Sheet = Color(0xFF172023)
    val SheetHigh = Color(0xFF1D292C)
    val Overlay = Color(0xF0172023)

    // Brand
    val Turquoise = Color(0xFF40E0D0)
    val TurquoiseDim = Color(0x2440E0D0)
    val TurquoiseBorder = Color(0x7340E0D0)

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
fun Modifier.knCard(selected: Boolean = false, radius: Dp = 18.dp, color: Color = KnColors.Card): Modifier =
    this
        .clip(RoundedCornerShape(radius))
        .background(if (selected) KnColors.TurquoiseDim else color)
        .border(0.75.dp, if (selected) KnColors.TurquoiseBorder else KnColors.Border, RoundedCornerShape(radius))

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
    surfaceContainer = KnColors.Sheet,
    surfaceContainerHigh = KnColors.SheetHigh,
    surfaceContainerHighest = KnColors.SheetHigh,
    surfaceContainerLow = KnColors.Sheet,
    surfaceTint = Color.Transparent,
    outline = KnColors.Divider,
    outlineVariant = KnColors.Divider,
    error = KnColors.Danger,
)

private val KnTypography = Typography(
    headlineMedium = TextStyle(fontSize = 26.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.3).sp),
    titleLarge = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.3).sp),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.1).sp),
    titleSmall = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 15.sp),
    bodyMedium = TextStyle(fontSize = 14.sp),
    bodySmall = TextStyle(fontSize = 12.sp, letterSpacing = 0.1.sp),
    labelLarge = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.2.sp),
    labelSmall = TextStyle(fontSize = 11.sp, letterSpacing = 0.2.sp),
)

@Composable
fun KnExplorerTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = KnColorScheme, typography = KnTypography,
        shapes = androidx.compose.material3.Shapes(
            extraSmall = RoundedCornerShape(8.dp), small = RoundedCornerShape(12.dp), medium = RoundedCornerShape(16.dp),
            large = RoundedCornerShape(22.dp), extraLarge = RoundedCornerShape(28.dp),
        ),
        content = content,
    )
}
