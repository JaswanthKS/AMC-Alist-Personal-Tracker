package com.alisttracker

import com.alisttracker.data.Lists
import com.alisttracker.data.Movie
import com.alisttracker.data.OptType
import com.alisttracker.data.Option
import org.junit.Assert.assertEquals
import org.junit.Test

/** Checks for the add-your-own lists (theaters, formats, languages, swag). Run with: gradlew testDebugUnitTest */
class ListsTest {
    private val opts = listOf(
        Option(OptType.THEATER, "AMC Empire 25"), Option(OptType.THEATER, "AMC Lincoln Square 13"),
        Option(OptType.FORMAT, "IMAX"), Option(OptType.FORMAT, "IMAX 70mm"), Option(OptType.FORMAT, "70mm"), Option(OptType.FORMAT, "Dolby Cinema"), Option(OptType.FORMAT, "Standard"),
        Option(OptType.LANGUAGE, "English"), Option(OptType.LANGUAGE, "Telugu"),
        Option(OptType.SWAG, "Poster"))
    private val logged = listOf(
        Movie(date = "2026-01-01", title = "A", theater = "AMC Metreon 16", format = "Prime"),
        Movie(date = "2026-01-02", title = "B", theater = "Regal Union Square", format = "RPX", amc = false))
    private fun mv(f: String = "Standard", l: String = "English", t: String = "AMC Empire 25", s: String = "", d3: Boolean = false) =
        Movie(date = "2026-11-15", title = "T", format = f, language = l, theater = t, swag = s, threeD = d3)

    @Test fun tidiesTypedText() {
        assertEquals("AMC River East 21", Lists.clean("  AMC   River\tEast  21 "))
        assertEquals("AMC Kips Bay 15", Lists.clean("AMC\nKips Bay\u0001 15"))
        assertEquals(60, Lists.clean("x".repeat(200)).length)
        assertEquals("", Lists.clean(" \n "))
    }

    @Test fun readsPricesAsTyped() {
        assertEquals("12.50", Lists.money("12.50"))
        assertEquals("12.50", Lists.money("12,50"))
        assertEquals("1234.50", Lists.money("$1,234.50"))
        assertEquals("12.", Lists.money("12."))
        assertEquals(".5", Lists.money(".5"))
        assertEquals("12.34", Lists.money("12.3.456"))
        assertEquals("", Lists.money("abc"))
    }

    @Test fun addingToAList() {
        assertEquals("AMC River East 21", Lists.checkNew(OptType.THEATER, " AMC River  East 21 ", opts).value)
        assertEquals(null, Lists.checkNew(OptType.THEATER, "AMC Empire 25", opts).value)       // already there
        assertEquals(null, Lists.checkNew(OptType.FORMAT, "imax", opts).value)                 // same, different case
        assertEquals(null, Lists.checkNew(OptType.FORMAT, " dolby  cinema ", opts).value)
        assertEquals(null, Lists.checkNew(OptType.LANGUAGE, "   ", opts).value)                // blank
        assertEquals("IMAX", Lists.checkNew(OptType.LANGUAGE, "IMAX", opts).value)             // same name in another list is fine
        assertEquals(null, Lists.checkNew(OptType.FORMAT, "3D", opts).value)                   // 3D is a tick box
        assertEquals("ScreenX", Lists.checkNew(OptType.FORMAT, "ScreenX 3D", opts).value)
        assertEquals(null, Lists.checkNew(OptType.FORMAT, "IMAX 3d", opts).value)
        assertEquals("4DX", Lists.checkNew(OptType.FORMAT, "4DX", opts).value)
        assertEquals("Cinema 3D", Lists.checkNew(OptType.THEATER, "Cinema 3D", opts).value)
        assertEquals("=SUM(A1)", Lists.checkNew(OptType.THEATER, "=SUM(A1)", opts).value)      // kept as text; the sheet script stores it safely
        assertEquals("Malayalam", Lists.checkNew(OptType.LANGUAGE, "Malayalam", opts).value)
    }

    @Test fun savingAMovie() {
        var n = Lists.normalize(mv(f = "imax", l = "telugu ", t = "amc empire 25"), opts, logged)
        assertEquals(listOf("IMAX", "Telugu", "AMC Empire 25"), listOf(n.format, n.language, n.theater))
        n = Lists.normalize(mv(f = "", l = " ", t = "", s = ""), opts, logged)
        assertEquals(listOf("Standard", "English", "", ""), listOf(n.format, n.language, n.theater, n.swag))
        n = Lists.normalize(mv(f = "IMAX 3D"), opts, logged)
        assertEquals("IMAX" to true, n.format to n.threeD)
        n = Lists.normalize(mv(f = "3d"), opts, logged)
        assertEquals("Standard" to true, n.format to n.threeD)
        n = Lists.normalize(mv(f = "IMAX", d3 = true), opts, logged)
        assertEquals("IMAX" to true, n.format to n.threeD)
        n = Lists.normalize(mv(f = "prime", t = "amc metreon 16"), opts, logged)
        assertEquals("Prime" to "AMC Metreon 16", n.format to n.theater)
        n = Lists.normalize(mv(f = "ScreenX", t = "AMC  Kips Bay 15", l = "Korean", s = "Tote Bag"), opts, logged)
        assertEquals(listOf("ScreenX", "AMC Kips Bay 15", "Korean", "Tote Bag"), listOf(n.format, n.theater, n.language, n.swag))
        assertEquals(n, Lists.normalize(n, opts, logged))   // saving twice changes nothing
        for (f in listOf("IMAX", "IMAX 70mm", "70mm", "Dolby Cinema", "Prime", "Standard", "XL", "Vistavision"))
            assertEquals(f to false, Lists.normalize(mv(f = f), opts, logged).let { it.format to it.threeD })
    }

