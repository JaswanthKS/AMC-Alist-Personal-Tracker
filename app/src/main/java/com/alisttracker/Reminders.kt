package com.alisttracker

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.alisttracker.data.AppDb
import com.alisttracker.data.Billing
import com.alisttracker.data.Movie
import com.alisttracker.ui.aListWeekStart
import com.alisttracker.ui.weekRuns
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.TemporalAdjusters
import java.util.concurrent.TimeUnit

/**
 * Two reminders, both on by default and both switchable in Settings → Reminders:
 *  - Rate after the show: for a visit logged ahead, one notification once the movie should be over
 *    (showtime + AMC's ads + the movie's length + 10 minutes). Tapping it opens a star sheet for that visit.
 *  - Streak reminder: Wednesday evening, when there is no movie yet in this A-List week (Friday to Thursday).
 * Every scheduled run checks the visit again when it fires, so edits, deletes and ratings made in between are respected.
 */
object Reminders {
    const val EXTRA_RATE = "rate_visit_id"
    private const val CH_RATE = "rate_after_show"
    private const val CH_STREAK = "week_streak"
    private const val PREFS = "reminders"
    /** AMC shows about 20-30 minutes of ads and trailers before the movie. */
    const val DEFAULT_ADS = 25
    /** Used when the movie's length is not known yet. */
    private const val FALLBACK_RUNTIME = 180
    /** Credits and walking out. */
    private const val AFTER = 10L
    private const val STREAK_HOUR = 18

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    fun rateOn(ctx: Context) = prefs(ctx).getBoolean("rate_on", true)
    fun adsMinutes(ctx: Context) = prefs(ctx).getInt("ads_minutes", DEFAULT_ADS).coerceIn(0, 60)
    fun streakOn(ctx: Context) = prefs(ctx).getBoolean("streak_on", true)
    fun setRateOn(ctx: Context, on: Boolean) = prefs(ctx).edit().putBoolean("rate_on", on).apply()
    fun setAdsMinutes(ctx: Context, min: Int) = prefs(ctx).edit().putInt("ads_minutes", min.coerceIn(0, 60)).apply()
    fun setStreakOn(ctx: Context, on: Boolean) {
        prefs(ctx).edit().putBoolean("streak_on", on).apply()
        if (on) scheduleStreak(ctx)
    }

    /**
     * When to ask for a rating: showtime + ads + movie length (3 hours when unknown) + 10 minutes.
     * A time between 1 AM and 8 AM moves to 9 AM, so a late show asks the next morning. Null without a date or showtime.
     */
    fun rateAt(m: Movie, runtime: Int, ads: Int): LocalDateTime? {
        val day = runCatching { LocalDate.parse(m.date) }.getOrNull() ?: return null
        val time = runCatching { LocalTime.parse(m.showtime) }.getOrNull() ?: return null
        val at = LocalDateTime.of(day, time).plusMinutes(ads + (if (runtime > 0) runtime else FALLBACK_RUNTIME) + AFTER)
        return if (at.hour in 1..7) at.toLocalDate().atTime(9, 0) else at
    }

    /**
     * Schedules a rating prompt for every unrated visit whose time to ask is still ahead, so a visit logged
     * after the movie never gets one. Safe to call often: each (visit, time) pair is scheduled once.
     */
    fun syncRatePrompts(ctx: Context, movies: List<Movie>, runtimes: Map<String, Int>, now: LocalDateTime = LocalDateTime.now()) {
        if (!rateOn(ctx)) return
        val ads = adsMinutes(ctx)
        val wm = runCatching { WorkManager.getInstance(ctx.applicationContext) }.getOrNull() ?: return
        movies.filter { it.rating == 0 && it.id != 0L }.forEach { m ->
            val at = rateAt(m, runtimes[m.title] ?: 0, ads) ?: return@forEach
            if (!at.isAfter(now)) return@forEach
            val req = OneTimeWorkRequestBuilder<RateWorker>()
                .setInitialDelay(Duration.between(now, at).toMillis(), TimeUnit.MILLISECONDS)
                .setInputData(workDataOf("id" to m.id))
                .build()
            runCatching { wm.enqueueUniqueWork("rate-${m.id}-$at", ExistingWorkPolicy.KEEP, req) }
        }
    }

