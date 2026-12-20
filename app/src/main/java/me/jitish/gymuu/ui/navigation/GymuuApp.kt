package me.jitish.gymuu.ui.navigation

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import me.jitish.gymuu.FilePicker
import me.jitish.gymuu.ui.AppViewModel
import me.jitish.gymuu.ui.exercise.SelectExerciseScreen
import me.jitish.gymuu.ui.routine.RoutineLaunchScreen
import me.jitish.gymuu.ui.routine.RoutineListScreen
import me.jitish.gymuu.ui.routine.WorkoutDayScreen
import me.jitish.gymuu.ui.settings.SettingsScreen
import me.jitish.gymuu.ui.theme.GymuuBlack

@Composable
fun GymuuApp(viewModel: AppViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val loadFailed by viewModel.loadFailed.collectAsStateWithLifecycle()
    val saveFailed by viewModel.saveFailed.collectAsStateWithLifecycle()
    val busy by viewModel.backupBusy.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val recoveryPicker = rememberLauncherForActivityResult(FilePicker) { viewModel.pendingBackup = it }

    Surface(color = GymuuBlack, modifier = Modifier.fillMaxSize()) {
        val pending = viewModel.pendingBackup
        if (busy || saveFailed || (loadFailed && pending == null)) {
            AlertDialog(
                onDismissRequest = {},
                title = { Text(when {
                    busy -> "Processing backup…"
                    loadFailed -> "Could not load workouts"
                    else -> "Could not save changes"
                }) },
                text = {
                    if (!busy) Text(
                        if (loadFailed) "Your stored data was left untouched. Check storage and app version."
                        else "Changes are still in memory. Free up storage before closing Gymuu."
                    )
                },
                confirmButton = {
                    if (!busy) TextButton(onClick = {
                        if (loadFailed) viewModel.loadWorkouts() else viewModel.flushWorkouts()
                    }) { Text("RETRY") }
                },
                dismissButton = {
                    if (loadFailed && !busy) TextButton(onClick = { recoveryPicker.launch(Unit) }) {
                        Text("RESTORE BACKUP")
                    }
                }
            )
        } else if (pending != null && (loadFailed || state.routines.isNotEmpty())) {
            AlertDialog(
                onDismissRequest = { viewModel.pendingBackup = null },
                title = { Text(if (loadFailed) "Restore from backup?" else "Import Gymuu backup?") },
                text = {
                    Text(if (loadFailed) "The backup will replace your unreadable workouts. Gymuu will keep the original data privately on this device. Only the restored workouts will be visible."
                        else "This adds routines and custom exercises to your workouts. Importing the same backup twice adds duplicate routines.")
                },
                confirmButton = {
                    TextButton(onClick = {
                        viewModel.pendingBackup = null
                        viewModel.importRoutineBackup(pending, recover = loadFailed)
                    }) { Text(if (loadFailed) "RESTORE" else "IMPORT") }
                },
                dismissButton = {
                    TextButton(onClick = { viewModel.pendingBackup = null }) { Text("CANCEL") }
                }
            )
        }
        if (state.routines.isEmpty()) {
            RoutineLaunchScreen()
            return@Surface
        }
        val start = rememberSaveable {
            val saved = viewModel.lastWorkoutRoute
            if (saved != null && state.day(saved.routineId, saved.dayId) != null) {
                Routes.workout(saved.routineId, saved.dayId)
            } else {
                val first = state.routines.first()
                first.days.firstOrNull()?.let { Routes.workout(first.id, it.id) } ?: Routes.ROUTINES
            }
        }
        LaunchedEffect(viewModel) { viewModel.loadLibrary() }
        val transitionSpec = tween<Float>(150)
        NavHost(
            navController = navController,
            startDestination = start,
            enterTransition = { fadeIn(transitionSpec) },
            exitTransition = { fadeOut(transitionSpec) },
            popEnterTransition = { fadeIn(transitionSpec) },
            popExitTransition = { fadeOut(transitionSpec) }
        ) {
            composable(Routes.ROUTINES) {
                RoutineListScreen(state = state, viewModel = viewModel, navController = navController)
            }
            composable(Routes.SETTINGS) {
                SettingsScreen(state = state, viewModel = viewModel, navController = navController)
            }
            composable(
                route = Routes.WORKOUT,
                arguments = listOf(
                    navArgument("routineId") { type = NavType.StringType },
                    navArgument("dayId") { type = NavType.StringType }
                )
            ) { entry ->
                val routineId = entry.arguments?.getString("routineId").orEmpty()
                val dayId = entry.arguments?.getString("dayId").orEmpty()
                WorkoutDayScreen(
                    state = state,
                    viewModel = viewModel,
                    navController = navController,
                    routineId = routineId,
                    dayId = dayId
                )
            }
            composable(
                route = Routes.SELECT,
                arguments = listOf(
                    navArgument("routineId") { type = NavType.StringType },
                    navArgument("dayId") { type = NavType.StringType },
                    navArgument("swapExerciseId") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    }
                )
            ) { entry ->
                SelectExerciseScreen(
                    state = state,
                    viewModel = viewModel,
                    navController = navController,
                    routineId = entry.arguments?.getString("routineId").orEmpty(),
                    dayId = entry.arguments?.getString("dayId").orEmpty(),
                    swapExerciseId = entry.arguments?.getString("swapExerciseId")
                )
            }
        }
    }
}

