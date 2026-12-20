package me.jitish.gymuu.data.routine

import androidx.annotation.Keep
import com.google.gson.annotations.SerializedName
import java.time.Instant

internal const val STORAGE_VERSION = 1

@Keep
internal data class PersistedAppState(
    @SerializedName("version") val version: Int,
    @SerializedName("exportedAt") val exportedAt: String,
    @SerializedName("routines") val routines: List<StoredRoutine?>? = null,
    @SerializedName("customExercises") val customExercises: List<StoredCustomExercise?>? = null
) {
    companion object {
        fun fromDomain(routines: List<Routine>, customExercises: List<CustomExercise>): PersistedAppState {
            return PersistedAppState(
                version = STORAGE_VERSION,
                exportedAt = Instant.now().toString(),
                routines = routines.map(::StoredRoutine),
                customExercises = customExercises.map(::StoredCustomExercise)
            )
        }
    }
}

// Default arguments keep no-arg constructors for Gson. Null fields are validated on read.
@Keep
internal class StoredRoutine(routine: Routine? = null) {
    @SerializedName("id") val id = routine?.id
    @SerializedName("name") val name = routine?.name
    @SerializedName("days") val days: List<StoredWorkoutDay?>? = routine?.days?.map(::StoredWorkoutDay)
}

@Keep
internal class StoredWorkoutDay(day: WorkoutDay? = null) {
    @SerializedName("id") val id = day?.id
    @SerializedName("name") val name = day?.name
    @SerializedName("exercises") val exercises: List<StoredRoutineExercise?>? = day?.exercises?.map(::StoredRoutineExercise)
}

@Keep
internal class StoredRoutineExercise(exercise: RoutineExercise? = null) {
    @SerializedName("id") val id = exercise?.id
    @SerializedName("exerciseId") val exerciseId = exercise?.exerciseId
    @SerializedName("name") val name = exercise?.name
    @SerializedName("gifUrl") val gifUrl = exercise?.gifUrl
    @SerializedName("mediaMimeType") val mediaMimeType = exercise?.mediaMimeType
    @SerializedName("sets") val sets: List<StoredWorkoutSet?>? = exercise?.sets?.map(::StoredWorkoutSet)
    @SerializedName("rest") val rest = exercise?.rest
    @SerializedName("notes") val notes = exercise?.notes
    @SerializedName("source") val source = exercise?.source?.name
}

@Keep
internal class StoredWorkoutSet(set: WorkoutSet? = null) {
    @SerializedName("id") val id = set?.id
    @SerializedName("setNo") val setNo = set?.setNo
    @SerializedName("reps") val reps = set?.reps
    @SerializedName("weight") val weight = set?.weight
    @SerializedName("completed") val completed = set?.completed
}

@Keep
internal class StoredCustomExercise(exercise: CustomExercise? = null) {
    @SerializedName("id") val id = exercise?.id
    @SerializedName("name") val name = exercise?.name
    @SerializedName("sets") val sets = exercise?.sets
    @SerializedName("reps") val reps = exercise?.reps
    @SerializedName("rest") val rest = exercise?.rest
    @SerializedName("mediaUrl") val mediaUrl = exercise?.mediaUrl
    @SerializedName("mediaMimeType") val mediaMimeType = exercise?.mediaMimeType
}
