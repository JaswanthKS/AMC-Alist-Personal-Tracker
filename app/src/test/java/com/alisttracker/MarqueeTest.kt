package com.alisttracker

import com.alisttracker.data.Movie
import com.alisttracker.data.SubPayment
import com.alisttracker.ui.AListWeek
import com.alisttracker.ui.daysAway
import com.alisttracker.ui.leftLine
import com.alisttracker.ui.saveLabel
import com.alisttracker.ui.storyPages
import com.alisttracker.ui.storyTap
import com.alisttracker.ui.upNext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class MarqueeTest {
    private var nextId = 1L
    private fun visit(date: String, showtime: String = "19:00", format: String = "Standard", alist: String = "Yes", amc: Boolean = true) =
        Movie(id = nextId++, date = date, title = "Movie $nextId", showtime = showtime, format = format, alist = alist, amc = amc, ticket = 20.0)

    @Test fun upNextIsTheSoonestBookedShowOfTheDay() {
        val now = LocalDateTime.parse("2026-12-22T11:00")
        val early = visit("2026-12-24", "14:00")
        val log = listOf(visit("2026-12-31", "09:00"), visit("2026-12-24", "22:45"), early, visit("2026-12-20"))
        assertEquals(early, upNext(log, now))
        assertNull(upNext(listOf(visit("2026-12-20")), now))
    }

    @Test fun daysAwayReadsNaturally() {
        val today = LocalDate.parse("2026-12-22")
        assertEquals(listOf("today", "tomorrow", "in 9 days", "yesterday", "2 days ago"),
            listOf("2026-12-22", "2026-12-23", "2026-12-31", "2026-12-21", "2026-12-20").map { daysAway(it, today) })
    }

    @Test fun weekStripSaysWhatIsLeft() {
        val friday = LocalDate.parse("2026-12-18")
        assertEquals("1 movie left", leftLine(AListWeek(friday, 2, 1), 4))
        assertEquals("4 movies left", leftLine(AListWeek(friday, 0, 0), 4))
        assertEquals("All 4 used", leftLine(AListWeek(friday, 5, 0), 4))
    }

    @Test fun saveSaysWhatIsMissing() {
        assertEquals("Choose a movie", saveLabel(false, listOf("Theater"), null))
        assertEquals("Add screen number to save", saveLabel(true, listOf("Screen number"), null))
        assertEquals("2 details missing", saveLabel(true, listOf("Theater", "Showtime"), null))
        assertEquals("Save · \$30.58 covered", saveLabel(true, emptyList(), 30.58))
        assertEquals("Save", saveLabel(true, emptyList(), null))
    }

    @Test fun storyTapsLikeStories() {
        assertEquals(1, storyTap(800f, 1000f, 0, 4))
        assertEquals(1, storyTap(100f, 1000f, 2, 4))
        assertEquals(0, storyTap(100f, 1000f, 0, 4))   // nothing before the first page
        assertNull(storyTap(800f, 1000f, 3, 4))        // past the last page: close
    }

    @Test fun storyCountsEveryTheaterAndSavesOnlyAList() {
        val log = listOf(visit("2026-03-01", format = "IMAX"), visit("2026-12-01"), visit("2026-12-02", alist = "No", amc = false), visit("2025-12-02"))
        val pages = storyPages(2026, log, listOf(SubPayment(2026, 12, 10.0)), 360)
        assertEquals("3", pages[0].big)
        assertTrue(pages[0].tail.contains("6 hours"))
        assertEquals("1", pages[1].big)
        assertEquals("December", pages[2].big)
        assertEquals("\$30", pages[3].big)
        assertEquals(2, pages[3].lit)
        assertTrue(storyPages(2024, log, emptyList(), 0).isEmpty())
    }
}
