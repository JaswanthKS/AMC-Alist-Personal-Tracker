package com.alisttracker.ui

import com.alisttracker.data.Movie
import com.alisttracker.data.SubPayment

data class Stats(
    /** Every movie seen, at any theater. */
    val seen: Int,
    /** AMC visits only. */
    val totalMovies: Int,
    val aListMovies: Int,
    val aListValue: Double,
    val giftCardMovies: Int,
    val giftCardValue: Double,
    val voucherMovies: Int,
    val voucherValue: Double,
    val subsPaid: Double,
    val savings: Double,
    val outOfPocket: Double,
    val totalSpent: Double,
    val valuePerDollar: Double,
    val byTheater: List<Pair<String, Int>>,
    val byFormat: List<Pair<String, Int>>,
    val avgTicketByFormat: List<Pair<String, Double>>,
    val perMonth: Map<Int, IntArray> // year -> 12 counts
)

fun computeStats(all: List<Movie>, subs: List<SubPayment>, theaters: List<String>, formats: List<String>): Stats {
    val amc = all.filter { it.amc }
    val yes = amc.filter { it.alist == "Yes" }
    val gift = amc.filter { it.alist == "Gift Card" }
    val vouch = amc.filter { it.alist == "Voucher" }
    val no = amc.filter { it.alist == "No" }
    val subsPaid = subs.sumOf { it.amount }
    val aListValue = yes.sumOf { it.total }
    val oop = no.sumOf { it.total }
    val spent = subsPaid + oop
    val perMonth = sortedMapOf<Int, IntArray>()
    all.forEach {
        val y = it.date.substring(0, 4).toInt()
        val m = it.date.substring(5, 7).toInt()
        perMonth.getOrPut(y) { IntArray(12) }[m - 1]++
    }
    return Stats(
        seen = all.size,
        totalMovies = amc.size,
        aListMovies = yes.size,
        aListValue = aListValue,
        giftCardMovies = gift.size, giftCardValue = gift.sumOf { it.total },
        voucherMovies = vouch.size, voucherValue = vouch.sumOf { it.total },
        subsPaid = subsPaid,
        savings = aListValue - subsPaid,
        outOfPocket = oop,
        totalSpent = spent,
        valuePerDollar = if (spent > 0) aListValue / spent else 0.0,
        byTheater = (theaters + amc.map { it.theater }).filter { it.isNotBlank() }.distinct().map { t -> t to amc.count { it.theater == t } }.filter { it.second > 0 }.sortedByDescending { it.second },
        byFormat = (formats + amc.map { it.format }).filter { it.isNotBlank() }.distinct().map { f -> f to amc.count { it.format == f } }.filter { it.second > 0 }.sortedByDescending { it.second },
        avgTicketByFormat = amc.groupBy { it.format }.map { (k, v) -> k to v.map { it.total }.average() }
            .sortedByDescending { it.second },
        perMonth = perMonth
    )
}

/** [n] of [total] as a whole percent, rounded to the nearest one (19 of 163 is 12%). */
fun percent(n: Int, total: Int): Int = if (total <= 0) 0 else Math.round(n * 100.0 / total).toInt()

/** One month's A-List numbers: value of free tickets vs what the membership cost that month. */
data class MonthSummary(val visits: Int, val value: Double, val cost: Double, val movies: Int = visits) {
    val net: Double get() = value - cost
    val paidOff: Boolean get() = cost > 0 && value >= cost
}

fun monthSummary(all: List<Movie>, subs: List<SubPayment>, year: Int, month: Int): MonthSummary {
    val prefix = String.format(java.util.Locale.US, "%04d-%02d", year, month)
    val yes = all.filter { it.amc && it.alist == "Yes" && it.date.startsWith(prefix) }
    val every = all.count { it.date.startsWith(prefix) }   // also vouchers, paid tickets and other theaters
    return MonthSummary(yes.size, yes.sumOf { it.total }, subs.filter { it.year == year && it.month == month }.sumOf { it.amount }, every)
}

/** The Friday that starts the A-List week [day] is in. AMC's A-List week runs Friday to Thursday and resets every Friday. */
fun aListWeekStart(day: java.time.LocalDate): java.time.LocalDate =
    day.with(java.time.temporal.TemporalAdjusters.previousOrSame(java.time.DayOfWeek.FRIDAY))

/** A visit still to come: a later day, or later today with its showtime ahead. */
fun isBooked(m: Movie, now: java.time.LocalDateTime = java.time.LocalDateTime.now()): Boolean {
    val day = runCatching { java.time.LocalDate.parse(m.date) }.getOrNull() ?: return false
    val today = now.toLocalDate()
    return when {
        day.isAfter(today) -> true
        day.isBefore(today) -> false
        else -> runCatching { java.time.LocalTime.parse(m.showtime) }.getOrNull()?.isAfter(now.toLocalTime()) == true
    }
}

