package com.alisttracker.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Redeem
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alisttracker.data.Lists
import com.alisttracker.data.OptType
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

/** For names typed into a list: "amc empire 25" starts each word with a capital, and Done closes the keyboard. */
internal val NameKeyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done)

/*
 * Pieces of the Log a visit form that keep it short as your lists grow:
 * a chip row that shows your most-used options and puts the rest behind "More",
 * a swag button with a pick-several sheet, and sections that fold to a one-line summary.
 */

/**
 * A text box with its label inside the box (a filled Material field). The outlined kind cut a dark notch
 * around its raised label ("Fee $"), which showed as a black patch on the grey fields.
 * [autoFocus] puts the cursor in it as soon as it appears, for a box that opens because "+ New" was tapped.
 */
@Composable
internal fun FormField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    minLines: Int = 1,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    isError: Boolean = false,
    highlight: Boolean = false,
    supportingText: String? = null,
    autoFocus: Boolean = false,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val requester = remember { FocusRequester() }
    val window = LocalWindowInfo.current
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(autoFocus) {
        if (!autoFocus) return@LaunchedEffect
        // a menu that was just tapped still holds the focus; ask once it has closed, or the request is lost
        snapshotFlow { window.isWindowFocused }.first { it }
        delay(120)
        runCatching { requester.requestFocus() }
        keyboard?.show()
    }
    val shape = RoundedCornerShape(16.dp)
    val edge = when {
        isError -> Modifier.border(1.5.dp, Red, shape)
        focused -> Modifier.border(2.dp, T.primary, shape)
        highlight -> Modifier.border(1.dp, T.primary, shape)
        else -> Modifier
    }
    Column(modifier) {
        TextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            singleLine = singleLine,
            minLines = minLines,
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            isError = isError,
            leadingIcon = leadingIcon,
            trailingIcon = trailingIcon,
            interactionSource = interaction,
            shape = shape,
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Surface2, unfocusedContainerColor = Surface2,
                errorContainerColor = Surface2, disabledContainerColor = Surface2,
                focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                errorIndicatorColor = Color.Transparent, disabledIndicatorColor = Color.Transparent,
            ),
            modifier = Modifier.fillMaxWidth().focusRequester(requester).then(edge),
        )
        if (supportingText != null)
            Text(supportingText, fontSize = 11.sp, color = Muted, modifier = Modifier.padding(start = 14.dp, top = 4.dp))
    }
}

