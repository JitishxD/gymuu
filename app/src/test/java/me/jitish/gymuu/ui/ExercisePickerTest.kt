package me.jitish.gymuu.ui

import me.jitish.gymuu.data.exercise.EXERCISE_ASSET
import me.jitish.gymuu.data.exercise.Exercise
import me.jitish.gymuu.data.exercise.readExercises
import me.jitish.gymuu.data.routine.CustomExercise
import me.jitish.gymuu.data.routine.ExerciseSource
import me.jitish.gymuu.data.routine.RoutineExercise
import me.jitish.gymuu.data.routine.WorkoutDay
import me.jitish.gymuu.ui.ExerciseCategory.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ExercisePickerTest {
    @Test
    fun bundledLibraryIsCompleteSortedAndReachableOnceInAll() {
        val library = File("src/main/assets/$EXERCISE_ASSET").bufferedReader().use(::readExercises)
        assertEquals(1500, library.size)
        assertEquals(library.size, library.distinctBy { it.exerciseId }.size)
        assertEquals(library.sortedBy { it.name }, library)
        for (item in library) {
            assertTrue(item.exerciseId.isNotBlank() && item.name.isNotBlank())
            assertTrue(item.gifUrl.startsWith("https://") && item.gifUrl.endsWith(".gif"))
            for (values in listOf(item.targetMuscles, item.secondaryMuscles, item.bodyParts, item.equipments, item.instructions)) {
                assertTrue(item.exerciseId, values.isNotEmpty() && values.none(String::isBlank))
            }
        }

        val index = library.map(::IndexedExercise)
        val all = buildPicker(index, emptyList(), "", ALL).sections
        assertEquals(library.size, all.sumOf { it.second.size })
        assertEquals(library.toSet(), all.flatMap { it.second }.toSet())
        assertEquals(35, all.single { it.first == OTHER }.second.size)
        assertFalse(OTHER in ExerciseCategory.filters)
        val expected = mapOf(CHEST to 293, BACK to 239, SHOULDERS to 611, LEGS_GLUTES to 320,
            BICEPS to 392, TRICEPS to 472, CORE to 309)
        for ((category, count) in expected) {
            val section = buildPicker(index, emptyList(), "  ", category).sections.single()
            assertEquals(category, section.first)
            assertEquals(count, section.second.size)
        }
    }

    @Test
    fun matchesAllSearchFieldsAndSecondaryCategoriesWithoutDuplicateRows() {
        val press = Exercise(
            name = "incline press", bodyParts = listOf("Chest"), equipments = listOf("barbell"),
            targetMuscles = listOf("pectorals"), secondaryMuscles = listOf("TRICEPS", "shoulders")
        )
        val index = listOf(IndexedExercise(press))
        fun search(query: String, category: ExerciseCategory) =
            buildPicker(index, emptyList(), query, category).sections
        for (q in listOf("  PRESS ", "CHEST", "barbell", "pectorals", "triceps")) {
            assertEquals(listOf(CHEST to listOf(press)), search(q, ALL))
        }
        assertEquals(listOf(TRICEPS to listOf(press)), search("press", TRICEPS))
        assertTrue(search("press", BICEPS).isEmpty())
        assertTrue(search("unmatched", ALL).isEmpty())
    }

    @Test
    fun customSearchUsesNamesAndNeverLeaksIntoBuiltInSections() {
        val custom = CustomExercise(name = "My Row")
        val customs = listOf(custom, CustomExercise(name = "Squat"))
        assertEquals(listOf(custom), buildPicker(emptyList(), customs, "  ROW ", CUSTOM).customs)
        val index = listOf(IndexedExercise(Exercise(name = "row")))
        assertTrue(buildPicker(index, customs, "row", ALL).customs.isEmpty())
        assertTrue(buildPicker(index, customs, "", CUSTOM).sections.isEmpty())
    }

    @Test
    fun selectionDistinguishesSourcesAndRejectsStaleSwapTargets() {
        val first = RoutineExercise(id = "1", exerciseId = "shared")
        val custom = first.copy(id = "2", source = ExerciseSource.CUSTOM)
        val day = WorkoutDay(exercises = listOf(first, custom, first.copy(id = "3")))
        assertEquals(mapOf((ExerciseSource.BUILT_IN to "shared") to "3",
            (ExerciseSource.CUSTOM to "shared") to "2"), day.pickerSelection(null))
        assertEquals(mapOf((ExerciseSource.BUILT_IN to "shared") to "1"), day.pickerSelection("1"))
        assertNull(day.pickerSelection("deleted"))
    }
}
