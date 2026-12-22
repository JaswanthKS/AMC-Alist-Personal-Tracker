package com.alisttracker.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alisttracker.MainVM
import com.alisttracker.data.FilmInfo
import com.alisttracker.data.Movie
import com.alisttracker.data.SubPayment
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale

private val longMonth = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US)
private val dayFull = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US)
private fun ld(s: String): LocalDate? = runCatching { LocalDate.parse(s) }.getOrNull()
private fun lt(s: String): LocalTime? = runCatching { LocalTime.parse(s) }.getOrNull()
private fun dayText(s: String): String = ld(s)?.format(dayFull) ?: s
private fun yearsOf(movies: List<Movie>): List<Int> = movies.mapNotNull { it.date.take(4).toIntOrNull() }.distinct().sortedDescending()
private fun List<Movie>.inYear(y: Int): List<Movie> = if (y == 0) this else filter { it.date.startsWith("$y-") }
private fun plural(n: Int, word: String): String = if (n == 1) "1 $word" else "$n ${word}s"
private fun hm(min: Int): String = if (min >= 60) "${min / 60}h ${min % 60}m" else "${min}m"

@Composable
private fun YearChips(years: List<Int>, sel: Int, accent: Color, onPick: (Int) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        (listOf(0) + years).forEach { y ->
            val on = y == sel
            Text(
                if (y == 0) "All time" else "$y", color = if (on) Color.Black else Ink, fontWeight = FontWeight.Bold, fontSize = 14.sp,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(if (on) accent else Surface2)
                    .clickable { onPick(y) }.padding(horizontal = 16.dp, vertical = 9.dp)
            )
        }
    }
}

@Composable
private fun SubHead(text: String) {
    Spacer(Modifier.height(10.dp))
    Text(text, color = Ink, fontWeight = FontWeight.Bold, fontSize = 14.sp)
}

