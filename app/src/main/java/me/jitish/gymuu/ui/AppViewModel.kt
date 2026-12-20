package me.jitish.gymuu.ui

import android.app.Application
import android.content.Context
import android.net.Uri
import android.os.SystemClock
import android.widget.Toast
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.jitish.gymuu.GymuuApplication
import me.jitish.gymuu.data.exercise.Exercise
import me.jitish.gymuu.data.exercise.ExerciseRepository
import me.jitish.gymuu.data.routine.CreateExerciseDraft
import me.jitish.gymuu.data.routine.CustomExercise
import me.jitish.gymuu.data.routine.ExerciseClipboard
import me.jitish.gymuu.data.routine.Routine
import me.jitish.gymuu.data.routine.RoutineExercise
import me.jitish.gymuu.data.routine.RoutineExercisePastePosition
import me.jitish.gymuu.data.routine.WorkoutDay
import me.jitish.gymuu.data.routine.exclusiveCustomExercises
import me.jitish.gymuu.data.settings.AppSettingsRepository
import me.jitish.gymuu.data.settings.VibrationIntensity
import me.jitish.gymuu.data.settings.VibrationPattern
import me.jitish.gymuu.data.settings.VibrationRepeatOptions
import me.jitish.gymuu.ui.exercise.RestTimerAlarmStore
import me.jitish.gymuu.ui.exercise.RestTimerCompletion
import me.jitish.gymuu.ui.exercise.RestTimerNotifier
import me.jitish.gymuu.ui.exercise.RestTimerRecovery
import me.jitish.gymuu.ui.exercise.formatRestCountdown
import me.jitish.gymuu.ui.exercise.isAppInForeground
import me.jitish.gymuu.ui.exercise.nextTickDelay
import me.jitish.gymuu.ui.exercise.parseRestTimeToSeconds
import me.jitish.gymuu.ui.exercise.remainingSeconds
import me.jitish.gymuu.ui.exercise.triggerRestCompleteVibration
import java.io.IOException

class AppViewModel(application: Application) : AndroidViewModel(application) {
    private val app get() = getApplication<Application>()
    private val exerciseRepository = ExerciseRepository(application)
    private val routineRepository = (application as GymuuApplication).routines
    internal val loadFailed: StateFlow<Boolean> = routineRepository.loadFailed
    internal val saveFailed: StateFlow<Boolean> = routineRepository.saveFailed
    private val _backupBusy = MutableStateFlow(false)
    internal val backupBusy: StateFlow<Boolean> = _backupBusy
    internal var pendingBackup by mutableStateOf<Uri?>(null)
    private val settingsRepository = AppSettingsRepository(application)
    private val navigationPrefs =
        application.getSharedPreferences(NAVIGATION_PREFS_NAME, Context.MODE_PRIVATE)
    private val notifier = RestTimerNotifier(application)

    internal val searchQuery = TextFieldState()
    private val _selectedCategory = MutableStateFlow(ExerciseCategory.ALL)
    internal val selectedCategory: StateFlow<ExerciseCategory> = _selectedCategory
    private val clipboard = MutableStateFlow(ExerciseClipboard())
    internal var lastWorkoutRoute = loadLastWorkoutRoute()
        private set
    private val restTimers = MutableStateFlow<Map<String, RestTimerState>>(emptyMap())
    internal val workoutTimers: StateFlow<Map<String, RestTimerState>> = restTimers
    private var tickerJob: Job? = null

