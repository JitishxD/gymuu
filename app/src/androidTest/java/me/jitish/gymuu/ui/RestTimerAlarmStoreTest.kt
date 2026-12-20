package me.jitish.gymuu.ui

import android.app.Instrumentation
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.os.SystemClock
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import me.jitish.gymuu.GymuuApplication
import me.jitish.gymuu.data.exercise.Exercise
import me.jitish.gymuu.ui.exercise.RestTimerAlarmStore
import me.jitish.gymuu.ui.exercise.RestTimerCompleteReceiver
import me.jitish.gymuu.ui.exercise.RestTimerNotifier
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

class RestTimerAlarmStoreTest {
    private val id = UUID.randomUUID().toString()
    private val app = InstrumentationRegistry.getInstrumentation().targetContext
    private val context = object : ContextWrapper(app) {
        override fun getApplicationContext(): Context = this
        override fun getSharedPreferences(name: String, mode: Int) = app.getSharedPreferences(id, mode)
    }

    @After fun cleanUp() {
        app.deleteSharedPreferences(id)
    }

    @Test fun checkingASetKeepsItsRestTextAndAReplacementSurvivesTheOldDeadline() = runBlocking {
        val application = Instrumentation.newApplication(GymuuApplication::class.java, context) as GymuuApplication
        val repo = application.routines
        repo.load()
        val routine = repo.state.value.routines.single()
        val day = routine.days.single().id
        repo.addBuiltInExercise(routine.id, day, Exercise("press", "Press"))
        fun row() = repo.state.value.routines.single().days.single().exercises.single()
        val exercise = row().id
        val set = row().sets.first().id
        repo.updateRest(routine.id, day, exercise, ":1")
        val store = ViewModelStore()
        withContext(Dispatchers.Main) {
            val factory = ViewModelProvider.AndroidViewModelFactory(application)
            val vm = ViewModelProvider.create(store, factory)[AppViewModel::class]
            try {
                vm.updateSet(routine.id, day, exercise, set, completed = true)
                assertEquals(":1", row().rest)
                val timer = vm.workoutTimers.value.getValue(exercise)
                RestTimerAlarmStore.save(context, timer.copy(
                    totalSeconds = 60, remainingSeconds = 60,
                    endElapsedRealtimeMillis = SystemClock.elapsedRealtime() + 60_000,
                    endWallClockMillis = System.currentTimeMillis() + 60_000
                ))
                withTimeout(5_000) { vm.workoutTimers.first { it[exercise]?.totalSeconds == 60 } }
                assertNull(RestTimerAlarmStore.claim(context, exercise))
            } finally {
                vm.updateSet(routine.id, day, exercise, set, completed = false)
                store.clear()
            }
        }
        repo.flush().join()
    }

    @Test fun aQueuedAlarmCannotClaimANewerTimerAndOnlyOneCompletionWins() {
        val replacement = RestTimerState(
            "r", "d", id, "Press", 60, 60,
            SystemClock.elapsedRealtime() + 60_000, System.currentTimeMillis() + 60_000,
            setId = "new", bootCount = RestTimerAlarmStore.bootCount(context)
        )
        RestTimerAlarmStore.save(context, replacement)
        assertNull(RestTimerAlarmStore.claim(context, id))
        assertEquals(replacement, RestTimerAlarmStore.loadAll(context).single { it.routineExerciseId == id })

        val due = replacement.copy(
            endElapsedRealtimeMillis = SystemClock.elapsedRealtime(), endWallClockMillis = System.currentTimeMillis()
        )
        RestTimerAlarmStore.save(context, due)
        assertEquals(due, RestTimerAlarmStore.claim(context, id))
        assertNull(RestTimerAlarmStore.claim(context, id))
    }

    @Test fun rebootRearmsAnUnfinishedRestAndDropsStaleCompletions() {
        val boot = RestTimerAlarmStore.bootCount(context)
        val timer = RestTimerState(
            "r", "d", id, "Press", 60, 60, 1, System.currentTimeMillis() + 60_000, setId = "s", bootCount = boot - 1
        )
        RestTimerAlarmStore.save(context, timer)
        val notifier = RestTimerNotifier(context)
        try {
            InstrumentationRegistry.getInstrumentation().runOnMainSync {
                RestTimerCompleteReceiver().onReceive(context, Intent(Intent.ACTION_BOOT_COMPLETED))
            }
            val restored = RestTimerAlarmStore.loadAll(context).single()
            assertEquals(boot, restored.bootCount)
            assertTrue(restored.endElapsedRealtimeMillis > SystemClock.elapsedRealtime())
            assertNull(RestTimerAlarmStore.claim(context, id))
        } finally {
            notifier.cancelScheduledTimer(id)
            notifier.cancelRunningTimer(id)
        }
        RestTimerAlarmStore.save(context, timer.copy(endWallClockMillis = 1))
        assertNull(RestTimerAlarmStore.claim(context, id))
        assertFalse(context.getSharedPreferences(id, Context.MODE_PRIVATE).contains("timer_$id"))
    }

    @Test fun rejectsUnsupportedVersionsMissingSetIdsAndInvalidEntries() {
        val prefs = context.getSharedPreferences("gymuu_rest_timer_alarms", Context.MODE_PRIVATE)
        RestTimerAlarmStore.save(context, RestTimerState("r", "d", id, "Press", 60, 60, 1, 1, "s", 0))
        val timer = requireNotNull(prefs.getString("timer_$id", null))
        for (invalid in listOf("{", JSONObject(timer).put("version", 1), JSONObject(timer).put("setId", null))) {
            prefs.edit().putString("timer_$id", invalid.toString()).apply()
            assertTrue(RestTimerAlarmStore.loadAll(context).isEmpty())
        }
        prefs.edit().putInt("timer_$id", 1).apply()
        assertNull(RestTimerAlarmStore.claim(context, id))
    }
}
