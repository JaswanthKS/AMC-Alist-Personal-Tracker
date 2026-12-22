package com.alisttracker.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Theaters
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.alisttracker.MainVM
import com.alisttracker.data.Billing
import com.alisttracker.data.Movie
import com.alisttracker.data.SubPayment
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import java.util.Locale

/*
 * The marquee look: tall poster lettering for titles and big numbers, one accent, tickets with a torn edge,
 * and lists that sit on the page instead of in cards.
 */

/** A movie title at the largest size that keeps it to about two lines. */
internal fun titleSize(title: String): TextUnit = when {
    title.length <= 12 -> 68.sp
    title.length <= 24 -> 52.sp
    else -> 40.sp
}

/** The next show you have booked, soonest first. */
internal fun upNext(movies: List<Movie>, now: LocalDateTime = LocalDateTime.now()): Movie? =
    movies.filter { isBooked(it, now) }.minWithOrNull(compareBy<Movie>({ it.date }, { it.showtime }, { it.id }))

/** Fades artwork out towards its bottom edge, so whatever page is behind it (a sky, a tint, black) shows through with no seam. */
internal fun Modifier.fadeToPage(): Modifier = drawWithContent {
    // the artwork gets a layer of its own, so the fade can only remove the artwork and never the page behind it
    drawContext.canvas.saveLayer(Rect(Offset.Zero, size), Paint())
    drawContent()
    drawRect(Brush.verticalGradient(0f to Color.Black, 0.36f to Color.Black, 0.66f to Color.Black.copy(alpha = 0.18f), 0.92f to Color.Transparent), blendMode = BlendMode.DstIn)
    drawContext.canvas.restore()
}

/** A text size that follows the system font setting only up to [cap], for labels in a fixed-width bar. */
@Composable
internal fun cappedSp(size: Int, cap: Float = 1.1f): TextUnit = with(LocalDensity.current) { (size * minOf(fontScale, cap)).dp.toSp() }

/** "today", "tomorrow", "in 9 days", "2 days ago". */
internal fun daysAway(date: String, today: LocalDate = LocalDate.now()): String {
    val day = runCatching { LocalDate.parse(date) }.getOrNull() ?: return ""
    val n = ChronoUnit.DAYS.between(today, day)
    return when {
        n == 0L -> "today"
        n == 1L -> "tomorrow"
        n == -1L -> "yesterday"
        n > 0 -> "in $n days"
        else -> "${-n} days ago"
    }
}

/**
 * The top of the Log: your next booked movie across the full width with its art behind it, or the last one
 * you saw when nothing is booked. It runs up behind the status bar.
 */
