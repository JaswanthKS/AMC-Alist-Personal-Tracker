package com.alisttracker.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alisttracker.data.Movie
import com.alisttracker.data.SubPayment
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.util.Locale

private val monthNames = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
private val shortDay = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US)
private fun d(s: String) = runCatching { LocalDate.parse(s) }.getOrNull()
private fun nice(s: String) = d(s)?.format(shortDay) ?: s

/** Savings by year: what the free A-List tickets were worth vs what the membership cost, month by month. */
@Composable
fun YearSavingsSection(movies: List<Movie>, subs: List<SubPayment>) {
    val years = remember(movies, subs) {
        (movies.filter { it.amc }.mapNotNull { it.date.take(4).toIntOrNull() } + subs.map { it.year }).distinct().sortedDescending()
    }
    if (years.isEmpty()) return
    var year by rememberSaveable { mutableIntStateOf(0) }
    val sel = if (year in years) year else years.first()
    val rows = remember(movies, subs, sel) { (1..12).map { monthSummary(movies, subs, sel, it) } }
    val value = rows.sumOf { it.value }
    val cost = rows.sumOf { it.cost }
    val net = value - cost
    val paidMonths = subs.count { it.year == sel && it.amount > 0 }
    val wonMonths = rows.count { it.paidOff }
    val maxVal = rows.maxOfOrNull { maxOf(it.value, it.cost) }?.coerceAtLeast(1.0) ?: 1.0
    // every month tied for the best net (to the cent), the latest month first
    val bests = rows.withIndex().filter { it.value.visits > 0 }.toList().allMaxBy { cents(it.value.net) }.sortedByDescending { it.index }
    val best = bests.firstOrNull()
    var openBest by remember { mutableStateOf(false) }
    fun signed(v: Double) = (if (v >= 0) "+" else "-") + money(kotlin.math.abs(v))

    Section("Savings by year", Green) {
        Picker("$sel", Modifier.fillMaxWidth(), years.map { "$it" to it }) { year = it }
        Spacer(Modifier.height(12.dp))
        Text(if (net >= 0) "Saved in $sel" else "Behind in $sel", color = Muted, fontSize = 12.sp)
        Text(money(net), fontSize = 38.sp, fontWeight = FontWeight.ExtraBold, color = if (net >= 0) Green else Red)
        Text(
            "${money(value)} of free tickets for ${money(cost)} in membership" +
                if (cost > 0) String.format(Locale.US, " · %.1f× return", value / cost) else "",
            color = Ink, fontSize = 13.sp
        )
        if (paidMonths > 0) Text("$wonMonths of $paidMonths paid months earned back the membership", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
        if (best != null) Row(
            Modifier.padding(top = 2.dp).clip(RoundedCornerShape(8.dp)).then(if (bests.size > 1) Modifier.clickable { openBest = true } else Modifier),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Best month: ${monthNames[best.index]} (${signed(best.value.net)})", color = Gold, fontSize = 12.sp)
            MoreLabel(bests.size - 1, Modifier.padding(start = 6.dp), size = 12)
        }
        if (openBest && best != null) TiePopup("Best month in $sel · ${signed(best.value.net)}",
            bests.map { TieItem(monthNames[it.index], "${it.value.visits} visit${if (it.value.visits == 1) "" else "s"}") }) { openBest = false }
        Spacer(Modifier.height(10.dp))
        rows.forEachIndexed { i, r ->
            if (r.visits == 0 && r.cost <= 0) return@forEachIndexed
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(monthNames[i], color = Muted, fontSize = 12.sp, modifier = Modifier.width(34.dp))
                Column(Modifier.weight(1f)) {
                    Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(Surface2)) {
                        Box(Modifier.fillMaxWidth((r.value / maxVal).toFloat().coerceIn(0f, 1f)).height(8.dp).clip(RoundedCornerShape(4.dp)).background(Green))
                    }
                    Spacer(Modifier.height(3.dp))
                    Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(4.dp)).background(Surface2)) {
                        Box(Modifier.fillMaxWidth((r.cost / maxVal).toFloat().coerceIn(0f, 1f)).height(4.dp).clip(RoundedCornerShape(4.dp)).background(Purple))
                    }
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.width(78.dp), horizontalAlignment = Alignment.End) {
                    Text(
                        if (r.cost > 0) (if (r.net >= 0) "+" else "-") + money(kotlin.math.abs(r.net)) else money(r.value),
                        color = if (r.cost <= 0) Ink else if (r.net >= 0) Green else Red, fontWeight = FontWeight.Bold, fontSize = 13.sp
                    )
                    Text("${r.visits} visit${if (r.visits == 1) "" else "s"}", color = Muted, fontSize = 10.sp)
                }
            }
        }
        Text("Green bar: free tickets · purple bar: membership paid", color = Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp))
    }
}

