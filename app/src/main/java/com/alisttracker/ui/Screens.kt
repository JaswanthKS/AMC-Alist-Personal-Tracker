package com.alisttracker.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.ui.draw.shadow
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.ui.input.nestedscroll.nestedScroll

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import kotlinx.coroutines.launch
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.onGloballyPositioned
import coil.compose.AsyncImage
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alisttracker.MainVM
import com.alisttracker.data.Billing
import com.alisttracker.data.Lists
import com.alisttracker.data.Movie
import com.alisttracker.data.OptType
import com.alisttracker.data.Option
import com.alisttracker.data.SubPayment
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

// ---------- palette ----------
/** Headings and big numbers: the phone's own sans (Roboto Flex on a Pixel), set bold, as in Material 3 Expressive. */
internal val Display = FontFamily.Default
internal val Red = Color(0xFFFF3B4E)
internal val Color3D = Color(0xFFE879F9)

internal val money = { v: Double -> String.format(Locale.US, "$%,.2f", v) }

/** 1st, 2nd, 3rd, 4th … 11th, 12th, 13th … 21st. */
internal fun ordinal(n: Int): String = n.toString() + when {
    n % 100 in 11..13 -> "th"
    n % 10 == 1 -> "st"
    n % 10 == 2 -> "nd"
    n % 10 == 3 -> "rd"
    else -> "th"
}

/** Format tag colour; a little deeper on light looks so it stays readable on white. */
internal fun formatColor(f: String): Color = formatColorBase(f).let { if (Pal.light) androidx.compose.ui.graphics.lerp(it, Color.Black, 0.30f) else it }

/** The plain colour, for images that are always drawn on a dark card (share cards). */
internal fun formatColorBase(f: String): Color = when {
    f.equals("IMAX 70mm", true) -> Color(0xFF5FC9DC)
    f.contains("70mm") -> Gold
    f.contains("IMAX") -> Color(0xFF6FA8E8)
    f.contains("Dolby") -> Color(0xFFA48AEE)
    f.contains("Prime") -> Color(0xFF4DBFB0)
    f.contains("XL") -> Color(0xFFE89B5C)
    f.contains("4DX") -> Color(0xFF6FCB8E)
    else -> Color(0xFF9EA0B4)
}

internal fun aListColor(a: String): Color = when (a) {
    "Yes" -> Green
    "Gift Card" -> Gold
    "Voucher" -> Teal
    else -> Red
}

private val dayFmt = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.US)
private val monthFmt = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US)
private val timeFmt = DateTimeFormatter.ofPattern("h:mm a", Locale.US)

internal fun prettyDate(d: String) = runCatching { LocalDate.parse(d).format(dayFmt) }.getOrDefault(d)
internal fun prettyTime(t: String) = runCatching { LocalTime.parse(t).format(timeFmt) }.getOrDefault(t)
private fun monthKey(d: String) = runCatching { LocalDate.parse(d).format(monthFmt) }.getOrDefault(d)

/** Latest watched first: by date, then by showtime, then by entry order. */
private fun List<Movie>.latestFirst() =
    sortedWith(compareByDescending<Movie> { it.date }.thenByDescending { it.showtime }.thenByDescending { it.id })

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppRoot(vm: MainVM) {
    val user by vm.user.collectAsState()
    if (user == null) SignInScreen() else AppContent(vm)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppContent(vm: MainVM) {
    // Material colour roles from the current look (cinema red, a sky, or the wallpaper), so every
    // Material control (fields, switches, dialogs, pickers) matches the cards around it.
    val t = T
    val scheme = if (Pal.light) lightColorScheme(
        primary = t.primary, onPrimary = t.onPrimary, primaryContainer = t.primaryContainer, onPrimaryContainer = t.onPrimaryContainer,
        secondary = Gold, secondaryContainer = t.secondaryContainer, onSecondaryContainer = t.onSecondaryContainer,
        tertiary = t.tertiary, tertiaryContainer = t.tertiaryContainer, onTertiaryContainer = t.onTertiaryContainer,
        background = Bg, onBackground = Ink, surface = Surface1, onSurface = Ink,
        surfaceVariant = Surface2, onSurfaceVariant = Muted, outline = t.outline, outlineVariant = Hair,
        surfaceContainerLowest = Bg, surfaceContainerLow = t.containerLow, surfaceContainer = Surface1,
        surfaceContainerHigh = Surface2, surfaceContainerHighest = t.containerHighest
    ) else darkColorScheme(
        primary = t.primary, onPrimary = t.onPrimary, primaryContainer = t.primaryContainer, onPrimaryContainer = t.onPrimaryContainer,
        secondary = Gold, secondaryContainer = t.secondaryContainer, onSecondaryContainer = t.onSecondaryContainer,
        tertiary = t.tertiary, tertiaryContainer = t.tertiaryContainer, onTertiaryContainer = t.onTertiaryContainer,
        background = Bg, onBackground = Ink, surface = Surface1, onSurface = Ink,
        surfaceVariant = Surface2, onSurfaceVariant = Muted, outline = t.outline, outlineVariant = Hair,
        surfaceContainerLowest = Bg, surfaceContainerLow = t.containerLow, surfaceContainer = Surface1,
        surfaceContainerHigh = Surface2, surfaceContainerHighest = t.containerHighest
    )
    MaterialTheme(colorScheme = scheme) {
        val movies by vm.movies.collectAsState()
        val watchlist by vm.watchlist.collectAsState()
        var logging by remember { mutableStateOf<com.alisttracker.data.WatchItem?>(null) }
        val subs by vm.subs.collectAsState()
        val options by vm.options.collectAsState()
        var tab by remember { mutableIntStateOf(0) }
        var logTap by remember { mutableIntStateOf(0) }
        var statsTap by remember { mutableIntStateOf(0) }
        var editing by remember { mutableStateOf<Movie?>(null) }
        var askAll by remember { mutableStateOf<Movie?>(null) }
        var detailId by remember { mutableStateOf<Long?>(null) }
        var adding by remember { mutableStateOf(false) }
        var showSettings by remember { mutableStateOf(false) }
        val logState = remember { LogState() }
        val appCtx = LocalContext.current
        val scope = rememberCoroutineScope()
        val prefs = remember { appCtx.getSharedPreferences("settings", android.content.Context.MODE_PRIVATE) }
        val grad = Pal.gradient
        // keep the "How was …?" prompts in step with the log: visits logged ahead get one, edits move it (see Reminders)
        val runtimes by vm.runtimes.collectAsState()
        LaunchedEffect(movies, runtimes) {
            kotlinx.coroutines.delay(1500)
            com.alisttracker.Reminders.syncRatePrompts(appCtx, movies, runtimes)
        }
        val rateId by vm.rateRequest.collectAsState()
        val navColors = NavigationBarItemDefaults.colors(
            selectedIconColor = Color.White, selectedTextColor = Color.White,
            indicatorColor = Red, unselectedIconColor = Muted, unselectedTextColor = Muted)

        val nav = remember { NavState() }
        val scrollWatcher = remember {
            object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
                override fun onPreScroll(available: androidx.compose.ui.geometry.Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): androidx.compose.ui.geometry.Offset {
                    nav.onScroll(available.y)
                    return androidx.compose.ui.geometry.Offset.Zero
                }
            }
        }
        val view = androidx.compose.ui.platform.LocalView.current
        // First start of a new account (no movies, no theaters once the first sync is done): ask for theaters and plan, once.
        val firstSyncDone by vm.firstSyncDone.collectAsState()
        var welcomeDone by remember { mutableStateOf(prefs.getBoolean("welcome_done", false)) }
        val showWelcome = !welcomeDone && firstSyncDone && movies.isEmpty() && options.none { it.type == OptType.THEATER }
        // a sheet's scrim darkens the status bar, so its icons turn light while one is open
        val sheetUp = adding || editing != null || logging != null || logState.sheetOpen || showWelcome
        val darkIcons = Pal.light && detailId == null && !sheetUp
        SideEffect {
            (view.context as? android.app.Activity)?.window?.let { w ->
                androidx.core.view.WindowCompat.getInsetsController(w, view).apply {
                    isAppearanceLightStatusBars = darkIcons
                    isAppearanceLightNavigationBars = Pal.light
                }
            }
        }
        val tabs = listOf("Log" to Icons.Default.Theaters, "Stats" to Icons.Default.Insights, "Rewind" to Icons.Default.History, "Lists" to Icons.Default.Tune)

        Box(Modifier.fillMaxSize()) {
            FocusRest()   // first, so closing a menu or dialog never lands in a text box
            var refreshing by remember { mutableStateOf(false) }
            PullToRefreshBox(
                isRefreshing = refreshing,
                onRefresh = {
                    refreshing = true
                    vm.cloud.poke()
                    scope.launch {
                        kotlinx.coroutines.delay(1200)
                        refreshing = false
                        android.widget.Toast.makeText(appCtx, vm.cloud.status.value, android.widget.Toast.LENGTH_SHORT).show()
                    }
                },
                modifier = Modifier.fillMaxSize().appBackdrop().nestedScroll(scrollWatcher).statusBarsPadding()
            ) {
                when (tab) {
                    0 -> LogScreen("Movie Log", "", movies, watchlist, vm, onLogWatch = { logging = it }, scrollToTop = logTap, onSettings = { showSettings = true }, state = logState, onAdd = { adding = true }) { detailId = it.id }
                    // the movie page opens over Stats, so back returns to the same stats page and spot
                    1 -> DashboardScreen(movies, subs, options, vm, scrollToTop = statsTap) { detailId = it.id }
                    2 -> RewindScreen(movies, subs, vm, Pal.rewind) { detailId = it.id }
                    else -> ListsScreen(movies, subs, options, vm) { showSettings = true }
                }
            }
            FloatingChrome(nav, tab, tabs, onTab = {
                if (it == 0 && tab == 0) {
                    logTap++
                }
                if (it == 1 && tab == 1) statsTap++
                tab = it
            }, onAdd = { adding = true })

            val detail = detailId?.let { id -> movies.find { it.id == id } }
            if (detail != null) MovieDetailScreen(
                m = detail, vm = vm,
                onBack = { detailId = null },
                onEdit = { editing = detail },
                onDelete = { vm.delete(detail); detailId = null })
        }

        if (logState.sheetOpen && tab == 0) FilterSheet(logState, movies)

        if (showSettings) SettingsScreen(
            vm = vm, movieCount = movies.size,
            onRefetch = { vm.refetchAll() },
            onOpenLists = { showSettings = false; tab = 3 },
            onBack = { showSettings = false })

        if (adding) MovieEditor(
            initial = null, existing = movies, options = options, search = vm::searchTmdb,
            onSave = { vm.save(it); adding = false },
            onDelete = null, onDismiss = { adding = false })
        logging?.let { w ->
            MovieEditor(
                initial = Movie(date = LocalDate.now().toString(), title = w.title, fee = movies.firstOrNull { it.amc }?.fee ?: 0.0, posterPath = w.posterPath,
                    theater = movies.firstOrNull()?.theater ?: options.firstOrNull { it.type == OptType.THEATER }?.value ?: ""),
                existing = movies, options = options, search = vm::searchTmdb,
                onSave = { vm.save(it); vm.removeWatch(w); logging = null; tab = 0 },
                onDelete = null, onDismiss = { logging = null })
        }
        editing?.let { m ->
            MovieEditor(
                initial = m, existing = movies, options = options, search = vm::searchTmdb,
                onSave = {
                    vm.save(it)
                    // the rating changed on a movie seen more than once: offer to give every visit the same rating
                    if (it.rating != m.rating && movies.any { o -> o.id != m.id && normTitle(o.title) == normTitle(it.title) }) askAll = it
                    editing = null
                },
                onDelete = { vm.delete(m); editing = null },
                onDismiss = { editing = null })
        }

        // opened from a "How was …?" notification: rate that visit right here
        rateId?.let { id ->
            val m = movies.find { it.id == id }
            if (m != null) RateNowDialog(m, onSave = { r -> vm.save(m.copy(rating = r)); vm.rateRequest.value = null }, onDismiss = { vm.rateRequest.value = null })
            else if (movies.isNotEmpty()) LaunchedEffect(id) { vm.rateRequest.value = null }   // the visit was deleted
        }

        askAll?.let { a ->
            RatingAllDialog(a.title, a.rating, movies.count { normTitle(it.title) == normTitle(a.title) },
                onAll = { vm.setRatingForAll(a, a.rating); askAll = null }, onDismiss = { askAll = null })
        }

        if (showWelcome) WelcomeSheet(
            onTheaters = { list -> list.forEach { vm.addOption(OptType.THEATER, it) } },
            onPlan = { price, day -> vm.startMembership(price, day) },
            onDone = { welcomeDone = true; prefs.edit().putBoolean("welcome_done", true).apply() })
    }
}

