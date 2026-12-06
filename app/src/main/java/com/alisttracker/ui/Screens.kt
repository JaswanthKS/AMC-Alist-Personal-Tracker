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
/** Headings and big numbers: a serif gives the app a cinema-program feel. */
internal val Serif = FontFamily.Serif
internal val Red = Color(0xFFFF3B4E)
internal val Color3D = Color(0xFFE879F9)

internal val money = { v: Double -> String.format(Locale.US, "$%,.2f", v) }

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
    val scheme = if (Pal.light) lightColorScheme(
        primary = Red, onPrimary = Color.White, secondary = Gold,
        background = Bg, onBackground = Ink,
        surface = Surface1, onSurface = Ink,
        surfaceVariant = Surface2, onSurfaceVariant = Muted,
        surfaceContainerHigh = Surface2, surfaceContainer = Surface1
    ) else darkColorScheme(
        primary = Red, onPrimary = Color.White, secondary = Gold,
        background = Bg, onBackground = Ink,
        surface = Surface1, onSurface = Ink,
        surfaceVariant = Surface2, onSurfaceVariant = Muted,
        surfaceContainerHigh = Surface2, surfaceContainer = Surface1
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
        var detailId by remember { mutableStateOf<Long?>(null) }
        var adding by remember { mutableStateOf(false) }
        var showSettings by remember { mutableStateOf(false) }
        val appCtx = LocalContext.current
        val scope = rememberCoroutineScope()
        val prefs = remember { appCtx.getSharedPreferences("settings", android.content.Context.MODE_PRIVATE) }
        val grad = Pal.gradient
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
        val darkIcons = Pal.light && detailId == null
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
                    0 -> LogScreen("Movie Log", "", movies, watchlist, vm, onLogWatch = { logging = it }, scrollToTop = logTap, onSettings = { showSettings = true }) { detailId = it.id }
                    1 -> DashboardScreen(movies, subs, options, vm, scrollToTop = statsTap)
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

        if (showSettings) SettingsScreen(
            vm = vm, movieCount = movies.size,
            onRefetch = { vm.refetchAll() },
            onBack = { showSettings = false })

        if (adding) MovieEditor(
            initial = null, existing = movies, options = options, search = vm::searchTmdb,
            onSave = { vm.save(it); adding = false },
            onDelete = null, onDismiss = { adding = false })
        logging?.let { w ->
            MovieEditor(
                initial = Movie(date = LocalDate.now().toString(), title = w.title, fee = 2.19, posterPath = w.posterPath,
                    theater = movies.firstOrNull()?.theater ?: ""),
                existing = movies, options = options, search = vm::searchTmdb,
                onSave = { vm.save(it); vm.removeWatch(w); logging = null; tab = 0 },
                onDelete = null, onDismiss = { logging = null })
        }
        editing?.let { m ->
            MovieEditor(
                initial = m, existing = movies, options = options, search = vm::searchTmdb,
                onSave = { vm.save(it); editing = null },
                onDelete = { vm.delete(m); editing = null },
                onDismiss = { editing = null })
        }
    }
}

