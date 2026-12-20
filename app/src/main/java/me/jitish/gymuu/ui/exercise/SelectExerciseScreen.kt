package me.jitish.gymuu.ui.exercise

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import kotlinx.coroutines.flow.drop
import me.jitish.gymuu.data.exercise.Exercise
import me.jitish.gymuu.data.routine.CustomExercise
import me.jitish.gymuu.data.routine.ExerciseSource
import me.jitish.gymuu.ui.AppUiState
import me.jitish.gymuu.ui.AppViewModel
import me.jitish.gymuu.ui.ExerciseCategory
import me.jitish.gymuu.ui.components.CategoryChip
import me.jitish.gymuu.ui.components.CreateExerciseDialog
import me.jitish.gymuu.ui.components.EmptyState
import me.jitish.gymuu.ui.components.GymuuFab
import me.jitish.gymuu.ui.components.SearchBox
import me.jitish.gymuu.ui.components.SectionHeading
import me.jitish.gymuu.ui.components.TopTitleBar
import me.jitish.gymuu.ui.navigation.Routes
import me.jitish.gymuu.ui.pickerSelection
import me.jitish.gymuu.ui.theme.GymuuBlack

@Composable
internal fun SelectExerciseScreen(
    state: AppUiState,
    viewModel: AppViewModel,
    navController: NavHostController,
    routineId: String,
    dayId: String,
    swapExerciseId: String?
) {
    var creating by rememberSaveable { mutableStateOf(false) }
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    var infoExercise by remember { mutableStateOf<Exercise?>(null) }
    var customInfoExercise by remember { mutableStateOf<CustomExercise?>(null) }
    val listState = rememberLazyListState()

    val goBack: () -> Unit = {
        if (!navController.popBackStack()) {
            navController.navigate(Routes.workout(routineId, dayId)) { launchSingleTop = true }
        }
    }
    BackHandler(onBack = goBack)

    val targetDay = state.day(routineId, dayId)
    val selection = remember(targetDay?.exercises, swapExerciseId) {
        targetDay?.pickerSelection(swapExerciseId)
    }
    if (selection == null) {
        Scaffold(containerColor = GymuuBlack) { padding ->
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                TopTitleBar(title = "SELECT EXERCISE", onBack = goBack)
                EmptyState(if (targetDay == null) "Workout day not found" else "Exercise not found")
            }
        }
        return
    }

    val selectedCategory by viewModel.selectedCategory.collectAsStateWithLifecycle()
    val picker by viewModel.pickerState.collectAsStateWithLifecycle()

    fun toggle(selectedId: String?, add: () -> Unit, swap: (String) -> Unit) {
        when {
            swapExerciseId != null -> swap(swapExerciseId)
            selectedId != null -> viewModel.removeExercise(routineId, dayId, selectedId)
            else -> add()
        }
    }

    val currentCategory by rememberUpdatedState(selectedCategory)
    LaunchedEffect(listState) {
        snapshotFlow { viewModel.searchQuery.text.toString() to currentCategory }
            .drop(1)
            .collect { if (listState.canScrollBackward) listState.scrollToItem(0) }
    }

    Scaffold(
        containerColor = GymuuBlack,
        floatingActionButton = {
            if (swapExerciseId == null) GymuuFab(onClick = { creating = true })
        }
    ) { padding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding(),
            contentPadding = PaddingValues(
                start = 14.dp,
                end = 14.dp,
                top = 16.dp,
                bottom = 101.dp
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item(key = "title", contentType = "title") {
                TopTitleBar(
                    title = if (swapExerciseId != null) "SWAP EXERCISE" else "SELECT EXERCISE",
                    onBack = goBack
                )
            }
            item(key = "search", contentType = "search") {
                SearchBox(viewModel.searchQuery)
            }
            item(key = "chips", contentType = "chips") {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                    verticalArrangement = Arrangement.spacedBy(11.dp)
                ) {
                    ExerciseCategory.filters.forEach { c ->
                        CategoryChip(
                            label = c.label,
                            selected = selectedCategory == c,
                            onClick = { viewModel.onCategorySelected(c) })
                    }
                }
            }

            if (picker.customs.isNotEmpty()) {
                item(key = "h_custom", contentType = "heading") { SectionHeading("CUSTOM") }
                items(picker.customs, key = { "c_${it.id}" }, contentType = { "custom" }) { custom ->
                    val selectedId = selection[ExerciseSource.CUSTOM to custom.id]
                    CustomExerciseCard(
                        exercise = custom,
                        selected = selectedId != null,
                        onClick = {
                            toggle(
                                selectedId,
                                add = { viewModel.addCustomExercise(routineId, dayId, custom) },
                                swap = {
                                    viewModel.swapWithCustomExercise(
                                        routineId,
                                        dayId,
                                        it,
                                        custom
                                    )
                                })
                        },
                        onEdit = { editingId = custom.id },
                        onDelete = { viewModel.deleteCustomExercise(custom.id) },
                        onLongClick = { customInfoExercise = custom }
                    )
                }
            }

            picker.sections.forEach { (category, exercises) ->
                item(key = "h_${category.name}", contentType = "heading") { SectionHeading(category.label) }
                items(exercises, key = { "b_${it.exerciseId}" }, contentType = { "built_in" }) { exercise ->
                    val selectedId = selection[ExerciseSource.BUILT_IN to exercise.exerciseId]
                    ExerciseListCard(
                        exercise = exercise,
                        selected = selectedId != null,
                        onClick = {
                            toggle(
                                selectedId,
                                add = { viewModel.addBuiltInExercise(routineId, dayId, exercise) },
                                swap = {
                                    viewModel.swapWithBuiltInExercise(
                                        routineId,
                                        dayId,
                                        it,
                                        exercise
                                    )
                                })
                        },
                        onLongClick = { infoExercise = exercise }
                    )
                }
            }

            if (!picker.loading && picker.customs.isEmpty() && picker.sections.isEmpty()) {
                item(key = "empty", contentType = "empty") { EmptyState("No exercises match your search") }
            }
        }
    }

    val editing = editingId?.let { id -> state.customExercises.firstOrNull { it.id == id } }
    if (creating || editing != null) {
        fun dismissEditor() {
            creating = false
            editingId = null
        }
        CreateExerciseDialog(
            initial = editing,
            onDismiss = ::dismissEditor,
            onConfirm = { draft ->
                viewModel.upsertCustomExercise(draft)
                dismissEditor()
            }
        )
    }
    infoExercise?.let { ExerciseInfoDialog(exercise = it, onDismiss = { infoExercise = null }) }
    customInfoExercise?.let {
        CustomExerciseInfoDialog(
            exercise = it,
            onDismiss = { customInfoExercise = null })
    }
}