/**
 * What the Log shows: AMC / Other / Watchlist, the search and the filters. It lives above the Log (in
 * AppContent) so the filter sheet can open over the whole app, and the choice survives a trip to Stats.
 */
@Stable
class LogState {
    var scope by mutableIntStateOf(0)   // 0 = AMC, 1 = other theaters, 2 = watchlist
    var query by mutableStateOf("")
    var format by mutableStateOf<String?>(null)
    var year by mutableStateOf<String?>(null)
    var threeD by mutableStateOf(false)
    var rating by mutableStateOf<Int?>(null)   // null = any, 0 = unrated, 1..5 = exactly that many stars
    var lang by mutableStateOf<String?>(null)
    var alist by mutableStateOf<String?>(null)   // Yes / Gift Card / Voucher / No
    var rewatch by mutableStateOf(false)   // only movies seen more than once, every visit of them
    var sheetOpen by mutableStateOf(false)
    /** The Log's scroll position, kept here so coming back from Stats or Rewind lands where you were. */
    val listState = androidx.compose.foundation.lazy.LazyListState()
    /** The filters the list was last shown with; a change scrolls the list back to the top. */
    internal var shownWith: List<Any?>? = null
    /** How many Log-tab taps have already scrolled the list to the top. */
    internal var topTaps = 0

    val filterCount: Int
        get() = listOfNotNull(format, year, rating, lang, alist).size + (if (threeD) 1 else 0) + (if (rewatch) 1 else 0)

    fun clearFilters() { format = null; year = null; threeD = false; rating = null; lang = null; alist = null; rewatch = false }

    /** [sorted] (one scope, newest first) through the filters and the search. */
    fun visible(sorted: List<Movie>, rewatched: Set<Long>): List<Movie> {
        val f = format; val y = year; val d3 = threeD; val r = rating; val l = lang; val a = alist; val rw = rewatch
        val q = query.trim()
        val exactFormat = if (q.isEmpty()) null else sorted.firstOrNull { it.format.equals(q, true) }?.format
        return sorted.filter {
            (f == null || it.format.ifBlank { "Standard" } == f) && (y == null || it.date.startsWith(y)) &&
                (!d3 || it.threeD) && (r == null || it.rating == r) &&
                (l == null || it.language.ifBlank { "English" } == l) && (a == null || it.alist == a) &&
                (!rw || it.id in rewatched) &&
                (q.isEmpty() || (it.threeD && q.equals("3d", true)) || it.title.contains(q, true) || it.theater.contains(q, true) ||
                    (if (exactFormat != null) it.format.equals(exactFormat, true) else it.format.contains(q, true)))
        }
    }
}

/** One scope of the Log (AMC when [scope] is 0, other theaters otherwise), newest first. */
internal fun scopedVisits(movies: List<Movie>, scope: Int): List<Movie> = movies.filter { it.amc == (scope == 0) }.latestFirst()

/** A month of the Log, with its total worked out once rather than on every frame. */
@Immutable
private class MonthGroup(val month: String, val visits: List<Movie>, val total: Double)

@Composable
fun LogScreen(title: String, subtitle: String, movies: List<Movie>, watch: List<com.alisttracker.data.WatchItem>, vm: MainVM, onLogWatch: (com.alisttracker.data.WatchItem) -> Unit, scrollToTop: Int = 0, onSettings: () -> Unit = {}, state: LogState = remember { LogState() }, onAdd: () -> Unit = {}, onClick: (Movie) -> Unit) {
    val listState = state.listState
    LaunchedEffect(scrollToTop) {
        if (scrollToTop > state.topTaps) { state.topTaps = scrollToTop; listState.animateScrollToItem(0) }
    }
    // a new filter (from the sheet or a tapped tag) starts the list from the top; coming back to the Log doesn't
    val filterKey = listOf(state.format, state.year, state.threeD, state.rating, state.lang, state.alist, state.rewatch)
    LaunchedEffect(filterKey) {
        val before = state.shownWith
        state.shownWith = filterKey
        if (before != null && before != filterKey && listState.firstVisibleItemIndex > 0) listState.scrollToItem(0)
    }
    val scope = state.scope
    val amcCount = remember(movies) { movies.count { it.amc } }
    val sorted = remember(movies, scope) { scopedVisits(movies, scope) }
    val repeatIds = remember(movies) { rewatchIds(movies) }
    // worked out again only when the visits, the search or a filter change
    val list by remember(sorted, repeatIds) { derivedStateOf { state.visible(sorted, repeatIds) } }
    val groups = remember(list) { list.groupBy { monthKey(it.date) }.map { (month, v) -> MonthGroup(month, v, v.sumOf { it.total }) } }
    val filterCount = state.filterCount
    val filtersOn = filterCount > 0
    val query = state.query
    val subs by vm.subs.collectAsState()
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp)) {
            Row(Modifier.fillMaxWidth().padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    PageTitle(title)
                    Text(when (scope) { 0 -> "$amcCount AMC visit${if (amcCount == 1) "" else "s"}"; 1 -> "${movies.size - amcCount} at other theaters"; else -> "${watch.size} to watch" },
                        fontSize = 14.sp, color = Muted)
                }
                val account by vm.user.collectAsState()
                Box(Modifier.clip(CircleShape).clickable(onClick = onSettings)) {
                    ProfileAvatar(account?.photoUrl?.toString(), account?.displayName?.firstOrNull() ?: account?.email?.firstOrNull() ?: '?', 44.dp)
                }
            }
            if (scope == 0 && query.isBlank() && !filtersOn) {
                Spacer(Modifier.height(14.dp))
                WeekCard(movies, subs)
            }
            Spacer(Modifier.height(12.dp))
            ConnectedButtonGroup(
                listOf("AMC · $amcCount", "Other · ${movies.size - amcCount}", "Watchlist · ${watch.size}"),
                scope, { state.scope = it }, fontSize = 13)
            if (scope != 2) {
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        query, { state.query = it }, singleLine = true,
                        placeholder = { Text("Search title, theater or format", color = Muted, maxLines = 1) },
                        leadingIcon = { Icon(Icons.Default.Search, null, tint = Muted) },
                        trailingIcon = if (query.isNotEmpty()) {
                            { IconButton(onClick = { state.query = "" }) { Icon(Icons.Default.Close, "Clear search", tint = Muted) } }
                        } else null,
                        shape = RoundedCornerShape(28.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = Surface2, unfocusedContainerColor = Surface2,
                            focusedBorderColor = T.primary, unfocusedBorderColor = Color.Transparent),
                        modifier = Modifier.weight(1f)
                    )
                    FilterButton(filterCount) { state.sheetOpen = true }
                }
                if (filtersOn || query.isNotBlank()) Row(Modifier.fillMaxWidth().padding(start = 6.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${list.size} of ${sorted.size} shown", fontSize = 12.sp, color = Muted, modifier = Modifier.weight(1f))
                    if (filtersOn) Text("Clear filters", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = T.primary,
                        modifier = Modifier.clip(RoundedCornerShape(50)).clickable { state.clearFilters() }.padding(horizontal = 10.dp, vertical = 6.dp))
                }
            }
        }
        if (scope == 2) WatchlistPane(watch, vm, onLogWatch) else
        LazyColumn(state = listState, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 110.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            if (sorted.isEmpty()) item(key = "empty", contentType = "empty") {
                if (scope == 0) EmptyLog(Icons.Default.Theaters, "No movies yet",
                    "Log your first A-List movie and it shows up here as a ticket, with what you saved.", "Log a movie", onAction = onAdd)
                else EmptyLog(Icons.Default.Place, "No other theaters yet",
                    "Movies at other cinemas land here. Turn off \"AMC theater\" when you log one.", null, onAction = onAdd)
            } else if (list.isEmpty()) item(key = "nomatch", contentType = "empty") {
                EmptyLog(Icons.Default.FilterList, "No visits match",
                    if (filtersOn) "Try fewer filters." else "Nothing matches \"${query.trim()}\".",
                    if (filtersOn) "Clear filters" else "Clear search", actionIcon = null) { if (filtersOn) state.clearFilters() else state.query = "" }
            }
            groups.forEach { g ->
                item(key = "h${g.month}", contentType = "month") {
                    Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 16.dp, bottom = 5.dp), verticalAlignment = Alignment.Bottom) {
                        Text(g.month, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = Ink)
                        Spacer(Modifier.weight(1f))
                        Text("${g.visits.size} movie${if (g.visits.size == 1) "" else "s"} · ${money(g.total)}", fontSize = 12.sp, color = Muted)
                    }
                }
                itemsIndexed(g.visits, key = { _, m -> m.id }, contentType = { _, _ -> "visit" }) { i, m ->
                    MovieRow(m, m.id in repeatIds, segmentShape(i, g.visits.size),
                        // tapping a tag filters the log by it; tapping the same tag again clears it
                        onTag = { tag ->
                            when (tag) {
                                TAG_REWATCH -> state.rewatch = !state.rewatch
                                TAG_3D -> state.threeD = !state.threeD
                                TAG_FORMAT -> { val f = m.format.ifBlank { "Standard" }; state.format = if (state.format == f) null else f }
                                TAG_LANGUAGE -> { val l = m.language.ifBlank { "English" }; state.lang = if (state.lang == l) null else l }
                            }
                        }) { onClick(m) }
                }
            }
        }
    }
}

