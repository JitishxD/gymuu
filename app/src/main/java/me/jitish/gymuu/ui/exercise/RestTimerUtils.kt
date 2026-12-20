package me.jitish.gymuu.ui.exercise

import android.content.Context
import android.media.AudioAttributes
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import me.jitish.gymuu.data.settings.VibrationIntensity
import me.jitish.gymuu.data.settings.VibrationPattern
import me.jitish.gymuu.data.settings.VibrationRepeatOptions

internal const val MAX_REST_SECONDS = 5999 // 99:59
private const val REPEAT_GAP_MILLIS = 300L

internal val TIME_INPUT_PATTERN = Regex("""^(\d{0,4})(?::(\d{0,2}))?$""")

/** Returns 0 for "no rest" (blank, 0, 0:00); never invents a default. */
internal fun parseRestTimeToSeconds(restValue: String): Int {
    val match = TIME_INPUT_PATTERN.matchEntire(restValue.trim()) ?: return 0
    val minutes = match.groupValues[1].toIntOrNull() ?: 0
    val seconds = match.groupValues[2].toIntOrNull() ?: 0
    return (minutes * 60 + seconds).coerceAtMost(MAX_REST_SECONDS)
}

internal fun remainingSeconds(remainingMs: Long): Int =
    ((remainingMs.coerceAtLeast(0L) + 999L) / 1_000L).toInt()

/** Recalculate from the deadline after every wakeup so a late tick never accumulates drift. */
internal fun nextTickDelay(remainingMs: Long): Long =
    if (remainingMs <= 0L) 1L else (remainingMs - 1L) % 1_000L + 1L

internal fun formatRestCountdown(totalSeconds: Int): String {
    val safe = totalSeconds.coerceAtLeast(0)
    return "${(safe / 60).toString().padStart(2, '0')}:${(safe % 60).toString().padStart(2, '0')}"
}

internal fun triggerRestCompleteVibration(
    context: Context,
    intensity: VibrationIntensity,
    pattern: VibrationPattern,
    repeatCount: Int,
    untilCancelled: Boolean = false
) {
    if (!intensity.enabled) return

    val vibrator = vibrator(context) ?: return
    if (!vibrator.hasVibrator()) return

    val timings = patternTimings(pattern, repeatCount, untilCancelled)
    val repeatIndex = if (untilCancelled) 0 else -1
    val effect = if (vibrator.hasAmplitudeControl()) {
        val amplitudes = IntArray(timings.size) { if (it % 2 == 1) intensity.amplitude else 0 }
        VibrationEffect.createWaveform(timings, amplitudes, repeatIndex)
    } else {
        VibrationEffect.createWaveform(timings, repeatIndex)
    }

    // ALARM usage is allowed from the background and is the right semantic for "rest is over".
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        vibrator.vibrate(
            effect,
            VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM)
        )
    } else {
        @Suppress("DEPRECATION")
        vibrator.vibrate(
            effect,
            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build()
        )
    }
}

internal fun cancelRestCompleteVibration(context: Context) {
    vibrator(context)?.cancel()
}

private fun vibrator(context: Context): Vibrator? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        context.getSystemService(VibratorManager::class.java)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

internal fun patternTimings(pattern: VibrationPattern, repeatCount: Int, untilCancelled: Boolean): LongArray {
    val base = when (pattern) {
        VibrationPattern.SHORT -> longArrayOf(0, 350)
        VibrationPattern.LONG -> longArrayOf(0, 1_000)
        VibrationPattern.DOUBLE -> longArrayOf(0, 250, 130, 250)
        VibrationPattern.TRIPLE -> longArrayOf(0, 260, 140, 260, 140, 360)
    }
    if (untilCancelled) return base + REPEAT_GAP_MILLIS
    val count = VibrationRepeatOptions.sanitize(repeatCount)
    if (count == 1) return base
    return LongArray(base.size * count) { index ->
        if (index > 0 && index % base.size == 0) REPEAT_GAP_MILLIS else base[index % base.size]
    }
}
