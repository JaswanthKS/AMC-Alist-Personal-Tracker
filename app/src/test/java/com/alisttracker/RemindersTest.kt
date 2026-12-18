package com.alisttracker

import com.alisttracker.data.Movie
import com.alisttracker.ui.isBooked
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class RemindersTest {
    private var nextId = 1L
    private fun visit(date: String, showtime: String = "", title: String = "Movie $nextId") =
        Movie(id = nextId++, date = date, title = title, showtime = showtime)
    private fun at(x: String) = LocalDateTime.parse(x)

    @Test fun rateAtIsShowtimePlusAdsRuntimeAndTenMinutes() {
        // 2:00 PM show, 25 min of ads, 2h 40m movie -> starts 2:25, ends 5:05, asks 5:15
        assertEquals(at("2026-12-20T17:15"), Reminders.rateAt(visit("2026-12-20", "14:00"), runtime = 160, ads = 25))
    }

    @Test fun unknownLengthCountsAsThreeHours() {
        assertEquals(at("2026-12-20T17:35"), Reminders.rateAt(visit("2026-12-20", "14:00"), runtime = 0, ads = 25))
    }

    @Test fun lateShowAsksAtNineTheNextMorning() {
        // 11 PM show would end around 2 AM: ask at 9 AM instead
        assertEquals(at("2026-12-19T09:00"), Reminders.rateAt(visit("2026-12-18", "23:00"), runtime = 166, ads = 25))
    }

    @Test fun noShowtimeMeansNoPrompt() {
        assertNull(Reminders.rateAt(visit("2026-12-20"), runtime = 120, ads = 25))
    }

    @Test fun streakCheckIsWednesdayAtSix() {
        assertEquals(at("2026-12-23T18:00"), Reminders.nextStreakCheck(at("2026-12-17T23:00")))   // Thursday -> next Wednesday
        assertEquals(at("2026-12-23T18:00"), Reminders.nextStreakCheck(at("2026-12-23T09:00")))   // Wednesday morning -> that evening
        assertEquals(at("2026-12-30T18:00"), Reminders.nextStreakCheck(at("2026-12-23T18:00")))   // just ran -> next week
    }

    @Test fun streakReminderOnlyWhenTheWeekHasNoMovie() {
        val log = listOf(visit("2026-12-10"), visit("2026-12-16"))   // A-List weeks of Dec 4 and Dec 11
        val wed = LocalDate.parse("2026-12-23")                          // week of Dec 18, nothing yet
        val msg = Reminders.streakMessage(log, wed)
        assertEquals("Keep your 2-week streak going", msg?.first)
        // a ticket booked for Thursday counts: no reminder
        assertNull(Reminders.streakMessage(log + visit("2026-12-24"), wed))
        // not on other days
        assertNull(Reminders.streakMessage(log, LocalDate.parse("2026-12-21")))
    }

    @Test fun bookedMeansStillToCome() {
        val now = at("2026-12-17T22:30")
        assertTrue(isBooked(visit("2026-12-18", "23:00"), now))
        assertTrue(isBooked(visit("2026-12-17", "23:15"), now))
        assertFalse(isBooked(visit("2026-12-17", "14:00"), now))
        assertFalse(isBooked(visit("2026-12-16", "19:00"), now))
    }
}
