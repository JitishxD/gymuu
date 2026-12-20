package me.jitish.gymuu.data.routine

internal class ExerciseClipboard(
    val exercises: List<RoutineExercise> = emptyList(),
    val cutFrom: Source? = null
) {
    data class Source(val routineId: String, val dayId: String)

    private val cutIds = if (cutFrom == null) emptySet() else exercises.mapTo(HashSet()) { it.id }

    private fun sourceDay(routines: List<Routine>) = cutFrom?.let { source ->
        routines.firstOrNull { it.id == source.routineId }?.days?.firstOrNull { it.id == source.dayId }
    }

    fun hasDeletedCutSource(routines: List<Routine>) = cutFrom != null && sourceDay(routines) == null

    // A pending cut changes only the displayed list. A process restart simply cancels it.
    fun visibleRoutines(routines: List<Routine>): List<Routine> {
        val source = cutFrom ?: return routines
        return routines.map { routine ->
            if (routine.id != source.routineId) routine else routine.copy(days = routine.days.map { day ->
                if (day.id != source.dayId) day
                else day.copy(exercises = day.exercises.filterNot { it.id in cutIds })
            })
        }
    }

    fun paste(
        routines: List<Routine>,
        routineId: String,
        dayId: String,
        anchorId: String?,
        position: RoutineExercisePastePosition,
        newId: () -> String
    ): List<Routine>? {
        if (exercises.isEmpty()) return null
        val visible = visibleRoutines(routines)
        val target = visible.firstOrNull { it.id == routineId } ?: return null
        val day = target.days.firstOrNull { it.id == dayId } ?: return null
        val index = if (position == RoutineExercisePastePosition.END) {
            day.exercises.size
        } else {
            val anchor = day.exercises.indexOfFirst { it.id == anchorId }
            if (anchor < 0) return null
            if (position == RoutineExercisePastePosition.BEFORE) anchor else anchor + 1
        }
        // Custom exercise edits can update these rows while the cut is pending.
        val current = sourceDay(routines)?.exercises?.filter { it.id in cutIds }
        if (current != null && current.size != exercises.size) return null
        // After explicit source deletion the clipboard is still usable, with fresh IDs.
        val rows = current ?: exercises.map { exercise ->
            exercise.copy(id = newId(), sets = exercise.sets.mapIndexed { i, set ->
                set.copy(id = newId(), setNo = i + 1, completed = cutFrom != null && set.completed)
            })
        }
        val pasted = day.copy(exercises = day.exercises.toMutableList().apply { addAll(index, rows) })
        val updated = target.copy(days = target.days.map { if (it.id == dayId) pasted else it })
        return visible.map { if (it.id == routineId) updated else it }
    }
}
