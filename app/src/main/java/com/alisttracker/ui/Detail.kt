package com.alisttracker.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.alisttracker.MainVM
import com.alisttracker.data.Movie
import org.json.JSONObject
import java.util.Locale

private const val IMG = "https://image.tmdb.org/t/p/"

@Composable
fun MovieDetailScreen(m: Movie, vm: MainVM, onBack: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit) {
    var infoJson by remember(m.title) { mutableStateOf<String?>(null) }
    var loading by remember(m.title) { mutableStateOf(true) }
    var tick by remember(m.title) { mutableIntStateOf(0) }
    LaunchedEffect(m.title, tick) {
        loading = true
        infoJson = if (tick == 0) vm.loadInfo(m) else vm.refreshInfo(m)
        loading = false
    }
    val info = remember(infoJson) { infoJson?.let { runCatching { JSONObject(it) }.getOrNull() } }
    var confirmDelete by remember { mutableStateOf(false) }
    var showStub by remember { mutableStateOf(false) }
    var showPosters by remember { mutableStateOf(false) }
    BackHandler(onBack = onBack)

    val accent = formatColor(m.format)
    val poster = m.posterPath.takeIf { it.isNotBlank() && it != "-" } ?: info?.optString("poster", "")?.takeIf { it.isNotBlank() }
    val backdrop = info?.optString("backdrop", "").orEmpty()

    val rawTint = rememberPosterTint(poster?.let { "${IMG}w185$it" })
    val tint by animateColorAsState(rawTint ?: Color(0xFF2A2140), tween(700), label = "tint")
    val pageTop = lerpColor(Bg, tint, if (Pal.light) 0.18f else 0.32f)
    val allMovies by vm.movies.collectAsState()
    // how many times this movie has been seen; every visit of a movie seen more than once is a rewatch
    val timesSeen = remember(allMovies, m.title) { normTitle(m.title).let { t -> allMovies.count { normTitle(it.title) == t } } }
    val rewatch = timesSeen > 1
    var askAll by remember { mutableStateOf<Int?>(null) }
    askAll?.let { r ->
        RatingAllDialog(m.title, r, timesSeen, onAll = { vm.setRatingForAll(m, r); askAll = null }, onDismiss = { askAll = null })
    }
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(pageTop, Bg, Bg)))) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            // ---- hero: the backdrop (or poster) across the top, fading into the page, with the title on it ----
            Box(Modifier.fillMaxWidth().height(320.dp)) {
                val heroImg = backdrop.takeIf { it.isNotBlank() }?.let { "${IMG}w780$it" } ?: poster?.let { "${IMG}w500$it" }
                if (heroImg != null) {
                    AsyncImage(heroImg, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().clickable { showPosters = true })
                } else {
                    Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(accent.copy(alpha = 0.7f), tint, Bg))), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Theaters, null, tint = accent, modifier = Modifier.size(48.dp))
                    }
                }
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
                    0f to Color.Black.copy(alpha = 0.40f), 0.32f to Color.Transparent, 0.62f to pageTop.copy(alpha = 0.55f), 1f to pageTop)))
                Row(
                    Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically
                ) {
                    HeroButton(Icons.AutoMirrored.Filled.ArrowBack, "Back", onBack)
                    Spacer(Modifier.weight(1f))
                    HeroButton(Icons.Default.Image, "Change poster") { showPosters = true }
                    HeroButton(Icons.Default.ConfirmationNumber, "Ticket stub") { showStub = true }
                    HeroButton(Icons.Default.Refresh, "Fetch details again") { tick++ }
                    HeroButton(Icons.Default.Edit, "Edit visit", onEdit)
                }
                Column(Modifier.align(Alignment.BottomStart).padding(start = 20.dp, end = 20.dp, bottom = 4.dp)) {
                    Text(m.title, fontSize = 30.sp, lineHeight = 34.sp, fontWeight = FontWeight.ExtraBold, color = Ink, maxLines = 3)
                    val year = info?.optString("release", "").orEmpty().take(4)
                    val runtime = info?.optInt("runtime", 0) ?: 0
                    val tmdb = info?.optDouble("rating", 0.0) ?: 0.0
                    val genres = info?.optJSONArray("genres")?.let { g -> (0 until g.length()).map { g.getString(it) } }.orEmpty()
                    val facts = listOfNotNull(
                        year.ifBlank { null },
                        if (runtime > 0) "${runtime / 60}h ${runtime % 60}m" else null,
                        genres.take(2).joinToString(", ").ifBlank { null },
                        if (tmdb > 0) "★ " + String.format(Locale.US, "%.1f", tmdb) else null
                    ).joinToString(" · ")
                    if (facts.isNotBlank()) Text(facts, fontSize = 14.sp, color = InkSoft, modifier = Modifier.padding(top = 2.dp))
                }
            }

            Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // tags
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Chip(m.format.ifBlank { "Standard" }, accent)
                    if (m.threeD) Chip("3D", Color3D)
                    if (rewatch) TonalTag("Rewatch", T.tertiaryContainer, T.onTertiaryContainer)
                    if (m.language.isNotBlank() && m.language != "English") Chip(m.language, Orange)
                    if (m.amc) TonalTag(ticketLabel(m.alist), T.primaryContainer, T.onPrimaryContainer)
                }

                // your rating (tap a star to change it)
                Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Your rating", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
                    StarRating(m.rating, size = 34.dp) { r ->
                        val next = if (r == m.rating) 0 else r
                        vm.save(m.copy(rating = next))
                        if (timesSeen > 1) askAll = next
                    }
                }

                // when, where and the ticket, as one grouped list
                val whenText = listOfNotNull(prettyDate(m.date) + ", " + m.date.take(4), m.showtime.ifBlank { null }?.let { prettyTime(it) }).joinToString(" · ")
                val whereText = listOfNotNull(m.theater.ifBlank { null }, m.screen?.let { "Screen $it" }).joinToString(" · ")
                val ticketText = "${money(m.ticket)} + ${money(m.fee)} fee · ${ticketLabel(m.alist)}"
                val rows = listOfNotNull(
                    Triple(Icons.Default.DateRange, "When", whenText),
                    whereText.ifBlank { null }?.let { Triple(Icons.Default.Place, "Where", it) },
                    Triple(Icons.Default.ConfirmationNumber, "Ticket", ticketText),
                )
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    rows.forEachIndexed { i, (icon, label, value) ->
                        Row(
                            Modifier.fillMaxWidth().clip(segmentShape(i, rows.size)).background(Surface1).padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ShapeIcon(icon, Surface2, T.primary, CircleShape, 40.dp)
                            Spacer(Modifier.width(14.dp))
                            Column {
                                Text(label, fontSize = 12.sp, color = Muted)
                                Text(value, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Ink)
                            }
                        }
                    }
                }

                // what A-List saved on this visit
                if (m.alist == "Yes" && m.total > 0) {
                    val ink = T.onTertiaryContainer
                    HeroCard(fill = T.tertiaryContainer, padding = PaddingValues(horizontal = 18.dp, vertical = 14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ShapeIcon(Icons.Default.Savings, ink, T.tertiaryContainer, CookieShape, 40.dp)
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text("Saved ${money(m.total)}", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = ink)
                                Text(if (rewatch) "Seen $timesSeen times, covered by A-List" else "Covered by A-List", fontSize = 13.sp, color = ink.copy(alpha = 0.9f))
                            }
                        }
                    }
                }

                // notes
                if (m.notes.isNotBlank()) Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Surface1).padding(horizontal = 18.dp, vertical = 14.dp)) {
                    Text("Notes", fontSize = 12.sp, color = Muted)
                    Text(m.notes, fontSize = 15.sp, color = Ink, modifier = Modifier.padding(top = 3.dp))
                }

                // synopsis (with the tagline and director)
                Section("Synopsis", Red) {
                    val tagline = info?.optString("tagline", "").orEmpty()
                    if (tagline.isNotBlank()) Text("“$tagline”", fontStyle = FontStyle.Italic, color = Muted, fontSize = 14.sp, modifier = Modifier.padding(bottom = 8.dp))
                    val overview = info?.optString("overview", "").orEmpty()
                    Text(
                        when {
                            overview.isNotBlank() -> overview
                            loading -> "Loading details…"
                            else -> "No online details found. Check your internet connection and the TMDB key."
                        },
                        color = InkSoft, fontSize = 14.sp, lineHeight = 21.sp)
                    val director = info?.optString("director", "").orEmpty()
                    if (director.isNotBlank()) {
                        Spacer(Modifier.height(10.dp))
                        Text("DIRECTED BY", fontSize = 11.sp, color = Muted, letterSpacing = 1.sp, fontWeight = FontWeight.Bold)
                        Text(director, color = Ink, fontWeight = FontWeight.SemiBold)
                    }
                }

                // cast
                val cast = info?.optJSONArray("cast")
                if (cast != null && cast.length() > 0) {
                    Section("Cast", Blue) {
                        val people = (0 until cast.length()).map { cast.getJSONObject(it) }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(people) { p ->
                                Column(Modifier.width(80.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Box(Modifier.size(72.dp).clip(CircleShape).background(Surface2), contentAlignment = Alignment.Center) {
                                        Icon(Icons.Default.Person, null, tint = Muted)
                                        val photo = p.optString("photo", "")
                                        if (photo.isNotBlank() && photo != "null") {
                                            AsyncImage("${IMG}w185$photo", p.optString("name"), contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                        }
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    Text(p.optString("name"), color = Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 2)
                                    Text(p.optString("character"), color = Muted, fontSize = 11.sp, maxLines = 2)
                                }
                            }
                        }
                    }
                }

                // everything else you logged
                val conc = m.concItems()
                if (m.swag.isNotBlank() || conc.isNotEmpty() || !m.amc || m.language.isNotBlank()) Section("More details", accent) {
                    DetailRow("Format", if (m.threeD) "${m.format} · 3D" else m.format, accent)
                    DetailRow("Language", m.language)
                    DetailRow("Total value", money(m.total))
                    DetailRow("Swag", m.swag)
                    conc.forEach { DetailRow(it.what.ifBlank { "Concessions" }, money(it.price) + if (it.pay.isNotBlank()) " · ${it.pay}" else "") }
                    if (!m.amc) DetailRow("Counts toward A-List", "No (other theater)")
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onEdit, modifier = Modifier.weight(1f).height(52.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = T.secondaryContainer, contentColor = T.onSecondaryContainer)
                    ) { Icon(Icons.Default.Edit, null); Spacer(Modifier.width(6.dp)); Text("Edit", fontWeight = FontWeight.Bold) }
                    OutlinedButton(
                        onClick = { confirmDelete = true }, modifier = Modifier.weight(1f).height(52.dp),
                        border = BorderStroke(1.dp, T.outline)
                    ) { Icon(Icons.Default.Delete, null, tint = T.primary); Spacer(Modifier.width(6.dp)); Text("Delete", color = T.primary, fontWeight = FontWeight.Bold) }
                }
                Spacer(Modifier.navigationBarsPadding().height(16.dp))
            }
        }
    }

    if (showPosters) PosterPickerDialog(m, poster, vm, onDismiss = { showPosters = false })

    if (showStub) StubDialog(m, poster, onDismiss = { showStub = false })

    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("Delete \"${m.title}\"?") },
        text = { Text("This removes the visit from your log.") },
        confirmButton = { TextButton(onClick = { confirmDelete = false; onDelete() }) { Text("Delete", color = Red) } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } }
    )
}

