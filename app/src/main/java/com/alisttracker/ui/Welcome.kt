package com.alisttracker.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alisttracker.data.Lists

/**
 * The first start of a new account: the AMC theaters the person goes to, and their A-List plan (monthly price and
 * the day AMC charges it). Shown once, after the first sync has found an account with no movies and no theaters.
 * Everything here can be changed later (Lists tab, Stats → Money), and Skip leaves it all for later.
 *
 * [onTheaters] gets the theaters typed in, [onPlan] the price and charge day (only when both were filled in),
 * and [onDone] runs last, whichever way the sheet was closed.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WelcomeSheet(onTheaters: (List<String>) -> Unit, onPlan: (price: Double, day: Int) -> Unit, onDone: () -> Unit) {
    val theaters = remember { mutableStateListOf<String>() }
    var typed by remember { mutableStateOf("") }
    var price by remember { mutableStateOf("") }
    var day by remember { mutableStateOf("") }
    fun addTyped() {
        val t = Lists.clean(typed)
        if (t.isNotEmpty() && theaters.none { it.equals(t, ignoreCase = true) }) theaters += t
        typed = ""
    }
    val priceVal = price.replace(",", ".").toDoubleOrNull()
    val dayVal = day.toIntOrNull()
    val planStarted = price.isNotBlank() || day.isNotBlank()
    val priceOk = priceVal != null && priceVal > 0
    val dayOk = dayVal != null && dayVal in 1..31
    val planOk = !planStarted || (priceOk && dayOk)
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = Surface2, unfocusedContainerColor = Surface2,
        focusedBorderColor = T.primary, unfocusedBorderColor = Color.Transparent)

    SheetOverlay(
        onDismiss = onDone, dismissOnScrimTap = false, dragToDismiss = false,
        header = { close ->
            Text("Welcome", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = Ink, modifier = Modifier.weight(1f).padding(start = 12.dp))
            TextButton(onClick = { close(onDone) }) { Text("Skip", color = T.primary, fontWeight = FontWeight.Bold) }
        }
    ) { close ->
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Two quick things so your numbers are right from your first movie. Both can be changed later in Settings.", color = Muted, fontSize = 14.sp)

            // ---- the theaters they go to ----
            Text("Your AMC theaters", color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    typed, { typed = it.take(Lists.MAX_LEN) }, singleLine = true,
                    placeholder = { Text("e.g. AMC Empire 25", color = Muted) },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { addTyped() }),
                    shape = RoundedCornerShape(16.dp), colors = fieldColors, modifier = Modifier.weight(1f)
                )
                FilledTonalIconButton(onClick = { addTyped() }, enabled = typed.isNotBlank(), modifier = Modifier.size(52.dp)) {
                    Icon(Icons.Default.Add, "Add theater")
                }
            }
            if (theaters.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                theaters.forEach { t -> RemovableChip(t) { theaters.remove(t) } }
            }
            Text("Use the name AMC shows, like AMC Lincoln Square 13. Add every one you go to; more can be added any time.",
                color = Muted, fontSize = 12.sp)

            // ---- their plan ----
            Text("Your A-List plan", color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    price, { price = it.take(8) }, label = { Text("Monthly price $") }, singleLine = true,
                    isError = planStarted && !priceOk,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                    shape = RoundedCornerShape(16.dp), colors = fieldColors, modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    day, { day = it.filter { c -> c.isDigit() }.take(2) }, label = { Text("Charged on day") }, singleLine = true,
                    isError = planStarted && !dayOk,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                    shape = RoundedCornerShape(16.dp), colors = fieldColors, modifier = Modifier.weight(1f)
                )
            }
            Text(
                if (planOk) "Both are in the AMC app under your A-List membership. Your latest payment is recorded now, then one is added every month on that day."
                else "Fill in both: a price above \$0 and a day from 1 to 31.",
                color = if (planOk) Muted else Red, fontSize = 12.sp)
            Spacer(Modifier.height(4.dp))
        }
        Button(
            onClick = {
                addTyped()
                val picked = theaters.toList()
                val plan = if (planStarted && priceVal != null && dayVal != null) priceVal to dayVal else null
                close {
                    if (picked.isNotEmpty()) onTheaters(picked)
                    plan?.let { (p, d) -> onPlan(p, d) }
                    onDone()
                }
            },
            enabled = planOk,
            shape = RoundedCornerShape(50),
            colors = ButtonDefaults.buttonColors(containerColor = T.primary, contentColor = T.onPrimary),
            modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 12.dp).height(52.dp)
        ) { Text("Get started", fontSize = 15.sp, fontWeight = FontWeight.Bold) }
    }
}

/** A chosen theater with an × to take it off the list again. */
@Composable
private fun RemovableChip(label: String, onRemove: () -> Unit) {
    Row(
        Modifier.height(36.dp).clip(RoundedCornerShape(10.dp)).background(T.secondaryContainer).padding(start = 12.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = T.onSecondaryContainer, maxLines = 1)
        Box(Modifier.padding(start = 2.dp).size(28.dp).clip(CircleShape).clickable(onClick = onRemove), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.Close, "Remove $label", tint = T.onSecondaryContainer, modifier = Modifier.size(16.dp))
        }
    }
}