/** What the Log shows when it has nothing to list: an icon, a line or two, and one button. */
@Composable
private fun EmptyLog(icon: ImageVector, title: String, body: String, action: String?, actionIcon: ImageVector? = Icons.Default.Add, onAction: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(top = 16.dp).clip(RoundedCornerShape(28.dp)).background(Surface1).padding(horizontal = 24.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        ShapeIcon(icon, T.primaryContainer, T.onPrimaryContainer, CookieShape, 56.dp)
        Spacer(Modifier.height(14.dp))
        Text(title, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = Ink)
        Text(body, fontSize = 14.sp, color = Muted, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
        if (action != null) {
            Spacer(Modifier.height(16.dp))
            Button(onClick = onAction, shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(containerColor = T.primary, contentColor = T.onPrimary)) {
                if (actionIcon != null) { Icon(actionIcon, null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)) }
                Text(action, fontWeight = FontWeight.Bold)
            }
        }
    }
}

private val weekDayFmt = DateTimeFormatter.ofPattern("MMM d", Locale.US)

/** "Dec 4 – 10 · 3 booked ahead · resets Fri" */
internal fun weekLine(w: AListWeek): String {
    val range = if (w.start.month == w.end.month) "${w.start.format(weekDayFmt)} – ${w.end.dayOfMonth}"
        else "${w.start.format(weekDayFmt)} – ${w.end.format(weekDayFmt)}"
    return listOfNotNull(range, if (w.booked > 0) "${w.booked} booked ahead" else null, "resets Fri").joinToString(" · ")
}

/**
 * This A-List week as a headline card: AMC's week runs Friday to Thursday, and tickets booked for later in
 * the week count as soon as they are logged, as they do on AMC's side. Below it, whether this month has paid for itself.
 */
@Composable
private fun WeekCard(movies: List<Movie>, subs: List<SubPayment>) {
    val today = LocalDate.now()
    val week = remember(movies, today) { aListWeek(movies) }
    val limit = Billing.WEEKLY_LIMIT
    val ms = remember(movies, subs, today) { monthSummary(movies, subs, today.year, today.monthValue) }
    val ink = T.onPrimaryContainer
    HeroCard(padding = PaddingValues(start = 20.dp, end = 16.dp, top = 16.dp, bottom = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("This A-List week", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = ink.copy(alpha = 0.85f))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text("${week.used}", fontSize = 36.sp, fontWeight = FontWeight.ExtraBold, color = ink, lineHeight = 38.sp)
                    Text(" of $limit used", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = ink, modifier = Modifier.padding(bottom = 5.dp))
                }
            }
            // watched: filled ticket · booked for later this week: tonal ticket · still free: empty ring
            val shapes = listOf(CookieShape, CloverShape, SunnyShape, SquircleShape)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(limit.coerceAtMost(6)) { i ->
                    when {
                        i < week.watched -> ShapeIcon(Icons.Default.ConfirmationNumber, T.primary, T.onPrimary, shapes[i % shapes.size], 36.dp)
                        i < week.used -> ShapeIcon(Icons.Default.ConfirmationNumber, ink.copy(alpha = 0.16f), ink, shapes[i % shapes.size], 36.dp)
                        else -> Box(Modifier.size(36.dp).border(2.dp, ink.copy(alpha = 0.4f), CircleShape))
                    }
                }
            }
        }
        Text(weekLine(week), fontSize = 12.sp, color = ink.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 2.dp))
        if (ms.cost > 0) {
            Spacer(Modifier.height(10.dp))
            val month = today.month.getDisplayName(java.time.format.TextStyle.FULL, Locale.US)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.clip(RoundedCornerShape(16.dp)).background(Bg.copy(alpha = 0.33f)).padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    if (ms.paidOff) { Icon(Icons.Default.Check, null, tint = ink, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)) }
                    Text(if (ms.paidOff) "$month paid for itself" else "${money(ms.cost - ms.value)} to cover $month",
                        fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = ink, maxLines = 1)
                }
                if (ms.paidOff) Text("+" + money(ms.net), fontSize = 13.sp, color = ink.copy(alpha = 0.85f), maxLines = 1)
            }
        }
    }
}

/** Opens the filters; shows how many are on. */
@Composable
private fun FilterButton(count: Int, onClick: () -> Unit) {
    val on = count > 0
    Box {
        Box(
            Modifier.size(56.dp).clip(RoundedCornerShape(18.dp)).background(if (on) T.primary else T.secondaryContainer).clickable(onClick = onClick),
            contentAlignment = Alignment.Center
        ) { Icon(Icons.Default.FilterList, if (on) "Filters, $count on" else "Filters", tint = if (on) T.onPrimary else T.onSecondaryContainer) }
        if (on) Box(
            Modifier.align(Alignment.TopEnd).padding(5.dp).size(18.dp).clip(CircleShape).background(T.onPrimary),
            contentAlignment = Alignment.Center
        ) { Text("$count", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = T.primary) }
    }
}

/** Tonal tag colours for an accent: a soft fill and a label that reads on it. */
internal fun tagColors(accent: Color): Pair<Color, Color> =
    if (Pal.light) accent.copy(alpha = 0.16f) to lerp(accent, Color.Black, 0.35f)
    else accent.copy(alpha = 0.24f) to lerp(accent, Color.White, 0.45f)

/** A tonal tag; with [onClick] it can be tapped (the Log uses that to filter by the tag). */
@Composable
fun Chip(text: String, color: Color, onClick: (() -> Unit)? = null) {
    val (fill, ink) = tagColors(color)
    TapTag(onClick) { TonalTag(text, fill, ink) }
}

@Composable
private fun TapTag(onClick: (() -> Unit)?, content: @Composable () -> Unit) {
    Box(Modifier.clip(RoundedCornerShape(8.dp)).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)) { content() }
}

const val TAG_FORMAT = "format"
const val TAG_3D = "3d"
const val TAG_REWATCH = "rewatch"
const val TAG_LANGUAGE = "language"

/** The price stub on the right of a ticket, and the torn edge between it and the rest. */
private val StubWidth = 78.dp
private val EdgeWidth = 18.dp

/**
 * One visit as a ticket: poster, title, when and where, tags, then a torn edge (dashed line with
 * notches) and the price stub with the rating. [onTag] makes the tags tappable (the Log filters by them).
 *
 * The torn edge is drawn behind the row rather than laid out as a full-height column, so a row is measured
 * once (no intrinsic-height pass), which keeps scrolling the Log smooth.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun MovieRow(m: Movie, rewatch: Boolean = false, shape: Shape = RoundedCornerShape(24.dp), onTag: ((String) -> Unit)? = null, onClick: () -> Unit) {
    val accent = formatColor(m.format)
    val notch = Bg
    val dash = Hair
    Row(
        Modifier.fillMaxWidth().clip(shape).background(Surface1).clickable(onClick = onClick)
            .drawBehind {
                // the torn edge of the ticket: a dashed line with a notch at each end
                val x = size.width - StubWidth.toPx() - EdgeWidth.toPx() / 2f
                val inset = 12.dp.toPx()
                drawLine(dash, Offset(x, inset), Offset(x, size.height - inset), strokeWidth = 1.5.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())))
                drawCircle(notch, 9.dp.toPx(), Offset(x, 0f))
                drawCircle(notch, 9.dp.toPx(), Offset(x, size.height))
            }
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.padding(start = 12.dp).size(width = 60.dp, height = 90.dp)
                .clip(RoundedCornerShape(14.dp)).background(accent.copy(alpha = 0.25f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Default.Theaters, null, tint = accent.copy(alpha = 0.7f))
            if (m.posterPath.isNotBlank() && m.posterPath != "-") {
                AsyncImage(
                    // w185 is plenty for a 60 dp thumbnail and a fraction of the download and memory of w342
                    model = "https://image.tmdb.org/t/p/w185${m.posterPath}",
                    contentDescription = m.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize())
            }
        }
        Column(Modifier.weight(1f).padding(start = 12.dp, end = 4.dp)) {
            Text(m.title, fontWeight = FontWeight.Bold, fontSize = 16.sp, lineHeight = 20.sp, color = Ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(2.dp))
            val whenLine = listOfNotNull(prettyDate(m.date), m.showtime.ifBlank { null }?.let { prettyTime(it) }).joinToString(" · ")
            // a visit still to come is marked Booked, on a line of its own when the row is narrow (it used to cut off "PM")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(whenLine, fontSize = 13.sp, color = InkSoft, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (isBooked(m)) Text("Booked", fontSize = 13.sp, color = T.primary, fontWeight = FontWeight.Bold, maxLines = 1)
            }
            val where = listOfNotNull(m.theater.ifBlank { null }, m.screen?.let { "Screen $it" }).joinToString(" · ")
            if (where.isNotBlank()) Text(where, fontSize = 12.sp, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(7.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Chip(m.format.ifBlank { "Standard" }, accent, onTag?.let { tap -> { tap(TAG_FORMAT) } })
                if (m.threeD) Chip("3D", Color3D, onTag?.let { tap -> { tap(TAG_3D) } })
                if (rewatch) TapTag(onTag?.let { tap -> { tap(TAG_REWATCH) } }) { TonalTag("Rewatch", T.tertiaryContainer, T.onTertiaryContainer) }
                if (m.language.isNotBlank() && m.language != "English") Chip(m.language, Orange, onTag?.let { tap -> { tap(TAG_LANGUAGE) } })
            }
        }
        Spacer(Modifier.width(EdgeWidth))
        Column(Modifier.width(StubWidth).padding(end = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(money(m.total), fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = Ink, maxLines = 1)
            if (m.rating > 0) Text("★".repeat(m.rating), fontSize = 12.sp, color = Gold, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

/** The star sheet a "How was …?" notification opens. */
@Composable
private fun RateNowDialog(m: Movie, onSave: (Int) -> Unit, onDismiss: () -> Unit) {
    var stars by remember(m.id) { mutableIntStateOf(m.rating) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("How was ${m.title}?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(listOfNotNull("${prettyDate(m.date)}${m.showtime.ifBlank { null }?.let { " · ${prettyTime(it)}" } ?: ""}",
                    m.theater.ifBlank { null }, m.format.ifBlank { null }).joinToString(" · "), color = Muted, fontSize = 13.sp)
                StarRating(stars, size = 44.dp, modifier = Modifier.fillMaxWidth(), arrangement = Arrangement.SpaceEvenly) { stars = it }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(stars) }, enabled = stars > 0) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Later") } }
    )
}

