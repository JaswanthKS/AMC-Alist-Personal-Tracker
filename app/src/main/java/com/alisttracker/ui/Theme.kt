package com.alisttracker.ui

import android.content.Context
import android.os.Build
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance

/** The two looks: Black is a true-black page for OLED screens, Light is bright. */
enum class Mode { Light, Black }

/**
 * The look to open with, from what is saved on the phone. Before 1.7.0 there were also Dark and Sky: a phone on one
 * of the bright skies moves to Light, and everything else (a new install too) to Black.
 */
internal fun savedMode(theme: String?, sky: String?): Mode = when (theme) {
    "Light" -> Mode.Light
    "Sky" -> if (sky in setOf("SUNRISE", "CLOUD_LINE", "CRUISING")) Mode.Light else Mode.Black
    else -> Mode.Black
}

/**
 * Material 3 colour roles for one look: the page, its cards, text, and the accent fills
 * (primary for chosen things, containers for headline cards and tonal buttons).
 */
internal class Tones(
    val surface: Color, val containerLow: Color, val container: Color, val containerHigh: Color, val containerHighest: Color,
    val onSurface: Color, val onSurfaceVariant: Color, val outline: Color, val outlineVariant: Color,
    val primary: Color, val onPrimary: Color, val primaryContainer: Color, val onPrimaryContainer: Color,
    val secondaryContainer: Color, val onSecondaryContainer: Color,
    val tertiary: Color, val tertiaryContainer: Color, val onTertiaryContainer: Color,
)

/** Black look: a true-black page with neutral greys and marquee amber, so posters carry the colour. */
private val CinemaBlack = Tones(
    surface = Color.Black, containerLow = Color(0xFF101013), container = Color(0xFF151519),
    containerHigh = Color(0xFF1F1F24), containerHighest = Color(0xFF2A2A31),
    onSurface = Color(0xFFF4F1EA), onSurfaceVariant = Color(0xFFB9B6C0), outline = Color(0xFF8A8791), outlineVariant = Color(0xFF3E3E47),
    primary = Color(0xFFFFC247), onPrimary = Color(0xFF1D1403), primaryContainer = Color(0xFFFFC247), onPrimaryContainer = Color(0xFF1D1403),
    secondaryContainer = Color(0xFF33333C), onSecondaryContainer = Color(0xFFF4F1EA),
    tertiary = Color(0xFFFFC247), tertiaryContainer = Color(0xFF3D2F0C), onTertiaryContainer = Color(0xFFFFE0A0),
)

/** Light look: the same amber on warm white, deepened where it is used for text. */
private val CinemaLight = Tones(
    surface = Color(0xFFFFFBF5), containerLow = Color(0xFFF8F3EA), container = Color(0xFFF2EDE3),
    containerHigh = Color(0xFFEBE5DA), containerHighest = Color(0xFFE3DDD1),
    onSurface = Color(0xFF1E1B16), onSurfaceVariant = Color(0xFF5A5548), outline = Color(0xFF7D776A), outlineVariant = Color(0xFFCBC3B2),
    primary = Color(0xFF7A5200), onPrimary = Color.White, primaryContainer = Color(0xFFFFC247), onPrimaryContainer = Color(0xFF1D1403),
    secondaryContainer = Color(0xFFEDE3CF), onSecondaryContainer = Color(0xFF2A2210),
    tertiary = Color(0xFF7A5200), tertiaryContainer = Color(0xFFFFE3AE), onTertiaryContainer = Color(0xFF2A1D00),
)

private fun tonesOf(c: ColorScheme) = Tones(
    surface = c.surface, containerLow = c.surfaceContainerLow, container = c.surfaceContainer,
    containerHigh = c.surfaceContainerHigh, containerHighest = c.surfaceContainerHighest,
    onSurface = c.onSurface, onSurfaceVariant = c.onSurfaceVariant, outline = c.outline, outlineVariant = c.outlineVariant,
    primary = c.primary, onPrimary = c.onPrimary, primaryContainer = c.primaryContainer, onPrimaryContainer = c.onPrimaryContainer,
    secondaryContainer = c.secondaryContainer, onSecondaryContainer = c.onSecondaryContainer,
    tertiary = c.tertiary, tertiaryContainer = c.tertiaryContainer, onTertiaryContainer = c.onTertiaryContainer,
)

/** The wallpaper's dark tones moved onto a true-black page. */
private fun Tones.onBlack() = Tones(
    surface = Color.Black, containerLow = lerp(Color.Black, containerLow, 0.6f), container = containerLow,
    containerHigh = container, containerHighest = containerHigh,
    onSurface = onSurface, onSurfaceVariant = onSurfaceVariant, outline = outline, outlineVariant = outlineVariant,
    primary = primary, onPrimary = onPrimary, primaryContainer = primaryContainer, onPrimaryContainer = onPrimaryContainer,
    secondaryContainer = secondaryContainer, onSecondaryContainer = onSecondaryContainer,
    tertiary = tertiary, tertiaryContainer = tertiaryContainer, onTertiaryContainer = onTertiaryContainer,
)

