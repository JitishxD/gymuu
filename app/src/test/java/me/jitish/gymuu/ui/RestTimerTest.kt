package me.jitish.gymuu.ui

import me.jitish.gymuu.data.settings.VibrationPattern
import me.jitish.gymuu.ui.exercise.nextTickDelay
import me.jitish.gymuu.ui.exercise.patternTimings
import me.jitish.gymuu.ui.exercise.remainingMillis
import me.jitish.gymuu.ui.exercise.remainingSeconds
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RestTimerTest {
    private val timer = RestTimerState(
        "r", "day", "row", "Pull-up", totalSeconds = 30, remainingSeconds = 30,
        endElapsedRealtimeMillis = 60_000, endWallClockMillis = 120_000, setId = "b", bootCount = 4
    )

    @Test fun delayedTicksRoundUpAndRejoinTheOriginalSchedule() {
        assertEquals(2, remainingSeconds(1_219))
        assertEquals(219L, nextTickDelay(1_219))
        assertEquals(1, remainingSeconds(1_000))
        assertEquals(1_000L, nextTickDelay(1_000))
        assertEquals(1, remainingSeconds(1))
        assertEquals(0, remainingSeconds(0))
        assertEquals(0, remainingSeconds(-4_000))
    }

    @Test fun sameBootUsesElapsedTimeDespiteClockChangesOrProcessDeath() {
        assertEquals(10_000L, timer.remainingMillis(elapsedNow = 50_000, wallNow = 900_000, currentBoot = 4))
        assertEquals(-1L, timer.remainingMillis(elapsedNow = 60_001, wallNow = 0, currentBoot = 4))
    }

    @Test fun rebootOrUnknownBootUsesWallDeadlineWithinOriginalDuration() {
        assertEquals(3_000L, timer.remainingMillis(elapsedNow = 100, wallNow = 117_000, currentBoot = 5))
        assertEquals(30_000L, timer.remainingMillis(elapsedNow = 100, wallNow = 1, currentBoot = 5))
        assertEquals(-50L, timer.copy(bootCount = -1).remainingMillis(elapsedNow = 100, wallNow = 120_050, currentBoot = -1))
    }

    @Test fun deletionCanCancelTheWholeExerciseOrOnlyItsTriggeringSet() {
        assertTrue(timer.canCancelFor(null))
        assertTrue(timer.canCancelFor("b"))
        assertFalse(timer.canCancelFor("a"))
    }

    @Test fun vibrationHasPausesBetweenFiniteOrContinuousRepeats() {
        assertArrayEquals(longArrayOf(0, 350, 300, 350), patternTimings(VibrationPattern.SHORT, 2, false))
        assertArrayEquals(longArrayOf(0, 350, 300), patternTimings(VibrationPattern.SHORT, 5, true))
        assertArrayEquals(longArrayOf(0, 250, 130, 250), patternTimings(VibrationPattern.DOUBLE, 0, false))
    }
}
