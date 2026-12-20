package me.jitish.gymuu.ui

import me.jitish.gymuu.data.routine.normalizeRest
import me.jitish.gymuu.ui.exercise.formatRestCountdown
import me.jitish.gymuu.ui.exercise.parseRestTimeToSeconds
import org.junit.Assert.assertEquals
import org.junit.Test

class RestTimeParsingTest {
    @Test fun malformedCustomDefaultsKeepRestDisabled() {
        for (invalid in listOf("abc", "x:30", ":", "1:2:3", "12345")) {
            assertEquals(invalid, "0:00", normalizeRest(invalid))
        }
        assertEquals("1:30", normalizeRest(" "))
        assertEquals("2:00", normalizeRest(" 2 "))
        assertEquals(":30", normalizeRest(":30"))
    }

    @Test fun blankAndZeroMeanNoTimer() {
        assertEquals(0, parseRestTimeToSeconds(""))
        assertEquals(0, parseRestTimeToSeconds("0"))
        assertEquals(0, parseRestTimeToSeconds("0:00"))
        assertEquals(0, parseRestTimeToSeconds(":"))
    }

    @Test fun parsesPartialInput() {
        assertEquals(720, parseRestTimeToSeconds("12:"))
        assertEquals(30, parseRestTimeToSeconds(":30"))
        assertEquals(90, parseRestTimeToSeconds("1:30"))
        assertEquals(120, parseRestTimeToSeconds("2"))
    }

    @Test fun clampsToMax() = assertEquals(5999, parseRestTimeToSeconds("200:00"))

    @Test fun rejectsInvalidOrOverflowingImportedTimes() {
        for (time in listOf("2147483647", "999999999999:00", "1:234", "1:2:3", "-1:12")) {
            assertEquals(time, 0, parseRestTimeToSeconds(time))
        }
        assertEquals(5999, parseRestTimeToSeconds("9999:59"))
    }

    @Test fun formatsWithoutLocaleDigits() {
        assertEquals("01:05", formatRestCountdown(65))
        assertEquals("00:00", formatRestCountdown(-3))
    }
}
