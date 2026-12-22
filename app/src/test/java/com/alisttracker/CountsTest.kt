package com.alisttracker

import com.alisttracker.data.Movie
import com.alisttracker.data.SubPayment
import com.alisttracker.ui.computeStats
import com.alisttracker.ui.memberSince
import com.alisttracker.ui.monthSummary
import com.alisttracker.ui.percent
import org.junit.Assert.assertEquals
import org.junit.Test

class CountsTest {
    private var nextId = 1L
    private fun visit(date: String, theater: String = "AMC Test 10", format: String = "Standard", alist: String = "Yes", amc: Boolean = true, ticket: Double = 20.0, fee: Double = 2.0) =
        Movie(id = nextId++, date = date, title = "Movie $nextId", theater = theater, format = format, alist = alist, amc = amc, ticket = ticket, fee = fee)

    private val log = listOf(
        visit("2026-07-09"),
        visit("2026-07-16", alist = "No"),
        visit("2026-07-16", theater = "Other Cinema", format = "4DX", alist = "No", amc = false, ticket = 30.0, fee = 0.0),
        visit("2026-07-20", alist = "Voucher"),
    )

    @Test fun everyTheaterCountsAsSeenButOnlyAListIsSaved() {
        val s = computeStats(log, listOf(SubPayment(2026, 7, 10.0)), listOf("AMC Test 10", "Other Cinema"), listOf("Standard", "4DX"))
        assertEquals(4, s.seen)
        assertEquals(3, s.totalMovies)
        assertEquals(22.0, s.aListValue, 0.001)
        assertEquals(12.0, s.savings, 0.001)
        assertEquals(4, s.perMonth.getValue(2026)[6])
    }

    @Test fun namesWithNoAmcVisitsAreLeftOut() {
        val s = computeStats(log, emptyList(), listOf("AMC Test 10", "Other Cinema"), listOf("Standard", "4DX"))
        assertEquals(listOf("AMC Test 10" to 3), s.byTheater)
        assertEquals(listOf("Standard" to 3), s.byFormat)
    }

    @Test fun averageTicketIncludesTheFee() {
        val s = computeStats(log, emptyList(), emptyList(), emptyList())
        assertEquals(22.0, s.avgTicketByFormat.single().second, 0.001)
    }

    @Test fun monthCountsEveryMovieAndOnlyAListValue() {
        val m = monthSummary(log, listOf(SubPayment(2026, 7, 10.0)), 2026, 7)
        assertEquals(4, m.movies)
        assertEquals(1, m.visits)
        assertEquals(22.0, m.value, 0.001)
    }

    @Test fun memberSinceIsTheFirstPaymentNotAnEarlierPaidTicket() {
        val early = listOf(visit("2026-01-27", alist = "No"))
        assertEquals("February 2026", memberSince(early, listOf(SubPayment(2026, 2, 26.6))))
        assertEquals("January 2026", memberSince(early, emptyList()))
    }

    @Test fun percentsRoundToTheNearest() {
        assertEquals(12, percent(19, 163))
        assertEquals(83, percent(136, 163))
        assertEquals(0, percent(1, 0))
    }
}