@Composable
internal fun UpNextHero(m: Movie, vm: MainVM, top: @Composable RowScope.() -> Unit, onClick: () -> Unit) {
    val booked = isBooked(m)
    var backdrop by remember(m.title) { mutableStateOf("") }
    LaunchedEffect(m.title) {
        backdrop = vm.loadInfo(m)?.let { runCatching { JSONObject(it).optString("backdrop", "") }.getOrNull() }.orEmpty()
    }
    val art = backdrop.takeIf { it.isNotBlank() && it != "null" } ?: m.posterPath.takeIf { it.isNotBlank() && it != "-" }
    Box(Modifier.fillMaxWidth().height(400.dp).clickable(onClick = onClick)) {
        if (art != null) AsyncImage("https://image.tmdb.org/t/p/w780$art", null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().fadeToPage())
        // the count and the clock are white, so the top is always darkened
        Box(Modifier.fillMaxWidth().height(130.dp).background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.6f), Color.Transparent))))
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 20.dp, end = 16.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) { top() }
        Column(Modifier.align(Alignment.BottomStart).padding(start = 20.dp, end = 20.dp, bottom = 16.dp)) {
            Text(if (booked) "Up next, ${daysAway(m.date)}" else "Last seen ${daysAway(m.date)}", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = T.primary)
            val size = titleSize(m.title)
            Text(m.title, fontFamily = Display, fontWeight = FontWeight.Black, fontSize = size, lineHeight = size * 0.94f, color = Ink,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(6.dp))
            Text(prettyDate(m.date) + if (m.showtime.isNotBlank()) " at ${prettyTime(m.showtime)}" else "", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Ink)
            val where = listOfNotNull(m.theater.ifBlank { null }, m.screen?.let { "Screen $it" }).joinToString(", ")
            if (where.isNotBlank()) Text(where, fontSize = 15.sp, color = InkSoft, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** "1 movie left", "4 movies left" or "All 4 used" for this A-List week. */
internal fun leftLine(w: AListWeek, limit: Int = Billing.WEEKLY_LIMIT): String {
    val left = limit - w.used
    return if (left <= 0) "All $limit used" else "$left movie${if (left == 1) "" else "s"} left"
}

/** This A-List week in one strip: what is left, when it resets, a stub for each ticket, and whether the month has paid off. */
@Composable
internal fun WeekStrip(movies: List<Movie>, subs: List<SubPayment>) {
    val today = LocalDate.now()
    val week = remember(movies, today) { aListWeek(movies) }
    val ms = remember(movies, subs, today) { monthSummary(movies, subs, today.year, today.monthValue) }
    val ink = T.onPrimaryContainer
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp).clip(RoundedCornerShape(20.dp)).background(T.primaryContainer).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(leftLine(week), fontFamily = Display, fontWeight = FontWeight.Black, fontSize = 30.sp, lineHeight = 32.sp, color = ink)
            Text(weekLine(week.copy(booked = 0)).replace(" · resets Fri", ", resets Friday"), fontSize = 13.sp, fontWeight = FontWeight.Medium, color = ink)
            if (ms.cost > 0) {
                val month = today.month.getDisplayName(java.time.format.TextStyle.FULL, Locale.US)
                Text(if (ms.paidOff) "$month paid for itself, +\u2060${money(ms.net)}" else "${money(ms.cost - ms.value)} to cover $month",
                    fontSize = 13.sp, fontWeight = FontWeight.Medium, color = ink)
            }
        }
        Spacer(Modifier.width(10.dp))
        // a stub for each ticket: solid once watched, lighter while booked, dashed while free
        Row(
            Modifier.semantics { contentDescription = "${week.used} of ${Billing.WEEKLY_LIMIT} movies used, ${week.booked} of them booked" },
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            repeat(Billing.WEEKLY_LIMIT) { i ->
                Box(Modifier.size(width = 24.dp, height = 40.dp).drawBehind {
                    val r = CornerRadius(6.dp.toPx())
                    when {
                        i < week.watched -> drawRoundRect(ink, cornerRadius = r)
                        i < week.used -> drawRoundRect(ink.copy(alpha = 0.5f), cornerRadius = r)
                        else -> {
                            val sw = 2.dp.toPx()
                            drawRoundRect(ink, topLeft = Offset(sw / 2, sw / 2), size = Size(size.width - sw, size.height - sw), cornerRadius = r,
                                style = androidx.compose.ui.graphics.drawscope.Stroke(sw, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))))
                        }
                    }
                })
            }
        }
    }
}

/** One visit in the Log: poster, title and when, with the format and price at the end. [onTag] makes the tags filter the Log. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun VisitRow(m: Movie, rewatch: Boolean, onTag: (String) -> Unit, onClick: () -> Unit) {
    val accent = formatColor(m.format)
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(width = 56.dp, height = 84.dp).clip(RoundedCornerShape(8.dp)).background(accent.copy(alpha = 0.25f)), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.Theaters, null, tint = accent)
            if (m.posterPath.isNotBlank() && m.posterPath != "-") AsyncImage("https://image.tmdb.org/t/p/w185${m.posterPath}", null,
                contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(m.title, fontSize = 17.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold, color = Ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(prettyDate(m.date) + if (m.showtime.isNotBlank()) " at ${prettyTime(m.showtime)}" else "", fontSize = 13.sp, color = Muted,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
            val where = listOfNotNull(m.theater.ifBlank { null }, m.screen?.let { "Screen $it" }).joinToString(", ")
            if (where.isNotBlank()) Text(where, fontSize = 13.sp, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val foreign = m.language.isNotBlank() && m.language != "English"
            if (m.threeD || rewatch || foreign) FlowRow(Modifier.padding(top = 5.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (m.threeD) Chip("3D", Color3D) { onTag(TAG_3D) }
                if (rewatch) Chip("Rewatch", Gold) { onTag(TAG_REWATCH) }
                if (foreign) Chip(m.language, Orange) { onTag(TAG_LANGUAGE) }
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(shortFormat(m.format), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = accent, maxLines = 1,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { onTag(TAG_FORMAT) }.padding(start = 8.dp, top = 6.dp, bottom = 4.dp))
            Text(money(m.total), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Ink, maxLines = 1)
            when {
                isBooked(m) -> Text("Booked", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = T.primary, modifier = Modifier.padding(top = 3.dp))
                m.rating > 0 -> Text("★".repeat(m.rating), fontSize = 12.sp, color = Gold, modifier = Modifier.padding(top = 3.dp))
            }
        }
    }
}

/** Format names short enough for the end of a row. */
internal fun shortFormat(f: String): String = when {
    f.isBlank() -> "Standard"
    f.equals("Dolby Cinema", true) -> "Dolby"
    else -> f
}

