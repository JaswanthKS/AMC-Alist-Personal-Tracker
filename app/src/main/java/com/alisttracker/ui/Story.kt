package com.alisttracker.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alisttracker.data.Movie
import com.alisttracker.data.SubPayment
import java.time.Month
import java.time.format.TextStyle
import java.util.Locale

/** One page of the year's story: a line, one big fact, a line, and how many of the year's seats it fills. */
internal data class StoryPage(val lead: String, val big: String, val tail: String, val lit: Int, val total: Int, val key: String)

/** The pages for [year], from every movie logged that year. Empty when there are none. */
internal fun storyPages(year: Int, movies: List<Movie>, subs: List<SubPayment>, minutes: Int): List<StoryPage> {
    val list = movies.filter { it.date.startsWith("$year-") }
    val n = list.size
    if (n == 0) return emptyList()
    val pages = ArrayList<StoryPage>()
    val hours = Math.round(minutes / 60.0).toInt()
    pages += StoryPage("This year you took a seat for", "$n",
        (if (n == 1) "movie." else "movies.") + if (hours > 0) " That is $hours hours in the dark." else "", n, n, "One seat for each movie")
    val premium = list.count { it.format.isNotBlank() && it.format != "Standard" }
    if (premium > 0) pages += StoryPage(if (premium * 2 >= n) "You like it big." else "Sometimes only a big screen will do.", "$premium",
        "of $n were in a premium format.", premium, n, "Filled seats are premium formats")
    val busy = list.groupBy { it.date.substring(5, 7).toIntOrNull() ?: 1 }.mostVisited()
    busy.firstOrNull()?.let { (m, visits) ->
        fun name(k: Int) = Month.of(k.coerceIn(1, 12)).getDisplayName(TextStyle.FULL, Locale.US)
        val ties = busy.drop(1).joinToString(" and ") { name(it.key) }
        pages += StoryPage("Your busiest month was", name(m),
            "${visits.size} movie${if (visits.size == 1) "" else "s"}, ${percent(visits.size, n)}% of your year." + if (ties.isNotEmpty()) " Tied with $ties." else "",
            visits.size, n, "Filled seats are ${name(m)}")
    }
    val free = list.filter { it.amc && it.alist == "Yes" }
    val saved = free.sumOf { it.total } - subs.filter { it.year == year }.sumOf { it.amount }
    if (saved > 0) pages += StoryPage("And A-List saved you", String.format(Locale.US, "$%,.0f", saved), "after paying for the membership.", free.size, n, "Filled seats were on A-List")
    return pages
}

/** Page colours: a bright ground and a near-black ink of the same hue. */
private val Grounds = listOf(
    Color(0xFFFF5A45) to Color(0xFF240500), Color(0xFFBBA4FF) to Color(0xFF1B0B45),
    Color(0xFF6FD3E3) to Color(0xFF04252B), Color(0xFFFFC247) to Color(0xFF1D1403),
)

/** Where a tap at [x] takes the story: the left third goes back, the rest goes on. Null closes it, past the last page. */
internal fun storyTap(x: Float, width: Float, at: Int, count: Int): Int? = when {
    x < width / 3f -> (at - 1).coerceAtLeast(0)
    at < count - 1 -> at + 1
    else -> null
}

/** The year as a full-screen story, one fact at a time. Tap the right side for the next page and the left for the one before. */
@Composable
internal fun StoryScreen(year: Int, pages: List<StoryPage>, onClose: () -> Unit) {
    if (pages.isEmpty()) { LaunchedEffect(Unit) { onClose() }; return }
    var at by rememberSaveable(year) { mutableIntStateOf(0) }
    val i = at.coerceIn(0, pages.lastIndex)
    val page = pages[i]
    val (ground, ink) = Grounds[i % Grounds.size]
    val bg by animateColorAsState(ground, label = "story")
    BackHandler { if (i > 0) at = i - 1 else onClose() }
    val close by rememberUpdatedState(onClose)
    val count by rememberUpdatedState(pages.size)
    Column(Modifier.fillMaxSize().background(bg)
        .pointerInput(year) { detectTapGestures { p -> storyTap(p.x, size.width.toFloat(), at, count)?.let { at = it } ?: close() } }
        // the same two moves for TalkBack, which can't tell the sides apart
        .semantics {
            onClick(if (i < pages.lastIndex) "Next" else "Close") { if (i < pages.lastIndex) at = i + 1 else onClose(); true }
            if (i > 0) customActions = listOf(CustomAccessibilityAction("Back") { at = i - 1; true })
        }
        .statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            pages.indices.forEach { k -> Box(Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(2.dp)).background(ink.copy(alpha = if (k <= i) 1f else 0.3f))) }
        }
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Your $year Rewind", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = ink, modifier = Modifier.weight(1f))
            IconButton(onClick = onClose) { Icon(Icons.Default.Close, "Close", tint = ink) }
        }
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), verticalArrangement = Arrangement.Center) {
            Text(page.lead, fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold, color = ink)
            // sized in dp, so a large system font can't push the headline off the page
            val big = with(LocalDensity.current) {
                when { page.big.length <= 2 -> 250; page.big.length <= 4 -> 160; page.big.length <= 6 -> 124; page.big.length <= 8 -> 88; else -> 76 }.dp.toSp()
            }
            Text(page.big, fontFamily = Display, fontWeight = FontWeight.Black, fontSize = big, lineHeight = big * 0.96f, color = ink, maxLines = 1, softWrap = false)
            Text(page.tail, fontSize = 22.sp, lineHeight = 29.sp, fontWeight = FontWeight.SemiBold, color = ink)
            if (page.total <= 160) {
                Spacer(Modifier.height(30.dp))
                (0 until page.total).chunked(16).forEach { row ->
                    Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        row.forEach { k ->
                            Box(Modifier.weight(1f).height(18.dp).clip(RoundedCornerShape(6.dp, 6.dp, 3.dp, 3.dp)).background(ink.copy(alpha = if (k < page.lit) 1f else 0.22f)))
                        }
                        repeat(16 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
                Text(page.key, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = ink, modifier = Modifier.padding(top = 6.dp))
            }
        }
        // only the first page explains itself; after that the bars at the top show where you are
        Text(if (i == 0) "Tap the right side for next, the left to go back" else "", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = ink,
            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 20.dp))
    }
}
