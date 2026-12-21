package com.alisttracker.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import com.alisttracker.MainVM
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.border
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.ConfirmationNumber
import androidx.compose.material.icons.filled.Theaters
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class GradientPreset(val name: String, val colors: List<Color>)

/** Background gradients the user can pick in Settings (top → bottom). */
val GradientPresets = listOf(
    GradientPreset("Ocean Blue", listOf(Color(0xFF1E78C2), Color(0xFF0B2F52), Color(0xFF081426))),
    GradientPreset("Violet Night", listOf(Color(0xFF7B3FD6), Color(0xFF2D1759), Color(0xFF110A24))),
    GradientPreset("Teal Lagoon", listOf(Color(0xFF14A39A), Color(0xFF0B4A52), Color(0xFF07191F))),
    GradientPreset("Crimson Cinema", listOf(Color(0xFFD62F45), Color(0xFF5A1426), Color(0xFF1C0910))),
    GradientPreset("Emerald", listOf(Color(0xFF1FA463), Color(0xFF0D4A33), Color(0xFF07201A))),
    GradientPreset("Sunset", listOf(Color(0xFFF2784B), Color(0xFF8E2F5A), Color(0xFF2A1238))),
    GradientPreset("Midnight", listOf(Color(0xFF2B2F4A), Color(0xFF14172A), Color(0xFF0B0B12))),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(vm: MainVM, movieCount: Int, onRefetch: () -> Unit, onOpenLists: () -> Unit = {}, onBack: () -> Unit) {
    var page by rememberSaveable { mutableStateOf("main") }
    BackHandler(onBack = onBack)
    BackHandler(enabled = page != "main") { page = "main" }
    var confirm by remember { mutableStateOf(false) }
    var dupList by remember { mutableStateOf<List<com.alisttracker.data.Movie>?>(null) }
    var rewatchFix by remember { mutableStateOf<List<com.alisttracker.data.Movie>?>(null) }
    var pendingRestore by remember { mutableStateOf<android.net.Uri?>(null) }
    var confirmOut by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var working by remember { mutableStateOf(false) }
    var editPlan by remember { mutableStateOf(false) }
    val ctx = LocalContext.current
    // reminders (see Reminders.kt); notifications need the app's permission on Android 13 and later
    var rateOn by remember { mutableStateOf(com.alisttracker.Reminders.rateOn(ctx)) }
    var streakOn by remember { mutableStateOf(com.alisttracker.Reminders.streakOn(ctx)) }
    var adsMin by remember { mutableIntStateOf(com.alisttracker.Reminders.adsMinutes(ctx)) }
    var notifOn by remember { mutableStateOf(com.alisttracker.ReleaseReminders.canNotify(ctx)) }
    var askedNotif by remember { mutableStateOf(false) }
    val askNotif = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { notifOn = com.alisttracker.ReleaseReminders.canNotify(ctx) }
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) { notifOn = com.alisttracker.ReleaseReminders.canNotify(ctx) }
    fun turnOnNotifications() {
        if (android.os.Build.VERSION.SDK_INT >= 33 && !askedNotif) { askedNotif = true; askNotif.launch(android.Manifest.permission.POST_NOTIFICATIONS) }
        else runCatching {
            ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, ctx.packageName))
        }
    }
    val scope = rememberCoroutineScope()
    val user by vm.user.collectAsState()
    val status by vm.cloud.status.collectAsState()
    val backupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            val n = runCatching { vm.backupTo(uri) }.getOrNull()
            Toast.makeText(ctx, if (n != null) "Backed up $n movies" else "Backup failed", Toast.LENGTH_LONG).show()
        }
    }
    val xlsxLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")) { uri ->
        if (uri != null) scope.launch {
            val n = runCatching { vm.exportXlsx(uri) }.getOrNull()
            Toast.makeText(ctx, if (n != null) "Exported $n movies" else "Export failed", Toast.LENGTH_LONG).show()
        }
    }
    val restoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) pendingRestore = uri }
    val dateStamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    val version = com.alisttracker.BuildConfig.VERSION_NAME

    Box(Modifier.fillMaxSize().appBackdrop()) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { if (page == "main") onBack() else page = "main" }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Ink) }
                Text(when (page) {
                    "account" -> "Account"; "colors" -> "Theme"; "data" -> "Data and backup"
                    "movies" -> "Movie data"; "help" -> "Help and about"; "reminders" -> "Reminders"; else -> "Settings" },
                    fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, color = Ink)
            }
            Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when (page) {
                    "account" -> {
                        SetCard {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                ProfileAvatar(user?.photoUrl?.toString(), (user?.displayName?.firstOrNull() ?: user?.email?.firstOrNull() ?: '?'), 56.dp)
                                Column(Modifier.weight(1f)) {
                                    Text(user?.displayName?.ifBlank { null } ?: com.alisttracker.data.Auth.signInLabel(user), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Ink)
                                    Text(user?.email ?: "", fontSize = 14.sp, color = Muted, maxLines = 1)
                                }
                            }
                        }
                        SetCard {
                            SetTitle("Sync")
                            Text("Your movies are saved in your account and appear on every phone you sign in to. Changes sync by themselves, even after being offline.", fontSize = 13.sp, color = Muted)
                            Spacer(Modifier.height(6.dp))
                            Text(status, fontSize = 12.sp, color = Muted)
                            Spacer(Modifier.height(8.dp))
                            Button(onClick = { vm.cloud.poke() }) { Text("Sync now") }
                        }
                        SetCard {
                            SetTitle("Account")
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                OutlinedButton(onClick = { confirmOut = true }, enabled = !working) { Text("Sign out") }
                                TextButton(onClick = { confirmDelete = true }, enabled = !working) { Text(if (working) "Working…" else "Delete account", color = Red) }
                            }
                            if (com.alisttracker.data.Auth.hasPassword(user)) TextButton(enabled = !working, contentPadding = PaddingValues(vertical = 8.dp), onClick = {
                                val email = user?.email.orEmpty()
                                working = true
                                scope.launch {
                                    com.alisttracker.data.EmailAuth.sendReset(email)
                                        .onSuccess { Toast.makeText(ctx, "We sent a link to $email. Check spam too.", Toast.LENGTH_LONG).show() }
                                        .onFailure { Toast.makeText(ctx, com.alisttracker.data.EmailAuth.describe(it), Toast.LENGTH_LONG).show() }
                                    working = false
                                }
                            }) { Text("Change password") }
                        }
                    }
                    "colors" -> {
                        val ctx = LocalContext.current
                        if (Pal.wallpaperAvailable) SetCard {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                ShapeIcon(Icons.Default.Palette, T.secondaryContainer, T.onSecondaryContainer, CookieShape, 40.dp)
                                Spacer(Modifier.width(14.dp))
                                Column(Modifier.weight(1f)) {
                                    Text("Wallpaper colors", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Ink)
                                    Text(
                                        if (Pal.mode == Mode.Sky) "Not used with Sky, which keeps its own colors."
                                        else "Take the colors from your phone's wallpaper (Material You).",
                                        fontSize = 13.sp, color = Muted)
                                }
                                Spacer(Modifier.width(8.dp))
                                Switch(
                                    Pal.wallpaper, { Pal.setWallpaper(ctx, it) }, enabled = Pal.mode != Mode.Sky,
                                    thumbContent = if (Pal.wallpaper) { { Icon(Icons.Default.Check, null, modifier = Modifier.size(SwitchDefaults.IconSize)) } } else null
                                )
                            }
                        }
                        SetCard {
                            Text("Choose how the app looks. Movie pages always take their colors from the poster.", fontSize = 13.sp, color = Muted)
                            Spacer(Modifier.height(8.dp))
                            listOf(Mode.Dark, Mode.Black, Mode.Light, Mode.Sky).chunked(2).forEach { pair ->
                                Row(Modifier.padding(vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    pair.forEach { m -> ModeCard(m, Pal.mode == m, Modifier.weight(1f)) { Pal.setMode(ctx, m) } }
                                }
                            }
                        }
                        if (Pal.mode == Mode.Sky) SetCard {
                            SetTitle("Sky")
                            Text("The same skies as in Budget Tracker. Pick the one behind every tab.", fontSize = 13.sp, color = Muted)
                            Spacer(Modifier.height(8.dp))
                            Sky.entries.forEach { k ->
                                val chosen = k == Pal.sky
                                val onSky = if (k.dark) Color.White else Color(0xFF0F1B3D)
                                Row(
                                    Modifier.fillMaxWidth().padding(vertical = 5.dp).clip(RoundedCornerShape(14.dp))
                                        .border(BorderStroke(if (chosen) 2.dp else 0.dp, onSky), RoundedCornerShape(14.dp))
                                        .background(Brush.horizontalGradient(k.stops))
                                        .clickable { Pal.setSky(ctx, k) }.padding(horizontal = 16.dp, vertical = 16.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(k.label, color = onSky, fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.weight(1f))
                                    if (chosen) Icon(Icons.Default.Check, null, tint = onSky)
                                    else Text(k.altitude, color = onSky.copy(alpha = 0.8f), fontSize = 12.sp)
                                }
                            }
                        }
                    }
                    "data" -> {
                        SetCard {
                            SetTitle("Backup and restore")
                            Text("Save all your movies, payments and lists to one file, an extra copy on top of your account. In the file picker choose Google Drive or Downloads. Restore reads that file back.", fontSize = 13.sp, color = Muted)
                            Spacer(Modifier.height(8.dp))
                            Button(onClick = { backupLauncher.launch("alist-backup-$dateStamp.json") }) { Text("Back up now") }
                            Spacer(Modifier.height(6.dp))
                            // any file type: Drive can label a backup .json differently, and restoreFrom checks the file anyway
                            OutlinedButton(onClick = { restoreLauncher.launch(arrayOf("*/*")) }) { Text("Restore from a backup") }
                        }
                        SetCard {
                            SetTitle("Export to spreadsheet")
                            Text("One Excel file laid out like your tracker sheet: a summary, your movie log, other theatres and membership payments. Opens in Excel and Google Sheets. It's only a copy.", fontSize = 13.sp, color = Muted)
                            Spacer(Modifier.height(8.dp))
                            Button(onClick = { xlsxLauncher.launch("A-List-Tracker-$dateStamp.xlsx") }) { Text("Export to Excel (.xlsx)") }
                        }
                    }
                    "movies" -> {
                        SetCard {
                            SetTitle("Posters and details")
                            Text("Posters, cast and synopsis come from TMDB. If something looks wrong everywhere, download it all again.", fontSize = 13.sp, color = Muted)
                            Spacer(Modifier.height(8.dp))
                            Button(onClick = { confirm = true }) {
                                Text("Re-download all posters and details")
                            }
                        }
                        SetCard {
                            SetTitle("Fix duplicates")
                            Text("Finds movies that were added twice with dates one day apart and removes the extra copies.", fontSize = 13.sp, color = Muted)
                            Spacer(Modifier.height(8.dp))
                            OutlinedButton(onClick = { scope.launch { dupList = vm.findDuplicates() } }) { Text("Find duplicate movies") }
                        }
                        SetCard {
                            SetTitle("Rewatch ratings")
                            Text("Gives every unrated visit of a movie you rated on another visit the rating of your first rated viewing. Ratings you already set are never changed.", fontSize = 13.sp, color = Muted)
                            Spacer(Modifier.height(8.dp))
                            OutlinedButton(onClick = { scope.launch { rewatchFix = vm.missingRewatchRatings() } }) { Text("Fill missing rewatch ratings") }
                        }
                    }
                    "help" -> {
                        SetCard {
                            SetTitle("Feedback")
                            Text("Something wrong, or an idea? Opens your email app with the app version filled in. Nothing is sent until you press Send.", fontSize = 13.sp, color = Muted)
                            Spacer(Modifier.height(8.dp))
                            OutlinedButton(onClick = { sendFeedback(ctx, version) }) { Text("Email feedback") }
                            Text("App version $version", fontSize = 12.sp, color = Muted, modifier = Modifier.padding(top = 8.dp))
                        }
                        SetCard {
                            SetTitle("Privacy")
                            Text("What is stored, and how to delete it.", fontSize = 13.sp, color = Muted)
                            Spacer(Modifier.height(8.dp))
                            OutlinedButton(onClick = {
                                ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(PRIVACY_URL)))
                            }) { Text("Open privacy policy") }
                        }
                        SetCard {
                            Text("A-List Tracker · $movieCount movies logged", color = Ink)
                            Text("Unofficial personal project, not affiliated with AMC Theatres. Movie data from TMDB.", fontSize = 12.sp, color = Muted, modifier = Modifier.padding(top = 4.dp))
                        }
                    }
                    "reminders" -> {
                        if (!notifOn) SetCard {
                            SetTitle("Notifications are off")
                            Text("A-List Tracker can't show reminders until notifications are allowed for it.", fontSize = 13.sp, color = Muted)
                            Spacer(Modifier.height(8.dp))
                            Button(onClick = { turnOnNotifications() }) { Text("Allow notifications") }
                        }
                        SetCard {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("Rate after the show", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Ink)
                                    Text("For a movie you logged ahead, a \"How was it?\" notification once it should be over: showtime + ads + the movie's length + 10 minutes. A late show asks at 9 AM.",
                                        fontSize = 13.sp, color = Muted)
                                }
                                Spacer(Modifier.width(10.dp))
                                Switch(rateOn, { on ->
                                    rateOn = on; com.alisttracker.Reminders.setRateOn(ctx, on)
                                    if (on && !notifOn) turnOnNotifications()
                                    if (on) com.alisttracker.Reminders.syncRatePrompts(ctx, vm.movies.value, vm.runtimes.value)
                                })
                            }
                            if (rateOn) {
                                Spacer(Modifier.height(12.dp))
                                Text("Ads and trailers before the movie", fontSize = 14.sp, color = Ink)
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    OutlinedButton(onClick = { adsMin = (adsMin - 5).coerceAtLeast(0); com.alisttracker.Reminders.setAdsMinutes(ctx, adsMin)
                                        com.alisttracker.Reminders.syncRatePrompts(ctx, vm.movies.value, vm.runtimes.value) }, enabled = adsMin > 0) { Text("−") }
                                    Text("$adsMin min", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.padding(horizontal = 16.dp))
                                    OutlinedButton(onClick = { adsMin = (adsMin + 5).coerceAtMost(45); com.alisttracker.Reminders.setAdsMinutes(ctx, adsMin)
                                        com.alisttracker.Reminders.syncRatePrompts(ctx, vm.movies.value, vm.runtimes.value) }, enabled = adsMin < 45) { Text("+") }
                                }
                                Text("AMC usually runs 20–30 minutes.", fontSize = 12.sp, color = Muted)
                            }
                        }
                        SetCard {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("Wednesday streak reminder", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Ink)
                                    Text("At 6 PM on Wednesday, if there's no movie yet in this A-List week (Friday to Thursday), a reminder to watch one by Thursday and keep your streak.",
                                        fontSize = 13.sp, color = Muted)
                                }
                                Spacer(Modifier.width(10.dp))
                                Switch(streakOn, { on ->
                                    streakOn = on; com.alisttracker.Reminders.setStreakOn(ctx, on)
                                    if (on && !notifOn) turnOnNotifications()
                                })
                            }
                        }
                        SetCard {
                            SetTitle("Watchlist releases")
                            Text("Movies on your watchlist remind you the day before they open and on opening day.", fontSize = 13.sp, color = Muted)
                        }
                    }
                    else -> {
                        // who is signed in, as the page's headline card
                        val ink = T.onPrimaryContainer
                        HeroCard(padding = PaddingValues(16.dp), onClick = { page = "account" }) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                val shown = user?.displayName?.substringBefore(' ').orEmpty()
                                ProfileAvatar(user?.photoUrl?.toString(), shown.firstOrNull() ?: user?.email?.firstOrNull() ?: '?', 52.dp)
                                Column(Modifier.weight(1f)) {
                                    Text(shown.ifBlank { "Your account" }, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = ink)
                                    Text(if (status.startsWith("Synced")) "Synced · $movieCount movies" else (user?.email ?: com.alisttracker.data.Auth.signInLabel(user)),
                                        fontSize = 13.sp, color = ink.copy(alpha = 0.9f), maxLines = 1)
                                }
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = ink)
                            }
                        }
                        // ---- the look, right here: Dark / Black / Light / Sky, wallpaper colours and the skies ----
                        SetLabel("Look")
                        val modes = listOf(Mode.Dark, Mode.Black, Mode.Light, Mode.Sky)
                        ConnectedButtonGroup(modes.map { it.name }, modes.indexOf(Pal.mode), { Pal.setMode(ctx, modes[it]) }, fontSize = 13)
                        val lookRows = (if (Pal.wallpaperAvailable) 1 else 0) + 1
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            if (Pal.wallpaperAvailable) Row(
                                Modifier.fillMaxWidth().clip(segmentShape(0, lookRows)).background(Surface1)
                                    .clickable(enabled = Pal.mode != Mode.Sky) { Pal.setWallpaper(ctx, !Pal.wallpaper) }
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                ShapeIcon(Icons.Default.Palette, T.secondaryContainer, T.onSecondaryContainer, CookieShape, 40.dp)
                                Column(Modifier.weight(1f)) {
                                    Text("Wallpaper colors", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Ink)
                                    Text(if (Pal.mode == Mode.Sky) "Not used with Sky" else "Match your phone's Material You colors", fontSize = 13.sp, color = Muted, maxLines = 1)
                                }
                                Switch(
                                    Pal.wallpaper, { Pal.setWallpaper(ctx, it) }, enabled = Pal.mode != Mode.Sky,
                                    thumbContent = if (Pal.wallpaper) { { Icon(Icons.Default.Check, null, modifier = Modifier.size(SwitchDefaults.IconSize)) } } else null
                                )
                            }
                            Column(
                                Modifier.fillMaxWidth().clip(segmentShape(lookRows - 1, lookRows)).background(Surface1)
                                    .clickable { page = "colors" }.padding(horizontal = 16.dp, vertical = 12.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text("Skies", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Ink)
                                        Text("Used when the look is Sky · ${Pal.sky.label}", fontSize = 13.sp, color = Muted, maxLines = 1)
                                    }
                                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "All theme options", tint = Muted)
                                }
                                Spacer(Modifier.height(10.dp))
                                // tap a sky to use it
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Sky.entries.forEach { k ->
                                        val chosen = Pal.mode == Mode.Sky && k == Pal.sky
                                        Box(
                                            Modifier.size(24.dp)
                                                .border(if (chosen) 2.dp else 0.dp, if (chosen) T.primary else Color.Transparent, CircleShape)
                                                .padding(if (chosen) 3.dp else 0.dp).clip(CircleShape)
                                                .background(Brush.verticalGradient(k.stops))
                                                .clickable { Pal.setSky(ctx, k); Pal.setMode(ctx, Mode.Sky) }
                                        )
                                    }
                                }
                            }
                        }

                        // ---- the plan and the theaters (set on the welcome sheet, or here if it was skipped) ----
                        SetLabel("Your A-List")
                        val subs by vm.subs.collectAsState()
                        val price by vm.membershipPrice.collectAsState()
                        val billDay by vm.billDay.collectAsState()
                        val options by vm.options.collectAsState()
                        val now = com.alisttracker.data.Billing.priceNow(price, subs)
                        val theaterCount = options.count { it.type == com.alisttracker.data.OptType.THEATER }
                        SettingRows(listOf(
                            SettingRow("Plan", if (now > 0.0) "${money(now)} a month · charged on the ${ordinal(billDay)}" else "Not set up yet · tap to add",
                                "plan", Icons.Default.ConfirmationNumber, CookieShape),
                            SettingRow("Your theaters", when (theaterCount) { 0 -> "None yet · add them on the Lists tab"; 1 -> "1 theater · Lists tab"; else -> "$theaterCount theaters · Lists tab" },
                                "lists", Icons.Default.Theaters, SunnyShape),
                        )) { key -> if (key == "plan") editPlan = true else onOpenLists() }

                        // ---- reminders: rate after the show, the Wednesday streak reminder ----
                        SetLabel("Reminders")
                        SettingRows(listOf(SettingRow("Reminders",
                            listOfNotNull(if (rateOn) "Rate after the show" else null, if (streakOn) "Wednesday streak" else null).joinToString(" · ").ifBlank { "Off" },
                            "reminders", Icons.Default.Notifications, CircleShape))) { page = it }

                        // ---- your data and the rest ----
                        SetLabel("Your data")
                        val rows = listOf(
                            SettingRow("Account and sync", if (status.startsWith("Synced")) "Up to date" else "", "account", Icons.Default.CloudSync, CloverShape),
                            SettingRow("Data and backup", "Backup, Excel", "data", Icons.Default.Backup, SunnyShape),
                            SettingRow("Movie data", "Posters, duplicates", "movies", Icons.Default.Movie, SquircleShape),
                        )
                        SettingRows(rows) { page = it }
                        SetLabel("About")
                        SettingRows(listOf(SettingRow("Help and about", "Feedback, privacy · v$version", "help", Icons.Default.Info, CircleShape))) { page = it }
                        Spacer(Modifier.height(4.dp))
                        OutlinedButton(
                            onClick = { confirmOut = true }, modifier = Modifier.fillMaxWidth().height(52.dp),
                            border = BorderStroke(1.dp, T.outline)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Logout, null, tint = T.primary)
                            Spacer(Modifier.width(8.dp))
                            Text("Sign out", color = T.primary, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
    if (editPlan) PlanDialog(vm, vm.subs.collectAsState().value) { editPlan = false }
    if (confirmOut) AlertDialog(
        onDismissRequest = { confirmOut = false },
        title = { Text("Sign out?") },
        text = { Text("Your movies stay safe in your account. This phone is cleared and fills up again when you sign back in.") },
        confirmButton = { TextButton(onClick = {
            confirmOut = false; working = true
            scope.launch {
                val ok = vm.cloud.signOutAndClear()
                if (ok) com.alisttracker.data.Auth.signOut(ctx)
                else Toast.makeText(ctx, "Couldn't finish saving to your account (no connection?). You are still signed in, nothing was removed.", Toast.LENGTH_LONG).show()
                working = false
            }
        }) { Text("Sign out") } },
        dismissButton = { TextButton(onClick = { confirmOut = false }) { Text("Cancel") } }
    )
    if (confirmDelete) DeleteAccountDialog(
        needsPassword = com.alisttracker.data.Auth.hasPassword(user),
        onDismiss = { confirmDelete = false },
        onDelete = { password ->
            confirmDelete = false; working = true
            scope.launch {
                val auth = com.alisttracker.data.Auth
                // confirm the owner first, so nothing is deleted unless the account can be removed as well
                val owner = auth.confirmOwner(ctx as android.app.Activity, password)
                val problem = owner.exceptionOrNull()
                if (problem != null) {
                    if (!auth.cancelled(problem)) Toast.makeText(ctx, "Nothing was deleted. " + when {
                        auth.hasPassword(user) && problem is com.google.firebase.auth.FirebaseAuthInvalidCredentialsException -> "That password isn’t right."
                        else -> com.alisttracker.data.EmailAuth.describe(problem)
                    }, Toast.LENGTH_LONG).show()
                } else vm.cloud.deleteCloudData()
                    .onSuccess {
                        val gone = auth.deleteAccount().isSuccess
                        auth.signOut(ctx)
                        Toast.makeText(ctx, if (gone) "Your account and its data were deleted"
                            else "Your data was deleted, but the sign-in wasn’t. Write to contact@spacecuriosity.com to remove it.", Toast.LENGTH_LONG).show()
                    }
                    .onFailure { Toast.makeText(ctx, "Couldn't delete: ${it.message ?: "error"}", Toast.LENGTH_LONG).show() }
                working = false
            }
        }
    )
    rewatchFix?.let { f ->
        AlertDialog(
            onDismissRequest = { rewatchFix = null },
            title = { Text(if (f.isEmpty()) "Nothing to fill" else "Rate ${f.size} rewatch${if (f.size == 1) "" else "es"}?") },
            text = {
                Text(if (f.isEmpty()) "Every rewatch already has a rating, or its movie was never rated." else
                    "These visits have no rating yet and will get the rating of your first rated viewing:\n\n" +
                    f.take(8).joinToString("\n") { "${it.date}  ${it.title}  ${"★".repeat(it.rating)}" } + if (f.size > 8) "\n…and ${f.size - 8} more" else "")
            },
            confirmButton = {
                if (f.isNotEmpty()) TextButton(onClick = {
                    rewatchFix = null
                    vm.fillRewatchRatings { n -> Toast.makeText(ctx, "Rated $n rewatches", Toast.LENGTH_LONG).show() }
                }) { Text("Fill in") }
            },
            dismissButton = { TextButton(onClick = { rewatchFix = null }) { Text(if (f.isEmpty()) "OK" else "Cancel") } }
        )
    }
    dupList?.let { d ->
        AlertDialog(
            onDismissRequest = { dupList = null },
            title = { Text(if (d.isEmpty()) "No duplicates found" else "Remove ${d.size} duplicates?") },
            text = {
                Text(if (d.isEmpty()) "Everything looks fine." else
                    "These extra copies will be deleted (the older original of each stays):\n\n" +
                    d.take(8).joinToString("\n") { "${it.date}  ${it.title}" } + if (d.size > 8) "\n…and ${d.size - 8} more" else "")
            },
            confirmButton = {
                if (d.isNotEmpty()) TextButton(onClick = {
                    dupList = null
                    vm.removeDuplicates { n -> Toast.makeText(ctx, "Removed $n duplicates", Toast.LENGTH_LONG).show() }
                }) { Text("Remove") }
            },
            dismissButton = { TextButton(onClick = { dupList = null }) { Text(if (d.isEmpty()) "OK" else "Cancel") } }
        )
    }
    pendingRestore?.let { uri ->
        AlertDialog(
            onDismissRequest = { pendingRestore = null },
            title = { Text("Restore this backup?") },
            text = { Text("This replaces everything currently in the app (movies, payments and lists) with the backup's contents.") },
            confirmButton = { TextButton(onClick = {
                pendingRestore = null
                scope.launch {
                    val n = runCatching { vm.restoreFrom(uri) }.getOrDefault(-1)
                    Toast.makeText(ctx, if (n >= 0) "Restored $n movies" else "That file isn't an A-List backup", Toast.LENGTH_LONG).show()
                    if (n >= 0) vm.fetchPosters()
                }
            }) { Text("Restore") } },
            dismissButton = { TextButton(onClick = { pendingRestore = null }) { Text("Cancel") } }
        )
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("Re-download everything?") },
        text = { Text("This clears saved posters and details for all $movieCount movies and fetches them again. It can take a minute.") },
        confirmButton = { TextButton(onClick = { onRefetch(); confirm = false }) { Text("Re-download") } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } }
    )
}

