package me.jitish.gymuu.data.routine

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import me.jitish.gymuu.data.exercise.Exercise
import me.jitish.gymuu.data.media.ExerciseMediaStore
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID

/**
 * In-memory source of truth. Edits update the flows immediately; disk writes are
 * debounced onto IO so typing in reps/weight/notes never blocks the main thread.
 */
internal class RoutineRepository(context: Context, private val scope: CoroutineScope) {
    private val persistence = RoutinePersistence(context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE), ::newId)
    private val mediaStore = ExerciseMediaStore(context)
    private val backupArchive = RoutineBackupArchive(context.cacheDir, mediaStore)
    private val _state = MutableStateFlow(PersistedDomainState(emptyList(), emptyList()))
    val state = _state.asStateFlow()
    val loadFailed = MutableStateFlow(false)
    val saveFailed = MutableStateFlow(false)
    private val writer = Any()
    private var saved = state.value
    private var pendingSave: Job? = null

    // Load and commit on IO. No edit is accepted until a complete snapshot is available.
    fun load() = synchronized(writer) {
        if (state.value.routines.isNotEmpty()) return@synchronized
        try {
            val loaded = persistence.loadState()
            saved = loaded
            _state.value = loaded
            loadFailed.value = false
        } catch (_: IOException) {
            loadFailed.value = true
        } catch (_: RuntimeException) {
            loadFailed.value = true
        }
    }

    fun flush() = scope.launch(Dispatchers.IO) { persistChanges() }

    private fun scheduleSave() {
        pendingSave?.cancel()
        pendingSave = scope.launch(Dispatchers.IO) {
            delay(SAVE_DEBOUNCE_MS)
            persistChanges()
        }
    }

    private fun persistChanges() = synchronized(writer) {
        val snapshot = state.value
        if (snapshot === saved || snapshot.routines.isEmpty()) return@synchronized
        try {
            persistence.persistState(persistence.exportBackup(snapshot.routines, snapshot.customExercises))
            saved = snapshot
            saveFailed.value = false
        } catch (_: IOException) {
            saveFailed.value = true
        }
    }

    @Synchronized
    fun createRoutine(name: String) {
        if (state.value.routines.isEmpty()) return
        val routine = Routine(
            newId(),
            name.trim().ifBlank { "New Routine" },
            listOf(WorkoutDay(newId(), "DAY 1"))
        )
        setRoutines(state.value.routines + routine)
    }

    fun updateRoutineName(routineId: String, name: String) {
        updateRoutine(routineId) { it.copy(name = name.trim().ifBlank { it.name }) }
    }

    @Synchronized
    fun deleteRoutine(routineId: String, removeExclusiveCustomExercises: Boolean = false) {
        val current = state.value
        if (current.routines.none { it.id == routineId }) return
        val remaining = current.routines.filterNot { it.id == routineId }
            .ifEmpty { persistence.defaultRoutines() }
        val nextCustoms = if (!removeExclusiveCustomExercises) current.customExercises else {
            val removable = exclusiveCustomExercises(current.routines, current.customExercises, routineId)
                .mapTo(HashSet(), CustomExercise::id)
            if (removable.isEmpty()) current.customExercises
            else current.customExercises.filterNot { it.id in removable }
        }
        _state.value = PersistedDomainState(remaining, nextCustoms)
        scheduleSave()
    }

    fun addDay(routineId: String): WorkoutDay? {
        var created: WorkoutDay? = null
        updateRoutine(routineId) { routine ->
            WorkoutDay(newId(), nextDayName(routine.days)).also { created = it }
                .let { routine.copy(days = routine.days + it) }
        }
        return created
    }

    fun updateDayName(routineId: String, dayId: String, name: String) {
        val clean = name.trim()
        if (clean.isNotBlank()) updateDay(routineId, dayId) { it.copy(name = clean) }
    }

    fun removeDay(routineId: String, dayId: String) {
        updateRoutine(routineId) { routine ->
            routine.copy(days = routine.days.filterNot { it.id == dayId }
                .ifEmpty { listOf(WorkoutDay(newId(), "DAY 1")) })
        }
    }

    fun addBuiltInExercise(routineId: String, dayId: String, exercise: Exercise) = addExerciseToDay(
        routineId, dayId,
        RoutineExercise(
            id = newId(),
            exerciseId = exercise.exerciseId,
            name = exercise.name,
            gifUrl = exercise.gifUrl.takeIf(String::isNotBlank),
            mediaMimeType = "image/gif",
            sets = defaultSets(3, "8-12", ::newId),
            rest = "2:00",
            source = ExerciseSource.BUILT_IN
        )
    )

    fun addCustomExercise(routineId: String, dayId: String, exercise: CustomExercise) =
        addExerciseToDay(
            routineId, dayId,
            RoutineExercise(
                id = newId(),
                exerciseId = exercise.id,
                name = exercise.name,
                gifUrl = exercise.mediaUrl,
                mediaMimeType = exercise.mediaMimeType,
                sets = defaultSets(exercise.sets, exercise.reps.ifBlank { "10" }, ::newId),
                rest = normalizeRest(exercise.rest),
                source = ExerciseSource.CUSTOM
            )
        )

    fun swapWithBuiltInExercise(
        routineId: String,
        dayId: String,
        routineExerciseId: String,
        exercise: Exercise
    ) =
        updateExercise(routineId, dayId, routineExerciseId) {
            it.copy(
                exerciseId = exercise.exerciseId, name = exercise.name,
                gifUrl = exercise.gifUrl.takeIf(String::isNotBlank),
                mediaMimeType = "image/gif", source = ExerciseSource.BUILT_IN
            )
        }

    fun swapWithCustomExercise(
        routineId: String,
        dayId: String,
        routineExerciseId: String,
        exercise: CustomExercise
    ) =
        updateExercise(routineId, dayId, routineExerciseId) {
            it.copy(
                exerciseId = exercise.id, name = exercise.name, gifUrl = exercise.mediaUrl,
                mediaMimeType = exercise.mediaMimeType, source = ExerciseSource.CUSTOM
            )
        }

    fun removeExercise(routineId: String, dayId: String, routineExerciseId: String) =
        removeExercises(routineId, dayId, setOf(routineExerciseId))

    fun removeExercises(routineId: String, dayId: String, ids: Set<String>) {
        if (ids.isEmpty()) return
        updateDay(
            routineId,
            dayId
        ) { day -> day.copy(exercises = day.exercises.filterNot { it.id in ids }) }
    }

    @Synchronized
    internal fun pasteExercisesToDay(
        routineId: String,
        dayId: String,
        clipboard: ExerciseClipboard,
        anchorExerciseId: String? = null,
        position: RoutineExercisePastePosition = RoutineExercisePastePosition.END
    ): Boolean {
        val updated = clipboard.paste(state.value.routines, routineId, dayId, anchorExerciseId, position, ::newId)
            ?: return false
        setRoutines(updated)
        return true
    }

    fun moveExercise(routineId: String, dayId: String, routineExerciseId: String, offset: Int) {
        if (offset == 0) return
        updateDay(routineId, dayId) { day ->
            val from = day.exercises.indexOfFirst { it.id == routineExerciseId }
            if (from == -1) return@updateDay day
            val to = (from + offset).coerceIn(0, day.exercises.lastIndex)
            if (to == from) return@updateDay day
            day.copy(exercises = day.exercises.toMutableList().apply { add(to, removeAt(from)) })
        }
    }

    fun addSet(routineId: String, dayId: String, routineExerciseId: String) =
        updateExercise(routineId, dayId, routineExerciseId) { ex ->
            val last = ex.sets.lastOrNull()
            ex.copy(
                sets = ex.sets + WorkoutSet(
                    newId(),
                    ex.sets.size + 1,
                    last?.reps ?: "8-12",
                    last?.weight.orEmpty()
                )
            )
        }

    /** Removing the last set leaves zero sets (it no longer silently re-adds three). */
    fun removeSet(routineId: String, dayId: String, routineExerciseId: String, setId: String) =
        updateExercise(routineId, dayId, routineExerciseId) { ex ->
            ex.copy(sets = ex.sets.filterNot { it.id == setId }
                .mapIndexed { i, s -> s.copy(setNo = i + 1) })
        }

    fun updateSet(
        routineId: String, dayId: String, routineExerciseId: String, setId: String,
        reps: String? = null, weight: String? = null, completed: Boolean? = null
    ) = updateExercise(routineId, dayId, routineExerciseId) { ex ->
        ex.copy(sets = ex.sets.map { s ->
            if (s.id == setId) s.copy(
                reps = reps ?: s.reps,
                weight = weight ?: s.weight,
                completed = completed ?: s.completed
            ) else s
        })
    }

    fun updateRest(routineId: String, dayId: String, routineExerciseId: String, rest: String) =
        updateExercise(routineId, dayId, routineExerciseId) {
            if (it.rest == rest) it else it.copy(
                rest = rest
            )
        }

    fun updateNotes(routineId: String, dayId: String, routineExerciseId: String, notes: String) =
        updateExercise(routineId, dayId, routineExerciseId) { it.copy(notes = notes) }

    @Synchronized
    fun upsertCustomExercise(draft: CreateExerciseDraft) {
        if (state.value.routines.isEmpty()) return
        val exercise = CustomExercise(
            id = draft.id?.takeIf(String::isNotBlank) ?: newId(), name = draft.name.trim(), sets = draft.sets.coerceIn(1, 10),
            reps = draft.reps.trim().ifBlank { "10" }, rest = normalizeRest(draft.rest),
            mediaUrl = draft.mediaUrl?.trim()?.takeIf { it.isNotBlank() },
            mediaMimeType = draft.mediaMimeType?.trim()?.takeIf { it.isNotBlank() }
        )
        if (exercise.name.isBlank()) return

        val existing = state.value.customExercises
        val previous = draft.id?.takeIf(String::isNotBlank)?.let { id -> existing.firstOrNull { it.id == id } }
        if (!draft.id.isNullOrBlank() && previous == null) return
        if (previous == exercise) return
        val customs = if (previous == null) existing + exercise else existing.map {
            if (it.id == exercise.id) exercise else it
        }
        val routines = state.value.routines
        val updated = if (previous == null) routines else routines.mapExercises {
            it.syncCustomExercise(previous, exercise)
        }
        _state.value = PersistedDomainState(updated, customs)
        scheduleSave()
    }

    @Synchronized
    fun deleteCustomExercise(exerciseId: String) {
        val customs = state.value.customExercises.filterNot { it.id == exerciseId }
        if (customs.size == state.value.customExercises.size) return
        _state.value = state.value.copy(customExercises = customs)
        scheduleSave()
    }

    /** Keeps saved routines in sync when the bundled GIF URLs change between app updates. */
    @Synchronized
    fun refreshBuiltInGifUrls(exercises: List<Exercise>) {
        if (exercises.isEmpty()) return
        val library by lazy(LazyThreadSafetyMode.NONE) { exercises.associateBy(Exercise::exerciseId) }
        setRoutines(state.value.routines.mapExercises { row ->
            if (row.source != ExerciseSource.BUILT_IN) return@mapExercises row
            val url = library[row.exerciseId]?.gifUrl
            if (url.isNullOrBlank() || url == row.gifUrl) row else row.copy(gifUrl = url)
        })
    }

    fun exportBackupTo(output: OutputStream) {
        val (routines, customs) = state.value
        check(routines.isNotEmpty())
        backupArchive.write(output, persistence.exportBackup(routines, customs), mediaReferences(routines, customs))
    }

    fun importBackupFrom(input: InputStream, recover: Boolean = false): String {
        val merged = backupArchive.read(input) { json, media ->
            val imported = persistence.decode(json, media)
            synchronized(writer) {
                val current = state.value
                check(if (recover) loadFailed.value && current.routines.isEmpty() else current.routines.isNotEmpty()) {
                    "Workout storage changed. Please retry."
                }
                val result = persistence.mergeImportedState(
                    imported, current.routines, current.customExercises, mediaStore::sameMedia
                )
                // Encode before taking the edit lock so typing can continue during a large import.
                val jsonToSave = persistence.exportBackup(result.routines, result.customExercises)
                synchronized(this) {
                    check(state.value === current) { "Workouts changed during import. Please retry." }
                    persistence.persistState(jsonToSave, preserveUnreadable = recover)
                    _state.value = PersistedDomainState(result.routines, result.customExercises)
                    saved = state.value
                    loadFailed.value = false
                    saveFailed.value = false
                }
                result
            }
        }

        val routines = if (merged.routinesAdded == 1) "1 routine" else "${merged.routinesAdded} routines"
        val customs = if (merged.customExercisesAdded == 1) "1 new custom exercise"
            else "${merged.customExercisesAdded} new custom exercises"
        return if (recover) "Restored $routines and $customs. An unreadable copy was retained locally."
            else "Imported $routines and $customs. Your existing routines were kept."
    }

    private fun addExerciseToDay(routineId: String, dayId: String, exercise: RoutineExercise) =
        updateDay(routineId, dayId) { it.copy(exercises = it.exercises + exercise) }

    private inline fun List<Routine>.mapExercises(transform: (RoutineExercise) -> RoutineExercise) =
        mapChanged { routine ->
            val days = routine.days.mapChanged { day ->
                val rows = day.exercises.mapChanged(transform)
                if (rows === day.exercises) day else day.copy(exercises = rows)
            }
            if (days === routine.days) routine else routine.copy(days = days)
        }

    // Keep unchanged branches of a routine snapshot, especially on the startup GIF refresh.
    private inline fun <T> List<T>.mapChanged(transform: (T) -> T): List<T> {
        var result: MutableList<T>? = null
        for (index in indices) {
            val item = this[index]
            val next = transform(item)
            if (next === item) continue
            if (result == null) result = toMutableList()
            result[index] = next
        }
        return result ?: this
    }

    private fun RoutineExercise.syncCustomExercise(
        previous: CustomExercise,
        updated: CustomExercise
    ): RoutineExercise {
        if (source != ExerciseSource.CUSTOM || exerciseId != updated.id) return this
        val prevReps = previous.reps.ifBlank { "10" }
        val newReps = updated.reps.ifBlank { "10" }
        val untouched = sets.size == previous.sets.coerceIn(1, 10) &&
                sets.all { it.reps == prevReps && it.weight.isBlank() && !it.completed }
        val syncedSets = if (untouched) {
            List(updated.sets.coerceIn(1, 10)) { i ->
                sets.getOrNull(i)?.copy(setNo = i + 1, reps = newReps) ?: WorkoutSet(
                    newId(),
                    i + 1,
                    newReps
                )
            }
        } else sets
        val syncedRest =
            if (rest == normalizeRest(previous.rest)) normalizeRest(updated.rest) else rest
        return copy(
            name = updated.name,
            gifUrl = updated.mediaUrl,
            mediaMimeType = updated.mediaMimeType,
            sets = syncedSets,
            rest = syncedRest
        )
    }

    private fun updateExercise(
        routineId: String,
        dayId: String,
        exerciseId: String,
        transform: (RoutineExercise) -> RoutineExercise
    ) =
        updateDay(
            routineId,
            dayId
        ) { day -> day.copy(exercises = day.exercises.map { if (it.id == exerciseId) transform(it) else it }) }

    private fun updateDay(routineId: String, dayId: String, transform: (WorkoutDay) -> WorkoutDay) =
        updateRoutine(routineId) { r -> r.copy(days = r.days.map { if (it.id == dayId) transform(it) else it }) }

    @Synchronized
    private fun updateRoutine(routineId: String, transform: (Routine) -> Routine) =
        setRoutines(state.value.routines.map { if (it.id == routineId) transform(it) else it })

    private fun setRoutines(routines: List<Routine>) {
        if (routines == state.value.routines) return
        _state.value = state.value.copy(routines = routines)
        scheduleSave()
    }

    private fun nextDayName(days: List<WorkoutDay>): String {
        val used = days.mapNotNullTo(HashSet()) {
            DAY_NAME_REGEX.matchEntire(it.name.trim())?.groupValues?.get(1)?.toIntOrNull()
        }
        return "DAY ${generateSequence(1) { it + 1 }.first { it !in used }}"
    }

    private fun newId(): String = UUID.randomUUID().toString()

    companion object {
        private const val PREFS_NAME = "gymuu_user_data"
        private const val SAVE_DEBOUNCE_MS = 400L
        private val DAY_NAME_REGEX = Regex("DAY\\s+(\\d+)", RegexOption.IGNORE_CASE)
    }
}

private fun Routine.customExerciseIds(): Set<String> = buildSet {
    days.forEach { day ->
        day.exercises.forEach { exercise ->
            if (exercise.source == ExerciseSource.CUSTOM) {
                exercise.exerciseId?.takeIf(String::isNotBlank)?.let(::add)
            }
        }
    }
}

internal fun exclusiveCustomExercises(
    routines: List<Routine>,
    customExercises: List<CustomExercise>,
    routineId: String
): List<CustomExercise> {
    val target = routines.firstOrNull { it.id == routineId } ?: return emptyList()
    val inTarget = target.customExerciseIds()
    if (inTarget.isEmpty() || customExercises.isEmpty()) return emptyList()
    val inOthers = buildSet {
        routines.forEach { routine ->
            if (routine.id != routineId) addAll(routine.customExerciseIds())
        }
    }
    return customExercises.filter { it.id in inTarget && it.id !in inOthers }
}