/**
 * The current look. The colors below are read from here, so every screen that uses them
 * (Bg, Surface1, Ink, Gold and so on) redraws by itself when the look changes.
 */
object Pal {
    var mode by mutableStateOf(Mode.Black)
        private set
    /** Material You: take the colours from the phone's wallpaper (Android 12 and later). */
    var wallpaper by mutableStateOf(false)
        private set
    private var wallLight: Tones? = null
    private var wallBlack: Tones? = null

    val light: Boolean get() = mode == Mode.Light

    /** The phone can give wallpaper colours (Android 12 and later). */
    val wallpaperAvailable: Boolean get() = wallBlack != null
    /** Wallpaper colours are switched on. */
    val usingWallpaper: Boolean get() = wallpaper && wallBlack != null

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun load(ctx: Context) {
        val p = prefs(ctx)
        mode = savedMode(p.getString("theme", null), p.getString("sky", null))
        wallpaper = p.getBoolean("wallpaper", false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            wallLight = tonesOf(dynamicLightColorScheme(ctx))
            wallBlack = tonesOf(dynamicDarkColorScheme(ctx)).onBlack()
        }
    }

    fun setMode(ctx: Context, m: Mode) { mode = m; prefs(ctx).edit().putString("theme", m.name).apply() }
    fun setWallpaper(ctx: Context, on: Boolean) { wallpaper = on; prefs(ctx).edit().putBoolean("wallpaper", on).apply() }

    /** The colour roles of the current look. */
    internal val tones: Tones get() = when (mode) {
        Mode.Light -> wallLight?.takeIf { usingWallpaper } ?: CinemaLight
        Mode.Black -> wallBlack?.takeIf { usingWallpaper } ?: CinemaBlack
    }

    /** Year card and share images are always drawn dark with white text, whatever the look. */
    val yearCard: List<Color> get() = when (mode) {
        Mode.Black -> listOf(Color(0xFF1A1714), Color(0xFF08080A))
        Mode.Light -> listOf(Color(0xFF7A5200), Color(0xFF2A1D00))
    }

    /** The colour of a shared ticket: the wallpaper's accent, deep enough for white text on it, or the app's cinema red. */
    val ticket: Color get() = when {
        !usingWallpaper -> Color(0xFFC21F3A)
        tones.primary.luminance() > 0.12f -> lerp(tones.primary, Color.Black, 0.5f)
        else -> tones.primary
    }
}

/** Shorthand for the current look's Material colour roles. */
internal val T: Tones get() = Pal.tones

// Everyday colours. They read the Material roles in [T], which follow the wallpaper when that is switched on.
internal val Bg: Color get() = T.surface
internal val Surface1: Color get() = T.container
internal val Surface2: Color get() = T.containerHigh
/** Thin outline for cards, instead of heavy color. */
internal val Hair: Color get() = T.outlineVariant
internal val Muted: Color get() = T.onSurfaceVariant
/** Main text color. */
internal val Ink: Color get() = T.onSurface
/** Softer text color for second lines. */
internal val InkSoft: Color get() = lerp(T.onSurface, T.onSurfaceVariant, 0.5f)

// Accent colors. The Light ones are deep enough to be read as small text on a light card (4.5:1 or better).
internal val Gold: Color get() = when {
    Pal.usingWallpaper -> T.tertiary
    Pal.light -> Color(0xFF8A5E00)
    else -> Color(0xFFFFC247)
}
internal val Teal: Color get() = if (Pal.light) Color(0xFF0F6E66) else Color(0xFF2EC4B6)
internal val Purple: Color get() = if (Pal.light) Color(0xFF6B4BDB) else Color(0xFF9B7BFF)
internal val Blue: Color get() = if (Pal.light) Color(0xFF1F659E) else Color(0xFF4D9DE0)
internal val Orange: Color get() = if (Pal.light) Color(0xFFA84508) else BrightOrange
internal val Green: Color get() = if (Pal.light) Color(0xFF16733F) else Color(0xFF3DDC84)
internal val Red: Color get() = if (Pal.light) Color(0xFFC01F35) else BrightRed
/** The same in both looks, for things that are always drawn on a dark background (sign-in, shared tickets). */
internal val BrightRed = Color(0xFFFF3B4E)
internal val BrightOrange = Color(0xFFFF8A3D)
/** Text on a filled accent colour, such as a chosen year chip. */
internal val onAccent: Color get() = if (Pal.light) Color.White else Color.Black