/** A small accent heading above a group of settings. */
@Composable
private fun SetLabel(text: String) {
    Text(text, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = T.primary, modifier = Modifier.padding(start = 6.dp, top = 8.dp))
}

/** Settings rows as one segmented group; tapping a row opens its page. */
@Composable
private fun SettingRows(rows: List<SettingRow>, onOpen: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        rows.forEachIndexed { i, r ->
            Row(
                Modifier.fillMaxWidth().clip(segmentShape(i, rows.size)).background(Surface1).clickable { onOpen(r.key) }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                ShapeIcon(r.icon, T.secondaryContainer, T.onSecondaryContainer, r.shape, 40.dp)
                Column(Modifier.weight(1f)) {
                    Text(r.title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Ink)
                    if (r.value.isNotBlank()) Text(r.value, fontSize = 13.sp, color = Muted, maxLines = 1)
                }
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Muted)
            }
        }
    }
}

/** One row of the main Settings list. */
private class SettingRow(val title: String, val value: String, val key: String, val icon: androidx.compose.ui.graphics.vector.ImageVector, val shape: androidx.compose.ui.graphics.Shape)

/** A rounded card, like the cards in Budget Tracker's settings. */
@Composable
private fun SetCard(modifier: Modifier = Modifier, padding: androidx.compose.ui.unit.Dp = 16.dp, content: @Composable ColumnScope.() -> Unit) {
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), color = Surface1) {
        Column(Modifier.padding(padding), content = content)
    }
}

