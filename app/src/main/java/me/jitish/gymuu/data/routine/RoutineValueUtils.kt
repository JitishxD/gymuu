package me.jitish.gymuu.data.routine

internal fun defaultSets(count: Int, reps: String, newId: () -> String): List<WorkoutSet> {
    return List(count.coerceIn(1, 10)) { index ->
        WorkoutSet(id = newId(), setNo = index + 1, reps = reps.ifBlank { "10" })
    }
}

internal val TIME_INPUT_PATTERN = Regex("""^(\d{0,4})(?::(\d{0,2}))?$""")

internal fun normalizeRest(rest: String): String {
    val clean = rest.trim()
    return when {
        clean.isEmpty() -> "1:30"
        clean == ":" || !TIME_INPUT_PATTERN.matches(clean) -> "0:00"
        ':' in clean -> clean
        else -> "$clean:00"
    }
}