/**
 * One-of-a-list as chips. Only your most-used options show (the chosen one always does); the rest wait behind
 * "More", which opens [onMore]'s sheet with every option, a search and "+ New". A short list shows in full
 * with "+ New" at the end, like before.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ChipChoice(
    label: String,
    value: String,
    ranked: List<String>,
    cap: Int = 5,
    trailing: (@Composable () -> Unit)? = null,
    onMore: () -> Unit,
    onChange: (String) -> Unit,
) {
    val shown = Lists.shortList(ranked, value, cap)
    val hidden = ranked.size - shown.size
    val inList = ranked.any { it.equals(value, ignoreCase = true) }
    val custom = value.isNotBlank() && !inList
    var adding by remember { mutableStateOf(false) }
    // what is being typed is kept apart from the choice, so passing a name already in the list on the way
    // ("IMAX" while typing "IMAX Laser") doesn't close the box, and an emptied box goes back to the last choice
    var draft by remember { mutableStateOf("") }
    var before by remember { mutableStateOf(if (inList) value else "") }
    LaunchedEffect(value) { if (inList && draft.isNotBlank() && !value.equals(draft.trim(), ignoreCase = true)) adding = false }   // picked from the sheet
    fun startNew() {
        if (inList) before = value
        draft = if (custom) value else ""
        adding = true
    }
    Text(label, color = Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        shown.forEach { o -> PickChip(o, o.equals(value, ignoreCase = true) && !adding) { adding = false; onChange(o) } }
        trailing?.invoke()
        if (hidden > 0) {
            // a name typed in (not in the list yet) stays on screen as its own chip; "+ New" itself is in the sheet
            if (custom) PickChip(value, true) { startNew() }
            MoreChip(hidden, onMore)
        } else PickChip(if (custom) value else "+ New", custom || adding) { startNew() }
    }
    if (adding || custom) FormField(
        if (adding) draft else value,
        { t -> draft = t.take(Lists.MAX_LEN); adding = true; onChange(draft.ifBlank { before }) },
        "New ${label.lowercase()}", Modifier.fillMaxWidth(), keyboardOptions = NameKeyboard, autoFocus = adding)
}

/** "+4 more", with an arrow, in the chip row. */
@Composable
private fun MoreChip(hidden: Int, onClick: () -> Unit) {
    Row(
        Modifier.height(44.dp).clip(RoundedCornerShape(14.dp))
            .border(1.dp, T.outline.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick).padding(start = 12.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("+$hidden more", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = T.primary, maxLines = 1)
        Icon(Icons.Default.KeyboardArrowDown, null, tint = T.primary, modifier = Modifier.size(18.dp))
    }
}

/** Every option of one list, most used first, with a search once the list is long. Tapping one picks it and closes. */
@Composable
internal fun OptionSheet(title: String, ranked: List<String>, chosen: String, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    var query by remember { mutableStateOf("") }
    SheetOverlay(
        onDismiss = onDismiss,
        header = { _ ->
            Text(title, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = Ink, modifier = Modifier.weight(1f).padding(start = 12.dp))
        }
    ) { close ->
        if (ranked.size > 8) FormField(
            query, { query = it }, "Search", Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            leadingIcon = { Icon(Icons.Default.Search, null, tint = Muted) })
        val q = query.trim()
        val list = if (q.isEmpty()) ranked else ranked.filter { it.contains(q, ignoreCase = true) }
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp)) {
            list.forEach { o ->
                SheetRow(o, o.equals(chosen, ignoreCase = true), check = false) { onPick(o); close(onDismiss) }
            }
            if (list.isEmpty()) Text("Nothing called \"$q\" yet", color = Muted, fontSize = 14.sp, modifier = Modifier.padding(16.dp))
        }
        NewItemRow(title.lowercase(), seed = q, known = ranked) { v -> onPick(v); close(onDismiss) }
    }
}

/**
 * Swag in the form: a single "+ Add swag" button while there is none (most visits), or what you got,
 * tappable to change it. The list itself is in [SwagSheet].
 */
@Composable
internal fun SwagField(value: String, onOpen: () -> Unit) {
    val items = Lists.parts(OptType.SWAG, value)
    if (items.isEmpty()) {
        Row(
            Modifier.height(40.dp).clip(RoundedCornerShape(50)).background(Surface2)
                .clickable(onClick = onOpen).padding(start = 14.dp, end = 18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.Add, null, tint = Ink, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Add swag", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Ink)
        }
    } else Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Surface2).clickable(onClick = onOpen)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Default.Redeem, null, tint = Muted, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text("Swag / freebies", color = Muted, fontSize = 11.sp)
            Text(items.joinToString(", "), color = Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.Default.Edit, "Change swag", tint = Muted, modifier = Modifier.size(20.dp))
    }
}

/** Tick everything you got; each tick saves straight away (like the Log's filters), Done just closes. */
@Composable
internal fun SwagSheet(ranked: List<String>, value: String, onDismiss: () -> Unit, onChange: (String) -> Unit) {
    val picked = remember { Lists.parts(OptType.SWAG, value).toMutableStateList() }
    // the list, plus anything on this visit that isn't in it (typed on an older version, or removed from Lists since)
    val all = remember { (ranked + picked.filter { p -> ranked.none { it.equals(p, ignoreCase = true) } }).toMutableStateList() }
    fun isOn(o: String) = picked.any { it.equals(o, ignoreCase = true) }
    fun publish() = onChange(Lists.joinParts(all.filter { isOn(it) }))
    SheetOverlay(
        onDismiss = onDismiss,
        header = { _ ->
            Text("Swag / freebies", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = Ink, modifier = Modifier.weight(1f).padding(start = 12.dp))
            if (picked.isNotEmpty()) TextButton(onClick = { picked.clear(); publish() }) {
                Text("Clear", color = T.primary, fontWeight = FontWeight.Bold)
            }
        }
    ) { close ->
        Text("Pick everything you got on this visit.", color = Muted, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 20.dp))
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp)) {
            all.forEach { o ->
                SheetRow(o, isOn(o), check = true) {
                    if (isOn(o)) picked.removeAll { it.equals(o, ignoreCase = true) } else picked.add(o)
                    publish()
                }
            }
        }
        NewItemRow("swag", seed = "", known = all) { v ->
            val existing = all.firstOrNull { it.equals(v, ignoreCase = true) }
            if (existing == null) all.add(v)
            if (!isOn(v)) picked.add(existing ?: v)
            publish()
        }
        Button(
            onClick = { close(onDismiss) },
            shape = RoundedCornerShape(50),
            colors = ButtonDefaults.buttonColors(containerColor = T.primary, contentColor = T.onPrimary),
            modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 12.dp).height(52.dp)
        ) { Text("Done", fontSize = 15.sp, fontWeight = FontWeight.Bold) }
    }
}

