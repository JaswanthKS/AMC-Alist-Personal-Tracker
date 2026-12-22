package com.alisttracker.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

// Material 3 Expressive pieces: playful shapes, wavy progress, connected button groups,
// tonal headline cards and segmented lists. Colours come from [T], the current look's roles.

/** Big, bold page title. */
@Composable
fun PageTitle(text: String, modifier: Modifier = Modifier, color: Color = Ink) {
    Text(
        text, modifier, fontFamily = Display, fontSize = 42.sp, lineHeight = 44.sp, fontWeight = FontWeight.Black, color = color,
        maxLines = 1, overflow = TextOverflow.Ellipsis,
    )
}

/**
 * A round shape whose edge rises and falls [lobes] times: few deep lobes make a clover,
 * many shallow ones a scalloped "cookie" or a sunny badge.
 */
private fun wavyCircle(lobes: Int, depth: Float, turn: Float = 0f): Shape = GenericShape { size, _ ->
    val cx = size.width / 2f
    val cy = size.height / 2f
    val r = min(cx, cy)
    val base = r * (1f - depth)
    val steps = 96
    for (i in 0..steps) {
        val t = (2 * PI * i / steps).toFloat()
        val rr = base + r * depth * cos(lobes * (t + turn))
        val x = cx + rr * cos(t)
        val y = cy + rr * sin(t)
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

val CookieShape: Shape = wavyCircle(9, 0.07f)
val CloverShape: Shape = wavyCircle(4, 0.14f, (PI / 4).toFloat())
val SunnyShape: Shape = wavyCircle(12, 0.05f)
val SquircleShape: Shape = RoundedCornerShape(34)

/** Corners for one row of a segmented list: round at the ends of the group, small in between. */
fun segmentShape(index: Int, count: Int, big: Dp = 24.dp, small: Dp = 6.dp): Shape = when {
    count <= 1 -> RoundedCornerShape(big)
    index == 0 -> RoundedCornerShape(big, big, small, small)
    index == count - 1 -> RoundedCornerShape(small, small, big, big)
    else -> RoundedCornerShape(small)
}

/** An icon on a filled expressive shape (cookie, clover, sunny or squircle). */
@Composable
fun ShapeIcon(icon: ImageVector, fill: Color, tint: Color, shape: Shape = CookieShape, size: Dp = 40.dp) {
    Box(Modifier.size(size).clip(shape).background(fill), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(size * 0.5f))
    }
}

/** The headline card of a page: big rounded corners and a tonal fill. */
@Composable
fun HeroCard(
    modifier: Modifier = Modifier,
    fill: Color = T.primaryContainer,
    padding: PaddingValues = PaddingValues(20.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(32.dp)).background(fill)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(padding),
        content = content,
    )
}

/** A small tonal label, like a Material assist chip that only shows information. */
@Composable
fun TonalTag(text: String, fill: Color, ink: Color, check: Boolean = false) {
    Row(
        Modifier.clip(RoundedCornerShape(8.dp)).background(fill).padding(horizontal = 9.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (check) { Icon(Icons.Default.Check, null, tint = ink, modifier = Modifier.size(14.dp)); Spacer(Modifier.width(4.dp)) }
        Text(text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = ink, maxLines = 1)
    }
}

/**
 * Material 3 Expressive progress: a gently moving wave up to [fraction], then a flat track and a stop dot.
 */
@Composable
fun WavyProgress(
    fraction: Float,
    color: Color,
    trackColor: Color,
    modifier: Modifier = Modifier,
    height: Dp = 16.dp,
    stroke: Dp = 5.dp,
    amplitude: Dp = 3.dp,
    wavelength: Dp = 20.dp,
) {
    val f by animateFloatAsState(fraction.coerceIn(0f, 1f), tween(700), label = "wavy")
    val phase by rememberInfiniteTransition(label = "wave").animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Restart),
        label = "phase",
    )
    Canvas(modifier.fillMaxWidth().height(height)) {
        val sw = stroke.toPx()
        val amp = amplitude.toPx()
        val wl = wavelength.toPx()
        val mid = size.height / 2f
        val start = sw / 2f
        val endAll = size.width - sw / 2f
        val end = start + (endAll - start) * f
        val gap = if (f in 0.001f..0.999f) sw * 1.6f else 0f
        if (end + gap < endAll) drawLine(trackColor, Offset(end + gap, mid), Offset(endAll, mid), sw, StrokeCap.Round)
        drawCircle(color, sw * 0.42f, Offset(endAll, mid))
        if (end > start) {
            val path = Path()
            var x = start
            path.moveTo(x, mid)
            val shift = phase * wl
            while (x <= end) {
                val ease = ((x - start) / (wl / 2f)).coerceIn(0f, 1f)
                path.lineTo(x, mid + amp * ease * sin(((x + shift) / wl) * 2f * PI.toFloat()))
                x += 1.5f
            }
            drawPath(path, color, style = Stroke(width = sw, cap = StrokeCap.Round))
        }
    }
}

