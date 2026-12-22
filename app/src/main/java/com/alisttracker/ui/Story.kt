package com.alisttracker.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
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

/** The year as a full-screen story, one fact at a time. */
@Composable
internal fun StoryScreen(year: Int, pages: List<StoryPage>, onClose: () -> Unit) {
    if (pages.isEmpty()) { LaunchedEffect(Unit) { onClose() }; return }
    var at by rememberSaveable(year) { mutableIntStateOf(0) }
    val i = at.coerceIn(0, pages.lastIndex)
    val page = pages[i]
    val (ground, ink) = Grounds[i % Grounds.size]
    val bg by animateColorAsState(ground, label = "story")
    BackHandler { if (i > 0) at = i - 1 else onClose() }
    Column(Modifier.fillMaxSize().background(bg).pointerInput(Unit) { detectTapGestures { } }.statusBarsPadding().navigationBarsPadding()) {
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
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (i > 0) OutlinedButton(onClick = { at = i - 1 }, shape = RoundedCornerShape(20.dp), border = BorderStroke(2.dp, ink), modifier = Modifier.height(56.dp)) {
                Text("Back", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = ink)
            }
            Button(
                onClick = { if (i < pages.lastIndex) at = i + 1 else onClose() }, shape = RoundedCornerShape(20.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ink, contentColor = ground), modifier = Modifier.weight(1f).height(56.dp)
            ) { Text(if (i < pages.lastIndex) "Next" else "Done", fontSize = 17.sp, fontWeight = FontWeight.Bold) }
        }
    }
}
