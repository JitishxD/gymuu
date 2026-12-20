package me.jitish.gymuu.ui

import me.jitish.gymuu.data.exercise.Exercise
import me.jitish.gymuu.data.routine.CustomExercise
import me.jitish.gymuu.data.routine.ExerciseSource
import me.jitish.gymuu.data.routine.WorkoutDay
import me.jitish.gymuu.ui.ExerciseCategory.*

enum class ExerciseCategory(val label: String) {
    ALL("ALL"), CUSTOM("CUSTOM"), CHEST("CHEST"), BACK("BACK"), LEGS_GLUTES("LEGS/GLUTES"),
    BICEPS("BICEPS"), TRICEPS("TRICEPS"), SHOULDERS("SHOULDERS"), CORE("CORE"), OTHER("OTHER");

    companion object {
        val filters = entries - OTHER
        val sectionOrder = listOf(CHEST, BACK, SHOULDERS, LEGS_GLUTES, BICEPS, TRICEPS, CORE, OTHER)
    }
}

internal data class PickerState(
    val customs: List<CustomExercise> = emptyList(),
    val sections: List<Pair<ExerciseCategory, List<Exercise>>> = emptyList(),
    val loading: Boolean = false
)

internal fun WorkoutDay.pickerSelection(swapId: String?): Map<Pair<ExerciseSource, String?>, String>? {
    if (swapId == null) return exercises.associate { (it.source to it.exerciseId) to it.id }
    val target = exercises.firstOrNull { it.id == swapId } ?: return null
    return mapOf((target.source to target.exerciseId) to target.id)
}

private val backMuscles = setOf("lats", "upper back", "spine")
private val legMuscles = setOf("glutes", "quads", "hamstrings", "calves", "abductors")

internal class IndexedExercise(val exercise: Exercise) {
    val searchText = buildString {
        append(exercise.name)
        exercise.bodyParts.forEach { append(' ').append(it) }
        exercise.equipments.forEach { append(' ').append(it) }
        exercise.targetMuscles.forEach { append(' ').append(it) }
        exercise.secondaryMuscles.forEach { append(' ').append(it) }
    }.lowercase()

    val categories = buildList {
        val body = exercise.bodyParts.map { it.lowercase() }
        val target = exercise.targetMuscles.map { it.lowercase() }
        val secondary = exercise.secondaryMuscles.map { it.lowercase() }
        if ("chest" in body || "pectorals" in target || "chest" in secondary) add(CHEST)
        if ("back" in body || target.any { it in backMuscles }) add(BACK)
        if ("shoulders" in body || "delts" in target || "shoulders" in secondary) add(SHOULDERS)
        if ("upper legs" in body || "lower legs" in body || target.any { it in legMuscles }) add(LEGS_GLUTES)
        if ("biceps" in target || "biceps" in secondary) add(BICEPS)
        if ("triceps" in target || "triceps" in secondary) add(TRICEPS)
        if ("waist" in body || "abs" in target || "core" in secondary || "obliques" in secondary) add(CORE)
        if (isEmpty()) add(OTHER)
    }
}

internal fun buildPicker(
    index: List<IndexedExercise>,
    customs: List<CustomExercise>,
    query: String,
    category: ExerciseCategory
): PickerState {
    val q = query.trim().lowercase()
    if (category == CUSTOM) {
        return PickerState(customs = if (q.isEmpty()) customs else customs.filter { q in it.name.lowercase() })
    }
    if (index.isEmpty()) return PickerState(loading = true)

    if (category != ALL) {
        val matches = index.mapNotNull { item ->
            item.exercise.takeIf { category in item.categories && (q.isEmpty() || q in item.searchText) }
        }
        return if (matches.isEmpty()) PickerState() else PickerState(sections = listOf(category to matches))
    }

    val grouped = mutableMapOf<ExerciseCategory, MutableList<Exercise>>()
    for (item in index) {
        if (q.isNotEmpty() && q !in item.searchText) continue
        val heading = item.categories.first()
        grouped.getOrPut(heading) { mutableListOf() }.add(item.exercise)
    }
    return PickerState(sections = ExerciseCategory.sectionOrder.mapNotNull { key ->
        grouped[key]?.let { key to it }
    })
}
