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
import androidx.room.withTransaction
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

    /** When this movie's tickets go on sale, and standard tickets if those come later (epoch millis, 0 = none). */
    fun setSale(w: com.alisttracker.data.WatchItem, first: Long, second: Long) = viewModelScope.launch { dao.setSale(w.tmdbId, first, second) }
    fun checkTickets() = viewModelScope.launch { runCatching { TicketReminders.check(getApplication()) } }

    val options = dao.options().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** The signed-in person (null = signed out). The app shows the sign-in screen until this is set. */
    val user = kotlinx.coroutines.flow.MutableStateFlow(Auth.ready(com.google.firebase.auth.FirebaseAuth.getInstance().currentUser))

    /** Keeps this phone and the person's account in step (see data/Cloud.kt). */
    val cloud = CloudSync(app, dao, viewModelScope,
        onPrefsApplied = {
            membershipPrice.value = billPrefs.getFloat("membership_price", 0f).toDouble()
            billDay.value = storedBillDay()
        },
        onFirstSync = {
            seedOptionsIfEmpty(dao)   // first ever start: fill the lists once the account's own lists have been checked
            firstSyncDone.value = true
            runCatching { ReleaseReminders.check(app) }
            autoBill()
            fetchPosters()
        })

    /** True once this start's first sync has finished, so "no movies yet" really means a new account (see the welcome sheet). */
    val firstSyncDone = kotlinx.coroutines.flow.MutableStateFlow(false)

    /** A visit to rate, from tapping a "How was …?" notification (see Reminders). */
    val rateRequest = kotlinx.coroutines.flow.MutableStateFlow<Long?>(null)

    init {
        ReleaseReminders.schedule(app)
        Reminders.scheduleStreak(app)
        // ticket alerts follow the watchlist, whichever way it changed: here, from another phone, or at sign-out
        viewModelScope.launch { dao.watchlist().collect { runCatching { TicketReminders.check(app) } } }
        viewModelScope.launch {
            var wasSignedIn = false
            Auth.user.collect { u ->
                user.value = u
                if (u != null) {
                    wasSignedIn = true
                    cloud.start(u.uid)
                    fetchPosters()   // every start: fill in any poster that is still missing (no-op when none are)
                } else {
                    cloud.stop()
                    if (wasSignedIn) {
                        // just signed out: forget that account's plan, and wait for the next account's own first sync
                        wasSignedIn = false
                        firstSyncDone.value = false
                        membershipPrice.value = billPrefs.getFloat("membership_price", 0f).toDouble()
                        billDay.value = storedBillDay()
                    }
                }
            }
        }
    }

    // ---- automatic monthly membership payment (AMC charges on the day you joined; the 30th until one is set) ----
    private val billPrefs = app.getSharedPreferences("settings", android.content.Context.MODE_PRIVATE)
    val membershipPrice = kotlinx.coroutines.flow.MutableStateFlow(billPrefs.getFloat("membership_price", 0f).toDouble())
    private fun storedBillDay() = billPrefs.getInt("bill_day", 0).let { if (it in 1..31) it else Billing.DAY }
    /** Day of the month AMC charges the membership. */
    val billDay = kotlinx.coroutines.flow.MutableStateFlow(storedBillDay())

    fun setBillDay(day: Int) {
        if (day !in 1..31) return
        billDay.value = day
        billPrefs.edit().putInt("bill_day", day).apply()
        cloud.poke()
        autoBill()
    }

    /**
     * From the welcome sheet: the plan's price and charge day. On an account with no payments yet it records the
     * latest charge, so the monthly payments carry on from there by themselves.
     */
    fun startMembership(price: Double, day: Int) {
        if (price <= 0.0 || day !in 1..31) return
        billDay.value = day
        billPrefs.edit().putInt("bill_day", day).apply()
        setMembershipPrice(price)
    }

    /** Adds every month that has been charged but is not recorded yet. Never changes a month already recorded. */
    fun autoBill() = viewModelScope.launch {
        val have = dao.allSubs()
        val price = Billing.priceNow(membershipPrice.value, have)
        val add = Billing.missing(have, price, java.time.LocalDate.now(), billDay.value)
        if (add.isNotEmpty()) { dao.upsertSubs(add); MonthWidget.refresh(getApplication()) }
    }

    /** New price. Only months that have not been charged yet change; earlier months stay as they were. */
    fun setMembershipPrice(price: Double) = viewModelScope.launch {
        if (price <= 0.0) return@launch
        membershipPrice.value = price
        billPrefs.edit().putFloat("membership_price", price.toFloat()).apply()
        // no payment recorded yet (a new account): record the latest charge, so the monthly fill has somewhere to start
        if (dao.allSubs().isEmpty()) {
            val ym = Billing.lastCharged(java.time.LocalDate.now(), billDay.value)
            dao.upsertSubs(listOf(SubPayment(ym.year, ym.monthValue, price)))
        }
        cloud.poke()
        val ahead = Billing.futureWithPrice(dao.allSubs(), price, java.time.LocalDate.now(), billDay.value)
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

        // ---------- Dashboard: the same blocks as the old sheet's Dashboard tab, plus charts ----------
        val grid = HashMap<Long, Xlsx.Cell>()
        fun put(r: Int, c: Int, cell: Xlsx.Cell) { grid[r.toLong() * 100 + c] = cell }
        fun sec(r: Int, c: Int, title: String, vararg heads: String) {   // a burgundy header; extra heads fill the next cells
            put(r, c, Xlsx.Cell(title, Xlsx.S_SEC))
            heads.forEachIndexed { i, h -> put(r, c + 1 + i, Xlsx.Cell(h, Xlsx.S_SEC)) }
        }
        val aMovies = amc.filter { it.alist == "Yes" }
        val aValue = aMovies.sumOf { it.total }
        val paid = allSubs.sumOf { it.amount }
        val outOfPocket = amc.filter { it.alist == "No" }.sumOf { it.total }
        val totalSpent = paid + outOfPocket
        val ratings = amc.filter { it.rating > 0 }
        val summary = listOf<Triple<String, Any?, Int>>(
            Triple("Total Movies Watched", amc.size, Xlsx.S_INT),
            Triple("A-List Movies", aMovies.size, Xlsx.S_INT),
            Triple("A-List Ticket Value", aValue, Xlsx.S_MONEY),
            Triple("Subscription Fees Paid", paid, Xlsx.S_MONEY),
            Triple("A-List Total Savings", aValue - paid, Xlsx.S_MONEY_BOLD),
            Triple("Out-of-Pocket Tickets", outOfPocket, Xlsx.S_MONEY),
            Triple("Total Spent", totalSpent, Xlsx.S_MONEY),
            Triple("Value per \$1 Spent", if (totalSpent > 0) aValue / totalSpent else null, Xlsx.S_DEC),
            Triple("Movies with Freebies", amc.count { it.swag.isNotBlank() }, Xlsx.S_INT),
            Triple("Gift Card Movies", amc.count { it.alist == "Gift Card" }, Xlsx.S_INT),
            Triple("Gift Card Value", amc.filter { it.alist == "Gift Card" }.sumOf { it.total }, Xlsx.S_MONEY),
            Triple("Voucher Movies", amc.count { it.alist == "Voucher" }, Xlsx.S_INT),
            Triple("Voucher Value", amc.filter { it.alist == "Voucher" }.sumOf { it.total }, Xlsx.S_MONEY),
            Triple("Concessions Spent", amc.sumOf { it.concessions }, Xlsx.S_MONEY),
            Triple("Average Rating", if (ratings.isEmpty()) null else ratings.sumOf { it.rating }.toDouble() / ratings.size, Xlsx.S_DEC),
            Triple("Other Theatre Visits", other.size, Xlsx.S_INT))
        val top = 3   // first block header row (zero-based)
        sec(top, 1, "Summary"); put(top, 2, Xlsx.Cell(null, Xlsx.S_SEC))
        summary.forEachIndexed { i, (label, v, st) ->
            put(top + 1 + i, 1, Xlsx.Cell(label, if (i % 2 == 0) Xlsx.S_LABEL else Xlsx.S_BOLD))
            put(top + 1 + i, 2, Xlsx.Cell(v, st))
        }
        fun counts(sel: (Movie) -> String) = amc.groupingBy { sel(it).ifBlank { "Unknown" } }.eachCount().entries.sortedByDescending { it.value }
        fun sums(sel: (Movie) -> String) = amc.groupBy { sel(it).ifBlank { "Unknown" } }.map { (k, v) -> k to v.sumOf { it.total } }.sortedByDescending { it.second }
        val theaters = counts { it.theater }; val formats = counts { sheetFmt(it) }; val langs = counts { it.language }
        fun countBlock(c: Int, title: String, rows: List<Map.Entry<String, Int>>) {
            sec(top, c, title); put(top, c + 1, Xlsx.Cell(rows.sumOf { it.value }, Xlsx.S_SEC))
            rows.forEachIndexed { i, e ->
                put(top + 1 + i, c, Xlsx.Cell(e.key, if (i % 2 == 0) Xlsx.S_LABEL else Xlsx.S_BOLD))
                put(top + 1 + i, c + 1, Xlsx.Cell(e.value, Xlsx.S_INT))
            }
        }
        countBlock(4, "Theater Visits", theaters); countBlock(7, "Format Count", formats); countBlock(10, "Languages", langs)
        val sec1Rows = maxOf(summary.size, theaters.size, formats.size, langs.size)

        val r2 = top + sec1Rows + 3   // second row of blocks
        fun valueBlock(c: Int, title: String, rows: List<Pair<String, Double>>) {
            sec(r2, c, title); put(r2, c + 1, Xlsx.Cell(rows.sumOf { it.second }, Xlsx.S_SEC))
            rows.forEachIndexed { i, (k, v) ->
                put(r2 + 1 + i, c, Xlsx.Cell(k, if (i % 2 == 0) Xlsx.S_LABEL else Xlsx.S_BOLD))
                put(r2 + 1 + i, c + 1, Xlsx.Cell(v, Xlsx.S_MONEY))
            }
        }
        val valByTheater = sums { it.theater }; val valByFormat = sums { sheetFmt(it) }
        val avgByFormat = amc.groupBy { sheetFmt(it).ifBlank { "Unknown" } }.map { (k, v) -> k to v.sumOf { it.total } / v.size }.sortedByDescending { it.second }
        valueBlock(1, "Ticket Value by Theater", valByTheater)
        valueBlock(4, "Ticket Value by Format", valByFormat)
        valueBlock(7, "Avg Ticket by Format", avgByFormat)
        val amcYears = amc.map { it.date.take(4) }.distinct().sorted()
        sec(r2, 10, "Year in Review", "Movies", "Ticket Value", "Avg Ticket")
        amcYears.forEachIndexed { i, y ->
            val ms = amc.filter { it.date.startsWith(y) }
            put(r2 + 1 + i, 10, Xlsx.Cell(y.toIntOrNull() ?: y, Xlsx.S_INT))
            put(r2 + 1 + i, 11, Xlsx.Cell(ms.size, Xlsx.S_INT))
            put(r2 + 1 + i, 12, Xlsx.Cell(ms.sumOf { it.total }, Xlsx.S_MONEY))
            put(r2 + 1 + i, 13, Xlsx.Cell(if (ms.isEmpty()) null else ms.sumOf { it.total } / ms.size, Xlsx.S_MONEY))
        }
        val sec2Rows = maxOf(valByTheater.size, valByFormat.size, avgByFormat.size, amcYears.size)
        val chartTop = r2 + sec2Rows + 3

        // movies per month sheet (year rows, Jan..Dec)
        val monthRows = mutableListOf(hdr("Year", *months.toTypedArray(), "Total"))
        amcYears.forEachIndexed { i, y ->
            val z = alt(i); val r = i + 2
            val perMonth = (1..12).map { m -> amc.count { it.date.startsWith(y) && it.date.substring(5, 7).toIntOrNull() == m } }
            monthRows += listOf(Xlsx.Cell(y.toIntOrNull() ?: y, if (z) Xlsx.S_INT_ALT else Xlsx.S_INT)) +
                perMonth.map { Xlsx.Cell(if (it == 0) null else it, if (z) Xlsx.S_INT_ALT else Xlsx.S_INT) } +
                Xlsx.Cell(perMonth.sum(), Xlsx.S_BOLD, formula = "SUM(B$r:M$r)")
        }
        val palette = listOf("9C3134", "4D9DE0", "2EC4B6", "FFC857", "A06CD5", "F2784B", "3DDC84")
        val monthSheet = Xlsx.Sheet("Movies per Month", listOf(8.0) + List(12) { 7.0 } + listOf(9.0), monthRows, filter = false)

        fun cref(sheet: String, col: String, r1: Int, r2_: Int) = "$sheet!\$$col\$$r1:\$$col\$$r2_"
        fun colL(i: Int) = ('A' + i).toString()
        val charts = mutableListOf<Xlsx.Chart>()
        if (theaters.isNotEmpty()) charts += Xlsx.Chart("Theater Visits", cref("Dashboard", colL(4), top + 2, top + 1 + theaters.size),
            listOf(Xlsx.Series(null, cref("Dashboard", colL(5), top + 2, top + 1 + theaters.size), "9C3134")), 1, chartTop, 5, chartTop + 18, horizontal = true)
        if (formats.isNotEmpty()) charts += Xlsx.Chart("Format Count", cref("Dashboard", colL(7), top + 2, top + 1 + formats.size),
            listOf(Xlsx.Series(null, cref("Dashboard", colL(8), top + 2, top + 1 + formats.size), "4D9DE0")), 5, chartTop, 10, chartTop + 18)
        if (amcYears.isNotEmpty()) charts += Xlsx.Chart("Movies per Month", "'Movies per Month'!\$B\$1:\$M\$1",
            amcYears.mapIndexed { i, _ -> Xlsx.Series("'Movies per Month'!\$A\$${i + 2}", "'Movies per Month'!\$B\$${i + 2}:\$M\$${i + 2}", palette[i % palette.size]) }, 10, chartTop, 14, chartTop + 18)
        val maxRow = (grid.keys.maxOfOrNull { it / 100 } ?: 0L).toInt()
        val dashRows = (0..maxOf(maxRow, chartTop)).map { r -> (0..13).map { c -> grid[r.toLong() * 100 + c] ?: Xlsx.Cell(null, Xlsx.S_DEFAULT) } }.toMutableList()
        dashRows[1] = dashRows[1].toMutableList().also { it[1] = Xlsx.Cell("A-List Dashboard", Xlsx.S_TITLE) }
        dashRows[2] = dashRows[2].toMutableList().also { it[1] = Xlsx.Cell("Snapshot of your data on " + java.time.LocalDate.now().format(prettyDateFmt) + ".", Xlsx.S_NOTE) }
        val dashSheet = Xlsx.Sheet("Dashboard", listOf(2.0, 26.0, 14.0, 3.0, 28.0, 10.0, 3.0, 22.0, 10.0, 3.0, 14.0, 10.0, 14.0, 12.0), dashRows,
            freezeHeader = false, filter = false, showGrid = false, charts = charts)

        getApplication<Application>().contentResolver.openOutputStream(uri, "wt")!!.use { Xlsx.write(it, listOf(dashSheet, logSheet, otherSheet, subSheet, monthSheet)) }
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

    /** Visits with no rating whose movie was rated on another visit, and the rating each should get (that of the first rated viewing). */
    suspend fun missingRewatchRatings(): List<Movie> = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        dao.allMovies().groupBy { com.alisttracker.ui.normTitle(it.title) }.values.flatMap { visits ->
            val first = visits.filter { it.rating > 0 }.minWithOrNull(compareBy<Movie>({ it.date }, { it.id }))
            if (first == null) emptyList() else visits.filter { it.rating == 0 }.map { it.copy(rating = first.rating) }
        }
    }
    fun fillRewatchRatings(onDone: (Int) -> Unit) = viewModelScope.launch {
        val fix = missingRewatchRatings()
        if (fix.isNotEmpty()) { dao.upsertAll(fix); MonthWidget.refresh(getApplication()) }
        onDone(fix.size)
    }
    /** Gives every visit of this movie the same rating (0 clears it). */
    fun setRatingForAll(m: Movie, rating: Int) = viewModelScope.launch {
        val key = com.alisttracker.ui.normTitle(m.title)
        val all = dao.allMovies().filter { com.alisttracker.ui.normTitle(it.title) == key && it.rating != rating }
        if (all.isNotEmpty()) { dao.upsertAll(all.map { it.copy(rating = rating) }); MonthWidget.refresh(getApplication()) }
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
        // all or nothing: if anything goes wrong half way, what was in the app stays
        AppDb.get(getApplication()).withTransaction {
            dao.deleteAllMovies(); dao.deleteAllSubs(); dao.deleteAllOptions()
            dao.upsertAll(ms); dao.upsertSubs(ss); dao.addOptions(os)
        }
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
        if (m.rating > 0 && m.id != 0L) Reminders.clearRatePrompt(getApplication(), m.id)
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
        // a visit with "Poster + Pin" adds Poster and Pin, never the pair as one item
        Lists.kinds.forEach { k -> Lists.newFromSheet(k.type, ms.flatMap { Lists.parts(k.type, k.get(it)) }, opts, seen).forEach { dao.addOption(Option(k.type, it, 999)) } }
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
        com.alisttracker.ui.Pal.load(applicationContext)
        takeRateRequest(intent)
        setContent { AppRoot(vm) }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        takeRateRequest(intent)
    }

    /** Opened from a "How was …?" notification: show that visit's star sheet (once). */
    private fun takeRateRequest(intent: android.content.Intent?) {
        val id = intent?.getLongExtra(Reminders.EXTRA_RATE, 0L) ?: 0L
        if (id != 0L) {
            vm.rateRequest.value = id
            intent?.removeExtra(Reminders.EXTRA_RATE)
        }
    }

    override fun onResume() {
        super.onResume()
        vm.autoBill()
    }
}

