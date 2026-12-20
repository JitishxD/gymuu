package me.jitish.gymuu.data.routine

import android.content.SharedPreferences
import androidx.core.content.edit
import com.google.gson.GsonBuilder
import com.google.gson.Strictness
import java.io.IOException

internal class RoutinePersistence(
    private val prefs: SharedPreferences,
    private val newId: () -> String
) {
    private val gson = GsonBuilder().setStrictness(Strictness.STRICT).create()

    fun loadState(): PersistedDomainState {
        prefs.getString(KEY_APP_STATE, null)?.let { return decode(it) }

        check(prefs.all.isEmpty()) { "Unrecognized workout storage." }
        val routines = defaultRoutines()
        persistState(exportBackup(routines, emptyList()))
        return PersistedDomainState(routines, emptyList())
    }

    fun exportBackup(routines: List<Routine>, customExercises: List<CustomExercise>): String =
        gson.toJson(PersistedAppState.fromDomain(routines, customExercises))

    fun persistState(json: String, preserveUnreadable: Boolean = false) {
        val previous = prefs.getString(KEY_APP_STATE, null)
        val editor = prefs.edit().putString(KEY_APP_STATE, json)
        val recoveryKey = if (preserveUnreadable && previous != null) "recovery_${newId()}" else null
        if (recoveryKey != null) editor.putString(recoveryKey, previous)
        if (!editor.commit()) {
            // SharedPreferences publishes to process memory even when the disk write fails.
            prefs.edit {
                if (recoveryKey != null) remove(recoveryKey)
                putString(KEY_APP_STATE, previous)
            }
            throw IOException("Could not save workouts. Check available storage and try again.")
        }
    }

    fun defaultRoutines() = listOf(
        Routine(newId(), "DEMO", listOf(WorkoutDay(newId(), "DAY 1")))
    )

    fun decode(json: String, mediaUrls: Map<String, String>? = null): PersistedDomainState {
        val state = requireNotNull(gson.fromJson(json, PersistedAppState::class.java))
        require(state.version == STORAGE_VERSION) { "Unsupported workout data version." }
        require(!state.routines.isNullOrEmpty()) { "No routines in this file." }

        val ids = HashSet<String>()
        fun unique(id: String?): String {
            if (!id.isNullOrBlank() && ids.add(id)) return id
            return newId().also { ids.add(it) }
        }

        fun media(url: String?): String? {
            val ref = url?.trim()?.takeIf(String::isNotEmpty) ?: return null
            if (mediaUrls == null || ref.isRemoteMedia()) return ref
            return mediaUrls[ref] ?: error("Missing exercise media.")
        }

        val customs = state.customExercises.orEmpty().requireNoNulls().map { item ->
            val name = item.name.orEmpty().trim()
            require(name.isNotBlank()) { "Unnamed custom exercise." }
            val id = item.id?.trim()
            if (mediaUrls != null) require(id !in ids) { "Duplicate custom exercise ID." }
            CustomExercise(
                id = unique(id), name = name, sets = (item.sets ?: 3).coerceIn(1, 10),
                reps = item.reps.orEmpty().ifBlank { "10" }, rest = normalizeRest(item.rest.orEmpty()),
                mediaUrl = media(item.mediaUrl), mediaMimeType = item.mediaMimeType?.takeIf(String::isNotBlank)
            )
        }

        fun exercise(item: StoredRoutineExercise): RoutineExercise {
            require(item.id != null || item.name != null || item.exerciseId != null || item.sets != null)
            val source = item.source?.let { value ->
                requireNotNull(ExerciseSource.entries.firstOrNull { it.name.equals(value, true) })
            } ?: ExerciseSource.BUILT_IN
            return RoutineExercise(
                id = unique(item.id), exerciseId = item.exerciseId?.takeIf(String::isNotBlank),
                name = item.name.orEmpty().ifBlank { "Exercise" }, gifUrl = media(item.gifUrl),
                mediaMimeType = item.mediaMimeType?.takeIf(String::isNotBlank),
                sets = item.sets.orEmpty().requireNoNulls().mapIndexed { i, set ->
                    require(set.id != null || set.reps != null || set.weight != null || set.completed != null)
                    WorkoutSet(unique(set.id), i + 1, set.reps.orEmpty(), set.weight.orEmpty(), set.completed ?: false)
                },
                rest = item.rest.orEmpty(), notes = item.notes.orEmpty(), source = source
            )
        }

        val parsed = state.routines.requireNoNulls().map { routine ->
            require(routine.id != null || routine.name != null || routine.days != null)
            Routine(
                id = unique(routine.id),
                name = routine.name.orEmpty().ifBlank { "New Routine" },
                days = routine.days.orEmpty().requireNoNulls().mapIndexed { index, day ->
                    require(day.id != null || day.name != null || day.exercises != null)
                    WorkoutDay(
                        id = unique(day.id),
                        name = day.name.orEmpty().ifBlank { "DAY ${index + 1}" },
                        exercises = day.exercises.orEmpty().requireNoNulls().map(::exercise)
                    )
                }.ifEmpty {
                    require(mediaUrls == null) { "A backup routine has no workout days." }
                    listOf(WorkoutDay(unique(null), "DAY 1"))
                }
            )
        }
        return PersistedDomainState(parsed, customs)
    }

    fun mergeImportedState(
        imported: PersistedDomainState,
        currentRoutines: List<Routine>,
        currentCustoms: List<CustomExercise>,
        sameMedia: (String, String) -> Boolean
    ): ImportedMergeResult {
        val merged = currentCustoms.toMutableList()
        val bySignature = currentCustoms.groupByTo(HashMap()) { it.signature() }
        val byImportedId = HashMap<String, CustomExercise>()
        val reusedMedia = HashMap<String, String>()

        fun mergeOrReuse(exercise: CustomExercise): CustomExercise {
            val candidates = bySignature.getOrPut(exercise.signature()) { mutableListOf() }
            val url = exercise.mediaUrl
            candidates.firstOrNull {
                it.mediaUrl == url || (url != null && it.mediaUrl != null && sameMedia(it.mediaUrl, url))
            }?.let { existing ->
                if (url != null && existing.mediaUrl != null) reusedMedia[url] = existing.mediaUrl
                return existing
            }
            val copy = exercise.copy(id = newId())
            merged += copy
            candidates += copy
            return copy
        }

        imported.customExercises.forEach { byImportedId[it.id] = mergeOrReuse(it) }
        val added = imported.routines.map { routine ->
            routine.copy(id = newId(), days = routine.days.map { day ->
                day.copy(id = newId(), exercises = day.exercises.map { ex ->
                    val custom = when {
                        ex.source != ExerciseSource.CUSTOM -> null
                        ex.exerciseId == null -> mergeOrReuse(ex.toFallbackCustomExercise())
                        else -> byImportedId.getOrPut(ex.exerciseId) {
                            mergeOrReuse(ex.toFallbackCustomExercise())
                        }
                    }
                    ex.copy(
                        id = newId(),
                        exerciseId = custom?.id ?: ex.exerciseId,
                        gifUrl = reusedMedia[ex.gifUrl] ?: ex.gifUrl ?: custom?.mediaUrl,
                        mediaMimeType = ex.mediaMimeType ?: custom?.mediaMimeType,
                        sets = ex.sets.map { it.copy(id = newId()) }
                    )
                })
            })
        }
        return ImportedMergeResult(currentRoutines + added, merged, added.size, merged.size - currentCustoms.size)
    }

    private fun CustomExercise.signature() = copy(
        id = "", name = name.trim().lowercase(), reps = reps.trim(), rest = normalizeRest(rest),
        mediaUrl = null, mediaMimeType = mediaMimeType?.trim()?.lowercase()
    )

    private fun RoutineExercise.toFallbackCustomExercise() = CustomExercise(
        name = name,
        sets = sets.size.coerceIn(1, 10),
        reps = sets.firstOrNull { it.reps.isNotBlank() }?.reps ?: "10",
        rest = normalizeRest(rest),
        mediaUrl = gifUrl,
        mediaMimeType = mediaMimeType
    )

    private companion object {
        const val KEY_APP_STATE = "app_state"
    }
}

internal fun String.isRemoteMedia() =
    startsWith("https://", ignoreCase = true) || startsWith("http://", ignoreCase = true)