@Composable
fun LogScreen(title: String, subtitle: String, movies: List<Movie>, watch: List<com.alisttracker.data.WatchItem>, vm: MainVM, onLogWatch: (com.alisttracker.data.WatchItem) -> Unit, scrollToTop: Int = 0, onSettings: () -> Unit = {}, onClick: (Movie) -> Unit) {
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    LaunchedEffect(scrollToTop) { if (scrollToTop > 0) listState.animateScrollToItem(0) }
    var query by remember { mutableStateOf("") }
    var scope by remember { mutableStateOf(0) }   // 0 = AMC, 1 = other theaters, 2 = watchlist
    var fFormat by remember { mutableStateOf<String?>(null) }
    var fYear by remember { mutableStateOf<String?>(null) }
    var f3d by remember { mutableStateOf(false) }
    var fRating by remember { mutableStateOf<Int?>(null) }   // null = any, 0 = unrated, 1..5 = exactly that many stars
    var fLang by remember { mutableStateOf<String?>(null) }
    var fAlist by remember { mutableStateOf<String?>(null) }   // Yes / Gift Card / Voucher / No
    var fRewatch by remember { mutableStateOf(false) }   // only repeat visits (2nd watch onward), never the first
    val listScope = rememberCoroutineScope()
    fun clearFilters() { fFormat = null; fYear = null; f3d = false; fRating = null; fLang = null; fAlist = null; fRewatch = false }
    // Tapping a tag on a movie card filters the log by it; tapping the same tag again clears it.
    fun tagFilter(apply: () -> Unit) { apply(); listScope.launch { listState.scrollToItem(0) } }
    var showFilters by remember { mutableStateOf(false) }
    val amcCount = movies.count { it.amc }
    val scoped = remember(movies, scope) { movies.filter { it.amc == (scope == 0) } }
    val sorted = remember(scoped) { scoped.latestFirst() }
    val repeatIds = remember(movies) { rewatchIds(movies) }
    val exactFormat = remember(sorted, query) { sorted.map { it.format }.firstOrNull { it.equals(query.trim(), true) } }
    val formatChoices = remember(sorted) { sorted.groupingBy { it.format.ifBlank { "Standard" } }.eachCount().entries.sortedByDescending { it.value }.map { it.key } }
    val langChoices = remember(sorted) { sorted.groupingBy { it.language.ifBlank { "English" } }.eachCount().entries.sortedByDescending { it.value }.map { it.key } }
    val yearChoices = remember(sorted) { sorted.map { it.date.take(4) }.distinct().sortedDescending() }
    val filterCount = listOfNotNull(fFormat, fYear, fRating, fLang, fAlist).size + (if (f3d) 1 else 0) + (if (fRewatch) 1 else 0)
    val filtersOn = filterCount > 0
    val list = sorted.filter {
        (fFormat == null || it.format.ifBlank { "Standard" } == fFormat) && (fYear == null || it.date.startsWith(fYear!!)) &&
        (!f3d || it.threeD) && (fRating == null || it.rating == fRating) &&
        (fLang == null || it.language.ifBlank { "English" } == fLang) && (fAlist == null || it.alist == fAlist) &&
        (!fRewatch || it.id in repeatIds)
    }.filter {
        query.isBlank() || (it.threeD && query.trim().equals("3d", true)) || it.title.contains(query, true) || it.theater.contains(query, true) ||
            (if (exactFormat != null) it.format.equals(exactFormat, true) else it.format.contains(query, true))
    }
    val grouped = list.groupBy { monthKey(it.date) }
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(title, fontFamily = Serif, fontSize = 30.sp, fontWeight = FontWeight.SemiBold, color = Ink, modifier = Modifier.weight(1f))
                val account by vm.user.collectAsState()
                Box(Modifier.clip(androidx.compose.foundation.shape.CircleShape).clickable(onClick = onSettings)) {
                    ProfileAvatar(account?.photoUrl?.toString(), account?.displayName?.firstOrNull() ?: account?.email?.firstOrNull() ?: '?', 38.dp)
                }
            }
            Text(when (scope) { 0 -> "$amcCount AMC visits"; 1 -> "${movies.size - amcCount} at other theaters"; else -> "${watch.size} to watch" }, fontSize = 13.sp, color = Muted)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("AMC", "Other theaters", "Watchlist").forEachIndexed { i, label ->
                    val on = scope == i
                    Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (on) Color.White else Muted,
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(if (on) Red else Surface1)
                            .clickable { scope = i }.padding(horizontal = 14.dp, vertical = 7.dp))
                }
            }
            if (scope != 2) {
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                query, { query = it }, singleLine = true,
                placeholder = { Text("Search title, theater or format", color = Muted) },
                leadingIcon = { Icon(Icons.Default.Search, null, tint = Muted) },
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = Surface1, unfocusedContainerColor = Surface1,
                    focusedBorderColor = Red, unfocusedBorderColor = Surface2),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                FilterTag(if (filtersOn) "Filters · $filterCount  ▾" else "Filters  ▾", filtersOn) { showFilters = true }
                if (filtersOn) Text("Clear", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Red,
                    modifier = Modifier.clip(RoundedCornerShape(50)).clickable { clearFilters() }.padding(horizontal = 8.dp, vertical = 6.dp))
            }
            if (filtersOn || query.isNotBlank()) Text("${list.size} of ${sorted.size} shown", fontSize = 12.sp, color = Muted, modifier = Modifier.padding(top = 6.dp))
            }
        }
        if (showFilters) FiltersDialog(fRating, yearChoices, fYear, formatChoices, fFormat, f3d, langChoices, fLang, fAlist, fRewatch,
            { fRating = it }, { fYear = it }, { fFormat = it }, { f3d = it }, { fLang = it }, { fAlist = it }, { fRewatch = it }, { clearFilters() }, { showFilters = false })
        if (scope == 2) WatchlistPane(watch, vm, onLogWatch) else
        LazyColumn(state = listState, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            grouped.forEach { (month, items) ->
                item(key = "h$month") {
                    Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(month.uppercase(), fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Gold, letterSpacing = 1.sp)
                        Spacer(Modifier.weight(1f))
                        Text("${items.size} movie${if (items.size == 1) "" else "s"}", fontSize = 12.sp, color = Muted)
                    }
                }
                items(items, key = { it.id }) { m -> MovieRow(m, m.id in repeatIds,
                    onTag = { tag ->
                        tagFilter {
                            when (tag) {
                                TAG_REWATCH -> fRewatch = !fRewatch
                                TAG_3D -> f3d = !f3d
                                TAG_FORMAT -> { val f = m.format.ifBlank { "Standard" }; fFormat = if (fFormat == f) null else f }
                                TAG_LANGUAGE -> { val l = m.language.ifBlank { "English" }; fLang = if (fLang == l) null else l }
                            }
                        }
                    }) { onClick(m) } } }
            }
        }
    }
}