@Composable
fun Gauge(progress: Float, top: String, bottom: String, gaugeSize: Dp = 124.dp, color: Color = Ink) {
    Box(Modifier.size(gaugeSize), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 14.dp.toPx()
            val arc = Size(size.width - stroke, size.height - stroke)
            val tl = Offset(stroke / 2, stroke / 2)
            drawArc(color.copy(alpha = 0.22f), 135f, 270f, false, topLeft = tl, size = arc, style = Stroke(stroke, cap = StrokeCap.Round))
            drawArc(color, 135f, 270f * progress.coerceIn(0f, 1f), false, topLeft = tl, size = arc, style = Stroke(stroke, cap = StrokeCap.Round))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(top, fontFamily = Display, fontSize = 26.sp, fontWeight = FontWeight.SemiBold, color = color)
            Text(bottom, fontSize = 11.sp, color = color.copy(alpha = 0.8f))
        }
    }
}

@Composable
fun DashboardScreen(movies: List<Movie>, subs: List<SubPayment>, options: List<Option>, vm: MainVM, scrollToTop: Int = 0, onOpen: (Movie) -> Unit = {}) {
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    LaunchedEffect(scrollToTop) { if (scrollToTop > 0) scroll.animateScrollTo(0) }
    var addSub by remember { mutableStateOf(false) }
    var editPrice by remember { mutableStateOf(false) }
    // a tapped number or bar: its title and the visits behind it
    var visitsOf by remember { mutableStateOf<Pair<String, List<Movie>>?>(null) }
    val amcVisits = remember(movies) { movies.filter { it.amc } }
    val s = remember(movies, subs, options) {
        computeStats(movies, subs, options.filter { it.type == OptType.THEATER }.map { it.value }, options.filter { it.type == OptType.FORMAT }.map { it.value })
    }
    val multiple = if (s.subsPaid > 0) s.aListValue / s.subsPaid else 0.0
    val savedPct = if (s.aListValue > 0) (s.savings / s.aListValue).toFloat() else 0f
    Column(Modifier.fillMaxSize()) {
    val statTabs = listOf("Overview", "Money", "Theaters", "Habits", "Films")
    var stab by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(stab) { scroll.scrollTo(0) }
    val since = remember(movies, subs) { memberSince(movies, subs) }
    val ctx = LocalContext.current
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            PageTitle(if (stab == 0) "Your A-List" else statTabs[stab])
            if (since != null) Text("Member since $since", fontSize = 14.sp, color = Muted)
        }
        // share a one-line summary as text
        Box(
            Modifier.size(44.dp).clip(CircleShape).background(Surface2).clickable {
                val text = "My AMC A-List: ${s.totalMovies} movies, ${money(s.savings)} saved " +
                    "(${String.format(Locale.US, "%.1f", multiple)}× return on the membership)."
                val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(android.content.Intent.EXTRA_TEXT, text) }
                ctx.startActivity(android.content.Intent.createChooser(send, "Share your A-List"))
            },
            contentAlignment = Alignment.Center
        ) { Icon(Icons.Default.Share, "Share your A-List", tint = Muted, modifier = Modifier.size(20.dp)) }
    }
    PillTabs(statTabs, stab, { stab = it })
    Column(Modifier.weight(1f).verticalScroll(scroll).padding(start = 16.dp, end = 16.dp, top = 6.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {

        StatPage(0, stab) {
        // Headline: what A-List has saved, with the return as a wavy ring
        val heroInk = T.onTertiaryContainer
        HeroCard(fill = T.tertiaryContainer, padding = PaddingValues(start = 22.dp, end = 16.dp, top = 20.dp, bottom = 20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Total saved", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = heroInk.copy(alpha = 0.85f))
                    Text(money(s.savings), fontSize = 36.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-1).sp, color = heroInk, maxLines = 1)
                    Spacer(Modifier.height(4.dp))
                    Text("${money(s.aListValue)} of tickets for ${money(s.subsPaid)} of membership", fontSize = 13.sp, lineHeight = 18.sp, color = heroInk.copy(alpha = 0.9f))
                }
                Spacer(Modifier.width(10.dp))
                WavyRing(savedPct, heroInk, heroInk.copy(alpha = 0.2f), size = 112.dp) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(String.format(Locale.US, "%.1f×", multiple), fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = heroInk)
                        Text("return", fontSize = 12.sp, color = heroInk.copy(alpha = 0.85f))
                    }
                }
            }
        }

        // every format tied for the most AMC visits, the one seen most recently first
        val lastByFormat = remember(movies) { movies.filter { it.amc && it.format.isNotBlank() }.groupBy { it.format }.mapValues { e -> e.value.newest()!! } }
        val topFormats = s.byFormat.filter { it.second > 0 }.allMaxBy { it.second }
            .sortedWith(compareBy(nullsLast(newestFirst)) { p: Pair<String, Int> -> lastByFormat[p.first] })
        val topFormat = topFormats.firstOrNull()
        var openTopFormats by remember { mutableStateOf(false) }
        val streak = remember(movies) { bestWeekStreak(movies) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Tile("Movies seen", s.totalMovies.toString(), Red, Modifier.weight(1f), Icons.Default.Theaters, CookieShape)
            Tile("Per \$1 spent", String.format(Locale.US, "$%.2f", s.valuePerDollar), Gold, Modifier.weight(1f), Icons.Default.AttachMoney, CloverShape)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Tile("Top format", topFormat?.let { "${it.first} · ${it.second}" } ?: "—", topFormat?.let { formatColor(it.first) } ?: Blue,
                Modifier.weight(1f), Icons.Default.AutoAwesome, SunnyShape,
                more = topFormats.size - 1, onClick = if (topFormats.size > 1) ({ openTopFormats = true }) else null)
            Tile("Best streak", "$streak week${if (streak == 1) "" else "s"}", Orange, Modifier.weight(1f), Icons.Default.LocalFireDepartment, SquircleShape)
        }
        if (openTopFormats && topFormat != null) TiePopup("Top format · ${topFormat.second} visits",
            topFormats.map { p -> TieItem(p.first, lastByFormat[p.first]?.let { "Latest visit ${prettyDate(it.date)}, ${it.date.take(4)}" } ?: "") }) { openTopFormats = false }

        }
        StatPage(1, stab) {
        // the money tiles (moved here from Overview, which now matches the new design)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Tile("A-List value", money(s.aListValue), Green, Modifier.weight(1f), Icons.Default.ConfirmationNumber, SunnyShape)
            Tile("Membership paid", money(s.subsPaid), Purple, Modifier.weight(1f), Icons.Default.CardMembership, SquircleShape)
        }
        // tap either tile to see which visits it counts; tap a visit to open its movie page
        val paidVisits = remember(movies) { movies.filter { it.amc && it.alist == "No" }.sortedWith(newestFirst) }
        val giftVisits = remember(movies) { movies.filter { it.amc && (it.alist == "Gift Card" || it.alist == "Voucher") }.sortedWith(newestFirst) }
        var openMoneyList by remember { mutableStateOf<String?>(null) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Tile("Out of pocket", money(s.outOfPocket), Orange, Modifier.weight(1f), Icons.Default.Payments, CloverShape,
                onClick = if (paidVisits.isNotEmpty()) ({ openMoneyList = "paid" }) else null)
            Tile("Gift card + voucher", "${s.giftCardMovies + s.voucherMovies}", Teal, Modifier.weight(1f), Icons.Default.Redeem, CookieShape,
                onClick = if (giftVisits.isNotEmpty()) ({ openMoneyList = "gift" }) else null)
        }
        fun visitLine(m: Movie, lead: String) = listOf(lead, "${prettyDate(m.date)}, ${m.date.take(4)}", m.theater, money(m.total))
            .filter { it.isNotBlank() }.joinToString(" · ")
        when (openMoneyList) {
            "paid" -> TiePopup("Out of pocket · ${money(s.outOfPocket)}",
                paidVisits.map { TieItem(it.title, visitLine(it, it.format.ifBlank { "Standard" }), it) },
                note = "Tickets you paid for yourself, newest first. Tap one to open it.", limit = Int.MAX_VALUE, onOpen = onOpen) { openMoneyList = null }
            "gift" -> TiePopup("Gift card + voucher · ${giftVisits.size}",
                giftVisits.map { TieItem(it.title, visitLine(it, it.alist), it) },
                note = "${s.giftCardMovies} on a gift card, ${s.voucherMovies} with a voucher, newest first. Tap one to open it.",
                limit = Int.MAX_VALUE, onOpen = onOpen) { openMoneyList = null }
        }
        ConcessionsSection(movies, onOpen)

        }
        StatPage(0, stab) {
        run {
            val now = LocalDate.now()
            val ms = monthSummary(movies, subs, now.year, now.monthValue)
            val (won, total) = monthsPaidOff(movies, subs)
            // this month: visits and ticket value against the membership, with a Paid off badge
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Surface1).padding(horizontal = 18.dp, vertical = 16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(now.month.getDisplayName(java.time.format.TextStyle.FULL, Locale.US), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
                    if (ms.paidOff) TonalTag("Paid off", T.primaryContainer, T.onPrimaryContainer, check = true)
                }
                Text(
                    (if (ms.movies > ms.visits) "${ms.movies} movies · ${ms.visits} on A-List" else "${ms.visits} visit${if (ms.visits == 1) "" else "s"}") + " · ${money(ms.value)} of tickets" +
                        if (ms.cost > 0) " for a ${money(ms.cost)} month" else "",
                    fontSize = 13.sp, color = Muted, modifier = Modifier.padding(top = 6.dp))
                if (ms.cost > 0) {
                    Spacer(Modifier.height(12.dp))
                    WavyProgress((ms.value / ms.cost).toFloat(), T.primary, Surface2)
                }
                if (ms.cost <= 0 || !ms.paidOff) Text(
                    if (ms.cost <= 0) "Add this month's membership payment to see if it paid off."
                    else "${money(ms.cost - ms.value)} of tickets to go to cover the membership.",
                    color = InkSoft, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 10.dp))
                if (total > 0) Text("$won of $total months earned back the membership", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp))
                val wk = aListWeek(movies)
                Text("This A-List week (Fri to Thu): ${wk.used} of ${Billing.WEEKLY_LIMIT} movies used", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
            }
        }

        // the top formats at a glance (all of them are on the Theaters page)
        val allFormats = s.byFormat.filter { it.second > 0 }
        val shownFormats = allFormats.take(4)
        if (shownFormats.isNotEmpty()) Section("Formats", Blue) {
            val max = shownFormats.first().second
            shownFormats.forEach { f -> BarRow(f.first.ifBlank { "—" }, f.second, max, formatColor(f.first)) { visitsOf = f.first to amcVisits.filter { it.format == f.first } } }
            // formats left out that tie with the 4th
            val hidden = allFormats.tiedPastCap(shownFormats.size) { it.second }
            val n = shownFormats.last().second
            TiedTailLine(hidden.map { TieItem(it.first) }, "+${hidden.size} more with $n visit${if (n == 1) "" else "s"}", "Formats · $n visit${if (n == 1) "" else "s"}")
        }

        val other = movies.filter { !it.amc }
        if (other.isNotEmpty()) {
            Section("Other theaters (not counted above)", Gold) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Tile("Movies", other.size.toString(), Gold, Modifier.weight(1f))
                    Tile("Total spent", money(other.sumOf { it.total }), Orange, Modifier.weight(1f))
                }
            }
        }

        }
        StatPage(1, stab) {
        SpendingCharts(movies, subs)
        YearSavingsSection(movies, subs)
        }
        StatPage(2, stab) {
        Section("Theaters", Red) {
            val max = s.byTheater.maxOfOrNull { it.second } ?: 1
            s.byTheater.forEach { t -> BarRow(t.first.ifBlank { "—" }, t.second, max, Red) { visitsOf = t.first to amcVisits.filter { it.theater == t.first } } }
        }
        Section("Formats", Blue) {
            val max = s.byFormat.maxOfOrNull { it.second } ?: 1
            s.byFormat.forEach { f -> BarRow(f.first.ifBlank { "—" }, f.second, max, formatColor(f.first)) { visitsOf = f.first to amcVisits.filter { it.format == f.first } } }
        }
        TheaterStatsSection(movies, onOpen)
        LanguageSection(movies, onOpen)
        FormatYearSection(movies, options.filter { it.type == OptType.FORMAT }.map { it.value })
        Section("Average ticket by format", Gold) {
            s.avgTicketByFormat.forEach { (f, avg) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(formatColor(f)))
                    Spacer(Modifier.width(8.dp))
                    Text(f.ifBlank { "—" }, color = Ink, modifier = Modifier.weight(1f))
                    Text(money(avg), color = Ink, fontWeight = FontWeight.Bold)
                }
            }
        }
        }
        StatPage(3, stab) {
        StreaksSection(movies, onOpen)
        HabitsSection(movies, onOpen)
        MultiMovieDaysSection(movies)
        Section("Movies per month", Orange) {
            val months = listOf("J", "F", "M", "A", "M", "J", "J", "A", "S", "O", "N", "D")
            Row { Spacer(Modifier.width(44.dp)); months.forEach { Text(it, Modifier.weight(1f), fontSize = 11.sp, color = Muted) } }
            s.perMonth.forEach { (y, arr) ->
                val max = (arr.maxOrNull() ?: 1).coerceAtLeast(1)
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 2.dp)) {
                    Text("$y", Modifier.width(44.dp), fontSize = 12.sp, color = Muted)
                    arr.forEachIndexed { mi, c ->
                        val color = if (c == 0) Surface2 else lerp(Color(0xFF7A2A3A), Gold, c.toFloat() / max)
                        // tap a month to list its movies
                        val prefix = String.format(Locale.US, "%04d-%02d", y, mi + 1)
                        Box(Modifier.weight(1f).height(26.dp).padding(1.5.dp).clip(RoundedCornerShape(5.dp)).background(color)
                            .then(if (c > 0) Modifier.clickable {
                                visitsOf = (java.time.Month.of(mi + 1).getDisplayName(java.time.format.TextStyle.FULL, Locale.US) + " $y") to
                                    amcVisits.filter { it.date.startsWith(prefix) }
                            } else Modifier), contentAlignment = Alignment.Center) {
                            if (c > 0) Text("$c", fontSize = 10.sp, color = if (c * 2 > max) Color.Black else Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
        }
        StatPage(4, stab) {
        RecordsSection(movies, onOpen)
        YearCompareSection(movies, subs, vm)
        FilmStatsSection(movies, vm, onOpen)
        }
        StatPage(1, stab) {
        Section("Membership payments", Purple) {
            subs.groupBy { it.year }.forEach { (y, l) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                    Text("$y · ${l.size} months", color = Ink, modifier = Modifier.weight(1f))
                    Text(money(l.sumOf { it.amount }), color = Ink, fontWeight = FontWeight.Bold)
                }
            }
            val price by vm.membershipPrice.collectAsState()
            val billDay by vm.billDay.collectAsState()
            val now = Billing.priceNow(price, subs)
            Spacer(Modifier.height(6.dp))
            if (now <= 0.0 && subs.isEmpty()) {
                // nothing set yet (the welcome sheet was skipped): one button to set it up
                Text("No plan set up yet", color = Ink, fontWeight = FontWeight.Bold)
                Text("Add your monthly price and the day AMC charges you, and a payment is added for you every month.", color = Muted, fontSize = 12.sp)
                Spacer(Modifier.height(6.dp))
                Button(onClick = { editPrice = true }, colors = ButtonDefaults.buttonColors(containerColor = Purple)) { Text("Set up plan") }
            } else {
                Text("Currently paying ${money(now)} / month", color = Ink, fontWeight = FontWeight.Bold)
                Text("Added automatically on the ${ordinal(billDay)} of each month. A new price only changes months not charged yet.", color = Muted, fontSize = 12.sp)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { editPrice = true }, colors = ButtonDefaults.buttonColors(containerColor = Purple)) { Text("Change price or day") }
                    OutlinedButton(onClick = { addSub = true }) { Text("Add / edit payment") }
                }
            }
            if (editPrice) PlanDialog(vm, subs) { editPrice = false }
        }
        }
        Spacer(Modifier.height(110.dp))
    }
    }
    if (addSub) SubDialog(onSave = { vm.saveSub(it); addSub = false }, onDismiss = { addSub = false })
    visitsOf?.let { (title, list) -> VisitsPopup("$title · ${list.size} visit${if (list.size == 1) "" else "s"}", list, onOpen) { visitsOf = null } }
}

