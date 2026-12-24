package com.alisttracker.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.alisttracker.ReleaseReminders
import com.alisttracker.TicketReminders
import com.alisttracker.data.WatchItem
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

/** AMC usually opens sales in the morning. */
private val USUAL = LocalTime.of(10, 0)

/** Set, change or remove the time a watchlist movie's tickets go on sale. [onSave] gets epoch millis, 0 for none. */
@Composable
internal fun TicketSheet(w: WatchItem, onSave: (Long, Long) -> Unit, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val here = remember { ZoneId.systemDefault() }
    val offerEt = remember { Instant.now().let { here.rules.getOffset(it) != TicketReminders.ET.rules.getOffset(it) } }
    var inEt by remember { mutableStateOf(false) }
    val zone = if (inEt) TicketReminders.ET else here

    fun stored(ms: Long) = if (ms > 0) Instant.ofEpochMilli(ms).atZone(here) else null
    var day1 by remember { mutableStateOf(stored(w.saleAt)?.toLocalDate()) }
    var time1 by remember { mutableStateOf(stored(w.saleAt)?.toLocalTime() ?: USUAL) }
    var two by remember { mutableStateOf(w.saleAt2 > 0) }
    var day2 by remember { mutableStateOf(stored(w.saleAt2)?.toLocalDate()) }
    var time2 by remember { mutableStateOf(stored(w.saleAt2)?.toLocalTime() ?: USUAL) }
    var note by remember { mutableStateOf<String?>(null) }   // a problem, or what was read from a paste
    var bad by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf<String?>(null) }   // day1, time1, day2, time2

    var exact by remember { mutableStateOf(TicketReminders.canBeExact(ctx)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { exact = TicketReminders.canBeExact(ctx) }

    SheetOverlay(
        onDismiss = onDismiss,
        header = { _ ->
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text("Ticket alert", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = Ink)
                Text(w.title, fontSize = 14.sp, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (w.saleAt > 0) TextButton(onClick = { onSave(0L, 0L) }) { Text("Remove", color = Red, fontWeight = FontWeight.Bold) }
        }
    ) { close ->
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("When do tickets go on sale? You get a notification the evening before, 15 minutes before, and when sales open.", fontSize = 14.sp, color = Muted)
            OutlinedButton(onClick = {
                val now = Instant.now()
                val found = TicketReminders.parse(clipboard.getText()?.text.orEmpty(), now, here).map { it.atZone(here) }
                if (found.isEmpty()) {
                    bad = true
                    note = "No date and time found in what you copied. It should look like \"Jan 4 10AM ET\"."
                } else {
                    inEt = false
                    day1 = found[0].toLocalDate(); time1 = found[0].toLocalTime()
                    two = found.size > 1
                    if (two) { day2 = found[1].toLocalDate(); time2 = found[1].toLocalTime() }
                    bad = false
                    note = "Filled in from what you copied, in your time. Check it before you save."
                }
            }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.ContentPaste, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Paste an announcement")
            }
            SaleRow(if (two) "Premium screens (IMAX, Dolby)" else "Tickets on sale", day1, time1, { picking = "day1" }, { picking = "time1" })
            if (two) SaleRow("Standard screens", day2, time2, { picking = "day2" }, { picking = "time2" })
            TextButton(onClick = { two = !two; note = null }, contentPadding = PaddingValues(horizontal = 4.dp)) {
                Text(if (two) "Use one time for all tickets" else "Standard screens go on sale later? Add a second time", fontSize = 13.sp)
            }
            if (offerEt) Column {
                Text("These times are in", fontSize = 13.sp, color = Muted, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PickChip("My time", !inEt) { inEt = false }
                    PickChip("Eastern (ET)", inEt) { inEt = true }
                }
            }
            if (!exact && Build.VERSION.SDK_INT >= 31) Text(
                "Alerts may come late. Tap here and allow \"Alarms & reminders\" to get them on the minute.",
                fontSize = 13.sp, color = Gold,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable {
                    runCatching { ctx.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${ctx.packageName}"))) }
                }.padding(vertical = 6.dp)
            )
            note?.let { Text(it, fontSize = 13.sp, color = if (bad) Red else Green) }
        }
        Button(
            onClick = {
                val first = day1?.atTime(time1)?.atZone(zone)?.toInstant()
                val second = if (two) day2?.atTime(time2)?.atZone(zone)?.toInstant() else null
                val wrong = if (two && first != null && second == null) "Pick the date standard tickets go on sale."
                    else TicketReminders.problem(first, second, Instant.now())
                if (wrong != null || first == null) { bad = true; note = wrong }
                else close { onSave(first.toEpochMilli(), second?.toEpochMilli() ?: 0L) }
            },
            shape = RoundedCornerShape(50),
            colors = ButtonDefaults.buttonColors(containerColor = T.primary, contentColor = T.onPrimary),
            modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 12.dp).height(52.dp)
        ) { Text("Save ticket alert", fontSize = 15.sp, fontWeight = FontWeight.Bold) }
    }

    when (val p = picking) {
        "day1", "day2" -> PickDay(if (p == "day1") day1 else day2 ?: day1, { picking = null }) { if (p == "day1") day1 = it else day2 = it; note = null }
        "time1", "time2" -> PickTime(if (p == "time1") time1 else time2, { picking = null }) { if (p == "time1") time1 = it else time2 = it; note = null }
    }
}

/** Asks for the notification permission once a ticket alert has been saved without it. */
@Composable
internal fun rememberAskToNotify(onAllowed: () -> Unit): () -> Unit {
    val ctx = LocalContext.current
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) onAllowed()
        else android.widget.Toast.makeText(ctx, "Saved, but notifications are off for A-List Tracker, so the alert can't show.", android.widget.Toast.LENGTH_LONG).show()
    }
    return {
        if (!ReleaseReminders.canNotify(ctx)) {
            if (Build.VERSION.SDK_INT >= 33) ask.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            else android.widget.Toast.makeText(ctx, "Saved, but notifications are off for A-List Tracker, so the alert can't show.", android.widget.Toast.LENGTH_LONG).show()
        }
    }
}

@Composable
private fun SaleRow(label: String, day: LocalDate?, time: LocalTime, onDay: () -> Unit, onTime: () -> Unit) {
    Column {
        Text(label, fontSize = 13.sp, color = Muted, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SaleBox(day?.let { TicketReminders.prettyDay(it) } ?: "Pick a date", day == null, Modifier.weight(1.3f), onDay)
            SaleBox(TicketReminders.prettyTime(time), false, Modifier.weight(1f), onTime)
        }
    }
}

@Composable
private fun SaleBox(text: String, empty: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Text(
        text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = if (empty) Muted else Ink, maxLines = 1,
        modifier = modifier.clip(RoundedCornerShape(14.dp)).background(Surface2).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 14.dp)
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PickDay(now: LocalDate?, onDismiss: () -> Unit, onPick: (LocalDate) -> Unit) {
    val st = rememberDatePickerState(initialSelectedDateMillis = now?.atStartOfDay()?.toInstant(ZoneOffset.UTC)?.toEpochMilli())
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                st.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                onDismiss()
            }) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    ) { DatePicker(state = st) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PickTime(now: LocalTime, onDismiss: () -> Unit, onPick: (LocalTime) -> Unit) {
    val ts = rememberTimePickerState(initialHour = now.hour, initialMinute = now.minute, is24Hour = false)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tickets go on sale at") },
        text = { TimePicker(state = ts) },
        confirmButton = { TextButton(onClick = { onPick(LocalTime.of(ts.hour, ts.minute)); onDismiss() }) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
