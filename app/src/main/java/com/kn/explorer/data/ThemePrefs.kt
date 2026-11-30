package com.kn.explorer.data

import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color
import com.kn.explorer.data.remote.AppContext

/** One accent: its color on dark backgrounds and a deeper one that stays readable on light backgrounds. */
class Accent(val dark: Color, val light: Color)

/** Appearance: mode (0 dark, 1 AMOLED black, 2 light, 3 follow system, 4 glass, 5 black gradient) and accent color. Read from Compose, so changes apply instantly. */
object ThemePrefs {
    val ACCENTS = listOf(
        Accent(Color(0xFF40E0D0), Color(0xFF0E9C90)), // Turquoise (default)
        Accent(Color(0xFF4FA3E0), Color(0xFF1F6FB5)), // Blue
        Accent(Color(0xFFA070E6), Color(0xFF6D3FC0)), // Purple
        Accent(Color(0xFF5CC87A), Color(0xFF2E8B50)), // Green
        Accent(Color(0xFFE5A93C), Color(0xFFB07408)), // Amber
        Accent(Color(0xFFF06292), Color(0xFFC2185B)), // Pink
        Accent(Color(0xFFFF8A4C), Color(0xFFD4561A)), // Orange
    )

    const val GLASS = 4
    const val GRADIENT = 5
    val modeState = mutableIntStateOf(GLASS)
    val accentState = mutableIntStateOf(0)
    val systemDark = mutableStateOf(true)

    private fun p() = AppContext.app.getSharedPreferences("theme", 0)

    fun load() {
        modeState.intValue = p().getInt("mode", GLASS).coerceIn(0, 5)
        accentState.intValue = p().getInt("accent", 0).coerceIn(0, ACCENTS.size - 1)
    }

    fun setMode(m: Int) { modeState.intValue = m; p().edit().putInt("mode", m).apply() }
    fun setAccent(a: Int) { accentState.intValue = a; p().edit().putInt("accent", a).apply() }

    val isLight: Boolean get() = modeState.intValue == 2 || (modeState.intValue == 3 && !systemDark.value)
    val isAmoled: Boolean get() = modeState.intValue == 1
    val isGlass: Boolean get() = modeState.intValue == GLASS
    val isGradient: Boolean get() = modeState.intValue == GRADIENT
    /** Glass and black-gradient draw a backdrop, so screens stay transparent on top of it. */
    val hasBackdrop: Boolean get() = isGlass || isGradient
}