/**
 * The A-List plan: monthly price and the day AMC charges it. Used on Stats → Money and in Settings.
 * On an account with no payments yet, saving also records the latest charge, so the monthly ones follow by themselves.
 */
@Composable
internal fun PlanDialog(vm: MainVM, subs: List<SubPayment>, onDismiss: () -> Unit) {
    val price by vm.membershipPrice.collectAsState()
    val billDay by vm.billDay.collectAsState()
    val now = Billing.priceNow(price, subs)
    val firstTime = now <= 0.0 && subs.isEmpty()
    var txt by remember { mutableStateOf(if (firstTime) "" else String.format(Locale.US, "%.2f", now)) }
    var dayTxt by remember { mutableStateOf(if (firstTime) "" else billDay.toString()) }
    val v = txt.replace(",", ".").toDoubleOrNull()
    val d = dayTxt.toIntOrNull()
    val priceOk = v != null && v > 0
    val dayOk = d != null && d in 1..31
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (firstTime) "Set up your plan" else "Your plan") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(txt, { txt = it.take(8) }, label = { Text("Monthly price $") }, singleLine = true,
                    isError = txt.isNotEmpty() && !priceOk,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal))
                OutlinedTextField(dayTxt, { dayTxt = it.filter { c -> c.isDigit() }.take(2) }, label = { Text("Charged on day (1-31)") }, singleLine = true,
                    isError = dayTxt.isNotEmpty() && !dayOk,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number))
                Text(
                    if (subs.isEmpty()) "Both are in the AMC app under your A-List membership. Your latest payment is recorded now, then one is added every month on that day."
                    else "A new price only changes months not charged yet.",
                    fontSize = 12.sp, color = Muted)
            }
        },
        confirmButton = { TextButton(enabled = priceOk && dayOk, onClick = {
            if (v != null && d != null && priceOk && dayOk) {
                if (d != billDay) vm.setBillDay(d)
                vm.setMembershipPrice(v)
                onDismiss()
            }
        }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

/** One page of the Stats tab; only the page that is selected is shown. */
@Composable
private fun StatPage(page: Int, selected: Int, content: @Composable ColumnScope.() -> Unit) {
    if (page == selected) Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) { content() }
}

@Composable
fun Tile(label: String, value: String, accent: Color, modifier: Modifier = Modifier, icon: ImageVector? = null, shape: Shape = CookieShape,
         more: Int = 0, onClick: (() -> Unit)? = null) {
    Column(modifier.clip(RoundedCornerShape(24.dp)).background(Surface1).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(14.dp)) {
        if (icon != null) {
            val (fill, ink) = tagColors(accent)
            ShapeIcon(icon, fill, ink, shape, 36.dp)
        } else Box(Modifier.size(12.dp).clip(CookieShape).background(accent))
        Spacer(Modifier.height(8.dp))
        Text(value, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = Ink, maxLines = 1)
        // a tie shows "+N more" beside the label; tapping the tile lists them all
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, fontSize = 12.sp, color = Muted)
            MoreLabel(more, Modifier.padding(start = 6.dp), size = 12)
        }
    }
}

@Composable
fun Section(title: String, accent: Color, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Surface1).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).clip(CookieShape).background(accent))
            Spacer(Modifier.width(8.dp))
            Text(title, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Ink)
        }
        Spacer(Modifier.height(10.dp))
        content()
    }
}

@Composable
fun BarRow(label: String, count: Int, max: Int, color: Color, onClick: (() -> Unit)? = null) {
    // a bar with visits behind it can be tapped to list them
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).then(if (onClick != null && count > 0) Modifier.clickable(onClick = onClick) else Modifier).padding(vertical = 4.dp)) {
        Row {
            Text(label, color = Ink, fontSize = 13.sp, modifier = Modifier.weight(1f))
            Text("$count", color = Ink, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }
        Spacer(Modifier.height(5.dp))
        Box(Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(6.dp)).background(Surface2)) {
            Box(Modifier.fillMaxWidth(count.toFloat() / max.coerceAtLeast(1)).fillMaxHeight().clip(RoundedCornerShape(6.dp)).background(color))
        }
    }
}

@Composable
fun ListsScreen(movies: List<Movie>, subs: List<SubPayment>, options: List<Option>, vm: MainVM, onSettings: () -> Unit) {
    var pendingDelete by remember { mutableStateOf<Option?>(null) }
    var page by rememberSaveable { mutableIntStateOf(0) }
    val kinds = Lists.kinds
    val accents = listOf(Red, Blue, Teal, Gold, Purple, Orange, Green)
    val scroll = rememberScrollState()
    LaunchedEffect(page) { scroll.scrollTo(0) }
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp)) {
            PageTitle("Lists")
            Text("What shows up in the movie form and on Stats.", fontSize = 14.sp, color = Muted)
        }
        // one list at a time, with how many items each has
        PillTabs(kinds.map { k -> "${k.label.substringBefore(" /")} · ${options.count { it.type == k.type }}" } + "A-List types", page, { page = it })
        Column(Modifier.weight(1f).verticalScroll(scroll).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            val k = kinds.getOrNull(page)
            if (k != null) {
                OptionSection(k.label, accents[page % accents.size], k.type, options, { v -> movies.count { m -> Lists.uses(k.type, k.get(m), v) } }, { vm.addOption(k.type, it) }) { pendingDelete = it }
            } else {
                Section("A-List types", Green) {
                    listOf("Yes", "No", "Gift Card", "Voucher").forEach {
                        Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(10.dp).clip(CircleShape).background(aListColor(it)))
                            Spacer(Modifier.width(8.dp))
                            Text(it, color = Ink)
                        }
                    }
                    Text("Fixed, because the savings math depends on them.", fontSize = 12.sp, color = Muted)
                }
            }
            Spacer(Modifier.height(110.dp))
        }
    }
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

