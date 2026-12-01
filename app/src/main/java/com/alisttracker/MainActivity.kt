package com.alisttracker

import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.alisttracker.data.Xlsx
import com.alisttracker.data.*
import com.alisttracker.ui.AppRoot
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainVM(app: Application) : AndroidViewModel(app) {
    private val dao = AppDb.get(app).dao()
    val movies = dao.movies().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val subs = dao.subs().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** title -> runtime in minutes, from the saved TMDB details (used by Rewind's "hours watched"). */
    val runtimes = dao.allInfo()
        .map { list -> list.associate { it.title to (runCatching { org.json.JSONObject(it.json).optInt("runtime", 0) }.getOrDefault(0)) } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    /** title -> runtime, genres, directors and cast from the saved TMDB details (Stats: hours, genres, people). */
    val infos = dao.allInfo()
        .map { list -> list.mapNotNull { i -> parseFilmInfo(i.json)?.let { i.title to it } }.toMap() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    /** (done, total) while details are being looked up for Stats, otherwise null. */
    val infoProgress = kotlinx.coroutines.flow.MutableStateFlow<Pair<Int, Int>?>(null)
    private var infoFillStarted = false

    /** Looks up TMDB details for titles that have none yet. Once per app start; never touches posters. */
    fun fillMissingInfo() {
        val token = BuildConfig.TMDB_TOKEN
        if (infoFillStarted || token.isBlank()) return
        infoFillStarted = true
        viewModelScope.launch {
            runCatching {
                val todo = dao.allMovies().distinctBy { it.title }.filter { dao.info(it.title) == null }
                todo.forEachIndexed { i, m ->
                    infoProgress.value = i to todo.size
                    val json = Posters.details(token, m.title, m.date.take(4).toIntOrNull() ?: 0)
                    if (json != null) dao.putInfo(MovieInfo(m.title, json, System.currentTimeMillis()))
                    delay(150)
                }
            }
            infoProgress.value = null
        }
    }

    fun checkReleases() = viewModelScope.launch { runCatching { ReleaseReminders.check(getApplication()) } }

    val watchlist = dao.watchlist().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    suspend fun searchTmdb(q: String): List<Posters.Hit> {
        val token = BuildConfig.TMDB_TOKEN
        return if (token.isBlank()) emptyList() else Posters.searchMany(token, q)
    }
    fun addWatch(h: Posters.Hit) = viewModelScope.launch {
        dao.addWatch(com.alisttracker.data.WatchItem(h.id, h.title, h.release, h.poster, System.currentTimeMillis()))
        runCatching { ReleaseReminders.check(getApplication()) }
    }
    fun removeWatch(w: com.alisttracker.data.WatchItem) = viewModelScope.launch { dao.deleteWatch(w) }

    val options = dao.options().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** The signed-in person (null = signed out). The app shows the sign-in screen until this is set. */
    val user = kotlinx.coroutines.flow.MutableStateFlow(com.google.firebase.auth.FirebaseAuth.getInstance().currentUser)

    /** Keeps this phone and the person's account in step (see data/Cloud.kt). */
    val cloud = CloudSync(app, dao, viewModelScope,
        onPrefsApplied = { membershipPrice.value = billPrefs.getFloat("membership_price", 0f).toDouble() },
        onFirstSync = {
            seedOptionsIfEmpty(dao)   // first ever start: fill the lists once the account's own lists have been checked
            runCatching { ReleaseReminders.check(app) }
            autoBill()
            fetchPosters()
        })

    init {
        ReleaseReminders.schedule(app)
        viewModelScope.launch {
            Auth.user.collect { u ->
                user.value = u
                if (u != null) cloud.start(u.uid) else cloud.stop()
            }
        }
    }

    // ---- automatic monthly membership payment (AMC charges on the 30th) ----
    private val billPrefs = app.getSharedPreferences("settings", android.content.Context.MODE_PRIVATE)
    val membershipPrice = kotlinx.coroutines.flow.MutableStateFlow(billPrefs.getFloat("membership_price", 0f).toDouble())

    /** Adds every month that has been charged but is not recorded yet. Never changes a month already recorded. */
    fun autoBill() = viewModelScope.launch {
        val have = dao.allSubs()
        val price = Billing.priceNow(membershipPrice.value, have)
        val add = Billing.missing(have, price, java.time.LocalDate.now())
        if (add.isNotEmpty()) { dao.upsertSubs(add); MonthWidget.refresh(getApplication()) }
    }

    /** New price. Only months that have not been charged yet change; earlier months stay as they were. */
    fun setMembershipPrice(price: Double) = viewModelScope.launch {
        if (price <= 0.0) return@launch
        membershipPrice.value = price
        billPrefs.edit().putFloat("membership_price", price.toFloat()).apply()
        cloud.poke()
        val ahead = Billing.futureWithPrice(dao.allSubs(), price, java.time.LocalDate.now())
        if (ahead.isNotEmpty()) dao.upsertSubs(ahead)
        autoBill()
        MonthWidget.refresh(getApplication())
    }

    // ---- poster the user picked for a title (kept in settings so refreshes never replace it) ----
    private fun customPosters(): org.json.JSONObject =
        runCatching { org.json.JSONObject(sheetPrefs.getString("custom_posters", "{}") ?: "{}") }.getOrDefault(org.json.JSONObject())
    private fun customPoster(title: String): String? = customPosters().optString(title.trim().lowercase(), "").takeIf { it.isNotBlank() }

    suspend fun posterChoices(m: Movie): List<String> {
        val token = BuildConfig.TMDB_TOKEN
        return if (token.isBlank()) emptyList() else Posters.posterOptions(token, m.title, m.date.take(4).toIntOrNull() ?: 0)
    }
    fun choosePoster(title: String, path: String) = viewModelScope.launch {
        sheetPrefs.edit().putString("custom_posters", customPosters().put(title.trim().lowercase(), path).toString()).apply()
        dao.forcePoster(title, path)
        cloud.poke()
    }

    /** Fills in missing posters from TMDB when a key is set in local.properties. */
    fun fetchPosters() = viewModelScope.launch {
        val token = BuildConfig.TMDB_TOKEN
        if (token.isBlank()) return@launch
        for (td in dao.titlesWithoutPoster()) {
            val p = customPoster(td.title) ?: Posters.lookup(token, td.title, td.date.take(4).toIntOrNull() ?: 0) ?: continue
            dao.setPoster(td.title, p)
            delay(120)
        }
    }

    /** Writes every movie, payment and list item as JSON to a file the user picked (Drive, Downloads...). */
    suspend fun backupTo(uri: android.net.Uri): Int = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val all = dao.allMovies()
        val root = org.json.JSONObject()
        root.put("app", "alist-tracker")
        root.put("version", 1)
        root.put("exportedAt", System.currentTimeMillis())
        root.put("movies", org.json.JSONArray().also { arr -> all.forEach { m ->
            arr.put(org.json.JSONObject().apply {
                put("id", m.id); put("date", m.date); put("title", m.title); put("ticket", m.ticket); put("fee", m.fee)
                put("format", m.format); put("threeD", m.threeD); put("language", m.language); put("theater", m.theater)
                put("screen", m.screen ?: org.json.JSONObject.NULL); put("showtime", m.showtime); put("alist", m.alist)
                put("notes", m.notes); put("swag", m.swag); put("amc", m.amc); put("posterPath", m.posterPath); put("rating", m.rating)
                put("concessions", m.concessions); put("concessionsPay", m.concessionsPay); put("concessionItems", m.concessionItems); put("uid", m.uid)
            }) } })
        root.put("subs", org.json.JSONArray().also { arr -> subs.value.forEach { s ->
            arr.put(org.json.JSONObject().apply { put("year", s.year); put("month", s.month); put("amount", s.amount) }) } })
        root.put("options", org.json.JSONArray().also { arr -> options.value.forEach { o ->
            arr.put(org.json.JSONObject().apply { put("type", o.type); put("value", o.value); put("sortOrder", o.sortOrder) }) } })
        getApplication<Application>().contentResolver.openOutputStream(uri, "wt")!!.use { it.write(root.toString(2).toByteArray()) }
        all.size
    }

    private val prettyDateFmt = java.time.format.DateTimeFormatter.ofPattern("MMM d, yyyy", java.util.Locale.US)
    private fun sheetDate(d: String) = runCatching { java.time.LocalDate.parse(d).format(prettyDateFmt) }.getOrDefault(d)
    private fun sheetDay(d: String) = runCatching { java.time.LocalDate.parse(d).dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.US) }.getOrDefault("")
    private fun sheetTime(t: String) = runCatching { java.time.LocalTime.parse(t).format(java.time.format.DateTimeFormatter.ofPattern("h:mm a", java.util.Locale.US)) }.getOrDefault(t)
    private fun money2(v: Double) = String.format(java.util.Locale.US, "%.2f", v)

    /** One styled Excel workbook: Summary, Movie Log, Other Theatres and Membership tabs, laid out like the original tracker sheet. */
    suspend fun exportXlsx(uri: android.net.Uri): Int = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        fun hdr(vararg t: String) = t.map { Xlsx.Cell(it, Xlsx.S_HEADER) }
        val amc = dao.allMovies().filter { it.amc }.sortedWith(compareBy({ it.date }, { it.showtime }))
        val other = dao.allMovies().filter { !it.amc }.sortedBy { it.date }
        fun d(s: String): Any? = runCatching { java.time.LocalDate.parse(s) }.getOrNull() ?: s
        fun alt(i: Int) = i % 2 == 1

        val logRows = mutableListOf(hdr("Date", "Day", "Movie Title", "Ticket Value", "Conv. Fee", "Total Value", "Format", "Language", "Theater", "Screen",
            "Showtime", "A-List", "Notes", "Swag / Freebies", "Rating", "Concessions", "Paid with"))
        amc.forEachIndexed { i, m ->
            val z = alt(i); val r = i + 2
            logRows += listOf(
                Xlsx.Cell(d(m.date), if (z) Xlsx.S_DATE_ALT else Xlsx.S_DATE),
                Xlsx.Cell(sheetDay(m.date), if (z) Xlsx.S_TEXT_ALT else Xlsx.S_TEXT),
                Xlsx.Cell(m.title, if (z) Xlsx.S_TEXT_ALT else Xlsx.S_TEXT),
                Xlsx.Cell(m.ticket, if (z) Xlsx.S_MONEY_ALT else Xlsx.S_MONEY),
                Xlsx.Cell(m.fee, if (z) Xlsx.S_MONEY_ALT else Xlsx.S_MONEY),
                Xlsx.Cell(m.ticket + m.fee, if (z) Xlsx.S_MONEY_ALT else Xlsx.S_MONEY, formula = "D$r+E$r"),
                Xlsx.Cell(sheetFmt(m), Xlsx.S_PILL),
                Xlsx.Cell(m.language, if (z) Xlsx.S_TEXT_ALT else Xlsx.S_TEXT),
                Xlsx.Cell(m.theater, if (z) Xlsx.S_TEXT_ALT else Xlsx.S_TEXT),
                Xlsx.Cell(m.screen, if (z) Xlsx.S_CENTER_ALT else Xlsx.S_CENTER),
                Xlsx.Cell(sheetTime(m.showtime), if (z) Xlsx.S_CENTER_ALT else Xlsx.S_CENTER),
                Xlsx.Cell(m.alist, if (z) Xlsx.S_CENTER_ALT else Xlsx.S_CENTER),
                Xlsx.Cell(m.notes, if (z) Xlsx.S_TEXT_ALT else Xlsx.S_TEXT),
                Xlsx.Cell(m.swag, if (z) Xlsx.S_TEXT_ALT else Xlsx.S_TEXT),
                Xlsx.Cell(if (m.rating > 0) m.rating else null, if (z) Xlsx.S_INT_ALT else Xlsx.S_INT),
                Xlsx.Cell(if (m.concessions > 0) m.concessions else null, if (z) Xlsx.S_MONEY_ALT else Xlsx.S_MONEY),
                Xlsx.Cell(m.concessionsPay, if (z) Xlsx.S_TEXT_ALT else Xlsx.S_TEXT))
        }
        val logSheet = Xlsx.Sheet("Movie Log", listOf(12.0, 11.0, 38.0, 14.0, 12.0, 14.0, 16.0, 14.0, 28.0, 8.0, 12.0, 11.0, 40.0, 20.0, 8.0, 14.0, 14.0), logRows)

        val otherRows = mutableListOf(hdr("Date", "Day", "Movie Name", "Ticket Price", "Format", "Location", "Notes"))
        other.forEachIndexed { i, m ->
            val z = alt(i)
            otherRows += listOf(
                Xlsx.Cell(d(m.date), if (z) Xlsx.S_DATE_ALT else Xlsx.S_DATE),
                Xlsx.Cell(sheetDay(m.date), if (z) Xlsx.S_TEXT_ALT else Xlsx.S_TEXT),
                Xlsx.Cell(m.title, if (z) Xlsx.S_TEXT_ALT else Xlsx.S_TEXT),
                Xlsx.Cell(m.total, if (z) Xlsx.S_MONEY_ALT else Xlsx.S_MONEY),
                Xlsx.Cell(sheetFmt(m), if (z) Xlsx.S_TEXT_ALT else Xlsx.S_TEXT),
                Xlsx.Cell(m.theater, if (z) Xlsx.S_TEXT_ALT else Xlsx.S_TEXT),
                Xlsx.Cell(m.notes, if (z) Xlsx.S_TEXT_ALT else Xlsx.S_TEXT))
        }
        val otherSheet = Xlsx.Sheet("Other Theatres", listOf(12.0, 11.0, 38.0, 14.0, 22.0, 30.0, 42.0), otherRows)

        val allSubs = subs.value
        val years = allSubs.map { it.year }.distinct().sorted()
        val months = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
        val subRows = mutableListOf(hdr("Year", *months.toTypedArray(), "Total"))
        years.forEachIndexed { i, y ->
            val z = alt(i); val r = i + 2
            val vals = (1..12).map { m -> allSubs.find { it.year == y && it.month == m }?.amount }
            subRows += listOf(Xlsx.Cell(y, if (z) Xlsx.S_INT_ALT else Xlsx.S_INT)) +
                vals.map { Xlsx.Cell(it, if (z) Xlsx.S_MONEY_ALT else Xlsx.S_MONEY) } +
                Xlsx.Cell(vals.filterNotNull().sum(), Xlsx.S_MONEY_BOLD, formula = "SUM(B$r:M$r)")
        }
        val subSheet = Xlsx.Sheet("Membership", listOf(8.0) + List(12) { 10.0 } + listOf(12.0), subRows)

        val lastLog = amc.size + 1
        val paid = allSubs.sumOf { it.amount }
        val value = amc.sumOf { it.ticket + it.fee }
        fun row(label: String, v: Any?, f: String?, money: Boolean) =
            listOf(Xlsx.Cell(label, Xlsx.S_LABEL), Xlsx.Cell(v, if (money) Xlsx.S_MONEY_BOLD else Xlsx.S_INT, formula = f))
        val sumRows = listOf(
            listOf(Xlsx.Cell("A-List Tracker", Xlsx.S_TITLE)),
            listOf(Xlsx.Cell("Exported " + java.time.LocalDate.now().format(prettyDateFmt) + ". Numbers update if you edit the other tabs.", Xlsx.S_NOTE)),
            listOf(Xlsx.Cell(null)),
            row("AMC movies watched", amc.size, "COUNTA('Movie Log'!C2:C${maxOf(lastLog, 2)})", false),
            row("Other theatre visits", other.size, "COUNTA('Other Theatres'!C2:C${maxOf(other.size + 1, 2)})", false),
            row("Total ticket value", value, "SUM('Movie Log'!F2:F${maxOf(lastLog, 2)})", true),
            row("Membership paid", paid, "SUM(Membership!N2:N${maxOf(years.size + 1, 2)})", true),
            row("Savings", value - paid, "B6-B7", true))
        val sumSheet = Xlsx.Sheet("Summary", listOf(26.0, 16.0), sumRows, freezeHeader = false, filter = false, showGrid = false)

        getApplication<Application>().contentResolver.openOutputStream(uri, "wt")!!.use { Xlsx.write(it, listOf(sumSheet, logSheet, otherSheet, subSheet)) }
        amc.size + other.size
    }

    private val sheetPrefs = app.getSharedPreferences("settings", android.content.Context.MODE_PRIVATE)

    // ---------- Two-way sync: pull changes made in the sheet, merge safely, then push ----------
    /** The sheet has no 3D column: a 3D visit is written as "IMAX 3D" in the Format column. */
    private fun sheetFmt(m: Movie) = if (m.threeD) "${m.format} 3D" else m.format
    private fun is3dText(s: String) = Regex("(?i)3d\\s*$").containsMatchIn(s.trim())
    private fun baseFmt(s: String) = s.trim().replace(Regex("(?i)\\s*3d\\s*$"), "").trim().ifBlank { "Standard" }
    private fun m2s(v: Double) = String.format(java.util.Locale.US, "%.2f", v)
    private fun normTime(t: String): String {
        val x = Regex("^(\\d{1,2}):(\\d{2})").find(t.trim()) ?: return t.trim()
        return String.format(java.util.Locale.US, "%02d:%s", x.groupValues[1].toInt(), x.groupValues[2])
    }
    /** True when the app already has this same movie (same title/theater/format/price/time) within 10 days: a shifted copy, not a new visit. */
    private fun looksLikeCopy(m: Movie, existing: List<Movie>): Boolean {
        val d = runCatching { java.time.LocalDate.parse(m.date) }.getOrNull() ?: return false
        return existing.any { e ->
            e.amc == m.amc && e.title.trim().equals(m.title.trim(), true) && e.theater.trim() == m.theater.trim() &&
            e.format.trim() == m.format.trim() && e.threeD == m.threeD && m2s(e.ticket) == m2s(m.ticket) && normTime(e.showtime) == normTime(m.showtime) &&
            runCatching { kotlin.math.abs(java.time.temporal.ChronoUnit.DAYS.between(java.time.LocalDate.parse(e.date), d)) <= 10 }.getOrDefault(false)
        }
    }

    private fun keyOf(m: Movie) =
        if (m.amc) "A|${m.date}|${m.title.trim().lowercase()}|${normTime(m.showtime)}" else "O|${m.date}|${m.title.trim().lowercase()}"
    private fun canon(m: Movie) =
        (if (m.amc) listOf(m.date, m.title.trim(), m2s(m.ticket), m2s(m.fee), m.format.trim(), if (m.threeD) "3D" else "", m.language.trim(), m.theater.trim(),
            m.screen?.toString() ?: "", normTime(m.showtime), m.alist.trim(), m.notes.trim(), m.swag.trim()) + (if (m.rating > 0) listOf("r${m.rating}") else emptyList()) +
            (if (m.concessions > 0) listOf("c${m2s(m.concessions)}${m.concessionsPay.trim()}") else emptyList())
         else listOf(m.date, m.title.trim(), m2s(m.total), sheetFmt(m).trim(), m.theater.trim(), m.notes.trim())).joinToString("\u0001")




    /** Rows that look like copies made by a date-shifted import: same movie one day earlier than an older row. */
    suspend fun findDuplicates(): List<Movie> = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val all = dao.allMovies()
        val groups = all.groupBy { listOf(it.title.trim().lowercase(), it.theater, it.format, it.threeD, m2s(it.ticket), m2s(it.fee), normTime(it.showtime), it.amc) }
        val dups = mutableListOf<Movie>()
        for (g in groups.values) {
            val sorted = g.mapNotNull { m -> runCatching { java.time.LocalDate.parse(m.date) }.getOrNull()?.let { it to m } }
                .sortedWith(compareBy({ it.first }, { it.second.id }))
            var keep: java.time.LocalDate? = null
            for ((d, m) in sorted) {
                val k = keep
                if (k != null && java.time.temporal.ChronoUnit.DAYS.between(k, d) in 0..10) dups += m else keep = d
            }
        }
        dups
    }

    fun removeDuplicates(onDone: (Int) -> Unit) = viewModelScope.launch {
        val d = findDuplicates()
        d.forEach { dao.delete(it) }
        onDone(d.size)
    }






    /** Replaces everything in the app with the contents of a backup file. Returns the movie count, or -1 if the file is not a backup. */
    suspend fun restoreFrom(uri: android.net.Uri): Int = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val text = getApplication<Application>().contentResolver.openInputStream(uri)!!.use { String(it.readBytes()) }
        val root = runCatching { org.json.JSONObject(text) }.getOrNull()
        if (root == null || root.optString("app") != "alist-tracker") return@withContext -1
        val ms = root.getJSONArray("movies").let { a -> (0 until a.length()).map { a.getJSONObject(it) }.map { j ->
            Movie(
                id = j.optLong("id"), date = j.getString("date"), title = j.getString("title"),
                ticket = j.optDouble("ticket", 0.0), fee = j.optDouble("fee", 0.0),
                format = j.optString("format", "Standard"), threeD = j.optBoolean("threeD", false), language = j.optString("language", "English"),
                theater = j.optString("theater", ""), screen = if (j.isNull("screen")) null else j.optInt("screen"),
                showtime = j.optString("showtime", ""), alist = j.optString("alist", "Yes"),
                notes = j.optString("notes", ""), swag = j.optString("swag", ""), amc = j.optBoolean("amc", true),
                posterPath = j.optString("posterPath", ""), rating = j.optInt("rating", 0),
                concessions = j.optDouble("concessions", 0.0), concessionsPay = j.optString("concessionsPay", ""),
                concessionItems = j.optString("concessionItems", ""), uid = j.optString("uid", ""))
        } }
        val ss = root.getJSONArray("subs").let { a -> (0 until a.length()).map { a.getJSONObject(it) }.map { SubPayment(it.getInt("year"), it.getInt("month"), it.getDouble("amount")) } }
        val os = root.getJSONArray("options").let { a -> (0 until a.length()).map { a.getJSONObject(it) }.map { Option(it.getString("type"), it.getString("value"), it.optInt("sortOrder")) } }
        dao.deleteAllMovies(); dao.deleteAllSubs(); dao.deleteAllOptions()
        dao.upsertAll(ms); dao.upsertSubs(ss); dao.addOptions(os)
        ms.size
    }

    /** Settings → forget every saved poster/detail and download them again. */
    fun refetchAll() = viewModelScope.launch {
        dao.clearAllInfo()
        dao.clearAllPosters()
        fetchPosters()
    }

    /** Forget the saved details/poster for this title and look them up again. */
    suspend fun refreshInfo(m: Movie): String? {
        dao.deleteInfo(m.title)
        dao.clearPoster(m.title)
        val json = loadInfo(m)
        fetchPosters()
        return json
    }

    /** Cast, synopsis and other details for the movie screen (cached after the first look-up). */
    suspend fun loadInfo(m: Movie): String? {
        dao.info(m.title)?.let { return it }
        val token = BuildConfig.TMDB_TOKEN
        if (token.isBlank()) return null
        val json = Posters.details(token, m.title, m.date.take(4).toIntOrNull() ?: 0) ?: return null
        dao.putInfo(MovieInfo(m.title, json, System.currentTimeMillis()))
        if (customPoster(m.title) == null)
            org.json.JSONObject(json).optString("poster", "").takeIf { it.isNotBlank() }?.let { dao.forcePoster(m.title, it) }
        return json
    }

    fun save(m0: Movie) = viewModelScope.launch {
        // tidy what was typed and match it to the spelling already in use ("imax" -> "IMAX"), see data/Lists.kt
        val m = Lists.normalize(m0, dao.allOptions(), dao.allMovies().filter { it.id != m0.id })
        dao.upsert(m)
        MonthWidget.refresh(getApplication())
        // anything newly typed in the form becomes part of the lists
        addMissingOptions(listOf(m), emptySet())
        fetchPosters()
    }
    fun addOption(type: String, value: String) = viewModelScope.launch {
        Lists.checkNew(type, value, dao.allOptions()).value?.let { dao.addOption(Option(type, it, 999)) }
    }

    // ---------- lists (theaters, formats, languages, swag): one code path for every list, see data/Lists.kt ----------
    /** Adds list values found on these movies that the lists don't have yet (upper/lower case ignored). */
    private suspend fun addMissingOptions(ms: List<Movie>, seen: Set<String>) {
        val opts = dao.allOptions()
        Lists.kinds.forEach { k -> Lists.newFromSheet(k.type, ms.map { k.get(it) }, opts, seen).forEach { dao.addOption(Option(k.type, it, 999)) } }
    }
    /** Every list value this phone has had or has seen in the sheet. Used so that something removed here doesn't come back from the sheet. */
    private fun seenLists(): Set<String> = sheetPrefs.getStringSet("lists_seen", emptySet())?.toSet() ?: emptySet()
    private suspend fun rememberLists(extra: Collection<String> = emptyList()) {
        val s = HashSet(seenLists())
        dao.allOptions().forEach { s += Lists.seenKey(it.type, it.value) }
        s += extra
        sheetPrefs.edit().putStringSet("lists_seen", s).apply()
    }
    fun deleteOption(o: Option) = viewModelScope.launch { dao.deleteOption(o) }
    fun delete(m: Movie) = viewModelScope.launch { dao.delete(m); MonthWidget.refresh(getApplication()) }
    fun saveSub(s: SubPayment) = viewModelScope.launch { dao.upsertSub(s); MonthWidget.refresh(getApplication()) }
}

class MainActivity : ComponentActivity() {
    private val vm: MainVM by viewModels()
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent { AppRoot(vm) }
    }

    override fun onResume() {
        super.onResume()
        vm.autoBill()
    }
}

