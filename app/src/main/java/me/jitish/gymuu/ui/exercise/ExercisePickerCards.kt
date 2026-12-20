package me.jitish.gymuu.ui.exercise

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.jitish.gymuu.data.exercise.Exercise
import me.jitish.gymuu.data.routine.CustomExercise
import me.jitish.gymuu.ui.components.CompactIconButton
import me.jitish.gymuu.ui.components.toTitleCase
import me.jitish.gymuu.ui.theme.GymuuBorder
import me.jitish.gymuu.ui.theme.GymuuCard
import me.jitish.gymuu.ui.theme.GymuuDanger
import me.jitish.gymuu.ui.theme.GymuuMuted

@Composable
internal fun ExerciseListCard(exercise: Exercise, selected: Boolean, onClick: () -> Unit, onLongClick: (() -> Unit)? = null) {
    SelectableCard(selected = selected, onClick = onClick, onLongClick = onLongClick) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
            GifPreview(
                url = exercise.gifUrl,
                modifier = Modifier
                    .size(68.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(Color.White),
                showLoadingIndicator = false
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(remember(exercise.name) { exercise.name.toTitleCase() }, color = Color.White, fontSize = 18.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text("3 sets x 8-12 reps", color = GymuuMuted, fontSize = 12.sp)
            }
            SelectionIndicator(selected)
        }
    }
}

@Composable
internal fun CustomExerciseCard(exercise: CustomExercise, selected: Boolean, onClick: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit, onLongClick: (() -> Unit)? = null) {
    SelectableCard(selected = selected, onClick = onClick, onLongClick = onLongClick) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
            exercise.mediaUrl?.takeIf { it.isNotBlank() }?.let { mediaUrl ->
                ExerciseMediaPreview(
                    url = mediaUrl,
                    mimeType = exercise.mediaMimeType,
                    modifier = Modifier
                        .size(68.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(Color.White),
                    showVideoControls = false,
                    showLoadingIndicator = false
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(exercise.name, color = Color.White, fontSize = 18.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text("${exercise.sets} sets x ${exercise.reps} reps", color = GymuuMuted, fontSize = 12.sp)
                Row {
                    CompactIconButton(onClick = onEdit) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit ${exercise.name}", tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                    CompactIconButton(onClick = onDelete) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = "Delete ${exercise.name}", tint = GymuuDanger, modifier = Modifier.size(20.dp))
                    }
                }
            }
            SelectionIndicator(selected)
        }
    }
}

@Composable
private fun SelectionIndicator(selected: Boolean) {
    if (selected) {
        Box(Modifier.size(31.dp).clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.Check, contentDescription = null, tint = Color.Black, modifier = Modifier.size(22.dp))
        }
    } else {
        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = GymuuMuted, modifier = Modifier.size(31.dp))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SelectableCard(selected: Boolean, onClick: () -> Unit, onLongClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .semantics { this.selected = selected }
            .combinedClickable(onClick = onClick, onLongClick = onLongClick, onLongClickLabel = "Exercise details"),
        shape = RoundedCornerShape(7.dp),
        colors = CardDefaults.cardColors(containerColor = if (selected) Color(0xFF2B2B2B) else GymuuCard),
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) Color.White else GymuuBorder)
    ) {
        Box(modifier = Modifier.padding(14.dp)) {
            content()
        }
    }
}