@Composable
private fun OptionSection(
    title: String, accent: Color, type: String, options: List<Option>,
    usage: (String) -> Int, onAdd: (String) -> Unit, onDelete: (Option) -> Unit
) {
    val items = remember(options, type) { options.filter { it.type == type } }
    var text by remember { mutableStateOf("") }
    val ctx = LocalContext.current
    fun add() {
        // same check for every list: tidy the name, refuse blanks and repeats (upper/lower case ignored)
        val r = Lists.checkNew(type, text, options)
        android.widget.Toast.makeText(ctx, r.message, android.widget.Toast.LENGTH_SHORT).show()
        val v = r.value
        if (v != null) { onAdd(v); text = "" }
    }
    Section(title, accent) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                text, { text = it.take(Lists.MAX_LEN) }, singleLine = true,
                placeholder = { Text("Add new…", color = Muted) },
                keyboardOptions = NameKeyboard,
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { add() }),
                modifier = Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = { add() },
                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = if (Pal.light) Color.White else Color.Black)
            ) { Text("Add") }
        }
        Spacer(Modifier.height(4.dp))
        val sorted = items.sortedByDescending { usage(it.value) }
        sorted.forEachIndexed { i, o ->
            val n = usage(o.value)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(o.value, color = Ink, modifier = Modifier.weight(1f))
                Text(if (n == 0) "not used yet" else "$n used", fontSize = 12.sp, color = Muted)
                IconButton(onClick = { onDelete(o) }) { Icon(Icons.Default.Close, "Remove", tint = Muted) }
            }
            if (i < sorted.lastIndex) HorizontalDivider(color = Hair)
        }
        if (items.isEmpty()) Text("Nothing here yet. Add the first one above.", fontSize = 13.sp, color = Muted)
    }
}

