package me.jitish.gymuu.ui.routine

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import me.jitish.gymuu.FilePicker
import me.jitish.gymuu.R
import me.jitish.gymuu.data.routine.CustomExercise
import me.jitish.gymuu.data.routine.Routine
import me.jitish.gymuu.ui.AppUiState
import me.jitish.gymuu.ui.AppViewModel
import me.jitish.gymuu.ui.components.AppIconBadge
import me.jitish.gymuu.ui.components.ConfirmDeleteDialog
import me.jitish.gymuu.ui.components.DividerLine
import me.jitish.gymuu.ui.components.GymuuFab
import me.jitish.gymuu.ui.components.NameDialog
import me.jitish.gymuu.ui.components.RoutineRow
import me.jitish.gymuu.ui.components.SectionHeading
import me.jitish.gymuu.ui.navigation.Routes
import me.jitish.gymuu.ui.theme.GymuuBlack
import me.jitish.gymuu.ui.theme.GymuuCard
import me.jitish.gymuu.ui.theme.GymuuDanger
import me.jitish.gymuu.ui.theme.GymuuMuted
import java.time.LocalDate

private sealed interface RoutineDialogState {
    data object Create : RoutineDialogState
    data class Edit(val routine: Routine) : RoutineDialogState
}

@Composable
internal fun RoutineLaunchScreen() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(GymuuBlack)
            .statusBarsPadding()
            .padding(22.dp),
        contentAlignment = Alignment.Center
    ) {
        Text("LOADING ROUTINE", color = GymuuMuted, fontSize = 12.sp, letterSpacing = 2.5.sp)
    }
}

@Composable
internal fun RoutineListScreen(state: AppUiState, viewModel: AppViewModel, navController: NavHostController) {
    var routineDialogState by remember { mutableStateOf<RoutineDialogState?>(null) }
    var routineToDelete by remember { mutableStateOf<Routine?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(BACKUP_MIME_TYPE)
    ) { uri -> uri?.let(viewModel::exportRoutineBackup) }
    val importLauncher = rememberLauncherForActivityResult(FilePicker) { uri ->
        uri?.let(viewModel::importRoutineBackup)
    }

    Scaffold(
        containerColor = GymuuBlack,
        floatingActionButton = {
            GymuuFab(onClick = { routineDialogState = RoutineDialogState.Create })
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 11.dp, bottom = 86.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    AppIconBadge()
                    Text(
                        text = stringResource(R.string.app_name),
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.8.sp
                    )
                    Spacer(Modifier.height(22.dp))
                    DividerLine()
                }
            }
            item { SectionHeading("MY ROUTINES") }
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(11.dp)
                ) {
                    Button(
                        onClick = { exportLauncher.launch("gymuu-backup-${LocalDate.now()}.gymuu") },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White,
                            contentColor = Color.Black
                        ),
                        shape = RoundedCornerShape(7.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("EXPORT", fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp)
                    }
                    Button(
                        onClick = { importLauncher.launch(Unit) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF1D1D1D),
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(7.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("IMPORT", fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp)
                    }
                }
            }
            item {
                Text(
                    text = "Export saves all routines, custom exercises and their media as a .gymuu backup file.",
                    color = GymuuMuted,
                    fontSize = 13.sp
                )
            }
            items(state.routines, key = { it.id }) { routine ->
                RoutineRow(
                    routine = routine,
                    onOpen = {
                        val firstDay = routine.days.firstOrNull()
                        if (firstDay != null) navController.navigate(Routes.workout(routine.id, firstDay.id))
                    },
                    onEdit = {
                        routineDialogState = RoutineDialogState.Edit(routine)
                    },
                    onDelete = { routineToDelete = routine }
                )
            }
        }
    }

    routineDialogState?.let { dialogState ->
        val routineToEdit = (dialogState as? RoutineDialogState.Edit)?.routine
        NameDialog(
            title = if (dialogState is RoutineDialogState.Create) "CREATE ROUTINE" else "EDIT ROUTINE",
            initialValue = routineToEdit?.name.orEmpty(),
            label = "ROUTINE NAME",
            onDismiss = { routineDialogState = null },
            onConfirm = { name ->
                routineToEdit?.let { viewModel.updateRoutineName(it.id, name) } ?: viewModel.createRoutine(name)
                routineDialogState = null
            }
        )
    }

    routineToDelete?.let { routine ->
        val exclusiveCustoms = remember(routine.id, state.routines, state.customExercises) {
            viewModel.exclusiveCustomExercises(routine.id)
        }
        if (exclusiveCustoms.isEmpty()) {
            ConfirmDeleteDialog(
                title = "DELETE ROUTINE",
                text = "Delete ${routine.name}?",
                onDismiss = { routineToDelete = null },
                onConfirm = {
                    viewModel.deleteRoutine(routine.id)
                    routineToDelete = null
                }
            )
        } else {
            DeleteRoutineWithCustomsDialog(
                routineName = routine.name,
                exclusiveCustoms = exclusiveCustoms,
                onDismiss = { routineToDelete = null },
                onDeleteRoutineOnly = {
                    viewModel.deleteRoutine(routine.id, removeExclusiveCustomExercises = false)
                    routineToDelete = null
                },
                onDeleteAll = {
                    viewModel.deleteRoutine(routine.id, removeExclusiveCustomExercises = true)
                    routineToDelete = null
                }
            )
        }
    }
}

@Composable
private fun DeleteRoutineWithCustomsDialog(
    routineName: String,
    exclusiveCustoms: List<CustomExercise>,
    onDismiss: () -> Unit,
    onDeleteRoutineOnly: () -> Unit,
    onDeleteAll: () -> Unit
) {
    val heading = if (exclusiveCustoms.size == 1) {
        "This custom exercise is only used in this routine:"
    } else {
        "These ${exclusiveCustoms.size} custom exercises are only used in this routine:"
    }
    val names = exclusiveCustoms.joinToString("\n") { "• ${it.name}" }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = GymuuCard,
        title = { Text("DELETE ROUTINE", color = Color.White) },
        text = {
            Text(
                text = "Delete $routineName?\n\n$heading\n$names\n\nRemove them too, or keep them in your custom library?",
                color = GymuuMuted,
                modifier = Modifier.verticalScroll(rememberScrollState())
            )
        },
        confirmButton = {
            TextButton(onClick = onDeleteAll) { Text("DELETE ALL", color = GymuuDanger) }
        },
        dismissButton = {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onDismiss) { Text("CANCEL", color = GymuuMuted) }
                TextButton(onClick = onDeleteRoutineOnly) { Text("ROUTINE ONLY", color = Color.White) }
            }
        }
    )
}

// DocumentsUI appends ".zip" when the suggested .gymuu name is paired with application/zip.
private const val BACKUP_MIME_TYPE = "application/vnd.gymuu.backup"