/** Movies per language, for all time or one year. */
@Composable
fun LanguageSection(movies: List<Movie>, onOpen: (Movie) -> Unit = {}) {
    if (movies.isEmpty()) return
    val years = remember(movies) { yearsOf(movies) }
    var year by rememberSaveable { mutableIntStateOf(0) }
    val sel = if (year in years) year else 0
    val list = remember(movies, sel) { movies.inYear(sel) }
    var langOpen by remember { mutableStateOf<String?>(null) }
    val langs: List<Pair<String, Int>> = remember(list) {
        list.groupBy { it.language.trim().ifBlank { "Not set" } }.map { e -> e.key to e.value.size }.sortedByDescending { p -> p.second }
    }
    Section("Languages", Teal) {
        YearChips(years, sel, Teal) { year = it }
        Spacer(Modifier.height(12.dp))
        if (langs.isEmpty()) {
            Text("No movies in $sel", color = Muted, fontSize = 13.sp)
        } else {
            val max = langs.first().second
            langs.forEach { p -> BarRow("${p.first} · ${percent(p.second, list.size)}%", p.second, max, Teal) { langOpen = p.first } }
            if (sel == 0 && years.size > 1) {
                SubHead("By year")
                years.forEach { y ->
                    val line = movies.inYear(y).groupBy { it.language.trim().ifBlank { "Not set" } }.map { e -> e.key to e.value.size }
                        .sortedByDescending { p -> p.second }.joinToString(" · ") { p -> "${p.first} ${p.second}" }
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                        Text("$y", color = Muted, fontSize = 12.sp, modifier = Modifier.width(44.dp))
                        Text(line, color = Ink, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
    langOpen?.let { lang -> list.filter { it.language.trim().ifBlank { "Not set" } == lang }.let { l ->
        VisitsPopup("$lang · ${if (sel == 0) "all time" else "$sel"} · ${l.size}", l, onOpen) { langOpen = null } } }
}

private val SLOTS = listOf("Morning (before noon)", "Afternoon (12–5 PM)", "Evening (5–9 PM)", "Late night (after 9 PM)")
private fun slotOf(t: LocalTime): Int = when {
    t.hour < 4 -> 3
    t.hour < 12 -> 0
    t.hour < 17 -> 1
    t.hour < 21 -> 2
    else -> 3
}

/** Which weekdays and showtimes you go for. */
@Composable
fun HabitsSection(movies: List<Movie>, onOpen: (Movie) -> Unit = {}) {
    if (movies.isEmpty()) return
    val years = remember(movies) { yearsOf(movies) }
    var year by rememberSaveable { mutableIntStateOf(0) }
    val sel = if (year in years) year else 0
    val list = remember(movies, sel) { movies.inYear(sel) }
    val byDay: IntArray = remember(list) {
        IntArray(7).also { a -> list.forEach { m -> ld(m.date)?.let { a[it.dayOfWeek.value - 1]++ } } }
    }
    val bySlot: IntArray = remember(list) {
        IntArray(4).also { a -> list.forEach { m -> lt(m.showtime)?.let { a[slotOf(it)]++ } } }
    }
    val dayTotal = byDay.sum()
    val slotTotal = bySlot.sum()
    // ties: every weekday / showtime sharing the top count, the one you went on most recently first
    val dayTies: List<Int> = remember(list) {
        val last = list.filter { ld(it.date) != null }.groupBy { ld(it.date)!!.dayOfWeek.value - 1 }.mapValues { e -> e.value.newest()!! }
        byDay.indices.filter { byDay[it] > 0 }.toList().allMaxBy { byDay[it] }.sortedWith(compareBy(newestFirst) { i: Int -> last[i]!! })
    }
    val slotTies: List<Int> = remember(list) {
        val last = list.filter { lt(it.showtime) != null }.groupBy { slotOf(lt(it.showtime)!!) }.mapValues { e -> e.value.newest()!! }
        bySlot.indices.filter { bySlot[it] > 0 }.toList().allMaxBy { bySlot[it] }.sortedWith(compareBy(newestFirst) { i: Int -> last[i]!! })
    }
    var openHabit by remember { mutableStateOf<String?>(null) }
    var habitVisits by remember { mutableStateOf<Pair<String, List<Movie>>?>(null) }
    fun dayName(i: Int) = DayOfWeek.of(i + 1).getDisplayName(TextStyle.FULL, Locale.US)
    Section("Watching habits", Purple) {
        YearChips(years, sel, Purple) { year = it }
        Spacer(Modifier.height(12.dp))
        if (dayTotal == 0) {
            Text("No movies in $sel", color = Muted, fontSize = 13.sp)
        } else {
            val topDay = dayTies.firstOrNull() ?: 0
            Text("Favorite day", color = Muted, fontSize = 12.sp)
            Row(
                Modifier.clip(RoundedCornerShape(8.dp)).then(if (dayTies.size > 1) Modifier.clickable { openHabit = "day" } else Modifier),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(dayName(topDay) + " · ${percent(byDay[topDay], dayTotal)}%", color = Ink, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                MoreLabel(dayTies.size - 1, Modifier.padding(start = 8.dp))
            }
            val weekend = byDay[4] + byDay[5] + byDay[6]
            Text("Fri–Sun: ${percent(weekend, dayTotal)}% of visits · Mon–Thu: ${100 - percent(weekend, dayTotal)}%", color = Muted, fontSize = 12.sp)
            Spacer(Modifier.height(8.dp))
            val dmax = byDay.maxOrNull() ?: 1
            for (i in 0 until 7) BarRow(dayName(i), byDay[i], dmax, Purple) {
                habitVisits = "${dayName(i)}s" to list.filter { m -> ld(m.date)?.dayOfWeek?.value == i + 1 }
            }
            if (slotTotal > 0) {
                val topSlot = slotTies.firstOrNull() ?: 0
                Spacer(Modifier.height(12.dp))
                Text("Favorite showtime", color = Muted, fontSize = 12.sp)
                Row(
                    Modifier.clip(RoundedCornerShape(8.dp)).then(if (slotTies.size > 1) Modifier.clickable { openHabit = "slot" } else Modifier),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(SLOTS[topSlot] + " · ${percent(bySlot[topSlot], slotTotal)}%", color = Ink, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.weight(1f, fill = false))
                    MoreLabel(slotTies.size - 1, Modifier.padding(start = 8.dp))
                }
                Spacer(Modifier.height(8.dp))
                val smax = bySlot.maxOrNull() ?: 1
                for (i in 0 until 4) BarRow(SLOTS[i], bySlot[i], smax, Blue) {
                    habitVisits = SLOTS[i] to list.filter { m -> lt(m.showtime)?.let { slotOf(it) } == i }
                }
                if (slotTotal < dayTotal) Text("${plural(dayTotal - slotTotal, "visit")} ${if (dayTotal - slotTotal == 1) "has" else "have"} no showtime saved", color = Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
    when (openHabit) {
        "day" -> if (dayTies.isNotEmpty()) TiePopup("Favorite day · ${plural(byDay[dayTies.first()], "visit")}",
            dayTies.map { TieItem(dayName(it), "${percent(byDay[it], dayTotal)}% of visits") }) { openHabit = null }
        "slot" -> if (slotTies.isNotEmpty()) TiePopup("Favorite showtime · ${plural(bySlot[slotTies.first()], "visit")}",
            slotTies.map { TieItem(SLOTS[it], "${percent(bySlot[it], slotTotal)}% of visits") }) { openHabit = null }
    }
    habitVisits?.let { (title, l) -> VisitsPopup("$title · ${l.size}", l, onOpen) { habitVisits = null } }
}

/** One personal record. [ties] lists every entry that shares it, newest first; the row shows the first. */
private class Record(val label: String, val value: String, val sub: String, val ties: List<TieItem> = emptyList()) {
    /** The visit a one-movie record opens (most expensive ticket, earliest showtime...), when there is no tie. */
    val movie: Movie? get() = ties.singleOrNull()?.movie
    val more: Int get() = (ties.size - 1).coerceAtLeast(0)
}

private fun lateKey(t: LocalTime): Int = (if (t.hour < 4) t.hour + 24 else t.hour) * 60 + t.minute

private val shortMonthDay = DateTimeFormatter.ofPattern("MMM d", Locale.US)
private fun monthText(key: String): String = runCatching { YearMonth.parse(key).format(longMonth) }.getOrDefault(key)

/** An A-List week, Friday to Thursday: "Dec 11 – Dec 17, 2026". */
internal fun aListWeekText(start: LocalDate): String {
    val end = start.plusDays(6)
    return (if (start.year == end.year) start.format(shortMonthDay) else start.format(dayFull)) + " – " + end.format(dayFull)
}

private fun buildRecords(movies: List<Movie>): List<Record> {
    val out = ArrayList<Record>()
    val dated = movies.filter { ld(it.date) != null }
    if (dated.isEmpty()) return out
    // every record keeps all of its ties, newest first; the row shows the newest and "+N more"
    dated.groupBy { it.date.take(7) }.mostVisited().takeIf { it.isNotEmpty() }?.let { ties ->
        out.add(Record("Biggest month", plural(ties[0].value.size, "movie"), monthText(ties[0].key),
            ties.map { TieItem(monthText(it.key), titlesInOrder(it.value)) }))
    }
    // weeks run Friday to Thursday, like A-List
    dated.groupBy { aListWeekStart(ld(it.date)!!) }.mostVisited().takeIf { it.isNotEmpty() }?.let { ties ->
        out.add(Record("Biggest week", plural(ties[0].value.size, "movie"), aListWeekText(ties[0].key) + " (Fri–Thu)",
            ties.map { TieItem(aListWeekText(it.key), titlesInOrder(it.value)) }))
    }
    dated.groupBy { it.date }.mostVisited().takeIf { it.isNotEmpty() && it[0].value.size >= 2 }?.let { ties ->
        out.add(Record("Most in one day", plural(ties[0].value.size, "movie"), dayText(ties[0].key),
            ties.map { TieItem(dayText(it.key), titlesInOrder(it.value)) }))
    }
    dated.groupBy { normTitle(it.title) }.mostVisited().takeIf { it.isNotEmpty() && it[0].value.size >= 2 }?.let { ties ->
        out.add(Record("Most-watched movie", "${ties[0].value.size} times", ties[0].value.newest()!!.title,
            ties.map { e -> TieItem(e.value.newest()!!.title, e.value.map { it.date }.sorted().joinToString(" · ") { dayText(it) }, e.value.newest()) }))
    }
    dated.filter { it.total > 0 }.allMaxBy { cents(it.total) }.sortedWith(newestFirst).takeIf { it.isNotEmpty() }?.let { ties ->
        val m = ties[0]
        out.add(Record("Most expensive ticket", money(m.total), "${m.title} · ${m.format.ifBlank { "Standard" }} · ${dayText(m.date)}",
            ties.map { TieItem(it.title, "${it.format.ifBlank { "Standard" }} · ${dayText(it.date)}", it) }))
    }
    dated.filter { it.amc && it.alist == "Yes" }.groupBy { it.date.take(7) }.entries.toList()
        .allMaxBy { e -> cents(e.value.sumOf { it.total }) }.sortedByDescending { it.key }.takeIf { it.isNotEmpty() }?.let { ties ->
            val e = ties[0]
            out.add(Record("Best month for free tickets", money(e.value.sumOf { it.total }), "${monthText(e.key)} · ${plural(e.value.size, "A-List visit")}",
                ties.map { TieItem(monthText(it.key), plural(it.value.size, "A-List visit")) }))
        }
    val timed = dated.mapNotNull { m -> lt(m.showtime)?.let { m to it } }
    timed.allMinBy { lateKey(it.second) }.map { it.first }.sortedWith(newestFirst).takeIf { it.isNotEmpty() }?.let { ties ->
        out.add(Record("Earliest showtime", prettyTime(ties[0].showtime), "${ties[0].title} · ${dayText(ties[0].date)}",
            ties.map { TieItem(it.title, dayText(it.date), it) }))
    }
    timed.allMaxBy { lateKey(it.second) }.map { it.first }.sortedWith(newestFirst).takeIf { it.isNotEmpty() }?.let { ties ->
        out.add(Record("Latest showtime", prettyTime(ties[0].showtime), "${ties[0].title} · ${dayText(ties[0].date)}",
            ties.map { TieItem(it.title, dayText(it.date), it) }))
    }
    dated.map { m -> m to m.concItems().sumOf { it.price } }.filter { it.second > 0 }.allMaxBy { cents(it.second) }
        .sortedWith(compareBy(newestFirst) { p: Pair<Movie, Double> -> p.first }).takeIf { it.isNotEmpty() }?.let { ties ->
            out.add(Record("Biggest concession run", money(ties[0].second), "${ties[0].first.title} · ${dayText(ties[0].first.date)}",
                ties.map { TieItem(it.first.title, dayText(it.first.date), it.first) }))
        }
    return out
}

/**
 * Personal bests across everything logged. A record shared by several shows the newest plus "+N more"; tap for all.
 * A one-movie record (most expensive ticket, earliest showtime...) opens that movie's page when tapped.
 */
@Composable
fun RecordsSection(movies: List<Movie>, onOpen: (Movie) -> Unit = {}) {
    val records = remember(movies) { runCatching { buildRecords(movies) }.getOrDefault(emptyList()) }
    if (records.isEmpty()) return
    var open by remember { mutableStateOf<Record?>(null) }
    Section("Personal records", Gold) {
        records.forEach { r ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                    .then(when {
                        r.more > 0 -> Modifier.clickable { open = r }
                        r.movie != null -> Modifier.clickable { r.movie?.let(onOpen) }
                        else -> Modifier
                    })
                    .padding(vertical = 6.dp)
            ) {
                Column(Modifier.weight(1f)) {
                    Text(r.label, color = Muted, fontSize = 12.sp)
                    Text(r.sub, color = Ink, fontSize = 13.sp, maxLines = 2)
                    MoreLabel(r.more, Modifier.padding(top = 2.dp), size = 12)
                }
                Spacer(Modifier.width(10.dp))
                Text(r.value, color = Gold, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
            }
        }
    }
    open?.let { r -> TiePopup("${r.label} · ${r.value}", r.ties, onOpen = onOpen) { open = null } }
}

/** One row of Year vs year. [ties] holds every name sharing a "top" fact, newest first. */
private class Fact(val label: String, val text: String, val num: Double?, val ties: List<TieItem> = emptyList()) {
    val more: Int get() = (ties.size - 1).coerceAtLeast(0)
}

private fun latestLine(visits: List<Movie>): String = visits.newest()?.let { "Latest visit ${dayText(it.date)}" } ?: ""

private fun yearFacts(y: Int, movies: List<Movie>, subs: List<SubPayment>, infos: Map<String, FilmInfo>): List<Fact> {
    val all = movies.inYear(y)
    val yes = all.filter { it.amc && it.alist == "Yes" }
    val value = yes.sumOf { it.total }
    val cost = subs.filter { it.year == y }.sumOf { it.amount }
    val rated = all.filter { it.rating > 0 }
    val conc = all.sumOf { m -> m.concItems().sumOf { it.price } }
    val minutes = all.sumOf { infos[it.title]?.runtime ?: 0 }
    // ties: every format / theater / month sharing the top count, the most recent first
    val topFormats = all.groupBy { it.format.ifBlank { "Standard" } }.mostVisited()
    val topTheaters = all.filter { it.theater.isNotBlank() }.groupBy { it.theater }.mostVisited()
    val topMonths = all.groupBy { it.date.substring(5, 7.coerceAtMost(it.date.length)) }.mostVisited()
    val monthNames = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
    fun monthName(k: String) = k.toIntOrNull()?.let { monthNames.getOrNull(it - 1) } ?: k
    return listOf(
        Fact("Movies", "${all.size}", all.size.toDouble()),
        Fact("Different movies", "${all.map { normTitle(it.title) }.distinct().size}", all.map { normTitle(it.title) }.distinct().size.toDouble()),
        Fact("A-List visits", "${yes.size}", yes.size.toDouble()),
        Fact("Free tickets", money(value), value),
        Fact("Membership paid", money(cost), null),
        Fact("Saved", money(value - cost), value - cost),
        Fact("Avg rating", if (rated.isEmpty()) "—" else String.format(Locale.US, "%.1f ★", rated.map { it.rating }.average()), if (rated.isEmpty()) null else rated.map { it.rating }.average()),
        Fact("Hours watched", if (minutes == 0) "—" else "${minutes / 60} h", if (minutes == 0) null else minutes.toDouble()),
        Fact("Concessions", money(conc), null),
        Fact("Top format", topFormats.firstOrNull()?.let { "${it.key} (${it.value.size})" } ?: "—", null,
            topFormats.map { TieItem(it.key, latestLine(it.value)) }),
        Fact("Top theater", topTheaters.firstOrNull()?.let { "${it.key} (${it.value.size})" } ?: "—", null,
            topTheaters.map { TieItem(it.key, latestLine(it.value)) }),
        Fact("Busiest month", topMonths.firstOrNull()?.let { e -> monthName(e.key) + " (${e.value.size})" } ?: "—", null,
            topMonths.map { TieItem(monthName(it.key), titlesInOrder(it.value)) })
    )
}

/** Two years side by side. */
@Composable
fun YearCompareSection(movies: List<Movie>, subs: List<SubPayment>, vm: MainVM) {
    val years = remember(movies) { yearsOf(movies.filter { it.date.length >= 7 }) }
    if (years.size < 2) return
    val infos by vm.infos.collectAsState()
    var a by rememberSaveable { mutableIntStateOf(0) }
    var b by rememberSaveable { mutableIntStateOf(0) }
    val ya = if (a in years) a else years[0]
    val yb = if (b in years) b else years[1]
    val fa = remember(movies, subs, infos, ya) { runCatching { yearFacts(ya, movies, subs, infos) }.getOrDefault(emptyList()) }
    val fb = remember(movies, subs, infos, yb) { runCatching { yearFacts(yb, movies, subs, infos) }.getOrDefault(emptyList()) }
    var openFact by remember { mutableStateOf<Pair<Fact, Int>?>(null) }
    Section("Year vs year", Blue) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Picker("$ya", Modifier.weight(1f), years.map { "$it" to it }) { a = it }
            Picker("$yb", Modifier.weight(1f), years.map { "$it" to it }) { b = it }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
            Spacer(Modifier.weight(1.1f))
            Text("$ya", color = Muted, fontSize = 12.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
            Text("$yb", color = Muted, fontSize = 12.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
        }
        for (i in 0 until minOf(fa.size, fb.size)) {
            val x = fa[i]; val y = fb[i]
            val xn = x.num; val yn = y.num
            val xWins = xn != null && yn != null && xn > yn
            val yWins = xn != null && yn != null && yn > xn
            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                Text(x.label, color = Ink, fontSize = 13.sp, modifier = Modifier.weight(1.1f))
                FactCell(x, xWins, Modifier.weight(1f)) { openFact = x to ya }
                FactCell(y, yWins, Modifier.weight(1f)) { openFact = y to yb }
            }
        }
        Text("Green marks the higher number", color = Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
    }
    openFact?.let { (f, yr) -> TiePopup("${f.label} · $yr", f.ties) { openFact = null } }
}

/** One year's value in Year vs year, with "+N more" under it when several share it. */
@Composable
private fun FactCell(f: Fact, wins: Boolean, modifier: Modifier, onOpen: () -> Unit) {
    Column(
        modifier.padding(start = 10.dp).clip(RoundedCornerShape(8.dp)).then(if (f.more > 0) Modifier.clickable(onClick = onOpen) else Modifier),
        horizontalAlignment = Alignment.End
    ) {
        Text(f.text, color = if (wins) Green else Ink, fontWeight = if (wins) FontWeight.ExtraBold else FontWeight.Normal,
            fontSize = 13.sp, textAlign = TextAlign.End, maxLines = 2)
        MoreLabel(f.more, size = 12)
    }
}

/** Hours in the theater, favorite genres, directors and actors — from the TMDB details of each movie. */
@Composable
fun FilmStatsSection(movies: List<Movie>, vm: MainVM, onOpen: (Movie) -> Unit = {}) {
    if (movies.isEmpty()) return
    val infos by vm.infos.collectAsState()
    val progress by vm.infoProgress.collectAsState()
    LaunchedEffect(Unit) { vm.fillMissingInfo() }
    val years = remember(movies) { yearsOf(movies) }
    var year by rememberSaveable { mutableIntStateOf(0) }
    val sel = if (year in years) year else 0
    val list = remember(movies, sel) { movies.inYear(sel) }
    val known = remember(list, infos) { list.filter { infos[it.title] != null } }
    val uniq = remember(known) { known.distinctBy { it.title } }
    val uniqAll = remember(list) { list.distinctBy { it.title }.size }
    val minutes = known.sumOf { infos[it.title]?.runtime ?: 0 }
    val timedVisits = known.count { (infos[it.title]?.runtime ?: 0) > 0 }
    // full ranked lists; each shows its top rows, and rows left out that tie with the last one go behind "+N more"
    val allGenres: List<Pair<String, Int>> = remember(known, infos) {
        known.flatMap { infos[it.title]?.genres ?: emptyList() }.groupBy { it }.map { e -> e.key to e.value.size }.sortedByDescending { p -> p.second }
    }
    val allDirectors: List<Pair<String, Int>> = remember(uniq, infos) {
        uniq.flatMap { infos[it.title]?.directors ?: emptyList() }.groupBy { it }.map { e -> e.key to e.value.size }.sortedByDescending { p -> p.second }
    }
    val allActors: List<Pair<String, Int>> = remember(uniq, infos) {
        uniq.flatMap { infos[it.title]?.cast ?: emptyList() }.groupBy { it }.map { e -> e.key to e.value.size }
            .filter { p -> p.second >= 2 }.sortedByDescending { p -> p.second }
    }
    val genres = allGenres.take(6)
    val directors = allDirectors.take(5)
    val actors = allActors.take(8)
    // longest and shortest: every movie sharing the runtime, the one seen most recently first
    val lastSeen = remember(list) { list.groupBy { it.title }.mapValues { e -> e.value.newest()!! } }
    val withTime = uniq.filter { (infos[it.title]?.runtime ?: 0) > 0 }
        .sortedWith(compareBy(newestFirst) { m: Movie -> lastSeen[m.title] ?: m })
    val longest = withTime.allMaxBy { infos[it.title]?.runtime ?: 0 }
    val shortest = withTime.allMinBy { infos[it.title]?.runtime ?: 0 }
    var openRuntime by remember { mutableStateOf<String?>(null) }
    var filmVisits by remember { mutableStateOf<Pair<String, List<Movie>>?>(null) }

    Section("Hours, genres & people", Teal) {
        YearChips(years, sel, Teal) { year = it }
        Spacer(Modifier.height(12.dp))
        if (known.isEmpty()) {
            Text(if (progress != null) "Looking up movie details…" else "No movie details yet for this period. They load when you are online.", color = Muted, fontSize = 13.sp)
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Tile("Hours watched", String.format(Locale.US, "%.0f", minutes / 60.0), Teal, Modifier.weight(1f))
                Tile("Avg length", if (timedVisits > 0) hm(minutes / timedVisits) else "—", Blue, Modifier.weight(1f))
            }
            if (minutes > 0) Text(String.format(Locale.US, "That is %.1f full days in a theater seat", minutes / 1440.0), color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
            val lng = longest.firstOrNull()
            val sht = shortest.firstOrNull()
            if (lng != null) RuntimeLine("Longest", lng.title, hm(infos[lng.title]?.runtime ?: 0), longest.size - 1, Modifier.padding(top = 6.dp)) { openRuntime = "Longest" }
            if (sht != null && sht.title != lng?.title) RuntimeLine("Shortest", sht.title, hm(infos[sht.title]?.runtime ?: 0), shortest.size - 1) { openRuntime = "Shortest" }
            if (genres.isNotEmpty()) {
                SubHead("Top genres (visits)")
                val max = genres.first().second
                genres.forEach { p -> BarRow(p.first, p.second, max, Teal) { filmVisits = p.first to known.filter { infos[it.title]?.genres?.contains(p.first) == true } } }
                val hidden = allGenres.tiedPastCap(genres.size) { it.second }
                TiedTailLine(hidden.map { TieItem(it.first) }, "+${hidden.size} more with ${plural(genres.last().second, "visit")}", "Genres · ${plural(genres.last().second, "visit")}")
            }
            if (directors.isNotEmpty()) {
                SubHead("Most-watched directors (movies)")
                val max = directors.first().second
                directors.forEach { p -> BarRow(p.first, p.second, max, Gold) { filmVisits = p.first to uniq.filter { infos[it.title]?.directors?.contains(p.first) == true }.map { lastSeen[it.title] ?: it } } }
                val hidden = allDirectors.tiedPastCap(directors.size) { it.second }
                TiedTailLine(hidden.map { TieItem(it.first) }, "+${hidden.size} more with ${plural(directors.last().second, "movie")}", "Directors · ${plural(directors.last().second, "movie")}")
            }
            if (actors.isNotEmpty()) {
                SubHead("Actors you see most (movies)")
                val max = actors.first().second
                actors.forEach { p -> BarRow(p.first, p.second, max, Purple) { filmVisits = p.first to uniq.filter { infos[it.title]?.cast?.contains(p.first) == true }.map { lastSeen[it.title] ?: it } } }
                val hidden = allActors.tiedPastCap(actors.size) { it.second }
                TiedTailLine(hidden.map { TieItem(it.first) }, "+${hidden.size} more with ${plural(actors.last().second, "movie")}", "Actors · ${plural(actors.last().second, "movie")}")
            }
        }
        val pr = progress
        Text(
            if (pr != null) "Looking up details… ${pr.first} of ${pr.second}" else "Details found for ${uniq.size} of $uniqAll movies",
            color = Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 8.dp)
        )
    }
    openRuntime?.let { which ->
        val ties = if (which == "Longest") longest else shortest
        val len = hm(ties.firstOrNull()?.let { infos[it.title]?.runtime } ?: 0)
        TiePopup("$which · $len", ties.map { m -> TieItem(m.title, "Last seen ${dayText((lastSeen[m.title] ?: m).date)}", lastSeen[m.title] ?: m) },
            onOpen = onOpen) { openRuntime = null }
    }
    filmVisits?.let { (title, l) -> VisitsPopup("$title · ${l.size}", l, onOpen) { filmVisits = null } }
}

/** "Longest: Oppenheimer · 3h 0m", plus "+N more" when other movies run exactly as long. */
@Composable
private fun RuntimeLine(label: String, title: String, length: String, more: Int, modifier: Modifier = Modifier, onOpen: () -> Unit) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).then(if (more > 0) Modifier.clickable(onClick = onOpen) else Modifier),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("$label: $title · $length", color = Ink, fontSize = 13.sp, maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
        MoreLabel(more, Modifier.padding(start = 6.dp), size = 12)
    }
}