@Composable
fun SubDialog(onSave: (SubPayment) -> Unit, onDismiss: () -> Unit) {
    val now = LocalDate.now()
    var y by remember { mutableStateOf(now.year.toString()) }
    var m by remember { mutableStateOf(now.monthValue.toString()) }
    var a by remember { mutableStateOf("30.00") }
    val yy = y.toIntOrNull(); val mm = m.toIntOrNull(); val aa = a.toDoubleOrNull()
    val ok = yy != null && yy in 2000..2100 && mm != null && mm in 1..12 && aa != null
    val digits = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Subscription payment") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(y, { y = it.filter { c -> c.isDigit() }.take(4) }, label = { Text("Year") }, singleLine = true, keyboardOptions = digits)
                OutlinedTextField(m, { m = it.filter { c -> c.isDigit() }.take(2) }, label = { Text("Month (1-12)") }, singleLine = true, keyboardOptions = digits)
                OutlinedTextField(a, { a = Lists.money(it) }, label = { Text("Amount") }, singleLine = true,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal))
            }
        },
        confirmButton = {
            TextButton(enabled = ok, onClick = {
                if (ok && yy != null && mm != null && aa != null) onSave(SubPayment(yy, mm, aa))
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun MovieEditor(initial: Movie?, existing: List<Movie>, options: List<Option>, search: suspend (String) -> List<com.alisttracker.data.Posters.Hit> = { emptyList() }, onSave: (Movie) -> Unit, onDelete: (() -> Unit)?, onDismiss: () -> Unit) {
    var date by remember { mutableStateOf(initial?.date ?: LocalDate.now().toString()) }
    var title by remember { mutableStateOf(initial?.title ?: "") }
    var ticket by remember { mutableStateOf(initial?.ticket?.toString() ?: "") }
    // a new visit starts with the fee of the latest AMC visit (fees differ by city), or empty on a new account
    var fee by remember { mutableStateOf(initial?.fee?.toString() ?: existing.firstOrNull { it.amc }?.fee?.let { String.format(Locale.US, "%.2f", it) } ?: "") }
    var format by remember { mutableStateOf(initial?.format ?: "Standard") }
    var language by remember { mutableStateOf(initial?.language ?: "English") }
    var theater by remember { mutableStateOf(initial?.theater ?: existing.firstOrNull()?.theater ?: options.firstOrNull { it.type == OptType.THEATER }?.value ?: "") }
    var screen by remember { mutableStateOf(initial?.screen?.toString() ?: "") }
    var showtime by remember { mutableStateOf(initial?.showtime ?: "") }
    var alist by remember { mutableStateOf(initial?.alist ?: "Yes") }
    var threeD by remember { mutableStateOf(initial?.threeD ?: false) }
    var notes by remember { mutableStateOf(initial?.notes ?: "") }
    var swag by remember { mutableStateOf(initial?.swag ?: "") }
    var amc by remember { mutableStateOf(initial?.amc ?: true) }
    var rating by remember { mutableStateOf(initial?.rating ?: 0) }
    var ratingTouched by remember { mutableStateOf(false) }
    var ratingFromPrev by remember { mutableStateOf(false) }
    // a rewatch starts with the rating you gave the movie last time (until you tap a star yourself)
    LaunchedEffect(title) {
        if ((initial != null && initial.id != 0L) || ratingTouched) return@LaunchedEffect
        val key = normTitle(title)
        val prev = if (key.isEmpty()) null else existing.filter { it.rating > 0 && normTitle(it.title) == key }.maxWithOrNull(compareBy<Movie>({ it.date }, { it.id }))
        rating = prev?.rating ?: 0
        ratingFromPrev = prev != null
    }
    val concRows = remember { concRowsFor(initial).toMutableStateList() }
    var concBought by remember { mutableStateOf(concRows.isNotEmpty()) }
    var pickedTitle by remember { mutableStateOf<String?>(null) }
    var pickedPoster by remember { mutableStateOf("") }
    var hits by remember { mutableStateOf<List<com.alisttracker.data.Posters.Hit>>(emptyList()) }
    LaunchedEffect(title) {
        val q = title.trim()
        if (q.length < 2 || q == initial?.title || q == pickedTitle) { hits = emptyList(); return@LaunchedEffect }
        kotlinx.coroutines.delay(450)
        hits = search(q)
    }
    var showPicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }

    fun opt(t: String, extra: List<String>) =
        (options.filter { it.type == t }.map { it.value } + extra).filter { it.isNotBlank() }.distinctBy { it.lowercase() }
    // most used first, so the chips you need are the ones on screen and the rest wait behind "More"
    val formats = remember(options, existing) { Lists.byUse(opt(OptType.FORMAT, existing.map { it.format }), existing.map { it.format }) }
    val languages = remember(options, existing) { Lists.byUse(opt(OptType.LANGUAGE, existing.map { it.language }), existing.map { it.language }) }
    val theaters = opt(OptType.THEATER, existing.map { it.theater })
    // swag is pick-several: "Poster + Collectible Ticket" on an old visit is two items here
    val swagOpts = remember(options, existing) {
        val used = existing.flatMap { Lists.parts(OptType.SWAG, it.swag) }
        Lists.byUse((options.filter { it.type == OptType.SWAG }.map { it.value } + existing.map { it.swag })
            .flatMap { Lists.parts(OptType.SWAG, it) }.distinctBy { it.lowercase() }, used)
    }
    var picking by remember { mutableStateOf<String?>(null) }   // "Format" or "Language" while its full list is open
    var swagOpen by remember { mutableStateOf(false) }

    /** The visit as filled in, or null while it can't be saved yet (no title, or a broken date). */
    fun build(): Movie? {
        if (title.isBlank()) return null
        runCatching { LocalDate.parse(date) }.getOrNull() ?: return null
        val savedConc = if (concBought) concRows.map { it.toItem() }.filter { it.price > 0 } else emptyList()
        return Movie(
            id = initial?.id ?: 0, date = date, title = title.trim(),
            ticket = ticket.toDoubleOrNull() ?: 0.0, fee = fee.toDoubleOrNull() ?: 0.0,
            format = format, language = language, theater = theater,
            screen = screen.toIntOrNull(), showtime = showtime, alist = alist, threeD = threeD,
            notes = notes, swag = swag, amc = amc, rating = rating,
            concessions = savedConc.sumOf { it.price }, concessionsPay = payLabel(savedConc), concessionItems = encodeConc(savedConc),
            posterPath = if (initial != null && initial.title == title.trim()) initial.posterPath else if (pickedTitle == title.trim()) pickedPoster else "")
    }
    // a new visit needs the details that the stats are built from; editing an old visit is never blocked by this
    val isNewVisit = initial == null || initial.id == 0L
    var triedSave by remember { mutableStateOf(false) }
    var showMissing by remember { mutableStateOf(false) }
    val missing = buildList {
        if (isNewVisit) {
            if (theater.isBlank()) add("Theater")
            if (amc && screen.toIntOrNull() == null) add("Screen number")
            if (amc && showtime.isBlank()) add("Showtime")
            if ((ticket.toDoubleOrNull() ?: 0.0) <= 0.0) add("Ticket price")
        }
    }
    // The screen is learned from your own earlier visits (nothing is built in, so it works in any city): when a theater and
    // format were nearly always in the same auditorium before (IMAX at one theater, Dolby at another), it is filled in.
    var screenTouched by remember { mutableStateOf(false) }
    var screenAuto by remember { mutableStateOf(false) }
    LaunchedEffect(theater, format) {
        if (!isNewVisit || screenTouched) return@LaunchedEffect
        val seen = existing.filter { it.screen != null && it.theater.equals(theater, true) && it.format.equals(format, true) }
        val best = seen.groupBy { it.screen }.entries
            .maxWithOrNull(compareBy({ it.value.size }, { e -> e.value.maxOf { it.date } }))
        val need = if (format.equals("Standard", true)) 3 else 1   // standard screens change all the time, premium ones rarely do
        val sure = best != null && best.value.size >= need && best.value.size * 10 >= seen.size * 7
        screen = if (sure) best!!.key.toString() else ""
        screenAuto = sure
    }
    // the same movie already logged on the same day at the same showtime (easy to do when tickets are logged ahead)
    fun duplicateOf(): Movie? {
        val key = normTitle(title)
        if (key.isEmpty()) return null
        return existing.firstOrNull { o ->
            o.id != (initial?.id ?: 0L) && o.date == date && normTitle(o.title) == key &&
                (showtime.isBlank() || o.showtime.isBlank() || o.showtime == showtime)
        }
    }
    var dupOf by remember { mutableStateOf<Movie?>(null) }
    var dupClose by remember { mutableStateOf<CloseSheet?>(null) }
    dupOf?.let { d ->
        AlertDialog(
            onDismissRequest = { dupOf = null },
            title = { Text("Already logged") },
            text = {
                Text(
                    "${d.title} is already in your log for ${prettyDate(d.date)}" +
                        (if (d.showtime.isNotBlank()) " at ${prettyTime(d.showtime)}" else "") +
                        (if (d.theater.isNotBlank()) " (${d.theater})" else "") + ".\n\nSave this one as well?"
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val c = dupClose
                    dupOf = null
                    build()?.let { visit -> c?.invoke { onSave(visit) } }
                }) { Text("Save anyway") }
            },
            dismissButton = { TextButton(onClick = { dupOf = null }) { Text("Don't save") } }
        )
    }
    if (showMissing) AlertDialog(
        onDismissRequest = { showMissing = false },
        title = { Text("Before saving") },
        text = { Text("Please fill in:\n\n" + missing.joinToString("\n") { "•  $it" }) },
        confirmButton = { TextButton(onClick = { showMissing = false }) { Text("OK") } }
    )
    var confirmDelete by remember { mutableStateOf(false) }
    val money2 = (ticket.toDoubleOrNull() ?: 0.0) + (fee.toDoubleOrNull() ?: 0.0)
    val decimal = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal, imeAction = androidx.compose.ui.text.input.ImeAction.Done)
    // tapping a picker puts the keyboard away first, so it doesn't come back over the form afterwards
    val focus = androidx.compose.ui.platform.LocalFocusManager.current

    var newTheater by remember { mutableStateOf(false) }
    val ratingWord = when (rating) { 5 -> "Loved it"; 4 -> "Really good"; 3 -> "Good"; 2 -> "Okay"; 1 -> "Not for me"; else -> "Tap a star" }.let { if (ratingFromPrev && !ratingTouched && rating > 0) "$it · from last time" else it }

    // A full-height sheet with Material's full-screen-dialog header: close on the left, the title, and Save
    // on the right, so Save is always on screen however far down the form or the keyboard is.
    SheetOverlay(
        onDismiss = onDismiss, fullHeight = true, dismissOnScrimTap = false, dragToDismiss = false,
        header = { close ->
            IconButton(onClick = { close(onDismiss) }) { Icon(Icons.Default.Close, "Close without saving", tint = Ink) }
            Text(if (initial == null) "Log a visit" else "Edit visit", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = Ink,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(start = 4.dp))
            Button(
                onClick = {
                    if (missing.isNotEmpty() && title.isNotBlank()) { triedSave = true; showMissing = true }
                    else duplicateOf()?.let { d -> dupClose = close; dupOf = d }
                        ?: build()?.let { visit -> close { onSave(visit) } }
                }, enabled = title.isNotBlank(),
                shape = RoundedCornerShape(50), contentPadding = PaddingValues(start = 16.dp, end = 20.dp),
                colors = ButtonDefaults.buttonColors(containerColor = T.primary, contentColor = T.onPrimary),
                modifier = Modifier.height(44.dp)
            ) {
                Icon(Icons.Default.Check, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Save", fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
        }
    ) { _ ->
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Spacer(Modifier.height(2.dp))
            // ---- the movie: poster and a check once it matches a film ----
            val posterNow = when {
                pickedTitle == title.trim() && pickedPoster.isNotBlank() -> pickedPoster
                initial != null && initial.title == title.trim() -> initial.posterPath.takeIf { it.isNotBlank() && it != "-" }
                else -> null
            }
            val matched = posterNow != null || (initial != null && initial.title == title.trim() && title.isNotBlank())
            FormField(
                title, { title = it }, "Movie", Modifier.fillMaxWidth(), highlight = matched, keyboardOptions = NameKeyboard,
                leadingIcon = if (posterNow != null) {
                    {
                        Box(Modifier.padding(start = 6.dp).width(30.dp).height(44.dp).clip(RoundedCornerShape(8.dp)).background(Surface1)) {
                            AsyncImage("https://image.tmdb.org/t/p/w92$posterNow", null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        }
                    }
                } else {
                    { Icon(Icons.Default.Search, null, tint = Muted) }
                },
                trailingIcon = if (matched) { { Icon(Icons.Default.Check, "Found", tint = T.primary) } } else null,
            )
            if (pickedTitle == title.trim() && pickedPoster.isNotBlank())
                Text("Found on TMDB · poster added", fontSize = 12.sp, color = Muted, modifier = Modifier.padding(start = 14.dp))
                if (com.alisttracker.BuildConfig.TMDB_TOKEN.isBlank())
                    Text("Movie search is off in this build: it has no TMDB key. Add TMDB_TOKEN to local.properties and rebuild.",
                        color = Muted, fontSize = 12.sp)
                Column {
                val titleSuggestions = remember(title, existing) {
                    val q = title.trim()
                    if (q.length < 2 || q == initial?.title) emptyList() else existing.map { it.title }.distinct()
                        .filter { it.contains(q, ignoreCase = true) && !it.equals(q, ignoreCase = true) }
                        .sortedBy { if (it.startsWith(q, ignoreCase = true)) 0 else 1 }.take(4)
                }
                titleSuggestions.forEach { sug ->
                    Text(sug, color = Blue, fontSize = 14.sp, maxLines = 1,
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { title = sug; pickedTitle = sug; pickedPoster = ""; hits = emptyList() }.padding(horizontal = 8.dp, vertical = 6.dp))
                }
                // every film TMDB knows (same search as the watchlist), below the ones already logged
                val seenLower = titleSuggestions.map { it.lowercase() }.toSet()
                hits.filter { it.title.lowercase() !in seenLower && !it.title.equals(title.trim(), ignoreCase = true) }.take(6).forEach { h ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                        .clickable { title = h.title; pickedTitle = h.title; pickedPoster = h.poster; hits = emptyList() }
                        .padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.width(30.dp).height(44.dp).clip(RoundedCornerShape(4.dp)).background(Surface2)) {
                            if (h.poster.isNotBlank()) AsyncImage("https://image.tmdb.org/t/p/w92${h.poster}", h.title,
                                contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(h.title, fontSize = 14.sp, maxLines = 1, color = Ink)
                            Text(h.release.take(4).ifBlank { "—" }, fontSize = 12.sp, color = Muted)
                        }
                    }
                }
                }

            // ---- when and where ----
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TapField(Icons.Default.DateRange, "Date", runCatching { prettyDate(date) }.getOrDefault(date), Modifier.weight(1f)) { focus.clearFocus(); showPicker = true }
                TapField(Icons.Default.Schedule, "Showtime", if (showtime.isBlank()) "Not set" else prettyTime(showtime), Modifier.weight(1f), error = triedSave && "Showtime" in missing) { focus.clearFocus(); showTimePicker = true }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(2.2f)) {
                    var open by remember { mutableStateOf(false) }
                    TapField(Icons.Default.Place, "Theater", theater.ifBlank { "Choose" }, Modifier.fillMaxWidth(), error = triedSave && "Theater" in missing) { focus.clearFocus(); open = true }
                    DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                        theaters.forEach { t -> DropdownMenuItem(text = { Text(t) }, onClick = { theater = t; newTheater = false; open = false }) }
                        DropdownMenuItem(text = { Text("+ New theater") }, onClick = { newTheater = true; theater = ""; open = false })
                    }
                }
                FormField(
                    screen, { screen = it.filter { c -> c.isDigit() }.take(3); screenTouched = true; screenAuto = false }, "Screen", Modifier.weight(1f),
                    isError = triedSave && "Screen number" in missing, supportingText = if (screenAuto) "From your visits" else null,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number, imeAction = androidx.compose.ui.text.input.ImeAction.Done))
            }
            if (newTheater) FormField(theater, { theater = it.take(Lists.MAX_LEN) }, "New theater", Modifier.fillMaxWidth(),
                isError = triedSave && "Theater" in missing, keyboardOptions = NameKeyboard, autoFocus = true)

            // ---- format, with 3D as one of the chips ----
            ChipChoice("Format", format, formats, trailing = { PickChip("3D", threeD) { threeD = !threeD } }, onMore = { picking = "Format" }) { format = it }

            // ---- ticket and money ----
            Text("Ticket", color = Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            val ticketKinds = listOf("Yes", "No", "Gift Card", "Voucher")
            ConnectedButtonGroup(listOf("A-List", "Paid", "Gift card", "Voucher"), ticketKinds.indexOf(alist), { alist = ticketKinds[it] }, fontSize = 13)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                FormField(ticket, { ticket = Lists.money(it) }, "Ticket $", Modifier.weight(1f), keyboardOptions = decimal.copy(imeAction = androidx.compose.ui.text.input.ImeAction.Next), isError = triedSave && "Ticket price" in missing)
                FormField(fee, { fee = Lists.money(it) }, "Fee $", Modifier.weight(1f), keyboardOptions = decimal)
                Column(
                    Modifier.weight(1.1f).height(56.dp).clip(RoundedCornerShape(16.dp)).background(T.tertiaryContainer).padding(horizontal = 12.dp),
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(if (alist == "Yes") "You saved" else "Total", fontSize = 12.sp, color = T.onTertiaryContainer)
                    // nothing to show until there is a ticket price (the fee alone isn't a saving)
                    Text(if (ticket.isBlank()) "—" else money(money2), fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = T.onTertiaryContainer, maxLines = 1)
                }
            }

            // ---- your rating ----
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Your rating", color = Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text(ratingWord, color = Muted, fontSize = 13.sp)
            }
            StarRating(rating, size = 44.dp, modifier = Modifier.fillMaxWidth(), arrangement = Arrangement.SpaceEvenly) { ratingTouched = true; rating = it }

            // ---- everything else ----
            // folded to a one-line summary: these rarely change from visit to visit
            FoldSection("More details", Purple, "${language.ifBlank { "English" }} · ${if (amc) "AMC theater" else "Not an AMC theater"}") {
                ChipChoice("Language", language, languages, onMore = { picking = "Language" }) { language = it }
                SwitchRow("AMC theater (counts toward A-List stats)", amc) { amc = it }
            }
            val concTotal = if (concBought) concRows.sumOf { it.toItem().price } else 0.0
            val swagNow = Lists.parts(OptType.SWAG, swag)
            FoldSection("Popcorn and extras", Orange,
                (if (concTotal > 0) "Concessions ${money(concTotal)}" else "No concessions") + " · " +
                    (if (swagNow.isEmpty()) "no swag" else swagNow.joinToString(", "))) {
                ConcessionsEditor(concBought, { concBought = it }, concRows)
                Spacer(Modifier.height(14.dp))
                SwagField(swag) { swagOpen = true }
            }
            FormField(notes, { notes = it }, "Notes", Modifier.fillMaxWidth(), singleLine = false, minLines = 2,
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Sentences))

            if (onDelete != null) OutlinedButton(
                onClick = { confirmDelete = true }, modifier = Modifier.fillMaxWidth().height(48.dp),
                border = BorderStroke(1.dp, T.outline)
            ) { Icon(Icons.Default.Delete, null, tint = T.primary); Spacer(Modifier.width(8.dp)); Text("Delete this movie", color = T.primary) }
            Spacer(Modifier.height(24.dp))
        }
    }
    if (confirmDelete && onDelete != null) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("Delete this movie?") },
        text = { Text("\"${title.trim()}\" will be removed from your log and stats.") },
        confirmButton = { TextButton(onClick = { confirmDelete = false; onDelete() }) { Text("Delete", color = Red) } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } }
    )

    if (showTimePicker) {
        val init = runCatching { java.time.LocalTime.parse(showtime) }.getOrNull() ?: java.time.LocalTime.of(19, 0)
        val ts = rememberTimePickerState(initialHour = init.hour, initialMinute = init.minute, is24Hour = false)
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text("Showtime") },
            text = { TimePicker(state = ts) },
            confirmButton = { TextButton(onClick = { showtime = String.format(java.util.Locale.US, "%02d:%02d", ts.hour, ts.minute); showTimePicker = false }) { Text("OK") } },
            dismissButton = {
                Row {
                    if (showtime.isNotBlank()) TextButton(onClick = { showtime = ""; showTimePicker = false }) { Text("Clear") }
                    TextButton(onClick = { showTimePicker = false }) { Text("Cancel") }
                }
            }
        )
    }

    if (showPicker) {
        val st = rememberDatePickerState(
            initialSelectedDateMillis = runCatching { LocalDate.parse(date).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli() }.getOrNull())
        DatePickerDialog(
            onDismissRequest = { showPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    st.selectedDateMillis?.let { date = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().format(DateTimeFormatter.ISO_LOCAL_DATE) }
                    showPicker = false
                }) { Text("OK") }
            }
        ) { DatePicker(state = st) }
    }

    // the full lists open over the form
    when (picking) {
        "Format" -> OptionSheet("Format", formats, format, onDismiss = { picking = null }) { format = it }
        "Language" -> OptionSheet("Language", languages, language, onDismiss = { picking = null }) { language = it }
    }
    if (swagOpen) SwagSheet(swagOpts, swag, onDismiss = { swagOpen = false }) { swag = it }
}