/**
 * A round, wavy progress ring (Material 3 Expressive's circular indicator) with [content] in its middle.
 */
@Composable
fun WavyRing(
    fraction: Float,
    color: Color,
    trackColor: Color,
    size: Dp = 116.dp,
    stroke: Dp = 9.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    val f by animateFloatAsState(fraction.coerceIn(0f, 1f), tween(900), label = "ring")
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val sw = stroke.toPx()
            val amp = 2.2.dp.toPx()
            val r = min(this.size.width, this.size.height) / 2f - sw / 2f - amp - 1f
            val c = Offset(this.size.width / 2f, this.size.height / 2f)
            val start = (-PI / 2).toFloat()
            val sweep = (2 * PI).toFloat() * f
            val gap = if (f in 0.001f..0.999f) 0.22f else 0f
            if (f < 0.999f) {
                val path = Path()
                val from = start + sweep + gap
                val to = start + (2 * PI).toFloat() - gap
                val steps = 90
                for (i in 0..steps) {
                    val t = from + (to - from) * i / steps
                    val p = Offset(c.x + r * cos(t), c.y + r * sin(t))
                    if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
                }
                drawPath(path, trackColor, style = Stroke(sw, cap = StrokeCap.Round))
            }
            if (f > 0f) {
                val path = Path()
                val steps = (360 * f).toInt().coerceAtLeast(2)
                for (i in 0..steps) {
                    val t = start + sweep * i / steps
                    val rr = r + amp * sin(12f * (t - start))
                    val p = Offset(c.x + rr * cos(t), c.y + rr * sin(t))
                    if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
                }
                drawPath(path, color, style = Stroke(sw, cap = StrokeCap.Round))
            }
        }
        content()
    }
}

/**
 * Connected button group: options side by side with small inner corners and fully round ends.
 * The chosen one becomes a full pill with a check mark.
 */
@Composable
fun ConnectedButtonGroup(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 44.dp,
    fontSize: Int = 14,
) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        options.forEachIndexed { i, label ->
            val sel = i == selected
            val bg by animateColorAsState(if (sel) T.primary else Surface2, label = "seg")
            val fg = if (sel) T.onPrimary else Muted
            val full = CornerSize(50)
            val small = CornerSize(8.dp)
            val shape = when {
                sel || options.size == 1 -> RoundedCornerShape(full)
                i == 0 -> RoundedCornerShape(full, small, small, full)
                i == options.lastIndex -> RoundedCornerShape(small, full, full, small)
                else -> RoundedCornerShape(small)
            }
            Row(
                Modifier.weight(1f).height(height).clip(shape).background(bg)
                    .selectable(selected = sel, role = Role.RadioButton, onClick = { onSelect(i) })
                    .padding(horizontal = 6.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (sel) {
                    Icon(Icons.Default.Check, null, tint = fg, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                }
                Text(
                    label, fontSize = fontSize.sp, fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium, color = fg,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** A scrolling row of pill tabs; the chosen one fills with the accent and gets a check. */
@Composable
fun PillTabs(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        options.forEachIndexed { i, label ->
            val sel = i == selected
            val bg by animateColorAsState(if (sel) T.primary else Surface2, label = "tab")
            val fg = if (sel) T.onPrimary else Muted
            Row(
                Modifier.height(40.dp).clip(RoundedCornerShape(20.dp)).background(bg)
                    .selectable(selected = sel, role = Role.Tab, onClick = { onSelect(i) })
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (sel) { Icon(Icons.Default.Check, null, tint = fg, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)) }
                Text(label, fontSize = 14.sp, fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium, color = fg, maxLines = 1)
            }
        }
    }
}
