package com.alisttracker.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alisttracker.MainVM
import com.alisttracker.data.Lists
import com.alisttracker.data.Movie
import com.alisttracker.data.OptType
import com.alisttracker.data.Option

/** One line of a list: the saved item and the visits that use it, newest first. */
internal class ListLine(val option: Option, val visits: List<Movie>)

/**
 * A list as the Lists tab shows it, most used first; items used equally keep the list's own order.
 * A pair typed as one swag item on an old visit ("Poster + Pin") is left out when both halves are in the list,
 * because its visits already count for each of them. It is only hidden here: the saved list isn't touched.
 */
internal fun listLines(type: String, options: List<Option>, movies: List<Movie>): List<ListLine> {
    val kind = Lists.kind(type) ?: return emptyList()
    val mine = options.filter { it.type == type }
    val names = mine.map { it.value.lowercase() }.toSet()
    return mine.filter { o -> Lists.parts(type, o.value).let { p -> p.size < 2 || p.any { it.lowercase() !in names } } }
        .map { o -> ListLine(o, movies.filter { Lists.uses(type, kind.get(it), o.value) }.sortedWith(newestFirst)) }
        .sortedByDescending { it.visits.size }
}

/** How a ticket can be paid for: the value saved on the visit, and what it does to your savings. */
private val TicketKinds = listOf(
    "Yes" to "Free with your membership. Counts as saved.",
    "No" to "You paid for it. Counts as out of pocket.",
    "Gift Card" to "Paid with a gift card. Not counted as saved.",
    "Voucher" to "Paid with a voucher. Not counted as saved.",
)

private fun visitCount(n: Int) = if (n == 1) "1 visit" else "$n visits"

@Composable
fun ListsScreen(movies: List<Movie>, options: List<Option>, vm: MainVM, onOpen: (Movie) -> Unit) {
    var pendingDelete by remember { mutableStateOf<Option?>(null) }
    var visitsOf by remember { mutableStateOf<Pair<String, List<Movie>>?>(null) }
    var page by rememberSaveable { mutableIntStateOf(0) }
    val scroll = rememberScrollState()
    LaunchedEffect(page) { scroll.scrollTo(0) }
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp)) {
            PageTitle("Lists")
            Text("The choices in Log a visit. Tap one to see its visits.", fontSize = 14.sp, color = Muted)
        }
        EvenTabs(Lists.kinds.map { it.label.substringBefore(" /") } + "Tickets", page) { page = it }
        Column(Modifier.weight(1f).verticalScroll(scroll).padding(horizontal = 20.dp)) {
            val kind = Lists.kinds.getOrNull(page)
            if (kind != null) key(kind.type) {
                val lines = remember(options, movies, kind) { listLines(kind.type, options, movies) }
                AddLine(kind.type, options) { vm.addOption(kind.type, it) }
                Spacer(Modifier.height(10.dp))
                val max = lines.maxOfOrNull { it.visits.size } ?: 0
                lines.forEach { l ->
                    UseRow(l.option.value, l.visits.size, max, if (kind.type == OptType.FORMAT) formatColor(l.option.value) else T.primary,
                        onOpen = { visitsOf = l.option.value to l.visits }) {
                        IconButton(onClick = { pendingDelete = l.option }) { Icon(Icons.Default.Close, "Remove ${l.option.value}", tint = Muted, modifier = Modifier.size(20.dp)) }
                    }
                }
                if (lines.isEmpty()) Text("Nothing here yet. Add the first one above.", fontSize = 14.sp, color = Muted, modifier = Modifier.padding(vertical = 12.dp))
            } else {
                val amc = remember(movies) { movies.filter { it.amc }.groupBy { it.alist } }
                val max = amc.values.maxOfOrNull { it.size } ?: 0
                TicketKinds.forEach { (saved, note) ->
                    val visits = amc[saved].orEmpty().sortedWith(newestFirst)
                    UseRow(ticketLabel(saved), visits.size, max, aListColor(saved), note = note, onOpen = { visitsOf = ticketLabel(saved) to visits })
                }
                Text("These four stay as they are, because your savings are worked out from them.", fontSize = 13.sp, color = Muted, modifier = Modifier.padding(top = 10.dp))
            }
            Spacer(Modifier.height(110.dp))
        }
    }
    visitsOf?.let { (name, visits) -> VisitsPopup("$name · ${visitCount(visits.size)}", visits, onOpen) { visitsOf = null } }
    pendingDelete?.let { o ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Remove \"${o.value}\"?") },
            text = { Text("It disappears from the dropdowns. Movies already logged with it keep their value.") },
            confirmButton = { TextButton(onClick = { vm.deleteOption(o); pendingDelete = null }) { Text("Remove", color = Red) } },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Cancel") } }
        )
    }
}

/** One item: its name, a bar for how often you use it, and [end] (the remove button). Tap it to list the visits. */
@Composable
private fun UseRow(name: String, count: Int, max: Int, color: Color, note: String? = null, onOpen: () -> Unit, end: @Composable () -> Unit = {}) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(
            Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).then(if (count > 0) Modifier.clickable(onClickLabel = "Show visits", onClick = onOpen) else Modifier)
                .heightIn(min = 60.dp).padding(vertical = 9.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(name, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = if (count > 0) Ink else Muted, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text(if (count == 0) "Not used yet" else visitCount(count), fontSize = 14.sp, fontWeight = if (count > 0) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (count > 0) Ink else Muted, modifier = Modifier.padding(start = 12.dp))
            }
            if (note != null) Text(note, fontSize = 13.sp, color = Muted, modifier = Modifier.padding(top = 1.dp))
            if (count > 0 && max > 0) Box(Modifier.padding(top = 7.dp).fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(Surface2)) {
                Box(Modifier.fillMaxWidth((count.toFloat() / max).coerceIn(0.015f, 1f)).fillMaxHeight().clip(RoundedCornerShape(3.dp)).background(color))
            }
        }
        end()
    }
}

/** The box that adds to a list, with its + inside. */
@Composable
private fun AddLine(type: String, options: List<Option>, onAdd: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    val ctx = LocalContext.current
    fun add() {
        // same check for every list: tidy the name, refuse blanks and repeats (upper/lower case ignored)
        val r = Lists.checkNew(type, text, options)
        Toast.makeText(ctx, r.message, Toast.LENGTH_SHORT).show()
        val v = r.value
        if (v != null) { onAdd(v); text = "" }
    }
    val what = when (type) { OptType.THEATER -> "Add a theater"; OptType.FORMAT -> "Add a format"; OptType.LANGUAGE -> "Add a language"; else -> "Add swag" }
    FormField(text, { text = it.take(Lists.MAX_LEN) }, what, Modifier.fillMaxWidth(), keyboardOptions = NameKeyboard, keyboardActions = KeyboardActions(onDone = { add() }),
        trailingIcon = {
            Box(Modifier.padding(end = 8.dp).size(44.dp).clip(RoundedCornerShape(14.dp)).background(if (text.isBlank()) Color.Transparent else T.primary)
                .clickable(enabled = text.isNotBlank()) { add() }, contentAlignment = Alignment.Center) {
                Icon(Icons.Default.Add, what, tint = if (text.isBlank()) Muted else T.onPrimary)
            }
        })
}