/** A Material filter chip: tap to pick; the chosen one fills in and gets a check. */
@Composable
internal fun PickChip(label: String, on: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.height(36.dp).clip(RoundedCornerShape(10.dp))
            .background(if (on) T.secondaryContainer else Color.Transparent)
            .border(1.dp, if (on) T.secondaryContainer else T.outline.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
            .clickable(onClick = onClick).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (on) { Icon(Icons.Default.Check, null, tint = T.onSecondaryContainer, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)) }
        Text(label, fontSize = 14.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, color = if (on) T.onSecondaryContainer else Ink, maxLines = 1)
    }
}

/** A field that opens a picker when tapped (date, showtime). */
@Composable
private fun TapField(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, value: String, modifier: Modifier, error: Boolean = false, onClick: () -> Unit) {
    Row(modifier.clip(RoundedCornerShape(16.dp)).background(Surface2).then(if (error) Modifier.border(1.5.dp, Red, RoundedCornerShape(16.dp)) else Modifier).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = Muted, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Column {
            Text(label, color = Muted, fontSize = 11.sp)
            Text(value, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun SwitchRow(label: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!on) }, verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Ink, fontSize = 15.sp, modifier = Modifier.weight(1f))
        Switch(on, onChange, colors = SwitchDefaults.colors(checkedTrackColor = T.primary, checkedThumbColor = T.onPrimary, checkedIconColor = T.primary),
            thumbContent = if (on) { { Icon(Icons.Default.Check, null, modifier = Modifier.size(SwitchDefaults.IconSize)) } } else null)
    }
}

/** Free-text field with a dropdown of existing options, so new values can be typed in. */
@Composable
fun Choice(label: String, value: String, options: List<String>, onChange: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    Box {
        OutlinedTextField(
            value, onChange, label = { Text(label) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            trailingIcon = { IconButton({ focus.clearFocus(); open = true }) { Icon(Icons.Default.ArrowDropDown, null) } })
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { o -> DropdownMenuItem(text = { Text(o) }, onClick = { onChange(o); open = false }) }
        }
    }
}

class NavState {
    var expanded by mutableStateOf(true)
    private var acc = 0f
    /** Collapse after a decent scroll down, expand after a scroll up (ignores tiny jitter). */
    fun onScroll(dy: Float) {
        if (dy == 0f) return
        if ((acc > 0 && dy < 0) || (acc < 0 && dy > 0)) acc = 0f
        acc += dy
        if (acc < -90f && expanded) { expanded = false; acc = 0f }
        else if (acc > 50f && !expanded) { expanded = true; acc = 0f }
    }
}

/**
 * Floating toolbar (Material 3 Expressive): the tabs in a pill, the chosen one stretched with its name,
 * and the + button beside it on the Log. Scrolling down folds the pill into one round button.
 */
@Composable
fun BoxScope.FloatingChrome(nav: NavState, tab: Int, tabs: List<Pair<String, ImageVector>>, onTab: (Int) -> Unit, onAdd: () -> Unit) {
    val expanded = nav.expanded
    Row(
        Modifier.align(Alignment.BottomStart).fillMaxWidth().navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AnimatedContent(
            targetState = expanded,
            modifier = Modifier.weight(1f),
            transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
            label = "nav"
        ) { open ->
            if (open) {
                Row(
                    Modifier.fillMaxWidth().height(64.dp).shadow(10.dp, RoundedCornerShape(32.dp)).clip(RoundedCornerShape(32.dp))
                        .background(T.containerHighest).padding(6.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically
                ) {
                    tabs.forEachIndexed { i, (label, icon) ->
                        val sel = i == tab
                        val grow by animateFloatAsState(if (sel) 2.3f else 1f, label = "navWidth")
                        val fill by animateColorAsState(if (sel) T.primary else Color.Transparent, label = "navFill")
                        val fg = if (sel) T.onPrimary else Muted
                        Row(
                            Modifier.weight(grow).fillMaxHeight().clip(RoundedCornerShape(26.dp)).background(fill).clickable { onTab(i) },
                            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(icon, label, tint = fg, modifier = Modifier.size(22.dp))
                            AnimatedVisibility(visible = sel) {
                                Text(label, Modifier.padding(start = 6.dp), fontSize = 13.sp, color = fg, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }
            } else {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                    Box(
                        Modifier.size(58.dp).shadow(10.dp, CircleShape).clip(CircleShape).background(T.primary).clickable { nav.expanded = true },
                        contentAlignment = Alignment.Center
                    ) { Icon(tabs[tab].second, tabs[tab].first, tint = T.onPrimary) }
                }
            }
        }
        if (tab == 0) {
            Spacer(Modifier.width(12.dp))
            FloatingActionButton(
                onClick = onAdd, shape = RoundedCornerShape(20.dp),
                containerColor = T.primaryContainer, contentColor = T.onPrimaryContainer,
                modifier = Modifier.size(64.dp)
            ) { Icon(Icons.Default.Add, "Log a movie", modifier = Modifier.size(28.dp)) }
        }
    }
}

/** The choices a filter sheet offers, most used first (years newest first). */
@Immutable
internal class LogChoices(val years: List<String>, val formats: List<String>, val langs: List<String>)

internal fun logChoices(sorted: List<Movie>) = LogChoices(
    years = sorted.map { it.date.take(4) }.distinct().sortedDescending(),
    formats = sorted.groupingBy { it.format.ifBlank { "Standard" } }.eachCount().entries.sortedByDescending { it.value }.map { it.key },
    langs = sorted.groupingBy { it.language.ifBlank { "English" } }.eachCount().entries.sortedByDescending { it.value }.map { it.key },
)

/**
 * The Log's filters as a Material 3 bottom sheet: a group of filter chips for each filter, Clear all at the
 * top, and a button that shows how many visits match. Changes apply straight away; drag down, tap outside
 * or press back to close.
 */
@Composable
internal fun FilterSheet(state: LogState, movies: List<Movie>) {
    val sorted = remember(movies, state.scope) { scopedVisits(movies, state.scope) }
    val repeatIds = remember(movies) { rewatchIds(movies) }
    val choices = remember(sorted) { logChoices(sorted) }
    val shown by remember(sorted, repeatIds) { derivedStateOf { state.visible(sorted, repeatIds).size } }
    SheetOverlay(
        onDismiss = { state.sheetOpen = false },
        header = { _ ->
            Text("Filters", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = Ink, modifier = Modifier.weight(1f).padding(start = 12.dp))
            if (state.filterCount > 0) TextButton(onClick = { state.clearFilters() }) {
                Text("Clear all", color = T.primary, fontWeight = FontWeight.Bold)
            }
        }
    ) { close ->
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            FilterGroup("Rating") {
                FilterPill("Any", state.rating == null) { state.rating = null }
                FilterPill("Unrated", state.rating == 0) { state.rating = if (state.rating == 0) null else 0 }
                for (r in 1..5) FilterPill("$r ★", state.rating == r) { state.rating = if (state.rating == r) null else r }
            }
            if (choices.years.isNotEmpty()) FilterGroup("Year") {
                OneOf("All years", choices.years, state.year) { state.year = it }
            }
            if (choices.formats.isNotEmpty()) FilterGroup("Format") {
                OneOf("All formats", choices.formats, state.format) { state.format = it }
            }
            if (choices.langs.isNotEmpty()) FilterGroup("Language") {
                OneOf("All languages", choices.langs, state.lang) { state.lang = it }
            }
            FilterGroup("Ticket") {
                OneOf("All tickets", listOf("Yes", "Gift Card", "Voucher", "No"), state.alist,
                    label = { when (it) { "Yes" -> "A-List"; "Gift Card" -> "Gift card"; "No" -> "Paid"; else -> it } }) { state.alist = it }
            }
            FilterGroup("Show only") {
                FilterPill("Watched in 3D", state.threeD) { state.threeD = !state.threeD }
                FilterPill("Rewatched movies", state.rewatch) { state.rewatch = !state.rewatch }
            }
            Spacer(Modifier.height(2.dp))
        }
        Button(
            onClick = { close { state.sheetOpen = false } },
            shape = RoundedCornerShape(50),
            colors = ButtonDefaults.buttonColors(containerColor = T.primary, contentColor = T.onPrimary),
            modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 12.dp).height(52.dp)
        ) {
            Text(if (shown == 0) "No visits match" else "Show $shown visit${if (shown == 1) "" else "s"}", fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
    }
}

/** A labelled group of chips that wrap onto as many lines as they need. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun FilterGroup(label: String, chips: @Composable () -> Unit) {
    Column {
        Text(label, color = Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { chips() }
    }
}

/** Pick one of [options] or "all" ([all], null). Tapping the chosen chip again goes back to all. */
@Composable
private fun OneOf(all: String, options: List<String>, now: String?, label: (String) -> String = { it }, onPick: (String?) -> Unit) {
    FilterPill(all, now == null) { onPick(null) }
    options.forEach { o -> FilterPill(label(o), now == o) { onPick(if (now == o) null else o) } }
}

/** A Material 3 filter chip: outlined when off, tonal with a check when on. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FilterPill(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, maxLines = 1) },
        leadingIcon = if (selected) {
            { Icon(Icons.Default.Done, null, modifier = Modifier.size(FilterChipDefaults.IconSize)) }
        } else null,
        colors = FilterChipDefaults.filterChipColors(labelColor = Ink),
    )
}
