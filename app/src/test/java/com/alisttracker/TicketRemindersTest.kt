package com.alisttracker

import com.alisttracker.TicketReminders.Kind
import com.alisttracker.data.WatchItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

class TicketRemindersTest {
    private val et = ZoneId.of("America/New_York")
    private val pt = ZoneId.of("America/Los_Angeles")
    private fun at(x: String, z: ZoneId = et): Instant = LocalDateTime.parse(x).atZone(z).toInstant()
    private fun item(first: Instant?, second: Instant? = null) =
        WatchItem(7, "Made-up Movie", saleAt = first?.toEpochMilli() ?: 0L, saleAt2 = second?.toEpochMilli() ?: 0L)
    private val now = at("2026-12-24T11:30")
    private fun parse(t: String, z: ZoneId = et) = TicketReminders.parse(t, now, z)

    @Test fun readsAnnouncements() {
        assertEquals(listOf(at("2027-01-04T10:00")), parse("Made-up Movie 2 tickets on sale Jan 4 10AM ET @USA"))
        assertEquals(listOf(at("2027-02-12T10:00")), parse("Tickets on sale  Feb 12 10AM ET"))
        assertEquals(listOf(at("2027-12-14T12:00")), parse("Re-release tickets on sale Monday December 14th 12pm EST"))
        assertEquals(listOf(at("2027-01-06T09:00"), at("2027-01-12T09:00")),
            parse("Tickets on sale Jan 6 9AM ET(PLF), Jan 12 9AM ET(Standard)"))
        assertEquals(listOf(at("2027-03-05T21:30")), parse("March 5, 2027 at 9:30 p.m."))
    }

    @Test fun readsTheTimeZone() {
        assertEquals(at("2027-01-04T07:00", pt), parse("Jan 4 10AM ET", pt).single())
        assertEquals(at("2027-01-04T10:00", pt), parse("Jan 4 10AM", pt).single())
        assertEquals(at("2027-01-04T13:00"), parse("Jan 4 10AM PT").single())
    }

    @Test fun aDateWithoutAYearIsTheNextOne() {
        assertEquals(at("2026-12-24T17:00"), parse("Dec 24 5PM ET").single())
        assertEquals(at("2027-12-23T17:00"), parse("Dec 23 5PM ET").single())
    }

    @Test fun textWithoutARealTimeGivesNothing() {
        listOf("", "Tickets on sale soon", "Jan 4", "Feb 30 10AM ET", "Jan 4 15PM ET", "Jan 4 10:75AM").forEach { assertEquals(it, emptyList<Instant>(), parse(it)) }
    }

    @Test fun alertsComeTheEveningBeforeThenFifteenMinutesBeforeThenAtTheTime() {
        val a = TicketReminders.alerts(TicketReminders.sales(item(at("2027-01-04T10:00"))).single(), et)
        assertEquals(listOf(at("2027-01-03T19:00"), at("2027-01-04T09:45"), at("2027-01-04T10:00")), a.map { it.from })
    }

    @Test fun eachAlertShowsOnceAndSetsTheNext() {
        val s = TicketReminders.sales(item(at("2027-01-04T10:00")))
        val p0 = TicketReminders.plan(s, emptySet(), emptySet(), now, et)
        assertTrue(p0.show.isEmpty()); assertEquals(at("2027-01-03T19:00"), p0.next)
        val p1 = TicketReminders.plan(s, p0.seen, p0.sent, at("2027-01-03T19:00"), et)
        assertEquals(listOf(Kind.EVENING), p1.show.map { it.kind }); assertEquals(at("2027-01-04T09:45"), p1.next)
        assertTrue(TicketReminders.plan(s, p1.seen, p1.sent, at("2027-01-03T19:01"), et).show.isEmpty())
        val p2 = TicketReminders.plan(s, p1.seen, p1.sent, at("2027-01-04T09:45"), et)
        assertEquals(listOf(Kind.SOON), p2.show.map { it.kind })
        val p3 = TicketReminders.plan(s, p2.seen, p2.sent, at("2027-01-04T10:00"), et)
        assertEquals(listOf(Kind.OPEN), p3.show.map { it.kind }); assertNull(p3.next)
    }

