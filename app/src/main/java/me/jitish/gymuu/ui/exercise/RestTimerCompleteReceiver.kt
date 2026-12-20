package me.jitish.gymuu.ui.exercise

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import me.jitish.gymuu.data.settings.AppSettingsRepository
import me.jitish.gymuu.ui.RestTimerState

class RestTimerCompleteReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            // Only the small alarm preferences are needed. Never load workouts on boot.
            RestTimerRecovery.reconcile(context)
            return
        }
        val id = intent.getStringExtra(RestTimerNotifier.EXTRA_ROUTINE_EXERCISE_ID) ?: return
        when (intent.action) {
            RestTimerNotifier.ACTION_TIMER_COMPLETE ->
                RestTimerAlarmStore.claim(context, id)
                    ?.let { RestTimerCompletion.deliver(context, it) }

            RestTimerNotifier.ACTION_DISMISS_ALERT ->
                RestTimerNotifier(context).cancelRestCompleteAlert(id)
        }
    }
}

internal fun isAppInForeground(): Boolean =
    ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)

/** Called by whoever successfully claimed the timer (alarm receiver or in-app ticker). */
internal object RestTimerCompletion {
    fun deliver(context: Context, timer: RestTimerState) {
        val notifier = RestTimerNotifier(context)
        notifier.cancelRunningTimer(timer.routineExerciseId)
        // The alert is posted even when the app is in front: the user may be on another
        // screen and a skipped alert used to be lost for good. Foreground only relaxes
        // the "vibrate until confirmed" mode, since the user is already looking at the app.
        val settings = AppSettingsRepository(context)
        val intensity = settings.vibrationIntensity.value
        val requiresAck =
            intensity.enabled && !isAppInForeground() && settings.vibrateUntilConfirmed.value
        val shown = notifier.showTimerComplete(timer, requiresAck)
        triggerRestCompleteVibration(
            context, intensity, settings.vibrationPattern.value,
            settings.vibrationRepeatCount.value, untilCancelled = shown && requiresAck
        )
    }
}

/** Elapsed time is reliable only within the same known boot. */
internal fun RestTimerState.remainingMillis(elapsedNow: Long, wallNow: Long, currentBoot: Int): Long {
    val remaining = if (currentBoot >= 0 && bootCount == currentBoot) {
        endElapsedRealtimeMillis - elapsedNow
    } else {
        endWallClockMillis - wallNow
    }
    return remaining.coerceAtMost(totalSeconds * 1_000L)
}

/** Restore live countdowns from the same deadlines used to claim alarms. */
internal object RestTimerRecovery {
    fun reconcile(context: Context): Map<String, RestTimerState> {
        val timers = RestTimerAlarmStore.loadAll(context)
        if (timers.isEmpty()) return emptyMap()
        val notifier = RestTimerNotifier(context)
        val boot = RestTimerAlarmStore.bootCount(context)
        val wallNow = System.currentTimeMillis()
        val elapsedNow = SystemClock.elapsedRealtime()
        return timers.mapNotNull { stored ->
            val remainingMs = stored.remainingMillis(elapsedNow, wallNow, boot)
            if (remainingMs <= 0L) {
                RestTimerAlarmStore.claim(context, stored.routineExerciseId)
                    ?.let { RestTimerCompletion.deliver(context, it) }
                return@mapNotNull null
            }
            val live = stored.copy(
                bootCount = boot,
                remainingSeconds = remainingSeconds(remainingMs),
                endElapsedRealtimeMillis = elapsedNow + remainingMs
            )
            if (boot != stored.bootCount || live.endElapsedRealtimeMillis != stored.endElapsedRealtimeMillis) {
                RestTimerAlarmStore.save(context, live)
            }
            notifier.scheduleTimerComplete(live)
            if (isAppInForeground()) notifier.cancelRunningTimer(live.routineExerciseId)
            else notifier.showRunningTimer(live)
            live
        }.associateBy { it.routineExerciseId }
    }
}
