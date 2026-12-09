package com.alisttracker.data

import java.time.LocalDate
import java.time.YearMonth

/**
 * A-List membership billing: AMC charges on the same day every month, the day you joined (on the last day
 * of a month that is too short). The day is set by each person; [DAY] is used until they set one.
 *
 * - Months already recorded are never changed by the automatic fill.
 * - A new price only applies to months that have not been charged yet.
 */
object Billing {
    /** Charge day when none is set: the 30th, the fixed day the app used before the day became a setting. */
    const val DAY = 30
    /** A-List allows this many movies a week (Friday to Thursday). */
    const val WEEKLY_LIMIT = 4
    private const val MAX_FILL_MONTHS = 24

    fun dueDate(ym: YearMonth, day: Int = DAY): LocalDate = ym.atDay(minOf(day.coerceIn(1, 31), ym.lengthOfMonth()))

    /** True once the charge day of that month has arrived (today counts). */
    fun isCharged(year: Int, month: Int, today: LocalDate, day: Int = DAY): Boolean =
        !dueDate(YearMonth.of(year, month), day).isAfter(today)

    /** The month of the latest charge to have happened by [today]: this month once its charge day has come, otherwise last month. */
    fun lastCharged(today: LocalDate, day: Int = DAY): YearMonth {
        val ym = YearMonth.from(today)
        return if (!dueDate(ym, day).isAfter(today)) ym else ym.minusMonths(1)
    }

    private fun key(year: Int, month: Int) = year * 100 + month

    /**
     * Months charged by [today] but not recorded yet, starting after the latest recorded month.
     * Nothing is added when no payment was ever recorded, or the price is not above zero.
     * Gaps before the latest recorded month are left alone (they may be months you really skipped).
     */
    fun missing(subs: List<SubPayment>, price: Double, today: LocalDate, day: Int = DAY): List<SubPayment> {
        if (price <= 0.0 || subs.isEmpty()) return emptyList()
        val have = subs.map { key(it.year, it.month) }.toSet()
        val latest = subs.maxOf { key(it.year, it.month) }
        var ym = YearMonth.of(latest / 100, latest % 100).plusMonths(1)
        val out = mutableListOf<SubPayment>()
        var n = 0
        while (n++ < MAX_FILL_MONTHS && !dueDate(ym, day).isAfter(today)) {
            if (key(ym.year, ym.monthValue) !in have) out += SubPayment(ym.year, ym.monthValue, price)
            ym = ym.plusMonths(1)
        }
        return out
    }

    /** The price being paid now: the one you set, otherwise the amount of the latest month with a payment. */
    fun priceNow(stored: Double, subs: List<SubPayment>): Double =
        if (stored > 0.0) stored
        else subs.filter { it.amount > 0.0 }.maxByOrNull { key(it.year, it.month) }?.amount ?: 0.0

    /** Recorded months not charged yet, with the new price. Months already charged are not included. */
    fun futureWithPrice(subs: List<SubPayment>, price: Double, today: LocalDate, day: Int = DAY): List<SubPayment> =
        subs.filter { it.amount > 0.0 && !isCharged(it.year, it.month, today, day) && it.amount != price }
            .map { it.copy(amount = price) }
}