    @Test fun aPhoneThatWasOffShowsOnlyTheLatestAlert() {
        val s = TicketReminders.sales(item(at("2027-01-04T10:00")))
        val seen = TicketReminders.plan(s, emptySet(), emptySet(), now, et).seen
        assertEquals(listOf(Kind.OPEN), TicketReminders.plan(s, seen, emptySet(), at("2027-01-04T12:00"), et).show.map { it.kind })
        assertTrue(TicketReminders.plan(s, seen, emptySet(), at("2027-01-06T12:00"), et).show.isEmpty())
    }

    @Test fun settingItLateDoesNotAlertStraightAway() {
        val s = TicketReminders.sales(item(at("2027-01-04T10:00")))
        val p = TicketReminders.plan(s, emptySet(), emptySet(), at("2027-01-04T09:50"), et)
        assertTrue(p.show.isEmpty()); assertEquals(at("2027-01-04T10:00"), p.next)
        assertEquals(listOf(Kind.OPEN), TicketReminders.plan(s, p.seen, p.sent, at("2027-01-04T10:00"), et).show.map { it.kind })
    }

    @Test fun movingOrRemovingATimeForgetsTheOldOne() {
        val old = TicketReminders.plan(TicketReminders.sales(item(at("2027-01-04T10:00"))), emptySet(), emptySet(), now, et)
        val moved = TicketReminders.plan(TicketReminders.sales(item(at("2027-01-08T10:00"))), old.seen, old.sent, at("2027-01-04T10:00"), et)
        assertTrue(moved.show.isEmpty()); assertEquals(at("2027-01-07T19:00"), moved.next)
        val gone = TicketReminders.plan(emptyList(), moved.seen, moved.sent, now, et)
        assertNull(gone.next); assertTrue(gone.seen.isEmpty() && gone.sent.isEmpty())
    }

    @Test fun messagesSayWhenAndWhichTickets() {
        val (premium, standard) = TicketReminders.sales(item(at("2027-01-06T09:00"), at("2027-01-12T09:00")))
        val (eve, soon, open) = TicketReminders.alerts(premium, et)
        assertEquals("Premium tickets (IMAX, Dolby) go on sale tomorrow at 9:00 AM", TicketReminders.message(eve, eve.from, et))
        assertEquals("Premium tickets (IMAX, Dolby) go on sale in 15 minutes, at 9:00 AM", TicketReminders.message(soon, soon.from, et))
        assertEquals("Premium tickets (IMAX, Dolby) are on sale now", TicketReminders.message(open, open.from, et))
        assertEquals("Standard tickets are on sale now", TicketReminders.alerts(standard, et).last().let { TicketReminders.message(it, it.from, et) })
    }

    @Test fun watchlistLineShowsTheNextSale() {
        val w = item(at("2027-01-06T09:00"), at("2027-01-12T09:00"))
        assertEquals("Premium tickets on sale Wed, Jan 6 · 9:00 AM" to true, TicketReminders.line(w, now, et))
        assertEquals("Standard tickets on sale Tue, Jan 12 · 9:00 AM" to true, TicketReminders.line(w, at("2027-01-07T09:00"), et))
        assertEquals("Tickets on sale now" to false, TicketReminders.line(w, at("2027-01-13T09:00"), et))
        assertNull(TicketReminders.line(item(null), now, et))
    }

    @Test fun refusesTimesThatCannotWork() {
        assertNotNull(TicketReminders.problem(null, null, now))
        assertNotNull(TicketReminders.problem(at("2026-12-24T11:00"), null, now))
        assertNotNull(TicketReminders.problem(at("2027-01-12T09:00"), at("2027-01-06T09:00"), now))
        assertNull(TicketReminders.problem(at("2027-01-06T09:00"), at("2027-01-12T09:00"), now))
        // premium tickets are already on sale, standard ones are not
        assertNull(TicketReminders.problem(at("2026-12-20T09:00"), at("2027-01-12T09:00"), now))
    }
}