@Composable
fun Chip(text: String, color: Color, onClick: (() -> Unit)? = null) {
    val shape = RoundedCornerShape(6.dp)
    Text(
        text, fontSize = 11.sp, fontWeight = FontWeight.Medium, color = color,
        modifier = Modifier.clip(shape).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .border(1.dp, color.copy(alpha = 0.75f), shape).padding(horizontal = 7.dp, vertical = 2.dp))
}

const val TAG_FORMAT = "format"
const val TAG_3D = "3d"
const val TAG_REWATCH = "rewatch"
const val TAG_LANGUAGE = "language"

/** [onTag] makes the tags tappable (used by the Log to filter by format, 3D, rewatch or language). */
@Composable
fun MovieRow(m: Movie, rewatch: Boolean = false, onTag: ((String) -> Unit)? = null, onClick: () -> Unit) {
    val accent = formatColor(m.format)
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Surface1),
        border = BorderStroke(0.5.dp, Hair),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(Modifier.height(IntrinsicSize.Min)) {
            Box(Modifier.width(3.dp).fillMaxHeight().background(accent))
            Box(Modifier.width(72.dp).fillMaxHeight().heightIn(min = 108.dp).background(accent.copy(alpha = 0.25f)), contentAlignment = Alignment.Center) {
                Icon(Icons.Default.Theaters, null, tint = accent.copy(alpha = 0.7f))
                if (m.posterPath.isNotBlank() && m.posterPath != "-") {
                    AsyncImage(
                        model = "https://image.tmdb.org/t/p/w342${m.posterPath}",
                        contentDescription = m.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize())
                }
            }
            Column(Modifier.weight(1f).padding(horizontal = 14.dp, vertical = 12.dp)) {
                Text(m.title, fontFamily = Serif, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, color = Ink, maxLines = 2)
                Spacer(Modifier.height(2.dp))
                val whenLine = listOfNotNull(prettyDate(m.date), m.showtime.ifBlank { null }?.let { prettyTime(it) }).joinToString(" · ")
                Text(whenLine, fontSize = 13.sp, color = InkSoft)
                val where = listOfNotNull(m.theater.ifBlank { null }, m.screen?.let { "Screen $it" }).joinToString(" · ")
                if (where.isNotBlank()) Text(where, fontSize = 12.sp, color = Muted)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Chip(m.format.ifBlank { "Standard" }, accent, onTag?.let { tap -> { tap(TAG_FORMAT) } })
                    if (m.threeD) Chip("3D", Color3D, onTag?.let { tap -> { tap(TAG_3D) } })
                    if (rewatch) Chip("Rewatch", Gold, onTag?.let { tap -> { tap(TAG_REWATCH) } })
                    if (m.language.isNotBlank() && m.language != "English") Chip(m.language, Orange, onTag?.let { tap -> { tap(TAG_LANGUAGE) } })
                }
            }
            Box(Modifier.width(1.dp).fillMaxHeight().padding(vertical = 8.dp).drawBehind {
                drawLine(Color(0xFF3A3A4F), Offset(0f, 0f), Offset(0f, size.height),
                    strokeWidth = 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f)))
            })
            Column(Modifier.width(92.dp).padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Text(money(m.total), fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = Ink)
                if (m.rating > 0) Text("★".repeat(m.rating), fontSize = 12.sp, color = Gold, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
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
            Text(top, fontFamily = Serif, fontSize = 26.sp, fontWeight = FontWeight.SemiBold, color = color)
            Text(bottom, fontSize = 11.sp, color = color.copy(alpha = 0.8f))
        }
    }
}

