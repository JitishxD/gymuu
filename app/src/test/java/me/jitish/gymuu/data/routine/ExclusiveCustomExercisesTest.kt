package me.jitish.gymuu.data.routine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExclusiveCustomExercisesTest {
    private val onlyInA = CustomExercise(id = "c_only", name = "Cable Fly")
    private val shared = CustomExercise(id = "c_shared", name = "Belt Squat")
    private val unused = CustomExercise(id = "c_unused", name = "Landmine Press")
    private val collidesWithBuiltIn = CustomExercise(id = "row", name = "My Row")

    private fun row(id: String?, source: ExerciseSource = ExerciseSource.CUSTOM) =
        RoutineExercise(id = "re_$id", exerciseId = id, source = source)

    @Test fun returnsOnlyCustomExercisesExclusiveToTargetRoutine() {
        val routineA = Routine(
            id = "a",
            name = "Push",
            days = listOf(
                WorkoutDay(id = "a1", exercises = listOf(row(onlyInA.id), row(shared.id))),
                WorkoutDay(id = "a2", exercises = listOf(row(onlyInA.id), row(null)))
            )
        )
        val routineB = Routine(
            id = "b",
            name = "Pull",
            days = listOf(
                WorkoutDay(id = "b1", exercises = listOf(row(shared.id), row(collidesWithBuiltIn.id, ExerciseSource.BUILT_IN)))
            )
        )
        val customs = listOf(onlyInA, shared, unused, collidesWithBuiltIn)

        assertEquals(listOf(onlyInA), exclusiveCustomExercises(listOf(routineA, routineB), customs, "a"))
        assertTrue(exclusiveCustomExercises(listOf(routineA, routineB), customs, "b").isEmpty())
    }

    @Test fun matchesSameIdCustomWhenOtherRoutineOnlyHasBuiltInWithSameId() {
        val routineA = Routine(
            id = "a",
            days = listOf(WorkoutDay(id = "a1", exercises = listOf(row(collidesWithBuiltIn.id))))
        )
        val routineB = Routine(
            id = "b",
            days = listOf(WorkoutDay(id = "b1", exercises = listOf(row(collidesWithBuiltIn.id, ExerciseSource.BUILT_IN))))
        )

        assertEquals(
            listOf(collidesWithBuiltIn),
            exclusiveCustomExercises(listOf(routineA, routineB), listOf(collidesWithBuiltIn), "a")
        )
    }

    @Test fun ignoresDeletedCustomAndMissingRoutine() {
        val routineA = Routine(
            id = "a",
            days = listOf(WorkoutDay(id = "a1", exercises = listOf(row("already_deleted"))))
        )

        assertTrue(exclusiveCustomExercises(listOf(routineA), listOf(unused), "a").isEmpty())
        assertTrue(exclusiveCustomExercises(listOf(routineA), listOf(unused), "missing").isEmpty())
    }
}
