package com.alisttracker

import com.alisttracker.data.Movie
import com.alisttracker.ui.aListWeek
import com.alisttracker.ui.aListWeekStart
import com.alisttracker.ui.ordinal
import com.alisttracker.ui.rewatchIds
import com.alisttracker.ui.weekLine
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class WeekAndRewatchTest {
    private var nextId = 1L
    private fun visit(date: String, title: String = "Movie ${nextId}", alist: String = "Yes", amc: Boolean = true, showtime: String = "") =
        Movie(id = nextId++, date = date, title = title, alist = alist, amc = amc, showtime = showtime)
    private fun at(x: String) = LocalDateTime.parse(x)

    @Test fun weekStartsOnFriday() {
        assertEquals(LocalDate.parse("2026-12-04"), aListWeekStart(LocalDate.parse("2026-12-09")))   // Wednesday
        assertEquals(LocalDate.parse("2026-12-04"), aListWeekStart(LocalDate.parse("2026-12-10")))   // Thursday, last day
        assertEquals(LocalDate.parse("2026-12-11"), aListWeekStart(LocalDate.parse("2026-12-11")))   // Friday, a new week
    }

    @Test fun bookedTicketsLaterInTheWeekCount() {
        val log = listOf(
            visit("2026-12-03"),                      // Thursday: last week
            visit("2026-12-05"),                      // watched this week
            visit("2026-12-10", showtime = "10:00"),  // three booked for Thursday
            visit("2026-12-10", showtime = "12:30"),
            visit("2026-12-10", showtime = "16:00"),
            visit("2026-12-10", alist = "No"),        // paid: not an A-List ticket
            visit("2026-12-06", amc = false),         // another theater
            visit("2026-12-11"),                      // next week
        )
        val w = aListWeek(log, at("2026-12-09T08:05"))
        assertEquals(1, w.watched)
        assertEquals(3, w.booked)
        assertEquals(4, w.used)
        assertEquals("Dec 4 – 10 · 3 booked ahead · resets Fri", weekLine(w))
    }

    @Test fun laterTodayIsBookedUntilItsShowtime() {
        val log = listOf(visit("2026-12-10", showtime = "10:00"), visit("2026-12-10", showtime = "16:00"), visit("2026-12-10"))
        val w = aListWeek(log, at("2026-12-10T12:00"))
        assertEquals(2, w.watched)   // the 10:00 show, and the one with no showtime
        assertEquals(1, w.booked)
    }

    @Test fun weekAcrossTwoMonths() {
        val w = aListWeek(emptyList(), at("2027-01-02T09:00"))
        assertEquals("Jan 1 – 7 · resets Fri", weekLine(w))
        assertEquals("Nov 27 – Dec 3 · resets Fri", weekLine(aListWeek(emptyList(), at("2026-11-30T09:00"))))
    }

    @Test fun everyVisitOfARewatchedMovieIsTagged() {
        val first = visit("2026-07-16", "The Odyssey")
        val second = visit("2026-07-20", "the odyssey")
        val third = visit("2026-09-30", "The Odyssey")
        val once = visit("2026-12-10", "Behemoth!")
        assertEquals(setOf(first.id, second.id, third.id), rewatchIds(listOf(first, second, third, once)))
    }

    @Test fun chargeDayOrdinals() {
        assertEquals(listOf("1st", "2nd", "3rd", "4th", "11th", "12th", "13th", "21st", "22nd", "30th", "31st"),
            listOf(1, 2, 3, 4, 11, 12, 13, 21, 22, 30, 31).map { ordinal(it) })
    }
}
