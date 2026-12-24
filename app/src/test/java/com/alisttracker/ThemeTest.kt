package com.alisttracker

import com.alisttracker.ui.Mode
import com.alisttracker.ui.savedMode
import org.junit.Assert.assertEquals
import org.junit.Test

class ThemeTest {
    @Test fun looksThatStayAreKept() {
        assertEquals(Mode.Light, savedMode("Light", null))
        assertEquals(Mode.Black, savedMode("Black", "SUNRISE"))
    }

    @Test fun oldLooksMoveToTheClosestOne() {
        assertEquals(Mode.Black, savedMode("Dark", null))
        assertEquals(Mode.Black, savedMode("Sky", "ORION"))
        assertEquals(Mode.Black, savedMode("Sky", null))
        assertEquals(Mode.Light, savedMode("Sky", "SUNRISE"))
    }

    @Test fun aNewInstallStartsOnBlack() = assertEquals(Mode.Black, savedMode(null, null))
}