@Composable
fun DashboardScreen(movies: List<Movie>, subs: List<SubPayment>, options: List<Option>, vm: MainVM, scrollToTop: Int = 0) {
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    LaunchedEffect(scrollToTop) { if (scrollToTop > 0) scroll.animateScrollTo(0) }
    var addSub by remember { mutableStateOf(false) }
    var editPrice by remember { mutableStateOf(false) }
    val s = remember(movies, subs, options) {
        computeStats(movies, subs, options.filter { it.type == OptType.THEATER }.map { it.value }, options.filter { it.type == OptType.FORMAT }.map { it.value })
    }
    val multiple = if (s.subsPaid > 0) s.aListValue / s.subsPaid else 0.0
    val savedPct = if (s.aListValue > 0) (s.savings / s.aListValue).toFloat() else 0f
    Column(Modifier.fillMaxSize()) {
    val statTabs = listOf("Overview", "Money", "Theaters", "Habits", "Films")
    var stab by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(stab) { scroll.scrollTo(0) }
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        statTabs.forEachIndexed { i, label ->
            val on = stab == i
            Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                color = if (on) (if (Pal.light) Color.White else Color.Black) else Ink,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(if (on) Gold else Surface2)
                    .clickable { stab = i }
                    .padding(horizontal = 16.dp, vertical = 8.dp))
        }
    }
    Column(Modifier.weight(1f).verticalScroll(scroll).padding(start = 16.dp, end = 16.dp, top = 4.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(if (stab == 0) "Your A-List" else statTabs[stab], fontFamily = Serif, fontSize = 30.sp, fontWeight = FontWeight.SemiBold, color = Ink)

        StatPage(0, stab) {
        // Hero card with gauge
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp))
                .background(Surface1)
                .border(0.5.dp, Hair, RoundedCornerShape(26.dp))
                .padding(20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("TOTAL SAVED", fontSize = 12.sp, letterSpacing = 1.5.sp, color = Gold, fontWeight = FontWeight.Medium)
                Text(money(s.savings), fontFamily = Serif, fontSize = 36.sp, fontWeight = FontWeight.SemiBold, color = Gold)
                Spacer(Modifier.height(4.dp))
                Text("${money(s.aListValue)} of tickets for ${money(s.subsPaid)} in membership", fontSize = 13.sp, color = Muted)
            }
            Gauge(savedPct, String.format(Locale.US, "%.1f×", multiple), "return", color = Gold)
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Tile("Movies", s.totalMovies.toString(), Red, Modifier.weight(1f))
            Tile("Per \$1 spent", String.format(Locale.US, "$%.2f", s.valuePerDollar), Gold, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Tile("A-List value", money(s.aListValue), Green, Modifier.weight(1f))
            Tile("Membership paid", money(s.subsPaid), Purple, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Tile("Out of pocket", money(s.outOfPocket), Orange, Modifier.weight(1f))
            Tile("Gift card + voucher", "${s.giftCardMovies + s.voucherMovies}", Teal, Modifier.weight(1f))
        }

        }
        StatPage(1, stab) {
        ConcessionsSection(movies)

        }
        StatPage(0, stab) {
        run {
            val now = LocalDate.now()
            val ms = monthSummary(movies, subs, now.year, now.monthValue)
            val (won, total) = monthsPaidOff(movies, subs)
            Section("This month", Green) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Tile("A-List visits", ms.visits.toString(), Red, Modifier.weight(1f))
                    Tile("Free tickets", money(ms.value), Green, Modifier.weight(1f))
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    when {
                        ms.cost <= 0 -> "Add this month's membership payment to see if it paid off."
                        ms.paidOff -> "Paid for itself — ${money(ms.net)} ahead of the ${money(ms.cost)} membership."
                        else -> "${money(ms.cost - ms.value)} of tickets to go to cover the ${money(ms.cost)} membership."
                    }, color = if (ms.paidOff) Green else InkSoft, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                if (total > 0) Text("$won of $total paid months earned back their membership", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                val wk = visitsLast7Days(movies)
                Text("Last 7 days: $wk of ${Billing.WEEKLY_LIMIT} A-List movies used", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
            }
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
            s.byTheater.forEach { BarRow(it.first.ifBlank { "—" }, it.second, max, Red) }
        }
        Section("Formats", Blue) {
            val max = s.byFormat.maxOfOrNull { it.second } ?: 1
            s.byFormat.forEach { BarRow(it.first.ifBlank { "—" }, it.second, max, formatColor(it.first)) }
        }
        TheaterStatsSection(movies)
        LanguageSection(movies)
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
        StreaksSection(movies)
        HabitsSection(movies)
        MultiMovieDaysSection(movies)
        Section("Movies per month", Orange) {
            val months = listOf("J", "F", "M", "A", "M", "J", "J", "A", "S", "O", "N", "D")
            Row { Spacer(Modifier.width(44.dp)); months.forEach { Text(it, Modifier.weight(1f), fontSize = 11.sp, color = Muted) } }
            s.perMonth.forEach { (y, arr) ->
                val max = (arr.maxOrNull() ?: 1).coerceAtLeast(1)
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 2.dp)) {
                    Text("$y", Modifier.width(44.dp), fontSize = 12.sp, color = Muted)
                    arr.forEach { c ->
                        val color = if (c == 0) Surface2 else lerp(Color(0xFF7A2A3A), Gold, c.toFloat() / max)
                        Box(Modifier.weight(1f).height(26.dp).padding(1.5.dp).clip(RoundedCornerShape(5.dp)).background(color), contentAlignment = Alignment.Center) {
                            if (c > 0) Text("$c", fontSize = 10.sp, color = if (c * 2 > max) Color.Black else Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
        }
        StatPage(4, stab) {
        RecordsSection(movies)
        YearCompareSection(movies, subs, vm)
        FilmStatsSection(movies, vm)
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
            val now = Billing.priceNow(price, subs)
            Spacer(Modifier.height(6.dp))
            Text("Currently paying ${money(now)} / month", color = Ink, fontWeight = FontWeight.Bold)
            Text("Added automatically on the 30th of each month. A new price only changes months not charged yet.", color = Muted, fontSize = 12.sp)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { editPrice = true }, colors = ButtonDefaults.buttonColors(containerColor = Purple)) { Text("Change price") }
                OutlinedButton(onClick = { addSub = true }) { Text("Add / edit payment") }
            }
            if (editPrice) {
                var txt by remember { mutableStateOf(String.format(Locale.US, "%.2f", now)) }
                AlertDialog(
                    onDismissRequest = { editPrice = false },
                    title = { Text("Monthly price") },
                    text = { OutlinedTextField(txt, { txt = it }, label = { Text("Currently paying") }, singleLine = true) },
                    confirmButton = { TextButton(onClick = {
                        val v = txt.replace(",", ".").toDoubleOrNull()
                        if (v != null && v > 0) { vm.setMembershipPrice(v); editPrice = false }
                    }) { Text("Save") } },
                    dismissButton = { TextButton(onClick = { editPrice = false }) { Text("Cancel") } }
                )
            }
        }
        }
        Spacer(Modifier.height(110.dp))
    }
    }
    if (addSub) SubDialog(onSave = { vm.saveSub(it); addSub = false }, onDismiss = { addSub = false })
}

