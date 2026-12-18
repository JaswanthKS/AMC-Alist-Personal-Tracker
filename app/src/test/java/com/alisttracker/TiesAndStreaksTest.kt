package com.alisttracker

import com.alisttracker.data.Movie
import com.alisttracker.ui.allMaxBy
import com.alisttracker.ui.allMinBy
import com.alisttracker.ui.bestWeekStreak
import com.alisttracker.ui.cents
import com.alisttracker.ui.mostVisited
import com.alisttracker.ui.newest
import com.alisttracker.ui.tiedPastCap
import com.alisttracker.ui.weekRuns
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class TiesAndStreaksTest {
    private var nextId = 1L
    private fun visit(date: String, title: String = "Movie $nextId", showtime: String = "", price: Double = 20.0, amc: Boolean = true) =
        Movie(id = nextId++, date = date, title = title, showtime = showtime, ticket = price, amc = amc)

    @Test fun allMaxByKeepsEveryTie() {
        assertEquals(listOf(5, 5), listOf(3, 5, 1, 5).allMaxBy { it })
        assertEquals(listOf(1, 1), listOf(1, 4, 1).allMinBy { it })
        assertEquals(emptyList<Int>(), emptyList<Int>().allMaxBy { it })
    }

    @Test fun moneyTiesToTheCent() {
        assertEquals(cents(37.99), cents(30.00 + 7.99))
    }

    @Test fun mostVisitedListsTiesNewestFirst() {
        val log = listOf(
            visit("2025-08-23", "A"), visit("2025-08-23", "B"), visit("2025-08-23", "C"), visit("2025-08-23", "D"),
            visit("2026-12-24", "E"), visit("2026-12-24", "F"), visit("2026-12-24", "G"), visit("2026-12-24", "H"),
            visit("2026-12-10", "I"),
        )
        val ties = log.groupBy { it.date }.mostVisited()
        assertEquals(listOf("2026-12-24", "2025-08-23"), ties.map { it.key })
    }

    @Test fun newestUsesDateThenShowtime() {
        val late = visit("2026-12-19", "Late", showtime = "19:30")
        val early = visit("2026-12-19", "Early", showtime = "02:00")
        assertEquals(late, listOf(early, late).newest())
    }

    @Test fun tiedPastCapFindsRowsLeftOutThatTie() {
        assertEquals(listOf(3, 3), listOf(5, 4, 3, 3, 3, 2).tiedPastCap(3) { it })
        assertEquals(emptyList<Int>(), listOf(5, 4, 3, 2).tiedPastCap(3) { it })
    }

    @Test fun streaksUseAListWeeksFridayToThursday() {
        // Sat Nov 14 and Tue Nov 24 are in back-to-back A-List weeks (Nov 13-19, Nov 20-26),
        // though Monday-to-Sunday weeks would have an empty week between them.
        val log = listOf(visit("2026-11-14"), visit("2026-11-24"))
        val runs = weekRuns(log)
        assertEquals(1, runs.size)
        assertEquals(2, runs[0].weeks)
        assertEquals(LocalDate.parse("2026-11-13"), runs[0].start)
        assertEquals(LocalDate.parse("2026-11-26"), runs[0].lastDay)
    }

    @Test fun streakFromOct24ToDec31IsTenWeeks() {
        val days = listOf("2026-10-24", "2026-11-04", "2026-11-10", "2026-11-14", "2026-11-24", "2026-12-03", "2026-12-10", "2026-12-16", "2026-12-24", "2026-12-31")
        assertEquals(10, bestWeekStreak(days.map { visit(it) }))
    }

    @Test fun aGapBreaksTheStreak() {
        val runs = weekRuns(listOf(visit("2026-11-06"), visit("2026-11-20")))   // the week of Nov 13 is empty
        assertEquals(2, runs.size)
        assertEquals(1, bestWeekStreak(listOf(visit("2026-11-06"), visit("2026-11-20"))))
    }
}