/** Half of a ticket: round on the outside, with a notch bitten out of both corners where it tears. */
private class TicketHalf(private val top: Boolean) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val round = CornerRadius(with(density) { 22.dp.toPx() })
        val none = CornerRadius.Zero
        val notch = with(density) { 10.dp.toPx() }
        val body = Path().apply {
            addRoundRect(RoundRect(Rect(Offset.Zero, size),
                topLeft = if (top) round else none, topRight = if (top) round else none,
                bottomRight = if (top) none else round, bottomLeft = if (top) none else round))
        }
        val y = if (top) size.height else 0f
        val holes = Path().apply {
            addOval(Rect(Offset(0f, y), notch))
            addOval(Rect(Offset(size.width, y), notch))
        }
        return Outline.Generic(Path.combine(PathOperation.Difference, body, holes))
    }
}

private val TicketTop: Shape = TicketHalf(true)
private val TicketBottom: Shape = TicketHalf(false)

/** A ticket torn across the middle: [top] above the dashed line, [bottom] below it. */
@Composable
internal fun TornTicket(fill: Color, line: Color, modifier: Modifier = Modifier, top: @Composable ColumnScope.() -> Unit, bottom: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().clip(TicketTop).background(fill).drawBehind {
            val inset = 18.dp.toPx()
            drawLine(line, Offset(inset, size.height - 1.dp.toPx()), Offset(size.width - inset, size.height - 1.dp.toPx()), strokeWidth = 2.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx())))
        }) { top() }
        Column(Modifier.fillMaxWidth().clip(TicketBottom).background(fill)) { bottom() }
    }
}

/** The paper ticket in Log a visit. It stays cream on every look, so its text is always dark. */
internal val Paper = Color(0xFFF4EBD9)
internal val PaperInk = Color(0xFF1D1403)
internal val PaperMuted = Color(0xFF6B5C3F)
internal val PaperLine = Color(0xFFB9A988)
private val PaperError = Color(0xFFB3261E)

/** One detail printed on the ticket; tap it to change it. */
@Composable
internal fun PaperField(label: String, value: String, modifier: Modifier = Modifier, error: Boolean = false, empty: Boolean = false, onClick: () -> Unit) {
    Column(modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).heightIn(min = 56.dp).padding(horizontal = 10.dp, vertical = 8.dp)) {
        Text(label, fontSize = 13.sp, color = if (error) PaperError else PaperMuted)
        Text(value, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = if (error) PaperError else if (empty) PaperMuted else PaperInk, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** The screen number, typed straight onto the ticket. */
@Composable
internal fun PaperNumber(label: String, value: String, modifier: Modifier = Modifier, error: Boolean = false, onChange: (String) -> Unit) {
    BasicTextField(
        value, onChange, modifier.heightIn(min = 56.dp), singleLine = true,
        textStyle = TextStyle(fontSize = 17.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold, color = PaperInk),
        cursorBrush = SolidColor(PaperInk),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
        decorationBox = { field ->
            Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                Text(label, fontSize = 13.sp, color = if (error) PaperError else PaperMuted, maxLines = 1)
                Box {
                    if (value.isEmpty()) Text("Add number", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = if (error) PaperError else PaperMuted)
                    field()
                }
            }
        }
    )
}

/** The bar at the bottom of every tab, with Log a visit in the middle. It stays put while you scroll. */
@Composable
internal fun BoxScope.MarqueeNav(tab: Int, tabs: List<Pair<String, ImageVector>>, onTab: (Int) -> Unit, onAdd: () -> Unit) {
    @Composable fun RowScope.item(i: Int) {
        val on = i == tab
        val color = if (on) T.primary else Muted
        Column(
            Modifier.weight(1f).height(60.dp).clip(RoundedCornerShape(16.dp)).selectable(selected = on, role = Role.Tab, onClick = { onTab(i) }),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
        ) {
            Icon(tabs[i].second, null, tint = color, modifier = Modifier.size(24.dp))
            Text(tabs[i].first, fontSize = cappedSp(13), fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, color = color, maxLines = 1)
        }
    }
    Row(
        Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(T.containerLow).navigationBarsPadding().padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        item(0)
        item(1)
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            Box(Modifier.size(58.dp).clip(RoundedCornerShape(20.dp)).background(T.primary).clickable(role = Role.Button, onClick = onAdd), contentAlignment = Alignment.Center) {
                Icon(Icons.Default.Add, "Log a visit", tint = T.onPrimary, modifier = Modifier.size(28.dp))
            }
        }
        item(2)
        item(3)
    }
}