/** One page of the Stats tab; only the page that is selected is shown. */
@Composable
private fun StatPage(page: Int, selected: Int, content: @Composable ColumnScope.() -> Unit) {
    if (page == selected) Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) { content() }
}

@Composable
fun Tile(label: String, value: String, accent: Color, modifier: Modifier = Modifier) {
    Column(
        modifier.clip(RoundedCornerShape(20.dp))
            .background(Surface1)
            .border(0.5.dp, Hair, RoundedCornerShape(20.dp))
            .padding(14.dp)
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(accent))
        Spacer(Modifier.height(8.dp))
        Text(value, fontFamily = Serif, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = Ink, maxLines = 1)
        Text(label, fontSize = 12.sp, color = Muted)
    }
}

@Composable
fun Section(title: String, accent: Color, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Surface1).border(0.5.dp, Hair, RoundedCornerShape(20.dp)).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(3.dp).height(14.dp).clip(RoundedCornerShape(2.dp)).background(accent.copy(alpha = 0.9f)))
            Spacer(Modifier.width(8.dp))
            Text(title, fontFamily = Serif, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, color = Ink)
        }
        Spacer(Modifier.height(10.dp))
        content()
    }
}

@Composable
fun BarRow(label: String, count: Int, max: Int, color: Color) {
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row {
            Text(label, color = Ink, fontSize = 13.sp, modifier = Modifier.weight(1f))
            Text("$count", color = Ink, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }
        Spacer(Modifier.height(4.dp))
        Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(Surface2)) {
            Box(Modifier.fillMaxWidth(count.toFloat() / max.coerceAtLeast(1)).fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(color))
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
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp)) {
            Text("Lists", fontFamily = Serif, fontSize = 30.sp, fontWeight = FontWeight.SemiBold, color = Ink)
            Text("What shows up in the movie form and on Stats.", fontSize = 13.sp, color = Muted)
        }
        // one list at a time, with how many items each has
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            kinds.forEachIndexed { i, k ->
                val on = page == i
                val n = options.count { it.type == k.type }
                Text("${k.label.substringBefore(" /")} · $n", fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    color = if (on) (if (Pal.light) Color.White else Color.Black) else Ink,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(if (on) accents[i % accents.size] else Surface2)
                        .clickable { page = i }.padding(horizontal = 16.dp, vertical = 8.dp))
            }
            val on = page == kinds.size
            Text("A-List types", fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                color = if (on) (if (Pal.light) Color.White else Color.Black) else Ink,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(if (on) Green else Surface2)
                    .clickable { page = kinds.size }.padding(horizontal = 16.dp, vertical = 8.dp))
        }
        Column(Modifier.weight(1f).verticalScroll(scroll).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            val k = kinds.getOrNull(page)
            if (k != null) {
                OptionSection(k.label, accents[page % accents.size], k.type, options, { v -> movies.count { m -> k.get(m) == v } }, { vm.addOption(k.type, it) }) { pendingDelete = it }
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
    Section(title, accent) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                text, { text = it.take(Lists.MAX_LEN) }, singleLine = true,
                placeholder = { Text("Add new…", color = Muted) },
                modifier = Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = {
                    // same check for every list: tidy the name, refuse blanks and repeats (upper/lower case ignored)
                    val r = Lists.checkNew(type, text, options)
                    android.widget.Toast.makeText(ctx, r.message, android.widget.Toast.LENGTH_SHORT).show()
                    val v = r.value
                    if (v != null) { onAdd(v); text = "" }
                },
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
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Subscription payment") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(y, { y = it }, label = { Text("Year") }, singleLine = true)
                OutlinedTextField(m, { m = it }, label = { Text("Month (1-12)") }, singleLine = true)
                OutlinedTextField(a, { a = it }, label = { Text("Amount") }, singleLine = true)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val yy = y.toIntOrNull(); val mm = m.toIntOrNull(); val aa = a.toDoubleOrNull()
                if (yy != null && mm != null && mm in 1..12 && aa != null) onSave(SubPayment(yy, mm, aa))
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
    var fee by remember { mutableStateOf(initial?.fee?.toString() ?: "2.19") }
    var format by remember { mutableStateOf(initial?.format ?: "Standard") }
    var language by remember { mutableStateOf(initial?.language ?: "English") }
    var theater by remember { mutableStateOf(initial?.theater ?: existing.firstOrNull()?.theater ?: "") }
    var screen by remember { mutableStateOf(initial?.screen?.toString() ?: "") }
    var showtime by remember { mutableStateOf(initial?.showtime ?: "") }
    var alist by remember { mutableStateOf(initial?.alist ?: "Yes") }
    var threeD by remember { mutableStateOf(initial?.threeD ?: false) }
    var notes by remember { mutableStateOf(initial?.notes ?: "") }
    var swag by remember { mutableStateOf(initial?.swag ?: "") }
    var amc by remember { mutableStateOf(initial?.amc ?: true) }
    var rating by remember { mutableStateOf(initial?.rating ?: 0) }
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
    val formats = opt(OptType.FORMAT, existing.map { it.format })
    val languages = opt(OptType.LANGUAGE, existing.map { it.language })
    val theaters = opt(OptType.THEATER, existing.map { it.theater })
    val swagOpts = opt(OptType.SWAG, existing.map { it.swag })

    fun save() {
        if (title.isBlank()) return
        runCatching { LocalDate.parse(date) }.getOrNull() ?: return
        val savedConc = if (concBought) concRows.map { it.toItem() }.filter { it.price > 0 } else emptyList()
        onSave(Movie(
            id = initial?.id ?: 0, date = date, title = title.trim(),
            ticket = ticket.toDoubleOrNull() ?: 0.0, fee = fee.toDoubleOrNull() ?: 0.0,
            format = format, language = language, theater = theater,
            screen = screen.toIntOrNull(), showtime = showtime, alist = alist, threeD = threeD,
            notes = notes, swag = swag, amc = amc, rating = rating,
            concessions = savedConc.sumOf { it.price }, concessionsPay = payLabel(savedConc), concessionItems = encodeConc(savedConc),
            posterPath = if (initial != null && initial.title == title.trim()) initial.posterPath else if (pickedTitle == title.trim()) pickedPoster else ""))
    }
    var confirmDelete by remember { mutableStateOf(false) }
    val money2 = (ticket.toDoubleOrNull() ?: 0.0) + (fee.toDoubleOrNull() ?: 0.0)
    val decimal = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal)

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val view = androidx.compose.ui.platform.LocalView.current
        val light = Pal.light
        SideEffect {
            (view.parent as? DialogWindowProvider)?.window?.let { w ->
                androidx.core.view.WindowCompat.getInsetsController(w, view).apply {
                    isAppearanceLightStatusBars = light
                    isAppearanceLightNavigationBars = light
                }
            }
        }
        Box(Modifier.fillMaxSize().appBackdrop()) {
            Column(Modifier.fillMaxSize().systemBarsPadding().imePadding()) {
                // header: close, title, Save
                Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, "Close", tint = Ink) }
                    Text(if (initial == null) "Log a movie" else "Edit movie", fontFamily = Serif, fontSize = 24.sp,
                        fontWeight = FontWeight.SemiBold, color = Ink, modifier = Modifier.weight(1f))
                    Button(
                        onClick = { save() }, enabled = title.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = if (Pal.light) Color.White else Color.Black)
                    ) { Text("Save", fontWeight = FontWeight.Bold) }
                }
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // ---- what you watched ----
                    Section("Movie", Red) {
                        OutlinedTextField(title, { title = it }, label = { Text("Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        if (com.alisttracker.BuildConfig.TMDB_TOKEN.isBlank())
                            Text("Movie search is off in this build: it has no TMDB key. Add TMDB_TOKEN to local.properties and rebuild.",
                                color = Muted, fontSize = 12.sp)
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
                    Section("When and where", Blue) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            TapField(Icons.Default.DateRange, "Date", runCatching { prettyDate(date) }.getOrDefault(date), Modifier.weight(1f)) { showPicker = true }
                            TapField(Icons.Default.Schedule, "Showtime", if (showtime.isBlank()) "Not set" else prettyTime(showtime), Modifier.weight(1f)) { showTimePicker = true }
                        }
                        ChipChoice("Theater", theater, theaters, Blue) { theater = it }
                        OutlinedTextField(screen, { screen = it.filter { c -> c.isDigit() }.take(3) }, label = { Text("Screen number") }, singleLine = true,
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth())
                        SwitchRow("AMC theater (counts toward A-List stats)", amc) { amc = it }
                    }

                    // ---- how you watched it ----
                    Section("The screening", Purple) {
                        ChipChoice("Format", format, formats, Purple) { format = it }
                        SwitchRow("Watched in 3D", threeD) { threeD = it }
                        ChipChoice("Language", language, languages, Teal) { language = it }
                    }

                    // ---- money ----
                    Section("Tickets and cost", Green) {
                        Text("A-List", color = Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("Yes", "No", "Gift Card", "Voucher").forEach { PickChip(it, alist == it, aListColor(it)) { alist = it } }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(ticket, { ticket = it }, label = { Text("Ticket $") }, singleLine = true, keyboardOptions = decimal, modifier = Modifier.weight(1f))
                            OutlinedTextField(fee, { fee = it }, label = { Text("Fee $") }, singleLine = true, keyboardOptions = decimal, modifier = Modifier.weight(1f))
                        }
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Surface2).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("Total value", color = Muted, fontSize = 14.sp, modifier = Modifier.weight(1f))
                            Text(money(money2), color = Ink, fontFamily = Serif, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }

                    // ---- extras ----
                    Section("Popcorn and extras", Orange) {
                        ConcessionsEditor(concBought, { concBought = it }, concRows)
                        ChipChoice("Swag / freebies", swag, swagOpts, Orange, noneLabel = "None") { swag = it }
                    }

                    // ---- your take ----
                    Section("Your take", Gold) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Rating", color = Muted, fontSize = 14.sp, modifier = Modifier.width(64.dp))
                            StarRating(rating, size = 32.dp) { rating = it }
                        }
                        OutlinedTextField(notes, { notes = it }, label = { Text("Notes") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                    }

                    if (onDelete != null) OutlinedButton(
                        onClick = { confirmDelete = true }, modifier = Modifier.fillMaxWidth(),
                        border = BorderStroke(1.dp, Red.copy(alpha = 0.6f))
                    ) { Icon(Icons.Default.Delete, null, tint = Red); Spacer(Modifier.width(8.dp)); Text("Delete this movie", color = Red) }
                    Spacer(Modifier.height(24.dp))
                }
            }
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
}

