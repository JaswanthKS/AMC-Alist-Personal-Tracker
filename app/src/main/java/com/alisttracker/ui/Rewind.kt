package com.alisttracker.ui

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.alisttracker.MainVM
import com.alisttracker.data.Movie
import com.alisttracker.data.SubPayment
import java.time.LocalDate
import java.time.Month
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun RewindScreen(movies: List<Movie>, subs: List<SubPayment>, vm: MainVM, grad: List<Color>, onStory: (Int) -> Unit = {}, onOpen: (Movie) -> Unit) {
    val runtimes by vm.runtimes.collectAsState()
    val last = remember { LocalDate.now() }
    var year by remember { mutableIntStateOf(last.year) }
    var month by remember { mutableIntStateOf(last.monthValue) }
    val years = remember(movies) {
        (movies.mapNotNull { it.date.take(4).toIntOrNull() } + last.year).distinct().sortedDescending()
    }
    val prefix = if (month == 0) String.format(Locale.US, "%04d", year) else String.format(Locale.US, "%04d-%02d", year, month)
    val list = remember(movies, prefix) {
        movies.filter { it.date.startsWith(prefix) }.sortedWith(compareBy<Movie>({ it.date }, { it.showtime }))
    }
    // make sure runtimes are known for this month's movies (fetched once, then saved)
    LaunchedEffect(prefix, list.size) {
        list.forEach { if (!runtimes.containsKey(it.title)) vm.loadInfo(it) }
    }

    val yearMode = month == 0
    val monthName = if (yearMode) "$year" else Month.of(month).getDisplayName(TextStyle.FULL, Locale.US)
    val subFee = subs.filter { it.year == year && (yearMode || it.month == month) }.sumOf { it.amount }
    val aListValue = list.filter { it.amc && it.alist == "Yes" }.sumOf { it.total }
    val savings = aListValue - subFee
    val outOfPocket = list.filter { it.alist == "No" || !it.amc }.sumOf { it.total }
    val perMovie = if (list.isNotEmpty()) (subFee + outOfPocket) / list.size else 0.0
    val minutes = list.sumOf { runtimes[it.title] ?: 0 }
    val hours = String.format(Locale.US, "%.1f hr", minutes / 60.0)
    val plf = list.count { it.format.isNotBlank() && it.format != "Standard" }
    val theaters = list.map { it.theater }.filter { it.isNotBlank() }.distinct().size
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var lastMonth by remember { mutableIntStateOf(last.monthValue) }
    val yearList = remember(movies, year) {
        movies.filter { it.date.startsWith(String.format(Locale.US, "%04d", year)) }.sortedWith(compareBy<Movie>({ it.date }, { it.showtime }))
    }
    var showCard by remember { mutableStateOf(false) }
    if (showCard) YearCardDialog(year, yearList, Pal.yearCard.first().toArgb(), Pal.yearCard.last().toArgb()) { showCard = false }

    // back or forward one month (or one year), never past this month
    val now = java.time.YearMonth.from(last)
    val firstYear = years.minOrNull() ?: last.year
    val canNext = if (yearMode) year < last.year else java.time.YearMonth.of(year, month) < now
    val canPrev = if (yearMode) year > firstYear else java.time.YearMonth.of(year, month) > java.time.YearMonth.of(firstYear, 1)
    fun step(by: Long) {
        if (yearMode) year = (year + by.toInt()).coerceIn(firstYear, last.year)
        else {
            val ym = java.time.YearMonth.of(year, month).plusMonths(by).let { if (it > now) now else it }
            year = ym.year; month = ym.monthValue; lastMonth = month
        }
    }

    // the shared picture is the headline card plus everything under the buttons, recorded as two layers
    val layerTop = rememberGraphicsLayer()
    val layerRest = rememberGraphicsLayer()
    fun shareRecap() {
        scope.launch {
            val top = layerTop.toImageBitmap().asAndroidBitmap().copy(android.graphics.Bitmap.Config.ARGB_8888, false)
            val rest = layerRest.toImageBitmap().asAndroidBitmap().copy(android.graphics.Bitmap.Config.ARGB_8888, false)
            val gap = (12 * ctx.resources.displayMetrics.density).toInt()
            val out = android.graphics.Bitmap.createBitmap(maxOf(top.width, rest.width), top.height + gap + rest.height, android.graphics.Bitmap.Config.ARGB_8888)
            android.graphics.Canvas(out).apply {
                drawColor(grad.last().toArgb())
                drawBitmap(top, 0f, 0f, null)
                drawBitmap(rest, 0f, (top.height + gap).toFloat(), null)
            }
            val file = withContext(Dispatchers.IO) {
                val dir = File(ctx.cacheDir, "share").apply { mkdirs() }
                File(dir, "rewind_${year}_${month}.png").also { f ->
                    f.outputStream().use { out.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
                }
            }
            val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", file)
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            ctx.startActivity(Intent.createChooser(send, "Share rewind"))
        }
    }

    Column(
        Modifier.fillMaxSize()
            .background(grad.last())
            .verticalScroll(rememberScrollState())
    ) {
        // title and share
        Row(Modifier.fillMaxWidth().background(grad.first()).padding(top = 12.dp, start = 20.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            PageTitle("Rewind", Modifier.weight(1f))
            Box(Modifier.size(44.dp).clip(CircleShape).background(Surface2).clickable { shareRecap() }, contentAlignment = Alignment.Center) {
                Icon(Icons.Default.Share, "Share recap", tint = Muted, modifier = Modifier.size(20.dp))
            }
        }
        // which month (or year): arrows either side, and Month / Year
        Row(Modifier.fillMaxWidth().background(grad.first()).padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            StepButton(Icons.AutoMirrored.Filled.KeyboardArrowLeft, if (yearMode) "Previous year" else "Previous month", canPrev) { step(-1) }
            Text(
                if (yearMode) "$year" else Month.of(month).getDisplayName(TextStyle.SHORT, Locale.US) + " $year",
                color = Ink, fontWeight = FontWeight.Bold, fontSize = 16.sp, textAlign = TextAlign.Center, modifier = Modifier.weight(1f)
            )
            StepButton(Icons.AutoMirrored.Filled.KeyboardArrowRight, if (yearMode) "Next year" else "Next month", canNext) { step(1) }
            Spacer(Modifier.width(8.dp))
            ConnectedButtonGroup(
                listOf("Month", "Year"), if (yearMode) 1 else 0,
                { i -> if (i == 1) { if (month != 0) lastMonth = month; month = 0 } else { month = lastMonth } },
                Modifier.width(150.dp), height = 40.dp, fontSize = 13
            )
        }

        // headline card: how many movies, and a fan of their posters (part of the shared picture)
        Column(
            Modifier.fillMaxWidth()
                .drawWithContent { layerTop.record { this@drawWithContent.drawContent() }; drawLayer(layerTop) }
                .background(grad.last())
                .padding(start = 16.dp, end = 16.dp, top = 4.dp)
        ) {
            val heroInk = T.onPrimaryContainer
            HeroCard(padding = PaddingValues(start = 22.dp, end = 22.dp, top = 20.dp, bottom = 22.dp)) {
                Text(if (yearMode) "Your year at the movies" else "Your month at the movies", color = heroInk.copy(alpha = 0.85f), fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Text(monthName, color = heroInk, fontFamily = Display, fontSize = 68.sp, fontWeight = FontWeight.Black, lineHeight = 66.sp, maxLines = 1)
                Text(
                    buildAnnotatedString {
                        withStyle(SpanStyle(fontWeight = FontWeight.ExtraBold)) { append("${list.size} movie${if (list.size == 1) "" else "s"}") }
                        if (minutes > 0) append(" · ${String.format(Locale.US, "%.1f", minutes / 60.0)} hours in the dark")
                    },
                    color = heroInk, fontSize = 16.sp
                )
                val fan = list.filter { it.posterPath.isNotBlank() && it.posterPath != "-" }.let { if (yearMode) it.sortedByDescending { m -> m.rating } else it }.take(5)
                if (fan.isNotEmpty()) {
                    Spacer(Modifier.height(18.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                        val mid = (fan.size - 1) / 2f
                        fan.forEachIndexed { i, m ->
                            val step = i - mid
                            Box(
                                Modifier.offset(x = (-10 * step).dp, y = (kotlin.math.abs(step) * 4).dp)
                                    .zIndex(10f - kotlin.math.abs(step)).rotate(step * 5f)
                                    .width(60.dp).height(90.dp).shadow(6.dp, RoundedCornerShape(12.dp)).clip(RoundedCornerShape(12.dp)).background(Surface2)
                                    .clickable { onOpen(m) }
                            ) {
                                AsyncImage("https://image.tmdb.org/t/p/w185${m.posterPath}", m.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                            }
                        }
                    }
                }
            }
        }

        // the year as a full-screen story
        if (yearList.isNotEmpty()) Button(
            onClick = { onStory(year) }, shape = RoundedCornerShape(20.dp),
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp).height(56.dp),
            colors = ButtonDefaults.buttonColors(containerColor = T.primary, contentColor = T.onPrimary)
        ) { Icon(Icons.Default.PlayArrow, null, modifier = Modifier.size(22.dp)); Spacer(Modifier.width(8.dp)); Text("Play your $year story", fontSize = 16.sp, fontWeight = FontWeight.Bold) }

        // share and the year card (left out of the shared picture)
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { shareRecap() }, modifier = Modifier.weight(1f).height(48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = T.secondaryContainer, contentColor = T.onSecondaryContainer)
            ) { Icon(Icons.Default.Share, null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Share recap", fontWeight = FontWeight.Bold) }
            Button(
                onClick = { showCard = true }, enabled = yearList.isNotEmpty(), modifier = Modifier.weight(1f).height(48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = T.secondaryContainer, contentColor = T.onSecondaryContainer)
            ) { Icon(Icons.Default.GridView, null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Year card", fontWeight = FontWeight.Bold) }
        }

        // tiles, highlights and every poster (part of the shared picture)
        Column(
            Modifier.fillMaxWidth()
                .drawWithContent { layerRest.record { this@drawWithContent.drawContent() }; drawLayer(layerRest) }
                .background(grad.last())
                .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (list.isEmpty()) {
                Text("No movies logged in $monthName${if (yearMode) "" else " $year"}.", color = Muted, fontSize = 15.sp, modifier = Modifier.padding(4.dp))
            } else {
                val imax = tagColors(formatColorBase("IMAX"))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RewindTile(Icons.Default.Savings, CookieShape, T.tertiaryContainer, T.onTertiaryContainer, money(savings), "Saved", Modifier.weight(1f))
                    RewindTile(Icons.Default.ConfirmationNumber, CloverShape, T.secondaryContainer, T.onSecondaryContainer, money(perMovie), "Per movie", Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RewindTile(Icons.Default.AutoAwesome, SunnyShape, imax.first, imax.second, "$plf of ${list.size}", "Premium formats", Modifier.weight(1f))
                    RewindTile(Icons.Default.Place, SquircleShape, T.secondaryContainer, T.onSecondaryContainer, "$theaters", "Theaters", Modifier.weight(1f))
                }

                // highlights
                // every movie tied at the best rating (a rewatch counts once), ranked by times seen, then most recent
                val bestRating = list.maxOfOrNull { it.rating } ?: 0
                val seenCount = list.groupingBy { normTitle(it.title) }.eachCount()
                val tops = if (bestRating > 0) list.filter { it.rating == bestRating }
                    .sortedWith(compareByDescending<Movie> { it.date }.thenByDescending { it.id })
                    .distinctBy { normTitle(it.title) }
                    .sortedByDescending { seenCount[normTitle(it.title)] ?: 1 } else emptyList()
                val top = tops.firstOrNull()
                var showTops by remember { mutableStateOf(false) }
                var showAllTops by remember { mutableStateOf(false) }
                // the other highlights keep every tie too, the most recent first; the row shows that one plus "+N more"
                fun monthLabel(k: Int) = Month.of(k.coerceIn(1, 12)).getDisplayName(TextStyle.FULL, Locale.US)
                val busyDays = list.groupBy { it.date }.mostVisited().takeIf { it.isNotEmpty() && it[0].value.size >= 2 } ?: emptyList()
                val busyMonths = list.groupBy { it.date.substring(5, 7).toIntOrNull() ?: 0 }.mostVisited()
                val topFormats = list.groupBy { it.format.ifBlank { "Standard" } }.mostVisited()
                val topTheaters = list.filter { it.theater.isNotBlank() }.groupBy { it.theater }.mostVisited()
                fun latestLine(v: List<Movie>) = v.newest()?.let { "Latest visit ${prettyDate(it.date)}" } ?: ""
                val tieLists: Map<String, Pair<String, List<TieItem>>> = mapOf(
                    "Busiest day" to ("Busiest day · ${busyDays.firstOrNull()?.value?.size ?: 0} movies" to busyDays.map { TieItem(prettyDate(it.key), titlesInOrder(it.value)) }),
                    "Busiest month" to ("Busiest month · ${busyMonths.firstOrNull()?.value?.size ?: 0} movies" to busyMonths.map { TieItem(monthLabel(it.key), titlesInOrder(it.value)) }),
                    "Favorite format" to ("Favorite format · ${topFormats.firstOrNull()?.value?.size ?: 0} visits" to topFormats.map { TieItem(it.key, latestLine(it.value)) }),
                    "Top theater" to ("Top theater · ${topTheaters.firstOrNull()?.value?.size ?: 0} visits" to topTheaters.map { TieItem(it.key, latestLine(it.value)) }),
                )
                var openTie by remember { mutableStateOf<String?>(null) }
                val rows = listOfNotNull(
                    top?.let { Triple(Icons.Default.EmojiEvents, "Top rated", it.title) },
                    if (!yearMode) busyDays.firstOrNull()?.let { Triple(Icons.Default.Event, "Busiest day", "${prettyDate(it.key)} · ${it.value.size} movies") } else null,
                    if (yearMode) busyMonths.firstOrNull()?.let { Triple(Icons.Default.CalendarMonth, "Busiest month", monthLabel(it.key) + " · ${it.value.size}") } else null,
                    topFormats.firstOrNull()?.let { Triple(Icons.Default.Theaters, "Favorite format", "${it.key} · ${it.value.size}") },
                    if (yearMode) topTheaters.firstOrNull()?.let { Triple(Icons.Default.Place, "Top theater", it.key) } else null,
                    if (minutes > 0) Triple(Icons.Default.Schedule, "Time watched", hours) else null,
                )
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    rows.forEachIndexed { i, (icon, label, value) ->
                        val moreTops = if (label == "Top rated") tops.size - 1 else ((tieLists[label]?.second?.size ?: 1) - 1).coerceAtLeast(0)
                        Row(
                            Modifier.fillMaxWidth().clip(segmentShape(i, rows.size)).background(Surface1)
                                .then(if (moreTops > 0) Modifier.clickable { if (label == "Top rated") showTops = true else openTie = label } else Modifier)
                                .padding(horizontal = 16.dp, vertical = 13.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(icon, null, tint = T.primary, modifier = Modifier.size(22.dp))
                            Spacer(Modifier.width(12.dp))
                            Text(label, color = Muted, fontSize = 13.sp, modifier = Modifier.weight(1f))
                            Text(value, color = Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, textAlign = TextAlign.End,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                modifier = Modifier.padding(start = 12.dp).weight(1.4f, fill = false))
                            if (moreTops > 0) Text("+$moreTops more", color = T.primary, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                                modifier = Modifier.padding(start = 6.dp))
                        }
                    }
                }

                openTie?.let { label -> tieLists[label]?.let { (title, items) -> TiePopup(title, items) { openTie = null } } }

                if (showTops) AlertDialog(
                    onDismissRequest = { showTops = false; showAllTops = false },
                    title = { Text("Top rated · ${"★".repeat(bestRating)}") },
                    text = {
                        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Most rewatched first, then most recent", color = Muted, fontSize = 12.sp)
                            (if (showAllTops) tops else tops.take(5)).forEach { m ->
                                val n = seenCount[normTitle(m.title)] ?: 1
                                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { showTops = false; showAllTops = false; onOpen(m) }.padding(vertical = 4.dp)) {
                                    Text(m.title, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                                    Text(prettyDate(m.date) + if (n > 1) " · seen ${n}×" else "", color = Muted, fontSize = 12.sp)
                                }
                            }
                            if (!showAllTops && tops.size > 5) TextButton(onClick = { showAllTops = true }) { Text("Show all ${tops.size}") }
                        }
                    },
                    confirmButton = { TextButton(onClick = { showTops = false; showAllTops = false }) { Text("Close") } }
                )

                // every poster of the month (or year); tap one to open it
                Text("All ${list.size} movie${if (list.size == 1) "" else "s"}", color = Ink, fontFamily = Display, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(start = 4.dp, top = 12.dp))
                val perRow = if (yearMode) 5 else 4
                list.chunked(perRow).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        row.forEach { m -> PosterCell(m, Modifier.weight(1f)) { onOpen(m) } }
                        repeat(perRow - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
        Spacer(Modifier.height(110.dp))
    }
}

/** One Rewind number on a tonal shape. */
@Composable
private fun RewindTile(icon: ImageVector, shape: Shape, fill: Color, ink: Color, value: String, label: String, modifier: Modifier) {
    Row(modifier.clip(RoundedCornerShape(24.dp)).background(Surface1).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        ShapeIcon(icon, fill, ink, shape, 40.dp)
        Spacer(Modifier.width(12.dp))
        Column {
            Text(value, color = Ink, fontFamily = Display, fontSize = 27.sp, lineHeight = 29.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
            Text(label, color = Muted, fontSize = 12.sp, maxLines = 1)
        }
    }
}

/** A round previous / next button. */
@Composable
private fun StepButton(icon: ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(40.dp).clip(CircleShape).background(Surface2).clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Icon(icon, label, tint = if (enabled) Ink else Muted.copy(alpha = 0.4f)) }
}

@Composable
private fun PosterCell(m: Movie, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.aspectRatio(2f / 3f).clip(RoundedCornerShape(12.dp)).background(Ink.copy(alpha = 0.08f)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(m.title, color = Ink.copy(alpha = 0.8f), fontSize = 9.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(4.dp))
        if (m.posterPath.isNotBlank() && m.posterPath != "-") {
            AsyncImage("https://image.tmdb.org/t/p/w185${m.posterPath}", m.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
    }
}