/** A row in a picker sheet: a tick box for pick-several lists, or a check on the chosen one for pick-one lists. */
@Composable
private fun SheetRow(text: String, on: Boolean, check: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(16.dp))
            .background(if (on && !check) T.secondaryContainer else Color.Transparent)
            .clickable(onClick = onClick).padding(horizontal = if (check) 4.dp else 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (check) Checkbox(on, onCheckedChange = null, colors = CheckboxDefaults.colors(checkedColor = T.primary, checkmarkColor = T.onPrimary),
            modifier = Modifier.padding(horizontal = 12.dp))
        Text(text, fontSize = 16.sp, color = if (on && !check) T.onSecondaryContainer else Ink,
            fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        if (on && !check) Icon(Icons.Default.Check, null, tint = T.onSecondaryContainer)
    }
}

/** "+ New …" at the bottom of a picker sheet; tapped, it becomes a box and an Add button. */
@Composable
private fun NewItemRow(what: String, seed: String, known: List<String>, onAdd: (String) -> Unit) {
    var typing by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf("") }
    fun add() {
        val v = Lists.clean(text)
        if (v.isEmpty()) return
        onAdd(known.firstOrNull { it.equals(v, ignoreCase = true) } ?: v)
        text = ""; typing = false
    }
    if (!typing) {
        TextButton(onClick = { text = seed; typing = true }, modifier = Modifier.padding(horizontal = 12.dp)) {
            Icon(Icons.Default.Add, null, tint = T.primary, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("New $what", color = T.primary, fontWeight = FontWeight.Bold)
        }
    } else Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        FormField(
            text, { text = it.take(Lists.MAX_LEN) }, "New $what", Modifier.weight(1f),
            autoFocus = true, keyboardOptions = NameKeyboard, keyboardActions = KeyboardActions(onDone = { add() }))
        Spacer(Modifier.width(8.dp))
        Button(
            onClick = { add() }, enabled = Lists.clean(text).isNotEmpty(),
            colors = ButtonDefaults.buttonColors(containerColor = T.primary, contentColor = T.onPrimary),
            modifier = Modifier.height(52.dp)
        ) { Text("Add", fontWeight = FontWeight.Bold) }
    }
}

/**
 * A form section that folds to its title and a one-line [summary] ("English · AMC theater").
 * Used for the parts of a visit that rarely change, so the form opens short.
 */
@Composable
internal fun FoldSection(title: String, accent: Color, summary: String, content: @Composable ColumnScope.() -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    val turn by animateFloatAsState(if (open) 180f else 0f, label = "fold")
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Surface1)) {
        Row(
            Modifier.fillMaxWidth().clickable { open = !open }
                .padding(start = 16.dp, end = 12.dp, top = 16.dp, bottom = if (open) 10.dp else 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(10.dp).clip(CookieShape).background(accent))
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Ink)
                if (!open) Text(summary, fontSize = 13.sp, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.Default.KeyboardArrowDown, if (open) "Fold $title" else "Open $title", tint = Muted, modifier = Modifier.rotate(turn))
        }
        AnimatedVisibility(open) {
            Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) { content() }
        }
    }
}