/** A rounded pill you tap to pick one option. */
@Composable
private fun PickChip(label: String, on: Boolean, color: Color = Gold, onClick: () -> Unit) {
    Text(label, fontSize = 14.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
        color = if (on) (if (Pal.light) Color.White else Color.Black) else Ink,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(if (on) color else Surface2)
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp))
}

/** Options as pills; "+ New" lets you type one that is not in the list yet. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun ChipChoice(label: String, value: String, options: List<String>, accent: Color = Gold, noneLabel: String? = null, onChange: (String) -> Unit) {
    val inList = options.any { it.equals(value, ignoreCase = true) }
    var adding by remember { mutableStateOf(false) }
    Text(label, color = Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (noneLabel != null) PickChip(noneLabel, value.isBlank() && !adding, accent) { adding = false; onChange("") }
        options.forEach { o -> PickChip(o, o.equals(value, ignoreCase = true) && !adding, accent) { adding = false; onChange(o) } }
        val custom = value.isNotBlank() && !inList
        PickChip(if (custom) value else "+ New", custom || adding, accent) { adding = true }
    }
    if (adding || (value.isNotBlank() && !inList)) OutlinedTextField(
        if (inList) "" else value, { onChange(it.take(Lists.MAX_LEN)) }, singleLine = true,
        placeholder = { Text("Type a new one", color = Muted) }, modifier = Modifier.fillMaxWidth())
}

/** A field that opens a picker when tapped (date, showtime). */
@Composable
private fun TapField(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, value: String, modifier: Modifier, onClick: () -> Unit) {
    Row(modifier.clip(RoundedCornerShape(14.dp)).background(Surface2).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = Muted, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Column {
            Text(label, color = Muted, fontSize = 11.sp)
            Text(value, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
}

@Composable
private fun SwitchRow(label: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!on) }, verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Ink, fontSize = 15.sp, modifier = Modifier.weight(1f))
        Switch(on, onChange, colors = SwitchDefaults.colors(checkedTrackColor = Gold, checkedThumbColor = if (Pal.light) Color.White else Color.Black))
    }
}