    internal val pickerState = combine(
        exerciseRepository.exercises.map { list -> list.map(::IndexedExercise) },
        routineRepository.state.map { it.customExercises }.distinctUntilChanged(),
        snapshotFlow { searchQuery.text.toString() }, selectedCategory, ::buildPicker
    ).flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, PickerState(loading = true))

    private val settingsState = combine(
        settingsRepository.vibrationIntensity, settingsRepository.vibrationPattern,
        settingsRepository.vibrationRepeatCount, settingsRepository.vibrateUntilConfirmed
    ) { i, p, r, u -> AppSettingsState(i, p, r, u) }

    val uiState: StateFlow<AppUiState> = combine(
        routineRepository.state, clipboard, settingsState
    ) { (routines, customs), copied, settings ->
        AppUiState(
            routines = copied.visibleRoutines(routines),
            customExercises = customs,
            copiedExerciseCount = copied.exercises.size,
            cutPending = copied.cutFrom != null,
            vibrationIntensity = settings.intensity,
            vibrationPattern = settings.pattern,
            vibrationRepeatCount = settings.repeatCount,
            vibrateUntilConfirmed = settings.untilConfirmed
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppUiState())

    private val processObserver = LifecycleEventObserver { _, event ->
        when (event) {
            Lifecycle.Event.ON_START -> {
                notifier.cancelRestCompleteVibration()
                // The receiver may have claimed an alarm while the app was asleep.
                restTimers.value = RestTimerRecovery.reconcile(app).associateBy { it.routineExerciseId }
                restartTicker()
            }

            Lifecycle.Event.ON_STOP -> {
                restTimers.value.values.forEach(notifier::showRunningTimer)
                restartTicker()
            }

            else -> Unit
        }
    }

    init {
        ProcessLifecycleOwner.get().lifecycle.addObserver(processObserver)
        loadWorkouts()
    }

    internal fun loadWorkouts() {
        viewModelScope.launch(Dispatchers.IO) { routineRepository.load() }
    }

    // Start library work after the first workout composition, outside the launch path.
    internal suspend fun loadLibrary() = withContext(Dispatchers.IO) {
        exerciseRepository.loadExercises()
        routineRepository.refreshBuiltInGifUrls(exerciseRepository.exercises.value)
    }

    // ---------- Rest timers ----------

    private fun startRestTimer(routineId: String, dayId: String, exercise: RoutineExercise, setId: String) {
        val total = parseRestTimeToSeconds(exercise.rest)
        if (total <= 0) return
        routineRepository.updateRest(routineId, dayId, exercise.id, formatRestCountdown(total))

        val timer = RestTimerState(
            routineId = routineId,
            dayId = dayId,
            routineExerciseId = exercise.id,
            exerciseName = exercise.name,
            totalSeconds = total,
            remainingSeconds = total,
            endElapsedRealtimeMillis = SystemClock.elapsedRealtime() + total * 1_000L,
            endWallClockMillis = System.currentTimeMillis() + total * 1_000L,
            setId = setId,
            bootCount = RestTimerAlarmStore.bootCount(app)
        )
        notifier.cancelTimerComplete(exercise.id)
        restTimers.update { it + (exercise.id to timer) }
        RestTimerAlarmStore.save(app, timer)
        notifier.scheduleTimerComplete(timer)
        if (!isAppInForeground()) notifier.showRunningTimer(timer)
        restartTicker()
    }

    private fun cancelRestTimer(routineExerciseId: String, setId: String? = null) {
        val timer = restTimers.value[routineExerciseId] ?: return
        if (!timer.canCancelFor(setId)) return
        restTimers.update { it - routineExerciseId }
        notifier.cancelScheduledTimer(routineExerciseId)
        notifier.cancelRunningTimer(routineExerciseId)
        notifier.cancelTimerComplete(routineExerciseId)
        restartTicker()
    }

    private fun restartTicker() {
        tickerJob?.cancel()
        if (restTimers.value.isEmpty()) return
        tickerJob = viewModelScope.launch {
            while (restTimers.value.isNotEmpty()) {
                val deadline = restTimers.value.values.minOf { it.endElapsedRealtimeMillis }
                val remaining = deadline - SystemClock.elapsedRealtime()
                // In the background only wake for completion, as a fallback for inexact alarms.
                delay(if (isAppInForeground()) nextTickDelay(remaining) else remaining.coerceAtLeast(1L))
                tick()
            }
        }
    }

    private fun tick() {
        restTimers.value.values.forEach { timer ->
            val id = timer.routineExerciseId
            val remaining = remainingSeconds(timer.endElapsedRealtimeMillis - SystemClock.elapsedRealtime())
            when {
                remaining <= 0 -> {
                    restTimers.update { it - id }
                    // If the alarm receiver already claimed it, it already delivered completion.
                    RestTimerAlarmStore.claim(app, id)?.let {
                        notifier.cancelScheduledTimer(id)
                        RestTimerCompletion.deliver(app, it)
                    }
                }

                remaining != timer.remainingSeconds ->
                    restTimers.update { it + (id to timer.copy(remainingSeconds = remaining)) }
            }
        }
    }

    private fun cancelRestTimersMatching(predicate: (RestTimerState) -> Boolean) {
        restTimers.value.values.filter(predicate).forEach { cancelRestTimer(it.routineExerciseId) }
    }

    // ---------- Navigation memory ----------

    fun rememberLastWorkout(routineId: String, dayId: String) {
        if (routineId.isBlank() || dayId.isBlank()) return
        val route = LastWorkoutRoute(routineId, dayId)
        if (lastWorkoutRoute == route) return
        navigationPrefs.edit {
            putString(LAST_ROUTINE_ID_KEY, routineId)
            putString(LAST_DAY_ID_KEY, dayId)
        }
        lastWorkoutRoute = route
    }

    private fun loadLastWorkoutRoute(): LastWorkoutRoute? {
        val r = navigationPrefs.getString(LAST_ROUTINE_ID_KEY, null)?.takeIf { it.isNotBlank() }
            ?: return null
        val d = navigationPrefs.getString(LAST_DAY_ID_KEY, null)?.takeIf { it.isNotBlank() }
            ?: return null
        return LastWorkoutRoute(r, d)
    }

    // ---------- Picker ----------

    internal fun builtInExercise(exerciseId: String): Exercise? =
        exerciseRepository.exercises.value.firstOrNull { it.exerciseId == exerciseId }

    fun onCategorySelected(category: ExerciseCategory) {
        _selectedCategory.value = category
    }

    // ---------- Routine passthroughs ----------

    fun createRoutine(name: String) = routineRepository.createRoutine(name)
    fun updateRoutineName(routineId: String, name: String) =
        routineRepository.updateRoutineName(routineId, name)

    internal fun exclusiveCustomExercises(routineId: String): List<CustomExercise> {
        // Read repository state rather than visibleRoutines so a pending cut from another routine stays protected.
        val current = routineRepository.state.value
        return exclusiveCustomExercises(current.routines, current.customExercises, routineId)
    }

    fun deleteRoutine(routineId: String, removeExclusiveCustomExercises: Boolean = false) {
        cancelRestTimersMatching { it.routineId == routineId }
        routineRepository.deleteRoutine(routineId, removeExclusiveCustomExercises)
    }

    fun addDay(routineId: String): WorkoutDay? = routineRepository.addDay(routineId)
    fun updateDayName(routineId: String, dayId: String, name: String) =
        routineRepository.updateDayName(routineId, dayId, name)

    fun removeDay(routineId: String, dayId: String) {
        cancelRestTimersMatching { it.routineId == routineId && it.dayId == dayId }
        routineRepository.removeDay(routineId, dayId)
    }

    fun addBuiltInExercise(routineId: String, dayId: String, exercise: Exercise) =
        routineRepository.addBuiltInExercise(routineId, dayId, exercise)

    fun addCustomExercise(routineId: String, dayId: String, exercise: CustomExercise) =
        routineRepository.addCustomExercise(routineId, dayId, exercise)

    fun swapWithBuiltInExercise(
        routineId: String,
        dayId: String,
        routineExerciseId: String,
        exercise: Exercise
    ) {
        cancelRestTimer(routineExerciseId)
        routineRepository.swapWithBuiltInExercise(routineId, dayId, routineExerciseId, exercise)
    }

    fun swapWithCustomExercise(
        routineId: String,
        dayId: String,
        routineExerciseId: String,
        exercise: CustomExercise
    ) {
        cancelRestTimer(routineExerciseId)
        routineRepository.swapWithCustomExercise(routineId, dayId, routineExerciseId, exercise)
    }

    fun removeExercise(routineId: String, dayId: String, routineExerciseId: String) {
        cancelRestTimer(routineExerciseId)
        routineRepository.removeExercise(routineId, dayId, routineExerciseId)
    }

    fun removeExercises(routineId: String, dayId: String, routineExerciseIds: Set<String>) {
        cancelRestTimersMatching { it.routineExerciseId in routineExerciseIds }
        routineRepository.removeExercises(routineId, dayId, routineExerciseIds)
    }

    fun copyExercises(exercises: List<RoutineExercise>) {
        clipboard.value = ExerciseClipboard(exercises)
    }

    fun cutExercises(routineId: String, dayId: String, exercises: List<RoutineExercise>) {
        cancelRestTimersMatching { timer -> exercises.any { it.id == timer.routineExerciseId } }
        clipboard.value = ExerciseClipboard(exercises, ExerciseClipboard.Source(routineId, dayId))
    }

    fun hasDeletedCutSource() = clipboard.value.hasDeletedCutSource(routineRepository.state.value.routines)

    fun clearCopiedExercises() {
        clipboard.value = ExerciseClipboard()
    }

    fun pasteCopiedExercises(
        routineId: String, dayId: String, anchorExerciseId: String? = null,
        position: RoutineExercisePastePosition = RoutineExercisePastePosition.END
    ): Int {
        val copied = clipboard.value
        val pasted = routineRepository.pasteExercisesToDay(routineId, dayId, copied, anchorExerciseId, position)
        if (!pasted) return 0
        clearCopiedExercises()
        return copied.exercises.size
    }

    fun moveExercise(routineId: String, dayId: String, routineExerciseId: String, offset: Int) =
        routineRepository.moveExercise(routineId, dayId, routineExerciseId, offset)

    fun addSet(routineId: String, dayId: String, routineExerciseId: String) =
        routineRepository.addSet(routineId, dayId, routineExerciseId)

    fun removeSet(routineId: String, dayId: String, routineExerciseId: String, setId: String) {
        cancelRestTimer(routineExerciseId, setId)
        routineRepository.removeSet(routineId, dayId, routineExerciseId, setId)
    }

    fun updateSet(
        routineId: String, dayId: String, routineExerciseId: String, setId: String,
        reps: String? = null, weight: String? = null, completed: Boolean? = null
    ) {
        // Rapid taps can arrive before Compose reflects a completed set or a new timer.
        if (completed == true) {
            if (restTimers.value.isNotEmpty()) return
            val exercise = routineRepository.state.value.routines.firstOrNull { it.id == routineId }
                ?.days?.firstOrNull { it.id == dayId }
                ?.exercises?.firstOrNull { it.id == routineExerciseId } ?: return
            if (exercise.sets.none { it.id == setId && !it.completed }) return
            startRestTimer(routineId, dayId, exercise, setId)
        } else if (completed == false) {
            cancelRestTimer(routineExerciseId, setId)
        }
        routineRepository.updateSet(routineId, dayId, routineExerciseId, setId, reps, weight, completed)
        if (completed != null) flushWorkouts()
    }

    fun updateRest(routineId: String, dayId: String, routineExerciseId: String, rest: String) =
        routineRepository.updateRest(routineId, dayId, routineExerciseId, rest)

    fun updateNotes(routineId: String, dayId: String, routineExerciseId: String, notes: String) =
        routineRepository.updateNotes(routineId, dayId, routineExerciseId, notes)

    fun upsertCustomExercise(draft: CreateExerciseDraft) =
        routineRepository.upsertCustomExercise(draft)

    fun deleteCustomExercise(exerciseId: String) =
        routineRepository.deleteCustomExercise(exerciseId)

    internal fun flushWorkouts() {
        routineRepository.flush()
    }

    internal fun exportRoutineBackup(uri: Uri) = runBackup {
        val output = app.contentResolver.openOutputStream(uri, "wt") ?: error("Cannot open this file.")
        output.use(routineRepository::exportBackupTo)
        "Routines exported."
    }

    internal fun importRoutineBackup(uri: Uri, recover: Boolean = false) = runBackup {
        val input = app.contentResolver.openInputStream(uri) ?: error("Cannot read this file.")
        input.use { routineRepository.importBackupFrom(it, recover) }.also {
            if (recover) loadWorkouts() else routineRepository.refreshBuiltInGifUrls(exerciseRepository.exercises.value)
        }
    }

    private fun runBackup(operation: () -> String) {
        if (!_backupBusy.compareAndSet(false, true)) return
        viewModelScope.launch {
            val message = try {
                withContext(Dispatchers.IO) { operation() }
            } catch (e: CancellationException) {
                throw e
            } catch (_: IOException) {
                "Backup failed. Check the file and available storage."
            } catch (e: IllegalStateException) {
                e.message ?: "Backup failed."
            } catch (_: RuntimeException) {
                "Backup failed. Check file access, format and size."
            } finally {
                _backupBusy.value = false
            }
            Toast.makeText(app, message, Toast.LENGTH_LONG).show()
        }
    }

    // ---------- Settings ----------

    fun updateVibrationIntensity(intensity: VibrationIntensity) =
        settingsRepository.updateVibrationIntensity(intensity)

    fun updateVibrationPattern(pattern: VibrationPattern) =
        settingsRepository.updateVibrationPattern(pattern)

    fun updateVibrationRepeatCount(count: Int) =
        settingsRepository.updateVibrationRepeatCount(count)

    fun updateVibrateUntilConfirmed(enabled: Boolean) =
        settingsRepository.updateVibrateUntilConfirmed(enabled)

    fun previewRestCompleteVibration(
        intensity: VibrationIntensity = settingsRepository.vibrationIntensity.value,
        pattern: VibrationPattern = settingsRepository.vibrationPattern.value,
        repeatCount: Int = settingsRepository.vibrationRepeatCount.value
    ) = triggerRestCompleteVibration(app, intensity, pattern, repeatCount)

    override fun onCleared() {
        ProcessLifecycleOwner.get().lifecycle.removeObserver(processObserver)
        routineRepository.flush()
        // Activity finished (e.g. back pressed) while timers run: alarms stay scheduled, show countdowns.
        restTimers.value.values.forEach(notifier::showRunningTimer)
    }

    private companion object {
        const val NAVIGATION_PREFS_NAME = "gymuu_navigation"
        const val LAST_ROUTINE_ID_KEY = "last_routine_id"
        const val LAST_DAY_ID_KEY = "last_day_id"
    }
}

