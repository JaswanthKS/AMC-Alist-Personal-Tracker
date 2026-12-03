package com.alisttracker.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

/** The four looks: Dark and Black are solid, Light is bright, Sky uses one of the gradient presets. */
enum class Mode { Dark, Black, Light, Sky }

/**
 * The current look. The colors below are read from here, so every screen that uses them
 * (Bg, Surface1, Ink, Gold and so on) redraws by itself when the look changes.
 */
object Pal {
    var mode by mutableStateOf(Mode.Dark)
        private set
    var sky by mutableIntStateOf(0)
        private set

    val light: Boolean get() = mode == Mode.Light

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun load(ctx: Context) {
        val p = prefs(ctx)
        sky = p.getInt("gradient", 0).coerceIn(0, GradientPresets.lastIndex)
        // People who picked a gradient before themes existed keep their sky.
        mode = runCatching { Mode.valueOf(p.getString("theme", "") ?: "") }
            .getOrElse { if (p.contains("gradient")) Mode.Sky else Mode.Dark }
    }

    fun setMode(ctx: Context, m: Mode) { mode = m; prefs(ctx).edit().putString("theme", m.name).apply() }
    fun setSky(ctx: Context, i: Int) { sky = i.coerceIn(0, GradientPresets.lastIndex); prefs(ctx).edit().putInt("gradient", sky).apply() }

    /** Page background, top to bottom. */
    val gradient: List<Color> get() = backgroundOf(mode)

    /** Colors for the Rewind tab, which is always a colorful page with white text. */
    val rewind: List<Color> get() = when (mode) {
        Mode.Sky -> GradientPresets[sky].colors.take(2)
        Mode.Dark -> listOf(Color(0xFF2B2F4A), Color(0xFF14172A))
        Mode.Black -> listOf(Color(0xFF1A1A22), Color(0xFF08080C))
        Mode.Light -> listOf(Color(0xFF1E78C2), Color(0xFF0B2F52))
    }

    fun backgroundOf(m: Mode): List<Color> = when (m) {
        Mode.Dark -> listOf(Color(0xFF161622), Color(0xFF0B0B12))
        Mode.Black -> listOf(Color.Black, Color.Black)
        Mode.Light -> listOf(Color.White, Color(0xFFF3F3F8))
        Mode.Sky -> GradientPresets[sky].colors
    }

    fun cardOf(m: Mode): Color = when (m) {
        Mode.Black -> Color(0xFF0E0E12)
        Mode.Light -> Color.White
        else -> Color(0xFF14141F)
    }
}

internal val Bg: Color get() = when (Pal.mode) {
    Mode.Dark -> Color(0xFF0B0B12)
    Mode.Black -> Color.Black
    Mode.Light -> Color(0xFFF3F3F8)
    Mode.Sky -> GradientPresets[Pal.sky].colors.last()
}
internal val Surface1: Color get() = Pal.cardOf(Pal.mode)
internal val Surface2: Color get() = when (Pal.mode) {
    Mode.Black -> Color(0xFF1A1A20)
    Mode.Light -> Color(0xFFE9E9F1)
    else -> Color(0xFF1E1E2D)
}
/** Thin outline for cards, instead of heavy color. */
internal val Hair: Color get() = when (Pal.mode) {
    Mode.Black -> Color(0xFF26262E)
    Mode.Light -> Color(0xFFDADAE5)
    else -> Color(0xFF2A2A3C)
}
internal val Muted: Color get() = if (Pal.light) Color(0xFF5F6177) else Color(0xFF8B8DA0)
/** Main text color. */
internal val Ink: Color get() = if (Pal.light) Color(0xFF14141F) else Color.White
/** Softer text color for second lines. */
internal val InkSoft: Color get() = if (Pal.light) Color(0xFF3A3B4D) else Color(0xFFD7D8E6)

// Accent colors: a little deeper on the light look so they stay readable on white.
internal val Gold: Color get() = if (Pal.light) Color(0xFFA87512) else Color(0xFFE6B85C)
internal val Teal: Color get() = if (Pal.light) Color(0xFF17948A) else Color(0xFF2EC4B6)
internal val Purple: Color get() = if (Pal.light) Color(0xFF6B4BDB) else Color(0xFF9B7BFF)
internal val Blue: Color get() = if (Pal.light) Color(0xFF2F7FC0) else Color(0xFF4D9DE0)
internal val Orange: Color get() = if (Pal.light) Color(0xFFD9651A) else Color(0xFFFF8A3D)
internal val Green: Color get() = if (Pal.light) Color(0xFF1E9E5A) else Color(0xFF3DDC84)