@Composable
private fun SetTitle(text: String) {
    Text(text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Ink, modifier = Modifier.padding(bottom = 4.dp))
}

/** Opens the email app with the version and phone details filled in. Nothing is sent until the person presses Send. */
private fun sendFeedback(context: android.content.Context, version: String) {
    val body = "What happened (or what you'd like):\n\n\n---\nApp $version\nPhone: ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}\nAndroid ${android.os.Build.VERSION.RELEASE}"
    val uri = android.net.Uri.parse("mailto:contact@spacecuriosity.com?subject=${android.net.Uri.encode("A-List Tracker feedback")}&body=${android.net.Uri.encode(body)}")
    runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_SENDTO, uri)) }.onFailure {
        Toast.makeText(context, "No email app found. Write to contact@spacecuriosity.com", Toast.LENGTH_LONG).show()
    }
}

/** The Google account photo in a circle, or the first letter of the name while it loads (or if there is none). */
@Composable
internal fun ProfileAvatar(photoUrl: String?, letter: Char, size: androidx.compose.ui.unit.Dp) {
    Box(Modifier.size(size).clip(CircleShape).background(T.tertiaryContainer), contentAlignment = Alignment.Center) {
        Text(letter.uppercaseChar().toString(), color = T.onTertiaryContainer, fontSize = (size.value * 0.42f).sp, fontWeight = FontWeight.Bold)
        if (!photoUrl.isNullOrBlank() && photoUrl.startsWith("https://"))
            coil.compose.AsyncImage(model = photoUrl, contentDescription = "Profile photo", modifier = Modifier.size(size), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
    }
}


/** A preview of one look, with its name underneath. */
@Composable
private fun ModeCard(m: Mode, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.fillMaxWidth().height(86.dp).clip(RoundedCornerShape(16.dp))
                .background(Brush.verticalGradient(Pal.backgroundOf(m)))
                .border(if (selected) 2.dp else 0.5.dp, if (selected) T.primary else Hair, RoundedCornerShape(16.dp)),
            contentAlignment = Alignment.BottomCenter
        ) {
            Box(
                Modifier.padding(bottom = 10.dp, start = 14.dp, end = 14.dp).fillMaxWidth().height(32.dp).clip(RoundedCornerShape(10.dp))
                    .background(Pal.cardOf(m)).border(0.5.dp, if (m == Mode.Light || (m == Mode.Sky && !Pal.sky.dark)) Color(0xFFDADAE5) else Color(0xFF3E4154), RoundedCornerShape(10.dp))
            ) {
                Box(Modifier.padding(start = 10.dp, top = 11.dp).width(36.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(when (m) { Mode.Light -> Color(0xFFA87512); Mode.Sky -> Pal.sky.accent; else -> Color(0xFFE6B85C) }))
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(m.name, fontSize = 14.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium, color = if (selected) T.primary else Ink)
            if (selected) { Spacer(Modifier.width(4.dp)); Icon(Icons.Default.Check, null, tint = T.primary, modifier = Modifier.size(15.dp)) }
        }
        Spacer(Modifier.height(4.dp))
    }
}

/** The last check before an account goes. People who sign in with an email type their password; Google asks for itself. */
@Composable
private fun DeleteAccountDialog(needsPassword: Boolean, onDismiss: () -> Unit, onDelete: (password: String) -> Unit) {
    var password by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Delete your account?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("This permanently deletes every movie, payment and list saved in your account, removes the account, and clears this phone. It cannot be undone. Make a backup file first if you want to keep a copy.")
                if (needsPassword) PasswordField(password, { password = it }, "Your password", Modifier.fillMaxWidth())
                else Text("Google will ask you to pick your account to confirm.")
            }
        },
        confirmButton = {
            TextButton(onClick = { onDelete(password) }, enabled = !needsPassword || password.isNotEmpty()) { Text("Delete", color = Red) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
