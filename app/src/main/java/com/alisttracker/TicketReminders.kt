package com.alisttracker

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import com.alisttracker.data.AppDb
import com.alisttracker.data.WatchItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * "Tickets on sale" reminders. A person sets the time on a watchlist movie and gets a notification the evening
 * before, 15 minutes before, and when sales open.
 *
 * Only the next alert is ever set as an Android alarm. When it goes off, [check] shows what is due and sets the one
 * after it, so an edit, a removed movie or a sign-out never leaves an old alarm behind.
 */
object TicketReminders {
    /** Most US on-sale announcements give Eastern time. */
    val ET: ZoneId = ZoneId.of("America/New_York")
    private const val CHANNEL = "ticket_sales"
    private const val PREFS = "ticket_reminders"
    private const val AMC_URL = "https://www.amctheatres.com/movies"
    private const val EVENING_HOUR = 19
    private val SOON: Duration = Duration.ofMinutes(15)
    /** A phone that was off still hears that sales opened, up to a day later. */
    private val LATE: Duration = Duration.ofHours(24)

    private val dayFmt = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.US)
    private val timeFmt = DateTimeFormatter.ofPattern("h:mm a", Locale.US)
    fun prettyDay(d: LocalDate): String = d.format(dayFmt)
    fun prettyTime(t: LocalTime): String = t.format(timeFmt)

    // ---------------- plain logic (tested in TicketRemindersTest) ----------------

    enum class Part(val tickets: String) {
        ALL("Tickets"), PREMIUM("Premium tickets (IMAX, Dolby)"), STANDARD("Standard tickets")
    }

    data class Sale(val movie: Int, val title: String, val at: Instant, val part: Part) {
        val key: String get() = "$movie:${at.toEpochMilli()}"
    }

    enum class Kind { EVENING, SOON, OPEN }

    data class Alert(val sale: Sale, val kind: Kind, val from: Instant, val until: Instant) {
        val key: String get() = "${sale.key}:$kind"
    }

    fun sales(w: WatchItem): List<Sale> = buildList {
        if (w.saleAt > 0) add(Sale(w.tmdbId, w.title, Instant.ofEpochMilli(w.saleAt), if (w.saleAt2 > 0) Part.PREMIUM else Part.ALL))
        if (w.saleAt2 > 0) add(Sale(w.tmdbId, w.title, Instant.ofEpochMilli(w.saleAt2), Part.STANDARD))
    }

    /** The three alerts for a sale. Each is worth showing from its own time until the next one takes over. */
    fun alerts(s: Sale, zone: ZoneId): List<Alert> {
        val evening = s.at.atZone(zone).toLocalDate().minusDays(1).atTime(EVENING_HOUR, 0).atZone(zone).toInstant()
        val soon = s.at.minus(SOON)
        return listOf(Alert(s, Kind.EVENING, evening, soon), Alert(s, Kind.SOON, soon, s.at), Alert(s, Kind.OPEN, s.at, s.at.plus(LATE)))
    }

    /** [show] now, wake up again at [next], and remember [seen] sales and [sent] alerts. */
    data class Plan(val show: List<Alert>, val next: Instant?, val seen: Set<String>, val sent: Set<String>)

    /**
     * Works out what to do at [now]. For a sale this phone hasn't [seen] before, alerts whose time is already behind
     * us are skipped: someone who sets a reminder at 9:50 for 10:00 doesn't need "in 10 minutes" straight away.
     */
    fun plan(sales: List<Sale>, seen: Set<String>, sent: Set<String>, now: Instant, zone: ZoneId): Plan {
        val all = sales.flatMap { alerts(it, zone) }
        val done = all.filter { it.key in sent || (it.sale.key !in seen && !it.from.isAfter(now)) }.map { it.key }.toSet()
        val show = all.filter { it.key !in done && !it.from.isAfter(now) && it.until.isAfter(now) }
        return Plan(show, all.filter { it.from.isAfter(now) }.minOfOrNull { it.from },
            sales.map { it.key }.toSet(), done + show.map { it.key })
    }

    fun message(a: Alert, now: Instant, zone: ZoneId): String {
        val at = a.sale.at.atZone(zone)
        val time = at.format(timeFmt)
        val what = a.sale.part.tickets
        return when (a.kind) {
            Kind.EVENING -> "$what go on sale ${if (at.toLocalDate() == now.atZone(zone).toLocalDate()) "today" else "tomorrow"} at $time"
            Kind.SOON -> {
                val min = ((Duration.between(now, a.sale.at).seconds + 59) / 60).coerceAtLeast(1)
                "$what go on sale in $min minute${if (min == 1L) "" else "s"}, at $time"
            }
            Kind.OPEN -> if (Duration.between(a.sale.at, now) < Duration.ofHours(1)) "$what are on sale now"
                else "$what went on sale ${at.format(dayFmt)} at $time"
        }
    }

    /** The line on a watchlist movie and whether that sale is still ahead. Null when no time is set. */
    fun line(w: WatchItem, now: Instant, zone: ZoneId): Pair<String, Boolean>? {
        val all = sales(w)
        if (all.isEmpty()) return null
        val next = all.filter { it.at.isAfter(now) }.minByOrNull { it.at } ?: return "Tickets on sale now" to false
        val at = next.at.atZone(zone)
        val what = when (next.part) { Part.ALL -> "Tickets"; Part.PREMIUM -> "Premium tickets"; Part.STANDARD -> "Standard tickets" }
        return "$what on sale ${at.format(dayFmt)} · ${at.format(timeFmt)}" to true
    }

    /** What is wrong with the times in the form, or null when they can be saved. */
    fun problem(first: Instant?, second: Instant?, now: Instant): String? = when {
        first == null -> "Pick the date tickets go on sale."
        second != null && !second.isAfter(first) -> "Standard tickets have to go on sale after the premium ones."
        !(second ?: first).isAfter(now) -> "That time has already passed."
        else -> null
    }

    private val MONTHS = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")
    private val WHEN = Regex(
        """\b(jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*\.?\s+(\d{1,2})(?:st|nd|rd|th)?(?:,?\s+(\d{4}))?,?\s+(?:at\s+|@\s*)?""" +
            """(\d{1,2})(?::(\d{2}))?\s*([ap])\.?m\.?(?:\s*(e|c|m|p)[sd]?t)?(?![a-z])""", RegexOption.IGNORE_CASE)

    /**
     * Reads the on-sale times out of a pasted announcement, such as "Tickets on sale Jan 4 10AM ET": earliest first,
     * two at most. Without a time zone it means [zone]; without a year, the next time that date comes round.
     */
    fun parse(text: String, now: Instant, zone: ZoneId): List<Instant> = WHEN.findAll(text).mapNotNull { m ->
        val (mon, day, year, hour, min, half, tz) = m.destructured
        val z = when (tz.lowercase()) {
            "e" -> ET
            "c" -> ZoneId.of("America/Chicago")
            "m" -> ZoneId.of("America/Denver")
            "p" -> ZoneId.of("America/Los_Angeles")
            else -> zone
        }
        val h = hour.toInt()
        if (h !in 1..12) return@mapNotNull null
        runCatching {
            val today = now.atZone(z).toLocalDate()
            val month = MONTHS.indexOf(mon.lowercase()) + 1
            val date = if (year.isNotEmpty()) LocalDate.of(year.toInt(), month, day.toInt())
                else LocalDate.of(today.year, month, day.toInt()).let { if (it.isBefore(today)) LocalDate.of(today.year + 1, month, day.toInt()) else it }
            val time = LocalTime.of(h % 12 + (if (half.lowercase() == "p") 12 else 0), min.ifEmpty { "0" }.toInt())
            ZonedDateTime.of(LocalDateTime.of(date, time), z).toInstant()
        }.getOrNull()
    }.distinct().sorted().take(2).toList()

    // ---------------- Android ----------------

    private val lock = Mutex()

    /** Shows any alert that is due and sets the alarm for the next one. Safe to call often. */
    suspend fun check(context: Context) = lock.withLock {
        val ctx = context.applicationContext
        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val now = Instant.now()
        val zone = ZoneId.systemDefault()
        val p = plan(AppDb.get(ctx).dao().allWatch().flatMap { sales(it) },
            prefs.getStringSet("seen", emptySet()).orEmpty().toSet(), prefs.getStringSet("sent", emptySet()).orEmpty().toSet(), now, zone)
        val missed = p.show.filterNot { show(ctx, it, message(it, now, zone)) }.map { it.key }.toSet()
        prefs.edit().putStringSet("seen", p.seen).putStringSet("sent", p.sent - missed).apply()
        setAlarm(ctx, p.next)
    }

    private fun show(ctx: Context, a: Alert, text: String): Boolean {
        if (!ReleaseReminders.canNotify(ctx)) return false
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Tickets on sale", NotificationManager.IMPORTANCE_HIGH))
        // one per sale, so "on sale now" takes the place of "in 15 minutes"
        val id = 30_000_000 + (a.sale.movie % 10_000_000) + (if (a.sale.part == Part.STANDARD) 10_000_000 else 0)
        val open = Intent(Intent.ACTION_VIEW, Uri.parse(AMC_URL)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_notif)
            .setContentTitle(a.sale.title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText("$text\nTap to open AMC"))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(PendingIntent.getActivity(ctx, id, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            .build()
        return runCatching { nm.notify(id, n) }.isSuccess
    }

    /** Whether Android lets the app ring at the exact minute. Without it, alerts still come but can be late. */
    fun canBeExact(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < 31 || (ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager).canScheduleExactAlarms()

    private fun setAlarm(ctx: Context, at: Instant?) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = PendingIntent.getBroadcast(ctx, 0, Intent(ctx, TicketReceiver::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        am.cancel(pi)
        if (at == null) return
        val ms = at.toEpochMilli()
        val exact = canBeExact(ctx) && runCatching { am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pi) }.isSuccess
        if (!exact) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pi)
    }
}

/**
 * Runs when a ticket alert is due, and whenever Android has dropped or shifted the alarm: a restart, an app update,
 * a clock or time zone change, or "Alarms & reminders" being allowed.
 */
class TicketReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try { runCatching { TicketReminders.check(context) } } finally { pending.finish() }
        }
    }
}