    @Test fun syncingListsWithTheSheet() {
        val opts2 = opts + Option(OptType.THEATER, "Regal Union Square") + Option(OptType.THEATER, "AMC Unused 9") + Option(OptType.FORMAT, "RPX")
        assertEquals(listOf("AMC Empire 25", "AMC Lincoln Square 13", "AMC Unused 9"), Lists.forSheet(OptType.THEATER, opts2, logged))
        assertEquals(false, "RPX" in Lists.forSheet(OptType.FORMAT, opts2, logged))
        val both = logged + Movie(date = "2026-02-01", title = "C", theater = "Regal Union Square", amc = true)
        assertEquals(true, "Regal Union Square" in Lists.forSheet(OptType.THEATER, opts2, both))
        assertEquals(listOf("AMC River East 21"),
            Lists.newFromSheet(OptType.THEATER, listOf("AMC Empire 25", "amc lincoln square 13", "AMC River East 21", " ", "AMC River East 21"), opts, emptySet()))
        assertEquals(listOf("ScreenX"),   // Vistavision was removed in the app earlier, so it stays removed
            Lists.newFromSheet(OptType.FORMAT, listOf("Vistavision", "ScreenX"), opts, setOf(Lists.seenKey(OptType.FORMAT, "Vistavision"))))
    }

    @Test fun severalSwagItemsOnOneVisit() {
        assertEquals(listOf("Poster", "Collectible Ticket"), Lists.parts(OptType.SWAG, "Poster + Collectible Ticket"))
        assertEquals(listOf("Poster", "Pin"), Lists.parts(OptType.SWAG, " Poster+Pin "))
        assertEquals(emptyList<String>(), Lists.parts(OptType.SWAG, "  "))
        assertEquals(listOf("IMAX + more"), Lists.parts(OptType.FORMAT, "IMAX + more"))   // only swag is split
        assertEquals("Poster + Pin", Lists.joinParts(listOf("Poster", " Pin ", "poster")))
        // saving matches each item to the spelling already in use and stores them joined
        val n = Lists.normalize(mv(s = "poster+ film cell"), opts, logged)
        assertEquals("Poster + film cell", n.swag)
        assertEquals(n, Lists.normalize(n, opts, logged))
        // a pair typed by hand on an old visit still counts for each item
        assertEquals(true, Lists.uses(OptType.SWAG, "Poster + Collectible Ticket", "collectible ticket"))
        assertEquals(true, Lists.uses(OptType.SWAG, "Poster + Collectible Ticket", "Poster + Collectible Ticket"))
        assertEquals(false, Lists.uses(OptType.SWAG, "Poster + Collectible Ticket", "Pin"))
        assertEquals(listOf("Poster", "Pin", "Collectible Ticket"),
            Lists.known(OptType.SWAG, listOf(Option(OptType.SWAG, "Poster"), Option(OptType.SWAG, "Pin + Collectible Ticket")), emptyList()))
    }

    @Test fun formShowsMostUsedChipsFirst() {
        val all = listOf("Standard", "IMAX", "IMAX 70mm", "70mm", "Dolby Cinema", "Prime", "XL", "4DX")
        val used = listOf("Dolby Cinema", "IMAX", "dolby cinema", "Standard", "IMAX", "Dolby Cinema")
        val ranked = Lists.byUse(all, used)
        assertEquals(listOf("Dolby Cinema", "IMAX", "Standard", "IMAX 70mm", "70mm", "Prime", "XL", "4DX"), ranked)
        assertEquals(listOf("Dolby Cinema", "IMAX", "Standard", "IMAX 70mm", "70mm"), Lists.shortList(ranked, "IMAX", 5))
        // the chosen one is always on screen, in place of the last chip
        assertEquals(listOf("Dolby Cinema", "IMAX", "Standard", "IMAX 70mm", "4DX"), Lists.shortList(ranked, "4dx", 5))
        // a typed-in value that is not in the list doesn't push anything out
        assertEquals(listOf("Dolby Cinema", "IMAX", "Standard", "IMAX 70mm", "70mm"), Lists.shortList(ranked, "ScreenX", 5))
        // hiding a single chip isn't worth a "More" chip
        assertEquals(6, Lists.shortList(ranked.take(6), "", 5).size)
        assertEquals(5, Lists.shortList(ranked.take(7), "", 5).size)
        // a new account keeps the list's own order
        assertEquals(all, Lists.byUse(all, emptyList()))
    }

    @Test fun listsTabCountsVisitsAndHidesOldPairs() {
        val swag = listOf("Pin", "Poster + Pin", "Poster", "Tote + Mug").map { Option(OptType.SWAG, it) }
        val log = listOf(mv(s = "Poster + Pin"), mv(s = "poster"), mv())
        val lines = com.alisttracker.ui.listLines(OptType.SWAG, swag, log)
        // the pair counts for both of its items; a pair whose halves aren't listed stays visible
        assertEquals(listOf("Poster" to 2, "Pin" to 1, "Tote + Mug" to 0), lines.map { it.option.value to it.visits.size })
        assertEquals(emptyList<Any>(), com.alisttracker.ui.listLines("nothing", swag, log))
    }

    @Test fun everyListWorksTheSameWay() {
        assertEquals(Lists.kinds.size, Lists.kinds.map { it.type }.distinct().size)
        for (k in Lists.kinds) assertEquals("Zed", k.get(k.set(mv(), "Zed")))
    }
}