/** Free-text field with a dropdown of existing options, so new values can be typed in. */
@Composable
fun Choice(label: String, value: String, options: List<String>, onChange: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedTextField(
            value, onChange, label = { Text(label) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            trailingIcon = { IconButton({ open = true }) { Icon(Icons.Default.ArrowDropDown, null) } })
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

@Composable
fun BoxScope.FloatingChrome(nav: NavState, tab: Int, tabs: List<Pair<String, androidx.compose.ui.graphics.vector.ImageVector>>, onTab: (Int) -> Unit, onAdd: () -> Unit) {
    val expanded = nav.expanded
    val fabBottom by androidx.compose.animation.core.animateDpAsState(if (expanded) 92.dp else 20.dp, label = "fab")
    if (tab == 0) FloatingActionButton(
                onClick = onAdd, containerColor = Red, contentColor = Color.White, shape = CircleShape,
                modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(end = 16.dp, bottom = fabBottom)
            ) { Icon(Icons.Default.Add, "Add movie") }

            Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 14.dp)) {
                AnimatedContent(
                    targetState = expanded,
                    transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
                    label = "nav"
                ) { open ->
                    if (open) {
                        Row(
                            Modifier.fillMaxWidth().shadow(10.dp, RoundedCornerShape(36.dp)).clip(RoundedCornerShape(36.dp))
                                .background(Surface1.copy(alpha = 0.97f)).padding(6.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically
                        ) {
                            tabs.forEachIndexed { i, (label, icon) ->
                                val sel = i == tab
                                Column(
                                    Modifier.weight(1f).clip(RoundedCornerShape(28.dp))
                                        .background(if (sel) Red else Color.Transparent)
                                        .clickable { onTab(i) }.padding(vertical = 8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(icon, label, tint = if (sel) Color.White else Muted)
                                    Text(label, fontSize = 11.sp, color = if (sel) Color.White else Muted, fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium)
                                }
                            }
                        }
                    } else {
                        Box(
                            Modifier.size(58.dp).shadow(10.dp, CircleShape).clip(CircleShape).background(Red)
                                .clickable { nav.expanded = true },
                            contentAlignment = Alignment.Center
                        ) { Icon(tabs[tab].second, tabs[tab].first, tint = Color.White) }
                    }
                }
            }


}

@Composable
private fun FilterDropdown(label: String, value: String, options: List<String>, onPick: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Muted, fontSize = 14.sp, modifier = Modifier.width(76.dp))
        Box(Modifier.weight(1f)) {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Surface2).clickable { open = true }.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(value, color = Ink, fontSize = 15.sp, modifier = Modifier.weight(1f))
                Icon(Icons.Default.KeyboardArrowDown, null, tint = Muted)
            }
            DropdownMenu(open, { open = false }) {
                options.forEachIndexed { i, o -> DropdownMenuItem(text = { Text(o) }, onClick = { onPick(i); open = false }) }
            }
        }
    }
}

