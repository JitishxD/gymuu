package me.jitish.gymuu.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.text.TextRange
import me.jitish.gymuu.data.routine.WorkoutSet
import me.jitish.gymuu.ui.components.InlineEditText
import me.jitish.gymuu.ui.exercise.RestTimeInput
import me.jitish.gymuu.ui.exercise.SetRow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class WorkoutInputTest {
    @get:Rule val compose = createComposeRule()

    @Test fun setEditsKeepTheCursorAndDoNotEchoModelChanges() {
        var row by mutableStateOf(WorkoutSet("a", 1, "18"))
        val edits = mutableListOf<Pair<String, String>>()
        compose.setContent {
            val set = row
            key(set.id) {
                SetRow(set, stacked = false, onCompleted = {}, onReps = {
                    edits += set.id to it
                    row = set.copy(reps = it)
                }, onWeight = {}, onRemove = {}, completionBlocked = false, onBlockedCompletedClick = {})
            }
        }
        val reps = compose.onNodeWithContentDescription("REPS")
        reps.performTextInputSelection(TextRange(1))
        reps.performTextInput("0")
        reps.performTextInput("2")
        compose.runOnIdle { assertEquals("1028", row.reps) }
        compose.onNodeWithContentDescription("WEIGHT").performTextInputSelection(TextRange.Zero)
        compose.runOnIdle { row = row.copy(reps = "7") }
        reps.assertTextContains("7")
        compose.runOnIdle { row = WorkoutSet("b", 1, "12") }
        reps.assertTextContains("12")
        reps.performTextReplacement("9")
        compose.runOnIdle { assertEquals(listOf("a" to "108", "a" to "1028", "b" to "9"), edits) }
    }

    @Test fun invalidRestInputIsRejectedBeforeItCanAppearOrSave() {
        var rest by mutableStateOf("1:00")
        compose.setContent {
            InlineEditText(rest, { rest = it }, Modifier, label = "Rest", inputTransformation = RestTimeInput)
        }
        val field = compose.onNodeWithContentDescription("Rest")
        field.performTextReplacement("2:30")
        field.performTextInput("x")
        field.assertTextContains("2:30")
        compose.runOnIdle { assertEquals("2:30", rest) }
    }
}
