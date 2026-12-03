package com.alisttracker.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.Modifier

/** The four looks: Dark and Black are solid, Light is bright, Sky uses one of the gradient presets. */
enum class Mode { Dark, Black, Light, Sky }

/**
 * The same skies as in Budget Tracker, from sunrise to the edge of light.
 * [stops] is the page gradient, top to bottom. [dark] skies use light text; the others use dark text.
 */
enum class Sky(val label: String, val altitude: String, val stars: Boolean, val dark: Boolean, val stops: List<Color>, val accent: Color) {
    SUNRISE("Sunrise", "0 m", false, false,
        listOf(Color(0xFFFEE2CE), Color(0xFFFDD2C7), Color(0xFFFCA3A4), Color(0xFFE78DA5)), Color(0xFFC2456A)),
    CLOUD_LINE("Cloud line", "2 km", false, false,
        listOf(Color(0xFFB7E3FB), Color(0xFFABE0FD), Color(0xFFB7CAFA), Color(0xFFE4C3EA)), Color(0xFF3C6FD8)),
    CRUISING("Cruising", "11 km", false, false,
        listOf(Color(0xFF64C5FC), Color(0xFF59BEFD), Color(0xFF4B9EF4), Color(0xFF3A86EB)), Color(0xFF0B3D91)),
    STRATOSPHERE("Stratosphere", "50 km", false, true,
        listOf(Color(0xFF6F96F0), Color(0xFF628DEC), Color(0xFF626ACE), Color(0xFF4854B7)), Color(0xFFFFB3D9)),
    KARMAN("Kármán line", "100 km", true, true,
        listOf(Color(0xFF21569E), Color(0xFF174A8D), Color(0xFF123E82), Color(0xFF0D306F)), Color(0xFF4DF0A8)),
    LOW_ORBIT("Low orbit", "400 km", true, true,
        listOf(Color(0xFF1C458E), Color(0xFF113B7D), Color(0xFF102C6A), Color(0xFF0E235E)), Color(0xFFFFB347)),
    PLEIADES("Pleiades", "444 ly", true, true,
        listOf(Color(0xFF443784), Color(0xFF322B71), Color(0xFF252266), Color(0xFF1C1B5A)), Color(0xFF9DB4FF)),
    ORION("Orion nebula", "1,344 ly", true, true,
        listOf(Color(0xFF5C3976), Color(0xFF4E2F6A), Color(0xFF2A1E56), Color(0xFF1D164D)), Color(0xFFF08AD0)),
    ANDROMEDA("Andromeda", "2.5 M ly", true, true,
        listOf(Color(0xFF283167), Color(0xFF19234F), Color(0xFF0A1845), Color(0xFF061242)), Color(0xFFFFC66E)),
    EDGE_OF_LIGHT("Edge of light", "13.8 B ly", true, true,
        listOf(Color(0xFF0D1D46), Color(0xFF051333), Color(0xFF02102F), Color(0xFF000B29)), Color(0xFFFF9E6B));
}

/**
 * The current look. The colors below are read from here, so every screen that uses them
 * (Bg, Surface1, Ink, Gold and so on) redraws by itself when the look changes.
 */
object Pal {
    var mode by mutableStateOf(Mode.Dark)
        private set
    var sky by mutableStateOf(Sky.STRATOSPHERE)
        private set

    /** Light skies (sunrise, cloud line, cruising) read like the Light look: dark text on bright cards. */
    private val lightSky: Boolean get() = mode == Mode.Sky && !sky.dark
    val light: Boolean get() = mode == Mode.Light || lightSky

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun load(ctx: Context) {
        val p = prefs(ctx)
        sky = Sky.entries.firstOrNull { it.name == p.getString("sky", null) } ?: Sky.STRATOSPHERE
        mode = runCatching { Mode.valueOf(p.getString("theme", "") ?: "") }.getOrDefault(Mode.Dark)
    }

    fun setMode(ctx: Context, m: Mode) { mode = m; prefs(ctx).edit().putString("theme", m.name).apply() }
    fun setSky(ctx: Context, k: Sky) { sky = k; prefs(ctx).edit().putString("sky", k.name).apply() }

    /** Page background, top to bottom. */
    val gradient: List<Color> get() = backgroundOf(mode)

    /** Rewind follows the look: the same page colors as every other tab. */
    val rewind: List<Color> get() = gradient.let { listOf(it.first(), it.last()) }

    /** Year card and share images are always drawn dark with white text, whatever the look. */
    val yearCard: List<Color> get() = when (mode) {
        Mode.Sky -> if (sky.dark) listOf(sky.stops.first(), sky.stops.last())
            else listOf(lerp(sky.accent, Color.Black, 0.10f), lerp(sky.accent, Color.Black, 0.55f))
        Mode.Dark -> listOf(Color(0xFF2B2F4A), Color(0xFF14172A))
        Mode.Black -> listOf(Color(0xFF1A1A22), Color(0xFF08080C))
        Mode.Light -> listOf(Color(0xFF1E78C2), Color(0xFF0B2F52))
    }

