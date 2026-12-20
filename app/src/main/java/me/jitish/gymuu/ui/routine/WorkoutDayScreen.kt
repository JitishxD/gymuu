package me.jitish.gymuu.ui.routine

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import kotlinx.coroutines.launch
import me.jitish.gymuu.data.exercise.Exercise
import me.jitish.gymuu.data.routine.ExerciseSource
import me.jitish.gymuu.data.routine.RoutineExercise
import me.jitish.gymuu.data.routine.RoutineExercisePastePosition
import me.jitish.gymuu.data.routine.WorkoutDay
import me.jitish.gymuu.ui.AppUiState
import me.jitish.gymuu.ui.AppViewModel
import me.jitish.gymuu.ui.components.AppNavigationDrawer
import me.jitish.gymuu.ui.components.ConfirmDeleteDialog
import me.jitish.gymuu.ui.components.EmptyState
import me.jitish.gymuu.ui.components.GymuuFab
import me.jitish.gymuu.ui.components.NameDialog
import me.jitish.gymuu.ui.components.WorkoutHeader
import me.jitish.gymuu.ui.exercise.ExerciseInfoDialog
import me.jitish.gymuu.ui.exercise.RoutineExerciseCard
import me.jitish.gymuu.ui.exercise.RoutineExerciseInfoDialog
import me.jitish.gymuu.ui.exercise.formatRestCountdown
import me.jitish.gymuu.ui.navigation.Routes
import me.jitish.gymuu.ui.theme.GymuuBlack