@Composable
private fun DetailRow(label: String, value: String, valueColor: Color = Ink) {
    if (value.isBlank()) return
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.Top) {
        Text(label, color = Muted, fontSize = 13.sp, modifier = Modifier.width(130.dp))
        Text(value, color = valueColor, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
    }
}

/** Tappable 1-5 star row. Tapping the current rating again clears it (the caller decides). */
@Composable
fun StarRating(
    rating: Int, size: androidx.compose.ui.unit.Dp = 32.dp, modifier: Modifier = Modifier,
    arrangement: Arrangement.Horizontal = Arrangement.Start, onChange: (Int) -> Unit
) {
    Row(modifier, horizontalArrangement = arrangement) {
        for (i in 1..5) {
            Icon(
                Icons.Rounded.Star, "$i stars",
                tint = if (i <= rating) Gold else Hair,
                modifier = Modifier.size(size).clip(CircleShape).clickable { onChange(if (i == rating) 0 else i) }.padding(2.dp))
        }
    }
}

/** A round, see-through button on top of the poster. */
@Composable
private fun HeroButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Box(Modifier.size(44.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.42f)).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, label, tint = Color.White, modifier = Modifier.size(22.dp))
    }
}

/** How the ticket was covered, in plain words. */
internal fun ticketLabel(alist: String): String = when (alist) {
    "Yes" -> "A-List"
    "No" -> "Paid"
    else -> alist
}

/** After a rating changes on a movie that was seen more than once: give the same rating to every visit, or leave the others as they are. */
@Composable
internal fun RatingAllDialog(title: String, rating: Int, visits: Int, onAll: () -> Unit, onDismiss: () -> Unit) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (rating == 0) "Clear all ratings?" else "Rate all $visits visits?") },
        text = {
            Text(if (rating == 0) "Remove the rating from all $visits visits of $title?"
                 else "Give all $visits visits of $title ${"★".repeat(rating)}?")
        },
        confirmButton = { androidx.compose.material3.TextButton(onClick = onAll) { Text("All visits") } },
        dismissButton = { androidx.compose.material3.TextButton(onClick = onDismiss) { Text("Just this one") } }
    )
}
