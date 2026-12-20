package me.jitish.gymuu.data.routine

internal data class PersistedDomainState(
    val routines: List<Routine>,
    val customExercises: List<CustomExercise>
)

internal data class ImportedMergeResult(
    val routines: List<Routine>,
    val customExercises: List<CustomExercise>,
    val routinesAdded: Int,
    val customExercisesAdded: Int
)