    /** Runs when a prompt is due: asks only if the visit still exists, is unrated, and this is still its time. */
    suspend fun rateNow(context: Context, id: Long) {
        val ctx = context.applicationContext
        if (!rateOn(ctx) || !ReleaseReminders.canNotify(ctx)) return
        val dao = AppDb.get(ctx).dao()
        val m = dao.allMovies().firstOrNull { it.id == id } ?: return
        if (m.rating > 0) return
        val runtime = dao.info(m.title)?.let { runCatching { org.json.JSONObject(it).optInt("runtime", 0) }.getOrDefault(0) } ?: 0
        val at = rateAt(m, runtime, adsMinutes(ctx)) ?: return
        val now = LocalDateTime.now()
        if (now.isBefore(at.minusMinutes(2))) return          // the showtime moved later: the prompt for the new time will ask
        if (now.isAfter(at.plusDays(2))) return                // long overdue (phone was off): too late to be useful
        val key = "asked_${m.id}_${m.date}_${m.showtime}"
        val p = prefs(ctx)
        if (p.getBoolean(key, false)) return
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(NotificationChannel(CH_RATE, "Rate after the show", NotificationManager.IMPORTANCE_DEFAULT))
        val open = Intent(ctx, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(EXTRA_RATE, m.id)
        val pi = PendingIntent.getActivity(ctx, (m.id % Int.MAX_VALUE).toInt(), open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val where = listOf(m.format.ifBlank { "Standard" }, m.theater).filter { it.isNotBlank() }.joinToString(" at ")
        val n = NotificationCompat.Builder(ctx, CH_RATE)
            .setSmallIcon(R.drawable.ic_notif)
            .setContentTitle("How was ${m.title}?")
            .setContentText("Tap to rate it · $where")
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        runCatching { nm.notify(notifId(m.id), n) }.onSuccess { p.edit().putBoolean(key, true).apply() }
    }

    /** Clears a visit's prompt once it has been rated in the app. */
    fun clearRatePrompt(ctx: Context, id: Long) {
        runCatching { (ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancel(notifId(id)) }
    }

    private fun notifId(id: Long): Int = 20_000_000 + (id % 10_000_000).toInt()

    // ---- the Wednesday streak reminder ----

    /** The next Wednesday at 6 PM: today's when it is still ahead, otherwise next week's. */
    fun nextStreakCheck(now: LocalDateTime): LocalDateTime {
        val wed = now.toLocalDate().with(TemporalAdjusters.nextOrSame(DayOfWeek.WEDNESDAY))
        val at = wed.atTime(STREAK_HOUR, 0)
        return if (at.isAfter(now)) at else wed.plusWeeks(1).atTime(STREAK_HOUR, 0)
    }

    /** Schedules the next Wednesday check. Safe to call on every app start. */
    fun scheduleStreak(ctx: Context, now: LocalDateTime = LocalDateTime.now()) {
        if (!streakOn(ctx)) return
        val at = nextStreakCheck(now)
        val req = OneTimeWorkRequestBuilder<StreakWorker>()
            .setInitialDelay(Duration.between(now, at).toMillis(), TimeUnit.MILLISECONDS)
            .build()
        runCatching {
            WorkManager.getInstance(ctx.applicationContext).enqueueUniqueWork("streak-${at.toLocalDate()}", ExistingWorkPolicy.KEEP, req)
        }
    }

    /**
     * The reminder's text, or null when there is nothing to say: a movie is already watched or booked in this
     * A-List week, or the check runs after Thursday.
     */
    fun streakMessage(movies: List<Movie>, today: LocalDate): Pair<String, String>? {
        if (movies.isEmpty()) return null
        if (today.dayOfWeek != DayOfWeek.WEDNESDAY && today.dayOfWeek != DayOfWeek.THURSDAY) return null
        val start = aListWeekStart(today)
        val end = start.plusDays(6)
        val inWeek = movies.any { m -> runCatching { LocalDate.parse(m.date) }.getOrNull()?.let { !it.isBefore(start) && !it.isAfter(end) } == true }
        if (inWeek) return null
        val lastWeek = start.minusWeeks(1)
        val streak = weekRuns(movies).firstOrNull { lastWeek in it }?.weeks ?: 0
        val title = if (streak > 0) "Keep your $streak-week streak going" else "No movie yet this A-List week"
        val text = "Watch one by Thursday · ${Billing.WEEKLY_LIMIT} of ${Billing.WEEKLY_LIMIT} A-List tickets left, resets Friday"
        return title to text
    }

    /** Runs on Wednesday evening: schedules next week's check, then reminds if this week has no movie yet. */
    suspend fun streakNow(context: Context) {
        val ctx = context.applicationContext
        scheduleStreak(ctx)
        if (!streakOn(ctx) || !ReleaseReminders.canNotify(ctx)) return
        val today = LocalDate.now()
        val (title, text) = streakMessage(AppDb.get(ctx).dao().allMovies(), today) ?: return
        val key = "streak_${aListWeekStart(today)}"
        val p = prefs(ctx)
        if (p.getBoolean(key, false)) return
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(NotificationChannel(CH_STREAK, "Week streak", NotificationManager.IMPORTANCE_DEFAULT))
        val open = Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val pi = PendingIntent.getActivity(ctx, 1, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(ctx, CH_STREAK)
            .setSmallIcon(R.drawable.ic_notif)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        runCatching { nm.notify(19_999_999, n) }.onSuccess { p.edit().putBoolean(key, true).apply() }
    }
}

class RateWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        runCatching { Reminders.rateNow(applicationContext, inputData.getLong("id", 0L)) }
        return Result.success()
    }
}

class StreakWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        runCatching { Reminders.streakNow(applicationContext) }
        return Result.success()
    }
}
