package com.alisttracker.ui

import android.content.Context
import android.os.Build
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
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

/** Dark look: neutral greys with marquee amber, so posters carry the colour. */
private val CinemaDark = Tones(
    surface = Color(0xFF121214), containerLow = Color(0xFF1A1A1D), container = Color(0xFF1E1E22),
    containerHigh = Color(0xFF26262B), containerHighest = Color(0xFF313138),
    onSurface = Color(0xFFF4F1EA), onSurfaceVariant = Color(0xFFB9B6C0), outline = Color(0xFF8A8791), outlineVariant = Color(0xFF44444D),
    primary = Color(0xFFFFC247), onPrimary = Color(0xFF1D1403), primaryContainer = Color(0xFFFFC247), onPrimaryContainer = Color(0xFF1D1403),
    secondaryContainer = Color(0xFF33333C), onSecondaryContainer = Color(0xFFF4F1EA),
    tertiary = Color(0xFFFFC247), tertiaryContainer = Color(0xFF3D2F0C), onTertiaryContainer = Color(0xFFFFE0A0),
)

/** Black look: the dark tones on a true-black page. */
private val CinemaBlack = Tones(
    surface = Color.Black, containerLow = Color(0xFF101013), container = Color(0xFF151519),
    containerHigh = Color(0xFF1F1F24), containerHighest = Color(0xFF2A2A31),
    onSurface = CinemaDark.onSurface, onSurfaceVariant = CinemaDark.onSurfaceVariant, outline = CinemaDark.outline, outlineVariant = Color(0xFF3E3E47),
    primary = CinemaDark.primary, onPrimary = CinemaDark.onPrimary, primaryContainer = CinemaDark.primaryContainer, onPrimaryContainer = CinemaDark.onPrimaryContainer,
    secondaryContainer = CinemaDark.secondaryContainer, onSecondaryContainer = CinemaDark.onSecondaryContainer,
    tertiary = CinemaDark.tertiary, tertiaryContainer = CinemaDark.tertiaryContainer, onTertiaryContainer = CinemaDark.onTertiaryContainer,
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

/** The wallpaper's dark tones moved onto a true-black page, for the Black look. */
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
    var mode by mutableStateOf(Mode.Dark)
        private set
    var sky by mutableStateOf(Sky.STRATOSPHERE)
        private set
    /** Material You: take the colours from the phone's wallpaper (Android 12 and later; not on Sky). */
    var wallpaper by mutableStateOf(false)
        private set
    private var wallLight: Tones? = null
    private var wallDark: Tones? = null

    /** Light skies (sunrise, cloud line, cruising) read like the Light look: dark text on bright cards. */
    private val lightSky: Boolean get() = mode == Mode.Sky && !sky.dark
    val light: Boolean get() = mode == Mode.Light || lightSky

    /** The phone can give wallpaper colours (Android 12 and later). */
    val wallpaperAvailable: Boolean get() = wallDark != null
    /** Wallpaper colours are switched on and apply to the current look. */
    val usingWallpaper: Boolean get() = wallpaper && mode != Mode.Sky && wallDark != null

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun load(ctx: Context) {
        val p = prefs(ctx)
        sky = Sky.entries.firstOrNull { it.name == p.getString("sky", null) } ?: Sky.STRATOSPHERE
        mode = runCatching { Mode.valueOf(p.getString("theme", "") ?: "") }.getOrDefault(Mode.Dark)
        wallpaper = p.getBoolean("wallpaper", false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            wallLight = tonesOf(dynamicLightColorScheme(ctx))
            wallDark = tonesOf(dynamicDarkColorScheme(ctx))
        }
    }

    fun setMode(ctx: Context, m: Mode) { mode = m; prefs(ctx).edit().putString("theme", m.name).apply() }
    fun setSky(ctx: Context, k: Sky) { sky = k; prefs(ctx).edit().putString("sky", k.name).apply() }
    fun setWallpaper(ctx: Context, on: Boolean) { wallpaper = on; prefs(ctx).edit().putBoolean("wallpaper", on).apply() }

    /** The colour roles of the current look. */
    internal val tones: Tones get() {
        val wl = wallLight
        val wd = wallDark
        return when {
            mode == Mode.Sky -> skyTones()
            usingWallpaper && mode == Mode.Light && wl != null -> wl
            usingWallpaper && mode == Mode.Black && wd != null -> wd.onBlack()
            usingWallpaper && wd != null -> wd
            mode == Mode.Light -> CinemaLight
            mode == Mode.Black -> CinemaBlack
            else -> CinemaDark
        }
    }

    /** On a sky, the accent is the sky's own colour and cards are frosted. */
    private fun skyTones(): Tones {
        val card = cardOf(Mode.Sky)
        val acc = sky.accent
        val onAcc = if (acc.luminance() > 0.45f) Color(0xFF14141F) else Color.White
        return Tones(
            surface = Bg, containerLow = lerp(card, Bg, 0.4f), container = card, containerHigh = Surface2,
            containerHighest = lerp(Surface2, if (sky.dark) Color.White else Color.Black, 0.06f),
            onSurface = Ink, onSurfaceVariant = Muted, outline = Muted, outlineVariant = Hair,
            primary = acc, onPrimary = onAcc, primaryContainer = lerp(card, acc, 0.34f), onPrimaryContainer = Ink,
            secondaryContainer = lerp(card, acc, 0.18f), onSecondaryContainer = Ink,
            tertiary = acc, tertiaryContainer = lerp(card, acc, 0.24f), onTertiaryContainer = Ink,
        )
    }

    /** Page background, top to bottom: a sky's gradient, otherwise one flat Material surface. */
    val gradient: List<Color> get() = if (mode == Mode.Sky) sky.stops else listOf(Bg, Bg)

    /** Rewind follows the look: the same page colors as every other tab. */
    val rewind: List<Color> get() = gradient.let { listOf(it.first(), it.last()) }

    /** Year card and share images are always drawn dark with white text, whatever the look. */
    val yearCard: List<Color> get() = when (mode) {
        Mode.Sky -> if (sky.dark) listOf(sky.stops.first(), sky.stops.last())
            else listOf(lerp(sky.accent, Color.Black, 0.10f), lerp(sky.accent, Color.Black, 0.55f))
        Mode.Dark -> listOf(Color(0xFF2A2420), Color(0xFF121214))
        Mode.Black -> listOf(Color(0xFF1A1714), Color(0xFF08080A))
        Mode.Light -> listOf(Color(0xFF7A5200), Color(0xFF2A1D00))
    }

    /**
     * The colour of a shared ticket: the wallpaper's or the sky's accent, deep enough for white text on it.
     * Without either it is the app's cinema red.
     */
    val ticket: Color get() = when {
        mode != Mode.Sky && !usingWallpaper -> Color(0xFFC21F3A)
        tones.primary.luminance() > 0.12f -> lerp(tones.primary, Color.Black, 0.5f)
        else -> tones.primary
    }

    /** A look's page colours, for the previews in Settings (without wallpaper colours). */
    fun backgroundOf(m: Mode): List<Color> = when (m) {
        Mode.Dark -> listOf(CinemaDark.surface, CinemaDark.surface)
        Mode.Black -> listOf(Color.Black, Color.Black)
        Mode.Light -> listOf(CinemaLight.surface, CinemaLight.surface)
        Mode.Sky -> sky.stops
    }

    /** A look's card colour, for the previews in Settings (without wallpaper colours). */
    fun cardOf(m: Mode): Color = when (m) {
        Mode.Black -> CinemaBlack.container
        Mode.Light -> CinemaLight.container
        Mode.Sky -> if (sky.dark) lerp(sky.stops.last(), Color.White, 0.10f) else Color.White
        Mode.Dark -> CinemaDark.container
    }
}

