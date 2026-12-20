package me.jitish.gymuu.ui.exercise

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import androidx.core.content.edit
import me.jitish.gymuu.ui.RestTimerState
import org.json.JSONException
import org.json.JSONObject

/** Persists scheduled timers. Explicit JSON so R8 obfuscation can't break stored data. */
internal object RestTimerAlarmStore {
    private const val PREFS_NAME = "gymuu_rest_timer_alarms"
    private const val TIMER_PREFIX = "timer_"
    private const val VERSION = 2
    private const val MAX_OVERDUE_MILLIS = 15 * 60_000L

    fun bootCount(context: Context): Int =
        Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, -1)

    fun save(context: Context, timer: RestTimerState) {
        prefs(context).edit { putString(key(timer.routineExerciseId), timer.toJson()) }
    }

    fun remove(context: Context, id: String) {
        prefs(context).edit { remove(key(id)) }
    }

    fun loadAll(context: Context): List<RestTimerState> =
        prefs(context).all.mapNotNull { (k, v) ->
            if (k.startsWith(TIMER_PREFIX) && v is String) parse(k, v) else null
        }

    /** Atomically takes ownership of a finished timer. Only one caller ever gets non-null. */
    @Synchronized
    fun claim(context: Context, id: String): RestTimerState? {
        val key = key(id)
        val json = prefs(context).all[key] as? String ?: return null
        val timer = parse(key, json) ?: return null
        // A queued alarm may belong to an earlier rest for this exercise.
        val remaining = timer.remainingMillis(
            SystemClock.elapsedRealtime(), System.currentTimeMillis(), bootCount(context)
        )
        if (remaining > 0L) return null
        // The process can be killed as soon as the receiver returns.
        prefs(context).edit(commit = true) { remove(key) }
        // A delayed alarm, ticker or restore must never buzz for a long-finished rest.
        return timer.takeIf { remaining >= -MAX_OVERDUE_MILLIS }
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun key(id: String) = "$TIMER_PREFIX$id"

    private fun RestTimerState.toJson(): String = JSONObject()
        .put("version", VERSION).put("setId", setId).put("bootCount", bootCount)
        .put("routineId", routineId).put("dayId", dayId)
        .put("routineExerciseId", routineExerciseId).put("exerciseName", exerciseName)
        .put("totalSeconds", totalSeconds).put("remainingSeconds", remainingSeconds)
        .put("endElapsedRealtimeMillis", endElapsedRealtimeMillis)
        .put("endWallClockMillis", endWallClockMillis)
        .toString()

    private fun parse(storedKey: String, json: String): RestTimerState? = try {
        val o = JSONObject(json)
        val setId = o.opt("setId") as? String
        if (o.optInt("version") != VERSION || setId.isNullOrBlank()) null else RestTimerState(
            routineId = o.getString("routineId"),
            dayId = o.getString("dayId"),
            routineExerciseId = o.getString("routineExerciseId"),
            exerciseName = o.optString("exerciseName"),
            totalSeconds = o.getInt("totalSeconds"),
            remainingSeconds = o.optInt("remainingSeconds"),
            endElapsedRealtimeMillis = o.getLong("endElapsedRealtimeMillis"),
            endWallClockMillis = o.getLong("endWallClockMillis"),
            setId = setId,
            bootCount = o.getInt("bootCount")
        ).takeIf {
            storedKey == key(it.routineExerciseId) && it.totalSeconds in 1..MAX_REST_SECONDS &&
                it.endElapsedRealtimeMillis > 0L && it.endWallClockMillis > 0L
        }
    } catch (_: JSONException) {
        null
    }
}