/** The Stats pages as equal tabs, so every name fits on screen. */
@Composable
internal fun EvenTabs(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        options.forEachIndexed { i, label ->
            val on = i == selected
            Box(
                Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(14.dp)).background(if (on) T.secondaryContainer else Color.Transparent)
                    .selectable(selected = on, role = Role.Tab, onClick = { onSelect(i) }),
                contentAlignment = Alignment.Center
            ) {
                Text(label, fontSize = cappedSp(13), fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, color = if (on) T.onSecondaryContainer else Muted, maxLines = 1)
            }
        }
    }
}

/** What A-List has saved, with the tickets you got drawn against what you paid. */
@Composable
internal fun SavedHero(s: Stats) {
    val ink = T.onPrimaryContainer
    val fill = T.primaryContainer
    HeroCard(padding = PaddingValues(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 20.dp)) {
        Text(if (s.savings >= 0) "A-List has saved you" else "A-List is behind by", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = ink)
        Text(String.format(Locale.US, "$%,.0f", kotlin.math.abs(s.savings)), fontFamily = Display, fontWeight = FontWeight.Black, fontSize = 96.sp, lineHeight = 92.sp, color = ink, maxLines = 1)
        val top = maxOf(s.aListValue, s.subsPaid)
        if (top > 0) {
            Spacer(Modifier.height(8.dp))
            @Composable fun bar(label: String, value: Double, color: Color) {
                Text("$label, ${money(value)}", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = ink, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
                Box(Modifier.fillMaxWidth((value / top).toFloat().coerceIn(0.02f, 1f)).height(22.dp).clip(RoundedCornerShape(7.dp)).background(color))
            }
            bar("Tickets you got", s.aListValue, ink)
            bar("Membership you paid", s.subsPaid, lerpColor(ink, fill, 0.4f))
        }
    }
}

/** This year's savings month by month; tap a bar to read it. */
@Composable
internal fun SavedByMonth(movies: List<Movie>, subs: List<SubPayment>) {
    val today = LocalDate.now()
    val year = today.year
    val months = remember(movies, subs, year) { (1..12).map { monthSummary(movies, subs, year, it) } }
    if (months.none { it.visits > 0 || it.cost > 0 }) return
    var picked by rememberSaveable { mutableIntStateOf(today.monthValue - 1) }
    val max = months.maxOf { kotlin.math.abs(it.net) }.coerceAtLeast(1.0)
    fun name(i: Int) = java.time.Month.of(i + 1).getDisplayName(java.time.format.TextStyle.FULL, Locale.US)
    fun signed(v: Double) = (if (v >= 0) "+" else "-") + money(kotlin.math.abs(v))
    Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(name(picked), fontFamily = Display, fontWeight = FontWeight.ExtraBold, fontSize = 28.sp, color = Ink, modifier = Modifier.weight(1f))
            Text(signed(months[picked].net), fontSize = 17.sp, fontWeight = FontWeight.Bold, color = if (months[picked].net >= 0) T.primary else Red, modifier = Modifier.padding(bottom = 3.dp))
        }
        Text("Saved each month in $year. Tap a bar.", fontSize = 13.sp, color = Muted)
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth().height(170.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            months.forEachIndexed { i, m ->
                val on = i == picked
                Column(
                    Modifier.weight(1f).fillMaxHeight().selectable(selected = on, role = Role.Button, onClick = { picked = i })
                        .semantics { contentDescription = "${name(i)}, ${signed(m.net)}" },
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                        Box(Modifier.fillMaxWidth().fillMaxHeight((kotlin.math.abs(m.net) / max).toFloat().coerceIn(0.04f, 1f)).clip(RoundedCornerShape(6.dp))
                            .background(if (m.net < 0) Red else if (on) T.primary else T.outlineVariant))
                    }
                    Text(name(i).take(1), fontSize = 13.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, color = if (on) T.primary else Muted, modifier = Modifier.padding(top = 6.dp))
                }
            }
        }
    }
}

/** Formats as one bar split by share, with a tappable key under it. */
@Composable
internal fun FormatSplit(formats: List<Pair<String, Int>>, onOpen: (String) -> Unit) {
    if (formats.isEmpty()) return
    Section("How you watch", Blue) {
        Row(Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(10.dp)), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            formats.forEach { (f, n) -> Box(Modifier.weight(n.toFloat()).fillMaxHeight().background(formatColor(f))) }
        }
        Spacer(Modifier.height(8.dp))
        formats.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                pair.forEach { (f, n) ->
                    Row(Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).clickable { onOpen(f) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(12.dp).clip(RoundedCornerShape(4.dp)).background(formatColor(f)))
                        Spacer(Modifier.width(8.dp))
                        Text(shortFormat(f), fontSize = 15.sp, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Text("$n", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Ink)
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}