@Composable
private fun FiltersDialog(
    ratingNow: Int?, years: List<String>, yearNow: String?, formats: List<String>, formatNow: String?, threeD: Boolean,
    langs: List<String>, langNow: String?, alistNow: String?, rewatchOnly: Boolean,
    onRating: (Int?) -> Unit, onYear: (String?) -> Unit, onFormat: (String?) -> Unit, on3D: (Boolean) -> Unit, onLang: (String?) -> Unit, onAlist: (String?) -> Unit, onRewatch: (Boolean) -> Unit, onClear: () -> Unit, onDone: () -> Unit
) {
    val ratingOpts = listOf("Any rating", "0 · Unrated", "1 ★", "2 ★★", "3 ★★★", "4 ★★★★", "5 ★★★★★")
    val yearOpts = listOf("All years") + years
    val formatOpts = listOf("All formats") + formats
    val langOpts = listOf("All languages") + langs
    val alistValues = listOf("Yes", "Gift Card", "Voucher", "No")
    val alistOpts = listOf("All tickets", "A-List", "Gift Card", "Voucher", "No A-List")
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text("Filters") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                FilterDropdown("Rating", ratingOpts[if (ratingNow == null) 0 else ratingNow + 1], ratingOpts) { onRating(if (it == 0) null else it - 1) }
                FilterDropdown("Year", yearNow ?: yearOpts[0], yearOpts) { onYear(if (it == 0) null else years[it - 1]) }
                FilterDropdown("Format", formatNow ?: formatOpts[0], formatOpts) { onFormat(if (it == 0) null else formats[it - 1]) }
                FilterDropdown("Language", langNow ?: langOpts[0], langOpts) { onLang(if (it == 0) null else langs[it - 1]) }
                FilterDropdown("Ticket", alistNow?.let { alistOpts[alistValues.indexOf(it) + 1] } ?: alistOpts[0], alistOpts) { onAlist(if (it == 0) null else alistValues[it - 1]) }
                Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(threeD, on3D); Text("Watched in 3D") }
                Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(rewatchOnly, onRewatch); Text("Rewatches only (2nd visit on)") }
            }
        },
        confirmButton = { TextButton(onClick = onDone) { Text("Done") } },
        dismissButton = { TextButton(onClick = onClear) { Text("Clear all", color = Red) } }
    )
}

@Composable
private fun FilterTag(label: String, on: Boolean, onClick: () -> Unit) {
    Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = if (on) Color.White else InkSoft,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(if (on) Red else Surface2).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 6.dp))
}
