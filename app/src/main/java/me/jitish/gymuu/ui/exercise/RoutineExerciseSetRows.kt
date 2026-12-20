package me.jitish.gymuu.ui.exercise

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.jitish.gymuu.data.routine.WorkoutSet
import me.jitish.gymuu.ui.components.CompactIconButton
import me.jitish.gymuu.ui.components.InlineEditText
import me.jitish.gymuu.ui.components.VerticalRule
import me.jitish.gymuu.ui.theme.GymuuDanger
import me.jitish.gymuu.ui.theme.GymuuMuted

@Composable
internal fun SetRow(
    set: WorkoutSet,
    stacked: Boolean,
    onCompleted: (Boolean) -> Unit,
    onReps: (String) -> Unit,
    onWeight: (String) -> Unit,
    onRemove: () -> Unit,
    completionBlocked: Boolean,
    onBlockedCompletedClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Checkbox(
            checked = set.completed,
            onCheckedChange = { completed ->
                if (completionBlocked) onBlockedCompletedClick() else onCompleted(completed)
            },
            modifier = Modifier.semantics { contentDescription = "Set ${set.setNo} completed" },
            colors = CheckboxDefaults.colors(checkedColor = Color.White, uncheckedColor = GymuuMuted, checkmarkColor = Color.Black)
        )
        if (stacked) {
            Text("SET ${set.setNo}", color = Color.White, modifier = Modifier.weight(1f))
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                Text("SET NO.", color = GymuuMuted, fontSize = 11.sp, lineHeight = 20.sp, letterSpacing = 0.5.sp)
                Text(set.setNo.toString(), color = Color.White, fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold)
            }
            VerticalRule()
            SetValues(set, onReps, onWeight)
        }
        CompactIconButton(onClick = onRemove) {
            Icon(Icons.Default.RemoveCircleOutline, contentDescription = "Remove set ${set.setNo}", tint = GymuuDanger, modifier = Modifier.size(20.dp))
        }
    }
    if (stacked) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            SetValues(set, onReps, onWeight)
        }
    }
}

@Composable
private fun RowScope.SetValues(set: WorkoutSet, onReps: (String) -> Unit, onWeight: (String) -> Unit) {
    InlineEditText(set.reps, onReps, Modifier.weight(1f), label = "REPS")
    VerticalRule()
    InlineEditText(set.weight, onWeight, Modifier.weight(1f), label = "WEIGHT", placeholder = "-")
}