/**
 * Streaks (A-List weeks, Friday to Thursday), longest gap and visit-count milestones.
 * Tapping a milestone opens that movie's page; back comes straight back here.
 */
@Composable
fun StreaksSection(movies: List<Movie>, onOpen: (Movie) -> Unit = {}) {
    val dates = remember(movies) { movies.mapNotNull { d(it.date) }.sorted() }
    // every visit in the order watched (date, then showtime), so movie #n is the nth one you saw
    val inOrder = remember(movies) { movies.filter { d(it.date) != null }.sortedWith(compareBy<Movie>({ it.date }, { it.showtime }, { it.id })) }
    if (dates.isEmpty()) return
    val today = remember { LocalDate.now() }
    val runs = remember(movies) { weekRuns(movies) }
    // current streak: back from this A-List week (or last week, if nothing yet this week); booked weeks ahead shown apart
    val thisWeek = aListWeekStart(today)
    val curRun = runs.firstOrNull { thisWeek in it } ?: runs.firstOrNull { thisWeek.minusWeeks(1) in it }
    val cur = curRun?.let { r -> (ChronoUnit.DAYS.between(r.start, if (r.end.isBefore(thisWeek)) r.end else thisWeek) / 7).toInt() + 1 } ?: 0
    val ahead = if (curRun != null && thisWeek in curRun) (ChronoUnit.DAYS.between(thisWeek, curRun.end) / 7).toInt() else 0
    val thisWeekOpen = curRun != null && thisWeek !in curRun
    // best streak: every streak of the top length, the latest first
    val bestRuns = remember(runs) { runs.allMaxBy { it.weeks }.sortedByDescending { it.end } }
    val bestLen = bestRuns.firstOrNull()?.weeks ?: 0
    // longest gap between movie days: every gap of the top length, the latest first
    val gaps = remember(dates) {
        val days = dates.distinct()
        (1 until days.size).map { i -> Triple(ChronoUnit.DAYS.between(days[i - 1], days[i]), days[i - 1], days[i]) }
            .allMaxBy { it.first }.sortedByDescending { it.third }
    }
    val gap = gaps.firstOrNull()
    // days since the last movie already watched (visits booked for later don't reset it)
    val sinceLast = dates.lastOrNull { !it.isAfter(today) }?.let { ChronoUnit.DAYS.between(it, today) }
    var open by remember { mutableStateOf<String?>(null) }
    val total = dates.size
    val marks = listOf(1, 10, 25, 50, 75, 100, 150, 200, 250, 300, 400, 500, 750, 1000)
    val reached = marks.filter { it <= total }
    val next = marks.firstOrNull { it > total }

    Section("Streaks & milestones", Gold) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Tile("Week streak", "$cur", Gold, Modifier.weight(1f))
            Tile("Best streak", "$bestLen", Orange, Modifier.weight(1f))
        }
        Text(
            when {
                cur == 0 -> "No movie this A-List week yet — start a new streak"
                thisWeekOpen -> "$cur week${if (cur == 1) "" else "s"} in a row · watch one by Thursday to keep it going"
                ahead > 0 -> "$cur week${if (cur == 1) "" else "s"} in a row with a movie · $ahead more booked ahead"
                else -> "$cur week${if (cur == 1) "" else "s"} in a row with a movie"
            },
            color = Ink, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp)
        )
        bestRuns.firstOrNull()?.let { r ->
            Row(
                Modifier.clip(RoundedCornerShape(8.dp)).then(if (bestRuns.size > 1) Modifier.clickable { open = "streak" } else Modifier),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Best: $bestLen week${if (bestLen == 1) "" else "s"} in a row, ${range(r.start, r.lastDay)}", color = Muted, fontSize = 12.sp,
                    modifier = Modifier.weight(1f, fill = false))
                MoreLabel(bestRuns.size - 1, Modifier.padding(start = 6.dp), size = 12)
            }
        }
        Text("Weeks run Friday to Thursday, like A-List", color = Muted, fontSize = 11.sp)
        Spacer(Modifier.height(10.dp))
        Text("Longest gap between movies", color = Muted, fontSize = 12.sp)
        Row(
            Modifier.clip(RoundedCornerShape(8.dp)).then(if (gaps.size > 1) Modifier.clickable { open = "gap" } else Modifier),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("${gap?.first ?: 0} days", color = Ink, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
            MoreLabel(gaps.size - 1, Modifier.padding(start = 8.dp))
        }
        if (gap != null && gap.first > 0) Text("${nice(gap.second.toString())} → ${nice(gap.third.toString())}", color = Muted, fontSize = 12.sp)
        if (sinceLast != null) Text("Days since your last movie: $sinceLast", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
        Spacer(Modifier.height(12.dp))
        Text("Milestones", color = Ink, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        reached.reversed().forEach { n ->
            val m = inOrder.getOrNull(n - 1)
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                    .then(if (m != null) Modifier.clickable { onOpen(m) } else Modifier)
                    .padding(vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(if (n == 1) "First movie" else "Movie #$n", color = Gold, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.width(110.dp))
                Column(Modifier.weight(1f)) {
                    Text(m?.title ?: nice(dates[n - 1].toString()), color = Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    if (m != null) Text(listOf(nice(m.date), m.theater).filter { it.isNotBlank() }.joinToString(" · "), color = Muted, fontSize = 12.sp, maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                }
                if (m != null) Text("›", color = Muted, fontSize = 18.sp, modifier = Modifier.padding(start = 6.dp))
            }
        }
        if (next != null) Text("Next: movie #$next — ${next - total} to go", color = Blue, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
    }
    when (open) {
        "streak" -> TiePopup("Best streak · $bestLen weeks", bestRuns.map { TieItem(range(it.start, it.lastDay), "${it.weeks} A-List weeks in a row") }) { open = null }
        "gap" -> TiePopup("Longest gap · ${gap?.first ?: 0} days", gaps.map { TieItem("${nice(it.second.toString())} → ${nice(it.third.toString())}") }) { open = null }
    }
}

/** "Oct 23 – Dec 31, 2026", or with both years when it crosses into a new one. */
private fun range(from: LocalDate, to: LocalDate): String =
    (if (from.year == to.year) from.format(DateTimeFormatter.ofPattern("MMM d", Locale.US)) else nice(from.toString())) + " – " + nice(to.toString())

/** "AMC Empire 25" has 25 screens: the number at the end of the theater name. */
private fun screenCountFromName(theater: String): Int? =
    Regex("""(\d{1,2})\s*$""").find(theater.trim())?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it in 2..40 }

/** Per-theater breakdown: pick a theater to see its visits, formats, screens, spend and ratings. */
@Composable
fun TheaterStatsSection(movies: List<Movie>, onOpen: (Movie) -> Unit = {}) {
    val theaters = remember(movies) {
        movies.filter { it.theater.isNotBlank() }.groupBy { it.theater }.map { it.key to it.value.size }.sortedByDescending { it.second }
    }
    if (theaters.isEmpty()) return
    var picked by rememberSaveable { mutableStateOf("") }
    var openScreen by remember { mutableStateOf<Int?>(null) }
    var visitsOf by remember { mutableStateOf<Pair<String, List<Movie>>?>(null) }
    val sel = if (theaters.any { it.first == picked }) picked else theaters.first().first
    val list = remember(movies, sel) { movies.filter { it.theater == sel }.sortedBy { it.date } }
    val formats = remember(list) { list.groupBy { it.format.ifBlank { "Standard" } }.map { it.key to it.value.size }.sortedByDescending { it.second } }
    val screens = remember(list) { list.mapNotNull { it.screen }.groupBy { it }.map { it.key to it.value.size }.sortedByDescending { it.second }.take(5) }
    val rated = list.filter { it.rating > 0 }
    val screenVisits: Map<Int, Int> = remember(list) { list.mapNotNull { it.screen }.filter { it > 0 }.groupingBy { it }.eachCount() }
    val namedScreens = screenCountFromName(sel)
    val totalScreens = maxOf(namedScreens ?: 0, screenVisits.keys.maxOrNull() ?: 0)
    val avgTicket = list.map { it.ticket }.average()
    val years = remember(list) { list.groupBy { it.date.take(4) }.map { it.key to it.value.size }.sortedBy { p -> p.first } }

    Section("Theater stats", Red) {
        Picker(sel, Modifier.fillMaxWidth(), theaters.map { "${it.first} (${it.second})" to it.first }) { picked = it }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Tile("Visits", "${list.size}", Red, Modifier.weight(1f))
            Tile("Avg ticket", money(avgTicket), Gold, Modifier.weight(1f))
        }
        Text("First visit ${nice(list.first().date)} · latest ${nice(list.last().date)}", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
        if (rated.isNotEmpty()) Text(
            String.format(Locale.US, "Average rating here: %.1f ★ (%d rated)", rated.map { it.rating }.average(), rated.size),
            color = Gold, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp)
        )
        Spacer(Modifier.height(10.dp))
        Text("Formats here", color = Ink, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        val fmax = formats.maxOfOrNull { it.second } ?: 1
        formats.forEach { f -> BarRow(f.first, f.second, fmax, formatColor(f.first)) { visitsOf = "${f.first} at $sel" to list.filter { it.format.ifBlank { "Standard" } == f.first } } }
        if (totalScreens in 1..60) {
            val missing = (1..totalScreens).filter { (screenVisits[it] ?: 0) == 0 }
            val smax = (screenVisits.values.maxOrNull() ?: 1).coerceAtLeast(1)
            Spacer(Modifier.height(10.dp))
            Text("Screens", color = Ink, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text("Visited ${totalScreens - missing.size} of $totalScreens screens", color = Muted, fontSize = 12.sp)
            (1..totalScreens).chunked(5).forEach { row ->
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    row.forEach { n ->
                        val c = screenVisits[n] ?: 0
                        Column(
                            Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                                .background(if (c > 0) androidx.compose.ui.graphics.lerp(Color(0xFF1E3A5F), Blue, c.toFloat() / smax) else Surface2)
                                .clickable(enabled = c > 0) { openScreen = n }
                                .padding(vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("$n", color = if (c > 0) Color.White else Muted, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                            Text(if (c > 0) "$c×" else "—", color = if (c > 0) Color.White else Muted, fontSize = 11.sp)
                        }
                    }
                    repeat(5 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            Spacer(Modifier.height(8.dp))
            if (missing.isEmpty()) Text("You have been in every screen here", color = Green, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            else Text("Not visited yet: ${missing.joinToString(", ")}", color = Gold, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            if (namedScreens == null) Text("Screen count taken from the highest screen you logged here", color = Muted, fontSize = 11.sp)
            val noScreen = list.count { it.screen == null }
            if (noScreen > 0) Text("$noScreen visit${if (noScreen == 1) " has" else "s have"} no screen saved", color = Muted, fontSize = 11.sp)
        }
        if (years.size > 1) {
            Spacer(Modifier.height(10.dp))
            Text("By year", color = Ink, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            val ymax = years.maxOf { it.second }
            years.forEach { yr -> BarRow(yr.first, yr.second, ymax, Orange) { visitsOf = "$sel in ${yr.first}" to list.filter { it.date.startsWith(yr.first) } } }
        }
        openScreen?.let { n ->
            val seen = list.filter { it.screen == n }.sortedByDescending { it.date }
            AlertDialog(
                onDismissRequest = { openScreen = null },
                title = { Text("Screen $n · ${seen.size} visit${if (seen.size == 1) "" else "s"}") },
                text = {
                    LazyColumn {
                        items(seen, key = { it.id }) { m ->
                            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { openScreen = null; onOpen(m) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(nice(m.date), color = Muted, fontSize = 13.sp, modifier = Modifier.width(96.dp))
                                Text(m.title, color = Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { openScreen = null }) { Text("Close") } }
            )
        }
    }
    visitsOf?.let { (title, l) -> VisitsPopup("$title · ${l.size}", l, onOpen) { visitsOf = null } }
}
