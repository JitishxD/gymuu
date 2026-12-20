package me.jitish.gymuu.data.routine

import me.jitish.gymuu.data.routine.RoutineExercisePastePosition.AFTER
import me.jitish.gymuu.data.routine.RoutineExercisePastePosition.BEFORE
import me.jitish.gymuu.data.routine.RoutineExercisePastePosition.END
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ExerciseClipboardTest {
    private val first = RoutineExercise(
        id = "first", notes = "keep", sets = listOf(WorkoutSet("set", weight = "7.5", completed = true))
    )
    private val middle = RoutineExercise(id = "middle")
    private val last = RoutineExercise(id = "last")
    private val day = WorkoutDay("day", exercises = listOf(first, middle, last))
    private val original = listOf(
        Routine("source", days = listOf(day, WorkoutDay("empty"))),
        Routine("target", days = listOf(WorkoutDay("other")))
    )
    private val cut = ExerciseClipboard(listOf(first, last), ExerciseClipboard.Source("source", "day"))
    private var generated = 0
    private fun id() = "fresh-${generated++}"

    @Test fun pendingCutIsOnlyAViewAndCancellationNeedsNoRestore() {
        assertFalse(cut.hasDeletedCutSource(original))
        assertEquals(listOf(middle), cut.visibleRoutines(original).first().days.first().exercises)
        assertSame(original, ExerciseClipboard().visibleRoutines(original))
        assertEquals(listOf(first, middle, last), original.first().days.first().exercises)
    }

    @Test fun cutMovesInSourceOrderAcrossRoutinesWithoutResettingCompletedSets() {
        val moved = requireNotNull(cut.paste(original, "target", "other", null, END, ::id))
        assertEquals(listOf(middle), moved.first().days.first().exercises)
        assertEquals(listOf(first, last), moved.last().days.single().exercises)
        assertEquals(0, generated)
    }

    @Test fun sameDayAnchorIsResolvedAfterRemovingCutRows() {
        val before = requireNotNull(cut.paste(original, "source", "day", "middle", BEFORE, ::id))
        val after = requireNotNull(cut.paste(original, "source", "day", "middle", AFTER, ::id))
        assertEquals(listOf(first, last, middle), before.first().days.first().exercises)
        assertEquals(listOf(middle, first, last), after.first().days.first().exercises)
    }

    @Test fun staleTargetOrMissingAnchorNeverRemovesTheSource() {
        assertNull(cut.paste(original, "gone", "day", null, END, ::id))
        assertNull(cut.paste(original, "source", "gone", null, END, ::id))
        assertNull(cut.paste(original, "source", "day", "gone", AFTER, ::id))
        assertNull(cut.paste(original, "source", "day", "first", BEFORE, ::id))
        assertEquals(listOf(first, middle, last), original.first().days.first().exercises)
    }

    @Test fun moveUsesCurrentValuesAfterCustomExerciseChanges() {
        val updated = first.copy(name = "Updated")
        val source = original.first().copy(days = listOf(day.copy(exercises = listOf(updated, middle, last))))
        val moved = requireNotNull(cut.paste(listOf(source, original.last()), "target", "other", null, END, ::id))
        assertEquals(listOf(updated, last), moved.last().days.single().exercises)
    }

    @Test fun missingCutRowCannotProduceAPartialMove() {
        val source = original.first().copy(days = listOf(day.copy(exercises = listOf(first, middle))))
        assertNull(cut.paste(listOf(source, original.last()), "target", "other", null, END, ::id))
        assertEquals(listOf(first, middle), source.days.single().exercises)
    }

    @Test fun deletingSourceDayOrRoutineLeavesAPasteableSnapshot() {
        val removedDay = original.first().copy(days = listOf(WorkoutDay("replacement")))
        for (remaining in listOf(listOf(original.last()), listOf(removedDay, original.last()))) {
            assertTrue(cut.hasDeletedCutSource(remaining))
            val moved = requireNotNull(cut.paste(remaining, "target", "other", null, END, ::id))
            val recovered = moved.last().days.single().exercises
            assertEquals(2, recovered.size)
            assertNotEquals(first.id, recovered.first().id)
            assertEquals("keep", recovered.first().notes)
            assertEquals(true, recovered.first().sets.single().completed)
        }
    }

    @Test fun copyResetsCompletionAndCreatesUniqueIdsAtEveryPaste() {
        val copy = ExerciseClipboard(listOf(first))
        assertFalse(copy.hasDeletedCutSource(emptyList()))
        val once = requireNotNull(copy.paste(original, "source", "empty", null, END, ::id))
        val twice = requireNotNull(copy.paste(once, "source", "empty", null, END, ::id))
        val pasted = twice.first().days.last().exercises
        assertEquals(2, pasted.map { it.id }.distinct().size)
        assertEquals(2, pasted.map { it.sets.single().id }.distinct().size)
        pasted.forEach {
            assertNotEquals(first.id, it.id)
            assertEquals(first.notes, it.notes)
            assertNotEquals("set", it.sets.single().id)
            assertEquals("7.5", it.sets.single().weight)
            assertFalse(it.sets.single().completed)
        }
        assertEquals(day, twice.first().days.first())
    }
}