/** Shorthand for the current look's Material colour roles. */
internal val T: Tones get() = Pal.tones

// Everyday colours. A sky keeps its own frosted cards and text; every other look reads the
// Material roles in [T], which follow the wallpaper when that is switched on.
private val onSky: Boolean get() = Pal.mode == Mode.Sky

internal val Bg: Color get() =
    if (onSky) (if (Pal.sky.dark) Pal.sky.stops.last() else Pal.sky.stops[1]) else T.surface
internal val Surface1: Color get() = if (onSky) Pal.cardOf(Mode.Sky) else T.container
internal val Surface2: Color get() = when {
    onSky && Pal.sky.dark -> lerp(Pal.cardOf(Mode.Sky), Color.White, 0.09f)
    onSky -> lerp(Color.White, Pal.sky.stops[1], 0.28f)
    else -> T.containerHigh
}
/** Thin outline for cards, instead of heavy color. */
internal val Hair: Color get() = when {
    onSky && Pal.sky.dark -> Color.White.copy(alpha = 0.16f)
    onSky -> Color.Black.copy(alpha = 0.10f)
    else -> T.outlineVariant
}
internal val Muted: Color get() = when {
    onSky && Pal.light -> Color(0xFF4A5170)
    onSky -> lerp(Color.White, Bg, 0.22f)
    else -> T.onSurfaceVariant
}
/** Main text color. */
internal val Ink: Color get() = when {
    onSky && Pal.light -> Color(0xFF0F1B3D)
    onSky -> Color.White
    else -> T.onSurface
}
/** Softer text color for second lines. */
internal val InkSoft: Color get() = when {
    onSky && Pal.light -> Color(0xFF2A3558)
    onSky -> Color(0xFFD7D8E6)
    else -> lerp(T.onSurface, T.onSurfaceVariant, 0.5f)
}

// Accent colors: a little deeper on the light look so they stay readable on white.
internal val Gold: Color get() = when {
    Pal.mode == Mode.Sky -> Pal.sky.accent
    Pal.usingWallpaper -> T.tertiary
    Pal.light -> Color(0xFF8A5E00)
    else -> Color(0xFFFFC247)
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