data class LastWorkoutRoute(val routineId: String, val dayId: String)

data class RestTimerState(
    val routineId: String,
    val dayId: String,
    val routineExerciseId: String,
    val exerciseName: String,
    val totalSeconds: Int,
    val remainingSeconds: Int,
    val endElapsedRealtimeMillis: Long,
    val endWallClockMillis: Long,
    val setId: String,
    val bootCount: Int
) {
    fun canCancelFor(setId: String?): Boolean = setId == null || this.setId == setId
}

data class AppUiState(
    val routines: List<Routine> = emptyList(),
    val customExercises: List<CustomExercise> = emptyList(),
    val copiedExerciseCount: Int = 0,
    val cutPending: Boolean = false,
    val vibrationIntensity: VibrationIntensity = VibrationIntensity.DEFAULT,
    val vibrationPattern: VibrationPattern = VibrationPattern.DEFAULT,
    val vibrationRepeatCount: Int = VibrationRepeatOptions.DEFAULT,
    val vibrateUntilConfirmed: Boolean = false
) {
    fun routine(routineId: String): Routine? = routines.firstOrNull { it.id == routineId }
    fun day(routineId: String, dayId: String): WorkoutDay? =
        routine(routineId)?.days?.firstOrNull { it.id == dayId }
}

private data class AppSettingsState(
    val intensity: VibrationIntensity,
    val pattern: VibrationPattern,
    val repeatCount: Int,
    val untilConfirmed: Boolean
)