@Composable
internal fun WorkoutDayScreen(
    state: AppUiState,
    viewModel: AppViewModel,
    navController: NavHostController,
    routineId: String,
    dayId: String
) {
    val context = LocalContext.current
    val timers = viewModel.workoutTimers.collectAsStateWithLifecycle()
    val restCompletionLocked by remember(timers) { derivedStateOf { timers.value.isNotEmpty() } }
    val routine = state.routine(routineId)
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    var dayToRename by remember { mutableStateOf<WorkoutDay?>(null) }
    var dayToDelete by remember { mutableStateOf<WorkoutDay?>(null) }
    var confirmBulkDelete by remember { mutableStateOf(false) }
    var confirmDiscardCut by remember { mutableStateOf(false) }
    var selectedInfoExercise by remember { mutableStateOf<Exercise?>(null) }
    var selectedRoutineExerciseInfo by remember { mutableStateOf<RoutineExercise?>(null) }
    var pendingDayId by remember { mutableStateOf<String?>(null) }
    var selectedExerciseIds by rememberSaveable(routineId, dayId) { mutableStateOf(emptyList<String>()) }
    var bulkSelectionDayId by rememberSaveable(routineId, dayId) { mutableStateOf<String?>(null) }
    var pasteAnchor by remember { mutableStateOf<PasteAnchor?>(null) }
    val days = routine?.days.orEmpty()
    val routeDayIndex = days.indexOfFirst { it.id == dayId }.takeIf { it >= 0 } ?: 0
    val pagerState = rememberPagerState(initialPage = routeDayIndex, pageCount = { days.size })
    val activeDay = days.getOrNull(pagerState.currentPage.coerceIn(0, (days.size - 1).coerceAtLeast(0)))
    val bulkSelectionActive = activeDay != null && bulkSelectionDayId == activeDay.id
    val copiedExercisesCount = state.copiedExerciseCount
    val bulkToolbarVisible = bulkSelectionActive || copiedExercisesCount > 0
    val selectedExerciseIdSet = remember(selectedExerciseIds) { selectedExerciseIds.toSet() }
    val selectedExercises = remember(activeDay, selectedExerciseIdSet) {
        selectedRoutineExercises(activeDay, selectedExerciseIdSet)
    }

    fun closeBulkSelection() {
        selectedExerciseIds = emptyList()
        bulkSelectionDayId = null
        confirmBulkDelete = false
    }

    fun cancelBulkActions() {
        closeBulkSelection()
        pasteAnchor = null
        if (viewModel.hasDeletedCutSource()) {
            confirmDiscardCut = true
            return
        }
        viewModel.clearCopiedExercises()
        if (state.cutPending) {
            Toast.makeText(context, "Cut cancelled.", Toast.LENGTH_SHORT).show()
        }
    }

    fun enterBulkSelection(day: WorkoutDay, exerciseId: String) {
        bulkSelectionDayId = day.id
        selectedExerciseIds = listOf(exerciseId)
    }

    fun updateExerciseSelection(exerciseId: String, selected: Boolean) {
        selectedExerciseIds = updatedExerciseSelection(selectedExerciseIds, exerciseId, selected)
    }

    fun showRestTimeRemainingToast() {
        val activeTimer = timers.value.values.firstOrNull() ?: return
        val remainingTime = formatRestCountdown(activeTimer.remainingSeconds)
        Toast.makeText(context, "Rest time left: $remainingTime", Toast.LENGTH_SHORT).show()
    }

    fun copySelectedExercises() {
        if (selectedExercises.isEmpty()) return
        viewModel.copyExercises(selectedExercises)
        Toast.makeText(context, "Copied ${selectedExercises.size} exercises.", Toast.LENGTH_SHORT).show()
        closeBulkSelection()
    }

    fun cutSelectedExercises() {
        val targetDay = activeDay ?: return
        if (selectedExercises.isEmpty()) return
        viewModel.cutExercises(routineId, targetDay.id, selectedExercises)
        Toast.makeText(context, "Cut ${selectedExercises.size} exercises.", Toast.LENGTH_SHORT).show()
        closeBulkSelection()
    }

    fun pasteCopiedExercises(anchor: PasteAnchor? = null, position: RoutineExercisePastePosition = RoutineExercisePastePosition.END) {
        val targetRoutineId = anchor?.routineId ?: routine?.id ?: return
        val targetDayId = anchor?.dayId ?: activeDay?.id ?: return
        val pastedCount = viewModel.pasteCopiedExercises(
            routineId = targetRoutineId,
            dayId = targetDayId,
            anchorExerciseId = anchor?.exerciseId,
            position = position
        )
        pasteAnchor = null
        if (pastedCount > 0) {
            Toast.makeText(context, "Pasted $pastedCount exercises.", Toast.LENGTH_SHORT).show()
            closeBulkSelection()
        } else {
            Toast.makeText(context, "Couldn't paste. Choose a different location.", Toast.LENGTH_SHORT).show()
        }
    }

    fun deleteSelectedExercises() {
        val targetRoutine = routine ?: return
        val targetDay = activeDay ?: return
        val selectedIds = selectedExercises.mapTo(HashSet()) { it.id }
        if (selectedIds.isEmpty()) return

        viewModel.removeExercises(targetRoutine.id, targetDay.id, selectedIds)
        Toast.makeText(context, "Deleted ${selectedIds.size} exercises.", Toast.LENGTH_SHORT).show()
        closeBulkSelection()
    }

    fun requestAnchoredPaste(day: WorkoutDay, exercise: RoutineExercise) {
        if (copiedExercisesCount == 0) return
        pasteAnchor = PasteAnchor(
            routineId = routine?.id ?: return,
            dayId = day.id,
            exerciseId = exercise.id,
            exerciseName = exercise.name
        )
    }

    fun dismissPastePlacement() {
        if (state.cutPending) {
            cancelBulkActions()
        } else {
            pasteAnchor = null
        }
    }

    BackHandler(
        enabled = bulkToolbarVisible &&
            drawerState.currentValue == DrawerValue.Closed &&
            pasteAnchor == null &&
            dayToRename == null &&
            selectedInfoExercise == null &&
            selectedRoutineExerciseInfo == null
    ) {
        cancelBulkActions()
    }

    LaunchedEffect(routine?.id) {
        if (routine == null && navController.currentDestination?.route == Routes.WORKOUT) {
            navController.navigate(Routes.ROUTINES) {
                popUpTo(Routes.WORKOUT) { inclusive = true }
                launchSingleTop = true
            }
        }
    }

    LaunchedEffect(days.size, pendingDayId) {
        val targetId = pendingDayId ?: return@LaunchedEffect
        val targetIndex = days.indexOfFirst { it.id == targetId }
        if (targetIndex >= 0) {
            pagerState.animateScrollToPage(targetIndex)
            pendingDayId = null
        }
    }

    LaunchedEffect(days.size) {
        if (days.isNotEmpty() && pagerState.currentPage > days.lastIndex) {
            pagerState.scrollToPage(days.lastIndex)
        }
    }

    LaunchedEffect(activeDay?.id) {
        if (bulkSelectionDayId != activeDay?.id) closeBulkSelection()
    }

    val settledDay = days.getOrNull(pagerState.settledPage)
    LaunchedEffect(routine?.id, settledDay?.id) {
        val activeRoutine = routine ?: return@LaunchedEffect
        val day = settledDay ?: return@LaunchedEffect
        viewModel.rememberLastWorkout(activeRoutine.id, day.id)
    }

    fun navigateFromDrawer(navigate: () -> Unit) {
        scope.launch {
            drawerState.close()
            navigate()
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            AppNavigationDrawer(
                routines = state.routines,
                onManageRoutines = {
                    navigateFromDrawer {
                        navController.navigate(Routes.ROUTINES) {
                            launchSingleTop = true
                        }
                    }
                },
                onSettingsClick = {
                    navigateFromDrawer {
                        navController.navigate(Routes.SETTINGS) {
                            launchSingleTop = true
                        }
                    }
                },
                onRoutineClick = { selected ->
                    navigateFromDrawer {
                        selected.days.firstOrNull()?.let { firstDay ->
                            if (selected.id != routineId || activeDay?.id != firstDay.id) {
                                navController.navigate(Routes.workout(selected.id, firstDay.id)) {
                                    launchSingleTop = true
                                }
                            }
                        }
                    }
                }
            )
        }
    ) {
        Scaffold(
            containerColor = GymuuBlack,
            floatingActionButton = {
                if (routine != null && activeDay != null) {
                    GymuuFab(onClick = { navController.navigate(Routes.select(routine.id, activeDay.id)) })
                }
            }
        ) { padding ->
            if (routine == null || days.isEmpty() || activeDay == null) {
                EmptyState("Routine not found")
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .consumeWindowInsets(padding)
                        .imePadding()
                ) {
                    WorkoutHeader(
                        routineTitle = routine.name,
                        title = activeDay.name,
                        onMenu = { scope.launch { drawerState.open() } },
                        onRename = { dayToRename = activeDay },
                        onAddDay = {
                            viewModel.addDay(routine.id)?.let { newDay ->
                                pendingDayId = newDay.id
                            }
                        },
                        onRemoveDay = { dayToDelete = activeDay },
                        onPrevious = {
                            scope.launch {
                                val previous = (pagerState.currentPage - 1).coerceAtLeast(0)
                                pagerState.animateScrollToPage(previous)
                            }
                        },
                        onNext = {
                            scope.launch {
                                val next = (pagerState.currentPage + 1).coerceAtMost(days.lastIndex)
                                pagerState.animateScrollToPage(next)
                            }
                        },
                        modifier = Modifier.padding(start = 6.dp, end = 6.dp, top = 4.dp)
                    )

                    if (bulkToolbarVisible) {
                        WorkoutBulkActionBar(
                            selectionMode = bulkSelectionActive,
                            selectedCount = selectedExercises.size,
                            exerciseCount = activeDay.exercises.size,
                            copiedCount = copiedExercisesCount,
                            cutPending = state.cutPending,
                            onSelectAll = {
                                selectedExerciseIds = selectAllOrClearExerciseIds(activeDay, selectedExercises.size)
                            },
                            onCopy = ::copySelectedExercises,
                            onCut = ::cutSelectedExercises,
                            onPaste = { pasteCopiedExercises() },
                            onDelete = { confirmBulkDelete = true },
                            onClear = ::cancelBulkActions,
                            modifier = Modifier.padding(start = 13.dp, end = 13.dp, top = 13.dp)
                        )
                    }

                    val direction = LocalLayoutDirection.current
                    val width = LocalWindowInfo.current.containerDpSize.width -
                        padding.calculateLeftPadding(direction) - padding.calculateRightPadding(direction)
                    // Allow for list/card padding (24+18), two 48dp controls, gaps/dividers (20), slack (12), and scaled labels.
                    val stackedSets = width < 170.dp + with(LocalDensity.current) { 12.sp.toDp() * 12 }
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        beyondViewportPageCount = 0,
                        key = { days[it].id }
                    ) { page ->
                        val day = days[page]
                        val exercises = day.exercises
                        val pageActive = page == pagerState.currentPage
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 14.dp, bottom = 97.dp),
                            verticalArrangement = Arrangement.spacedBy(18.dp)
                        ) {
                            if (exercises.isEmpty()) {
                                item(contentType = "empty") { EmptyState("Add exercises to build this workout") }
                            } else {
                                itemsIndexed(
                                    exercises,
                                    key = { _, item -> item.id },
                                    contentType = { _, _ -> "exercise" }
                                ) { index, exercise ->
                                    val restTimer by remember(timers, exercise.id) {
                                        derivedStateOf { timers.value[exercise.id] }
                                    }
                                    RoutineExerciseCard(
                                        stackedSets = stackedSets,
                                        index = index + 1,
                                        routineId = routine.id,
                                        dayId = day.id,
                                        exercise = exercise,
                                        viewModel = viewModel,
                                        selectionMode = bulkSelectionDayId == day.id,
                                        selected = exercise.id in selectedExerciseIdSet,
                                        onSelectedChange = { selected ->
                                            updateExerciseSelection(exercise.id, selected)
                                        },
                                        showActions = !bulkToolbarVisible,
                                        onClick = {
                                            requestAnchoredPaste(day, exercise)
                                        },
                                        onLongClick = {
                                            if (copiedExercisesCount > 0) {
                                                requestAnchoredPaste(day, exercise)
                                            } else {
                                                enterBulkSelection(day, exercise.id)
                                            }
                                        },
                                        onInfoClick = {
                                            val info = if (exercise.source == ExerciseSource.BUILT_IN) {
                                                exercise.exerciseId?.let(viewModel::builtInExercise)
                                            } else null
                                            if (info != null) {
                                                selectedInfoExercise = info
                                            } else {
                                                selectedRoutineExerciseInfo = exercise
                                            }
                                        },
                                        onSwap = {
                                            navController.navigate(Routes.select(routine.id, day.id, exercise.id))
                                        },
                                        canMoveUp = index > 0,
                                        canMoveDown = index < exercises.lastIndex,
                                        onMoveUp = { viewModel.moveExercise(routine.id, day.id, exercise.id, -1) },
                                        onMoveDown = { viewModel.moveExercise(routine.id, day.id, exercise.id, 1) },
                                        restTimer = restTimer,
                                        restCompletionLocked = restCompletionLocked,
                                        onRestCompletionBlocked = ::showRestTimeRemainingToast,
                                        mediaActive = pageActive
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    dayToDelete?.let { day ->
        ConfirmDeleteDialog(
            title = "DELETE DAY",
            text = "Delete ${day.name} and all its exercises?",
            onDismiss = { dayToDelete = null },
            onConfirm = {
                viewModel.removeDay(routineId, day.id)
                dayToDelete = null
            }
        )
    }

    if (confirmDiscardCut && state.cutPending) {
        ConfirmDeleteDialog(
            title = "DELETE CUT EXERCISES",
            text = "The original workout day was deleted. Delete the cut exercises from the clipboard too?",
            onDismiss = { confirmDiscardCut = false },
            onConfirm = {
                viewModel.clearCopiedExercises()
                confirmDiscardCut = false
            }
        )
    }

    if (confirmBulkDelete && bulkSelectionActive) {
        ConfirmDeleteDialog(
            title = "DELETE EXERCISES",
            text = "Delete ${selectedExercises.size} selected exercises and their sets?",
            onDismiss = { confirmBulkDelete = false },
            onConfirm = ::deleteSelectedExercises
        )
    }

    dayToRename?.let { day ->
        NameDialog(
            title = "RENAME DAY",
            initialValue = day.name,
            label = "DAY NAME",
            onDismiss = { dayToRename = null },
            onConfirm = { name ->
                viewModel.updateDayName(routineId, day.id, name)
                dayToRename = null
            }
        )
    }

    selectedInfoExercise?.let { exercise ->
        ExerciseInfoDialog(
            exercise = exercise,
            onDismiss = { selectedInfoExercise = null }
        )
    }

    selectedRoutineExerciseInfo?.let { exercise ->
        RoutineExerciseInfoDialog(
            exercise = exercise,
            onDismiss = { selectedRoutineExerciseInfo = null }
        )
    }

    pasteAnchor?.let { anchor ->
        PastePlacementDialog(
            anchor = anchor,
            copiedCount = copiedExercisesCount,
            onDismiss = ::dismissPastePlacement,
            onPasteBefore = { pasteCopiedExercises(anchor, RoutineExercisePastePosition.BEFORE) },
            onPasteAfter = { pasteCopiedExercises(anchor, RoutineExercisePastePosition.AFTER) }
        )
    }
}