/** One A-List week: tickets already watched and tickets booked for later in the week. Both count toward the limit. */
data class AListWeek(val start: java.time.LocalDate, val watched: Int, val booked: Int) {
    val end: java.time.LocalDate get() = start.plusDays(6)
    val used: Int get() = watched + booked
}

/**
 * A-List tickets in the current A-List week (Friday to Thursday), the way AMC counts them: a ticket
 * booked for later in the week uses one of the week's movies as soon as it is booked.
 * A visit later today with a showtime still to come counts as booked.
 */
fun aListWeek(all: List<Movie>, now: java.time.LocalDateTime = java.time.LocalDateTime.now()): AListWeek {
    val today = now.toLocalDate()
    val start = aListWeekStart(today)
    val from = start.toString(); val to = start.plusDays(6).toString()
    val inWeek = all.filter { it.amc && it.alist == "Yes" && it.date >= from && it.date <= to }
    val booked = inWeek.count { m ->
        val day = runCatching { java.time.LocalDate.parse(m.date) }.getOrNull()
        when {
            day == null -> false
            day.isAfter(today) -> true
            day.isBefore(today) -> false
            else -> runCatching { java.time.LocalTime.parse(m.showtime) }.getOrNull()?.isAfter(now.toLocalTime()) == true
        }
    }
    return AListWeek(start, inWeek.size - booked, booked)
}

/** How many months with a payment recorded earned back at least what the membership cost. */
fun monthsPaidOff(all: List<Movie>, subs: List<SubPayment>): Pair<Int, Int> {
    val paid = subs.filter { it.amount > 0 }
    return paid.count { monthSummary(all, subs, it.year, it.month).paidOff } to paid.size
}

/** Popcorn-and-drinks spend across all visits, split by how it was paid. */
data class ConcessionStats(val total: Double, val visits: Int, val byPay: List<Pair<String, Double>>, val cashOut: Double)

fun concessionStats(all: List<Movie>): ConcessionStats {
    val withSpend = all.filter { it.concessions > 0 }
    val byPay = withSpend.groupBy { it.concessionsPay.ifBlank { "Not set" } }.map { (k, v) -> k to v.sumOf { it.concessions } }.sortedByDescending { it.second }
    // "Rewards" and "Gift Card" didn't come out of pocket on the day, so they are kept out of the true cost.
    val cashOut = withSpend.filter { it.concessionsPay != "Rewards" && it.concessionsPay != "Gift Card" }.sumOf { it.concessions }
    return ConcessionStats(withSpend.sumOf { it.concessions }, withSpend.size, byPay, cashOut)
}

/** A run of back-to-back A-List weeks (Friday to Thursday) with at least one movie. [end] is the Friday of its last week. */
data class WeekRun(val start: java.time.LocalDate, val end: java.time.LocalDate) {
    val weeks: Int get() = (java.time.temporal.ChronoUnit.DAYS.between(start, end) / 7).toInt() + 1
    /** The Thursday that closes the run. */
    val lastDay: java.time.LocalDate get() = end.plusDays(6)
    operator fun contains(week: java.time.LocalDate): Boolean = !week.isBefore(start) && !week.isAfter(end)
}

/**
 * Every streak of A-List weeks in a row with a movie (any theater), oldest first. Weeks run Friday to
 * Thursday, the way AMC counts A-List weeks. Visits logged ahead of time count too.
 */
fun weekRuns(all: List<Movie>): List<WeekRun> {
    val weeks = all.mapNotNull { runCatching { java.time.LocalDate.parse(it.date) }.getOrNull() }
        .map { aListWeekStart(it) }.distinct().sorted()
    if (weeks.isEmpty()) return emptyList()
    val out = ArrayList<WeekRun>()
    var start = weeks[0]
    var prev = weeks[0]
    for (w in weeks.drop(1)) {
        if (java.time.temporal.ChronoUnit.DAYS.between(prev, w) != 7L) { out.add(WeekRun(start, prev)); start = w }
        prev = w
    }
    out.add(WeekRun(start, prev))
    return out
}

/** Longest run of A-List weeks (Friday to Thursday) in a row with a movie. */
fun bestWeekStreak(all: List<Movie>): Int = weekRuns(all).maxOfOrNull { it.weeks } ?: 0

/** "March 2024": the first month with a membership payment, or else the first AMC visit. */
fun memberSince(all: List<Movie>, subs: List<SubPayment>): String? {
    val fromSubs = subs.filter { it.amount > 0 }.minWithOrNull(compareBy<SubPayment>({ it.year }, { it.month }))
        ?.let { java.time.YearMonth.of(it.year, it.month.coerceIn(1, 12)) }
    val fromVisits = all.filter { it.amc }.minOfOrNull { it.date }?.let { runCatching { java.time.YearMonth.parse(it.take(7)) }.getOrNull() }
    val ym = fromSubs ?: fromVisits ?: return null
    return ym.month.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.US) + " " + ym.year
}