    fun backgroundOf(m: Mode): List<Color> = when (m) {
        Mode.Dark -> listOf(Color(0xFF2A2C3B), Color(0xFF1D1E2A))
        Mode.Black -> listOf(Color.Black, Color.Black)
        Mode.Light -> listOf(Color.White, Color(0xFFF3F3F8))
        Mode.Sky -> sky.stops
    }

    fun cardOf(m: Mode): Color = when (m) {
        Mode.Black -> Color(0xFF0E0E12)
        Mode.Light -> Color.White
        Mode.Sky -> if (sky.dark) lerp(sky.stops.last(), Color.White, 0.10f) else Color.White
        Mode.Dark -> Color(0xFF282A39)
    }
}

internal val Bg: Color get() = when (Pal.mode) {
    Mode.Dark -> Color(0xFF1D1E2A)
    Mode.Black -> Color.Black
    Mode.Light -> Color(0xFFF3F3F8)
    Mode.Sky -> if (Pal.sky.dark) Pal.sky.stops.last() else Pal.sky.stops[1]
}
internal val Surface1: Color get() = Pal.cardOf(Pal.mode)
internal val Surface2: Color get() = when (Pal.mode) {
    Mode.Black -> Color(0xFF1A1A20)
    Mode.Light -> Color(0xFFE9E9F1)
    Mode.Sky -> if (Pal.sky.dark) lerp(Surface1, Color.White, 0.09f) else lerp(Color.White, Pal.sky.stops[1], 0.28f)
    else -> Color(0xFF353849)
}
/** Thin outline for cards, instead of heavy color. */
internal val Hair: Color get() = when (Pal.mode) {
    Mode.Black -> Color(0xFF26262E)
    Mode.Light -> Color(0xFFDADAE5)
    Mode.Sky -> if (Pal.sky.dark) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.10f)
    else -> Color(0xFF3E4154)
}
internal val Muted: Color get() = when {
    Pal.mode == Mode.Sky && Pal.light -> Color(0xFF4A5170)
    Pal.mode == Mode.Sky -> lerp(Color.White, Bg, 0.22f)
    Pal.light -> Color(0xFF5F6177)
    else -> Color(0xFF9B9EB3)
}
/** Main text color. */
internal val Ink: Color get() = when {
    Pal.mode == Mode.Sky && Pal.light -> Color(0xFF0F1B3D)
    Pal.light -> Color(0xFF14141F)
    else -> Color.White
}
/** Softer text color for second lines. */
internal val InkSoft: Color get() = when {
    Pal.mode == Mode.Sky && Pal.light -> Color(0xFF2A3558)
    Pal.light -> Color(0xFF3A3B4D)
    else -> Color(0xFFD7D8E6)
}

// Accent colors: a little deeper on the light look so they stay readable on white.
internal val Gold: Color get() = when {
    Pal.mode == Mode.Sky -> Pal.sky.accent
    Pal.light -> Color(0xFFA87512)
    else -> Color(0xFFE6B85C)
}
internal val Teal: Color get() = if (Pal.light) Color(0xFF17948A) else Color(0xFF2EC4B6)
internal val Purple: Color get() = if (Pal.light) Color(0xFF6B4BDB) else Color(0xFF9B7BFF)
internal val Blue: Color get() = if (Pal.light) Color(0xFF2F7FC0) else Color(0xFF4D9DE0)
internal val Orange: Color get() = if (Pal.light) Color(0xFFD9651A) else Color(0xFFFF8A3D)
internal val Green: Color get() = if (Pal.light) Color(0xFF1E9E5A) else Color(0xFF3DDC84)

/** The page behind every tab: the current gradient, plus faint stars on the night skies. */
internal fun Modifier.appBackdrop(): Modifier = drawWithCache {
    val brush = Brush.verticalGradient(Pal.gradient)
    val showStars = Pal.mode == Mode.Sky && Pal.sky.stars
    val stars = if (!showStars) emptyList() else {
        val rnd = java.util.Random(7L)
        List(48) {
            val x = rnd.nextFloat() * size.width
            val y = rnd.nextFloat() * size.height
            val r = (0.6f + rnd.nextFloat() * 1.4f) * density
            Triple(Offset(x, y), r, 0.25f + rnd.nextFloat() * 0.55f)
        }
    }
    onDrawBehind {
        drawRect(brush)
        stars.forEach { (c, r, a) -> drawCircle(Color.White.copy(alpha = a), r, c) }
    }
}
