package com.alisttracker.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alisttracker.data.Movie

/*
 * Ties. Wherever a stat names one winner (biggest month, top format, longest gap...), several can share it.
 * The rule everywhere: the row shows the most recent of them plus "+N more", and tapping it opens a popup
 * that lists every one, newest first.
 */

/** One entry in a popup list: a headline, a muted line under it, and the visit it opens, if any. */
internal class TieItem(val title: String, val sub: String = "", val movie: Movie? = null)

/** Newest visit first: by date, then showtime, then the order it was logged. */
internal val newestFirst: Comparator<Movie> =
    compareByDescending<Movie> { it.date }.thenByDescending { it.showtime }.thenByDescending { it.id }

/** The most recent visit in a list. */
internal fun List<Movie>.newest(): Movie? = minWithOrNull(newestFirst)

/** Money compared to the cent, so two $37.99 tickets count as a tie. */
internal fun cents(x: Double): Long = Math.round(x * 100)

/** Every item sharing the highest key, in the order given. */
internal fun <T, K : Comparable<K>> List<T>.allMaxBy(key: (T) -> K): List<T> {
    if (isEmpty()) return emptyList()
    val best = maxOf(key)
    return filter { key(it) == best }
}

/** Every item sharing the lowest key, in the order given. */
internal fun <T, K : Comparable<K>> List<T>.allMinBy(key: (T) -> K): List<T> {
    if (isEmpty()) return emptyList()
    val best = minOf(key)
    return filter { key(it) == best }
}

/** Groups tied for the most visits, the one visited most recently first. */
internal fun <K> Map<K, List<Movie>>.mostVisited(): List<Map.Entry<K, List<Movie>>> {
    val best = values.maxOfOrNull { it.size } ?: return emptyList()
    return entries.filter { it.value.size == best && it.value.isNotEmpty() }
        .sortedWith(compareBy<Map.Entry<K, List<Movie>>, Movie>(newestFirst) { e -> e.value.newest()!! })
}

/** In a list cut to its first [cap] rows: the rows left out that tie with the last row shown. */
internal fun <T> List<T>.tiedPastCap(cap: Int, count: (T) -> Int): List<T> {
    if (cap <= 0 || size <= cap) return emptyList()
    val last = count(this[cap - 1])
    return drop(cap).filter { count(it) == last }
}

/** Movie titles in the order they were watched, for a popup's second line. */
internal fun titlesInOrder(visits: List<Movie>): String =
    visits.sortedWith(compareBy<Movie>({ it.date }, { it.showtime }, { it.id })).joinToString(", ") { it.title }

/** "+N more" in the accent colour, after the first of several ties. Draws nothing when there is no tie. */
@Composable
internal fun MoreLabel(n: Int, modifier: Modifier = Modifier, size: Int = 13) {
    if (n > 0) Text("+$n more", color = T.primary, fontSize = size.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = modifier)
}

/**
 * Popup listing every tie: the first [limit], then "Show all N", like Top rated on the recap.
 * An entry that carries a visit opens that movie's page when tapped (back returns to the same stats page).
 */
@Composable
internal fun TiePopup(
    title: String, items: List<TieItem>, note: String? = "Newest first", limit: Int = 5,
    onOpen: ((Movie) -> Unit)? = null, onDismiss: () -> Unit
) {
    var showAll by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (note != null) Text(note, color = Muted, fontSize = 12.sp)
                (if (showAll) items else items.take(limit)).forEach { item ->
                    val m = item.movie
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                            .then(if (m != null && onOpen != null) Modifier.clickable { onDismiss(); onOpen(m) } else Modifier)
                            .padding(vertical = 4.dp)
                    ) {
                        Text(item.title, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                        if (item.sub.isNotBlank()) Text(item.sub, color = Muted, fontSize = 12.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (!showAll && items.size > limit) TextButton(onClick = { showAll = true }) { Text("Show all ${items.size}") }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

/**
 * Under a list cut to its top rows: "+3 more with 2 movies" when rows left out tie with the last one shown.
 * Tap it to see them.
 */
@Composable
internal fun TiedTailLine(hidden: List<TieItem>, line: String, popupTitle: String) {
    if (hidden.isEmpty()) return
    var open by remember { mutableStateOf(false) }
    Text(
        line, color = T.primary, fontSize = 13.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { open = true }.padding(vertical = 6.dp)
    )
    if (open) TiePopup(popupTitle, hidden, note = null) { open = false }
}

/** "Sat, Dec 19, 2026 · AMC Lincoln Square 13 · IMAX 70mm", the second line of a visit in a popup. */
internal fun visitLine(m: Movie): String =
    listOf("${prettyDate(m.date)}, ${m.date.take(4)}", m.theater, m.format.ifBlank { "Standard" }).filter { it.isNotBlank() }.joinToString(" · ")

/** A popup of visits behind a number or a bar, newest first; tap one to open its movie page. */
@Composable
internal fun VisitsPopup(title: String, visits: List<Movie>, onOpen: (Movie) -> Unit, onDismiss: () -> Unit) {
    TiePopup(
        title, visits.sortedWith(newestFirst).map { TieItem(it.title, visitLine(it), it) },
        note = "Newest first · tap one to open it", limit = 10, onOpen = onOpen, onDismiss = onDismiss
    )
}
