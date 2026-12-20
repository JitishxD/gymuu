package me.jitish.gymuu.data.exercise

import android.content.Context
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.io.Reader

class ExerciseRepository(private val context: Context) {
    private val _exercises = MutableStateFlow<Map<String, Exercise>>(emptyMap())
    val exercises: StateFlow<Map<String, Exercise>> = _exercises

    suspend fun loadExercises() = withContext(Dispatchers.IO) {
        if (_exercises.value.isNotEmpty()) return@withContext

        _exercises.value = context.assets.open(EXERCISE_ASSET).bufferedReader().use(::readExercises)
            .associateBy(Exercise::exerciseId)
    }
}

internal const val EXERCISE_ASSET = "exercises-paginated-indexed.json"

internal fun readExercises(reader: Reader): List<Exercise> =
    Gson().fromJson(reader, Array<Exercise>::class.java)
        .apply { sortBy { it.name } }
        .asList()

