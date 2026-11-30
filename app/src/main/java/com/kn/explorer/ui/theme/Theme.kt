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
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import android.content.ContextWrapper
import android.graphics.drawable.ColorDrawable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import com.kn.explorer.data.ThemePrefs
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object KnColors {
    private val light: Boolean get() = ThemePrefs.isLight
    private val amoled: Boolean get() = ThemePrefs.isAmoled

    // Flat, translucent surfaces: tinted washes over the background, hairline borders, no shadows.
    // Every value follows the chosen mode (dark / AMOLED / light), so a change applies instantly.
    val Background: Color get() = if (light) Color(0xFFF3F6F7) else if (amoled) Color(0xFF000000) else Color(0xFF0D1315)
    val TopBar: Color get() = Background
    val Card: Color get() = if (light) Color(0x0D000000) else Color(0x0DFFFFFF)
    val CardHigh: Color get() = if (light) Color(0x14000000) else Color(0x17FFFFFF)
    val Border: Color get() = if (light) Color(0x1A000000) else Color(0x14FFFFFF)
    val Divider: Color get() = if (light) Color(0x14000000) else Color(0x0FFFFFFF)
    val Track: Color get() = if (light) Color(0x1F000000) else Color(0x1FFFFFFF)

    // Opaque versions for anything that floats above content (dialogs, menus, sheets, bars)
    val Sheet: Color get() = if (light) Color(0xFFFFFFFF) else if (amoled) Color(0xFF0B0F10) else Color(0xFF172023)
    val SheetHigh: Color get() = if (light) Color(0xFFEDF2F3) else if (amoled) Color(0xFF131A1C) else Color(0xFF1D292C)
    val Overlay: Color get() = if (light) Color(0xF2FFFFFF) else if (amoled) Color(0xF00B0F10) else Color(0xF0172023)

    // Accent (named Turquoise for history; it follows the accent chosen in Settings)
    val Turquoise: Color get() = ThemePrefs.ACCENTS[ThemePrefs.accentState.intValue].let { if (light) it.light else it.dark }
    val TurquoiseDim: Color get() = Turquoise.copy(alpha = if (light) 0.14f else 0.14f)
    val TurquoiseBorder: Color get() = Turquoise.copy(alpha = 0.45f)

    // Text
    val Text: Color get() = if (light) Color(0xFF13201F) else Color(0xFFE6EEEE)
    val Muted: Color get() = if (light) Color(0xFF5E6E70) else Color(0xFF8A9A9C)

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

private fun knColorScheme(light: Boolean): ColorScheme {
    val base = if (light) lightColorScheme() else darkColorScheme()
    return base.copy(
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
}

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
fun KnExplorerTheme(lightSystemIcons: Boolean = true, content: @Composable () -> Unit) {
    val sysDark = isSystemInDarkTheme()
    if (ThemePrefs.systemDark.value != sysDark) ThemePrefs.systemDark.value = sysDark
    val light = ThemePrefs.isLight
    // Re-read on every change of mode / accent
    val scheme = knColorScheme(light)
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val activity = generateSequence(view.context) { (it as? ContextWrapper)?.baseContext }
                .filterIsInstance<ComponentActivity>().firstOrNull()
            if (activity != null) {
                val style = if (light && lightSystemIcons) SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                else SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                activity.enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                activity.window.setBackgroundDrawable(ColorDrawable(KnColors.Background.toArgb()))
            }
        }
    }
    MaterialTheme(
        colorScheme = scheme, typography = KnTypography,
        shapes = androidx.compose.material3.Shapes(
            extraSmall = RoundedCornerShape(8.dp), small = RoundedCornerShape(12.dp), medium = RoundedCornerShape(16.dp),
            large = RoundedCornerShape(22.dp), extraLarge = RoundedCornerShape(28.dp),
        ),
        content = content,
    )
}
