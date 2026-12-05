package ru.projectworkout.kinetimer.ui

import ru.projectworkout.kinetimer.domain.model.AppSettings
import ru.projectworkout.kinetimer.domain.model.AppDestination
import ru.projectworkout.kinetimer.domain.model.Exercise
import ru.projectworkout.kinetimer.domain.model.UpdateState
import ru.projectworkout.kinetimer.domain.model.WorkoutBlock
import ru.projectworkout.kinetimer.data.ImportChoices
import ru.projectworkout.kinetimer.data.ImportConflictChoice
import ru.projectworkout.kinetimer.data.ImportPreview
import ru.projectworkout.kinetimer.data.LibraryRecordType

sealed interface AppNavigationAction {
    data object OpenLibrary : AppNavigationAction
    data object OpenSettings : AppNavigationAction
    data object OpenImportExport : AppNavigationAction
    data object CloseImportExport : AppNavigationAction
    data class OpenExerciseEditor(val exerciseId: String?) : AppNavigationAction
    data class OpenBlockPreview(val blockId: String) : AppNavigationAction
    data class OpenBlockEditor(val blockId: String?) : AppNavigationAction
    data object CloseBlockEditor : AppNavigationAction
    data object GoHome : AppNavigationAction
    data class StartWorkout(val workoutActive: Boolean) : AppNavigationAction
    data object FinishWorkout : AppNavigationAction
}

object AppNavigationReducer {
    fun reduce(
        state: AppNavigationState,
        action: AppNavigationAction,
    ): AppNavigationState =
        when (action) {
            AppNavigationAction.OpenLibrary ->
                AppNavigationState(destination = AppDestination.ExerciseLibrary)
            AppNavigationAction.OpenSettings ->
                AppNavigationState(destination = AppDestination.Settings)
            AppNavigationAction.OpenImportExport ->
                state.copy(
                    destination = AppDestination.ImportExport,
                    importExportReturnDestination = state.destination,
                )
            AppNavigationAction.CloseImportExport ->
                AppNavigationState(
                    destination = state.importExportReturnDestination,
                    workoutActive = state.workoutActive,
                )
            is AppNavigationAction.OpenExerciseEditor ->
                AppNavigationState(
                    destination = AppDestination.ExerciseEditor(action.exerciseId),
                )
            is AppNavigationAction.OpenBlockPreview ->
                AppNavigationState(
                    destination = AppDestination.BlockPreview(action.blockId),
                )
            is AppNavigationAction.OpenBlockEditor ->
                state.copy(
                    destination = AppDestination.BlockEditor(action.blockId),
                    blockEditorReturnDestination = state.destination,
                )
            AppNavigationAction.CloseBlockEditor ->
                AppNavigationState(
                    destination = state.blockEditorReturnDestination,
                )
            AppNavigationAction.GoHome ->
                AppNavigationState(destination = AppDestination.Home)
            is AppNavigationAction.StartWorkout ->
                if (action.workoutActive) {
                    AppNavigationState(
                        destination = AppDestination.Workout,
                        workoutActive = true,
                    )
                } else {
                    state
                }
            AppNavigationAction.FinishWorkout ->
                AppNavigationState(destination = AppDestination.Home)
        }
}


sealed interface ImportExportUiAction {
    data class SelectionChanged(val type: LibraryRecordType, val id: String, val selected: Boolean) : ImportExportUiAction
    data class PreviewReady(val preview: ImportPreview) : ImportExportUiAction
    data class ExportReady(val request: ExportRequest) : ImportExportUiAction
    data object ExportRequestHandled : ImportExportUiAction
    data class ChoiceChanged(
        val type: LibraryRecordType,
        val importedId: String,
        val choice: ImportConflictChoice,
        val applyToRemaining: Boolean = false,
    ) : ImportExportUiAction
    data class ErrorShown(val message: Int) : ImportExportUiAction
    data object ImportFinished : ImportExportUiAction
    data object Cancelled : ImportExportUiAction
}

object ImportExportUiReducer {
    fun reduce(
        state: ImportExportUiState,
        action: ImportExportUiAction,
    ): ImportExportUiState =
        when (action) {
            is ImportExportUiAction.SelectionChanged ->
                when (action.type) {
                    LibraryRecordType.Exercise ->
                        state.copy(
                            selectedExerciseIds =
                                if (action.selected) state.selectedExerciseIds + action.id
                                else state.selectedExerciseIds - action.id,
                        )
                    LibraryRecordType.Block ->
                        state.copy(
                            selectedBlockIds =
                                if (action.selected) state.selectedBlockIds + action.id
                                else state.selectedBlockIds - action.id,
                        )
                }
            is ImportExportUiAction.PreviewReady ->
                state.copy(
                    preview = action.preview,
                    choices = ImportChoices(),
                    importSummary = null,
                    errorMessage = null,
                )
            is ImportExportUiAction.ExportReady ->
                state.copy(exportRequest = action.request, importSummary = null, errorMessage = null)
            ImportExportUiAction.ExportRequestHandled ->
                state.copy(exportRequest = null)
            is ImportExportUiAction.ChoiceChanged -> {
                val target = when (action.type) {
                    LibraryRecordType.Exercise -> state.choices.exercises
                    LibraryRecordType.Block -> state.choices.blocks
                }.toMutableMap()
                val conflicts = state.preview?.conflicts.orEmpty().filter { it.type == action.type }
                val selectedIndex = conflicts.indexOfFirst { it.importedId == action.importedId }
                conflicts.forEachIndexed { index, conflict ->
                    if (selectedIndex >= 0 &&
                        (index == selectedIndex || (action.applyToRemaining && index > selectedIndex))
                    ) {
                        if (action.choice is ImportConflictChoice.Replace &&
                            conflict.candidates.none { it.id == action.choice.candidateId }
                        ) {
                            return@forEachIndexed
                        }
                        target[conflict.importedId] = action.choice
                    }
                }
                val choices =
                    when (action.type) {
                        LibraryRecordType.Exercise -> state.choices.copy(exercises = target)
                        LibraryRecordType.Block -> state.choices.copy(blocks = target)
                    }
                state.copy(choices = choices)
            }
            is ImportExportUiAction.ErrorShown -> state.copy(errorMessage = action.message)
            ImportExportUiAction.ImportFinished,
            ImportExportUiAction.Cancelled,
            -> state.copy(
                preview = null,
                choices = ImportChoices(),
                exportRequest = null,
                importSummary = null,
                errorMessage = null,
            )
        }
}

sealed interface LibraryUiAction {
    data class Loaded(
        val exercises: List<Exercise>,
        val blocks: List<WorkoutBlock>,
    ) : LibraryUiAction

    data class MessageShown(val message: Int) : LibraryUiAction

    data object ClearMessage : LibraryUiAction
}

object LibraryUiReducer {
    fun reduce(
        state: LibraryUiState,
        action: LibraryUiAction,
    ): LibraryUiState =
        when (action) {
            is LibraryUiAction.Loaded ->
                state.copy(
                    exercises = action.exercises,
                    blocks = action.blocks,
                )

            is LibraryUiAction.MessageShown -> state.copy(message = action.message)
            LibraryUiAction.ClearMessage -> state.copy(message = null)
        }
}

sealed interface SettingsUiAction {
    data class SettingsChanged(val settings: AppSettings) : SettingsUiAction

    data class UpdateStateChanged(val updateState: UpdateState) : SettingsUiAction
}

object SettingsUiReducer {
    fun reduce(
        state: SettingsUiState,
        action: SettingsUiAction,
    ): SettingsUiState =
        when (action) {
            is SettingsUiAction.SettingsChanged -> state.copy(settings = action.settings)
            is SettingsUiAction.UpdateStateChanged -> state.copy(updateState = action.updateState)
        }
}

sealed interface ExerciseEditorUiAction {
    data class Initialized(
        val exerciseId: String?,
        val exercise: Exercise?,
        val defaultPhaseTitle: String,
    ) : ExerciseEditorUiAction

    data class NameChanged(val value: String) : ExerciseEditorUiAction
    data class TechniqueChanged(val value: String) : ExerciseEditorUiAction
    data class SetsChanged(val value: String) : ExerciseEditorUiAction
    data class RepetitionsChanged(val value: String) : ExerciseEditorUiAction
    data class PhaseTitleChanged(val index: Int, val value: String) : ExerciseEditorUiAction
    data class PhaseSecondsChanged(val index: Int, val value: String) : ExerciseEditorUiAction
    data class PhaseRemoved(val index: Int) : ExerciseEditorUiAction
    data class PhaseAdded(val defaultSeconds: String = "2") : ExerciseEditorUiAction
    data class ValidationChanged(val message: Int?) : ExerciseEditorUiAction
    data object Cleared : ExerciseEditorUiAction
}

object ExerciseEditorUiReducer {
    fun reduce(
        state: ExerciseEditorUiState,
        action: ExerciseEditorUiAction,
    ): ExerciseEditorUiState =
        when (action) {
            is ExerciseEditorUiAction.Initialized ->
                ExerciseEditorUiState(
                    exerciseId = action.exerciseId,
                    name = action.exercise?.name.orEmpty(),
                    technique = action.exercise?.technique?.joinToString("\n").orEmpty(),
                    sets = action.exercise?.sets?.toString() ?: "3",
                    repetitions = action.exercise?.repetitions?.toString() ?: "12",
                    phases =
                        action.exercise?.phases?.map {
                            ExercisePhaseDraft(it.title, it.durationSeconds.toString())
                        }?.ifEmpty {
                            listOf(ExercisePhaseDraft(action.defaultPhaseTitle, "3"))
                        } ?: listOf(ExercisePhaseDraft(action.defaultPhaseTitle, "3")),
                )

            is ExerciseEditorUiAction.NameChanged -> state.copy(name = action.value, validationMessage = null)
            is ExerciseEditorUiAction.TechniqueChanged -> state.copy(technique = action.value, validationMessage = null)
            is ExerciseEditorUiAction.SetsChanged ->
                state.copy(sets = action.value.filter(Char::isDigit), validationMessage = null)
            is ExerciseEditorUiAction.RepetitionsChanged ->
                state.copy(repetitions = action.value.filter(Char::isDigit), validationMessage = null)
            is ExerciseEditorUiAction.PhaseTitleChanged ->
                state.copy(
                    phases = state.phases.mapIndexed { index, phase ->
                        if (index == action.index) phase.copy(title = action.value) else phase
                    },
                    validationMessage = null,
                )
            is ExerciseEditorUiAction.PhaseSecondsChanged ->
                state.copy(
                    phases = state.phases.mapIndexed { index, phase ->
                        if (index == action.index) {
                            phase.copy(seconds = action.value.filter(Char::isDigit))
                        } else {
                            phase
                        }
                    },
                    validationMessage = null,
                )
            is ExerciseEditorUiAction.PhaseRemoved ->
                state.copy(
                    phases = state.phases.filterIndexed { index, _ -> index != action.index },
                    validationMessage = null,
                )
            is ExerciseEditorUiAction.PhaseAdded ->
                state.copy(
                    phases = state.phases + ExercisePhaseDraft("", action.defaultSeconds),
                    validationMessage = null,
                )
            is ExerciseEditorUiAction.ValidationChanged ->
                state.copy(validationMessage = action.message)
            ExerciseEditorUiAction.Cleared -> ExerciseEditorUiState()
        }
}

sealed interface BlockEditorUiAction {
    data class Initialized(val blockId: String?, val block: WorkoutBlock?) : BlockEditorUiAction
    data class NameChanged(val value: String) : BlockEditorUiAction
    data class ExerciseSelectionChanged(val exerciseId: String, val selected: Boolean) : BlockEditorUiAction
    data class ValidationChanged(val message: Int?) : BlockEditorUiAction
    data object Cleared : BlockEditorUiAction
}

object BlockEditorUiReducer {
    fun reduce(
        state: BlockEditorUiState,
        action: BlockEditorUiAction,
    ): BlockEditorUiState =
        when (action) {
            is BlockEditorUiAction.Initialized ->
                BlockEditorUiState(
                    blockId = action.blockId,
                    name = action.block?.name.orEmpty(),
                    selectedExerciseIds = action.block?.exerciseIds.orEmpty(),
                )
            is BlockEditorUiAction.NameChanged ->
                state.copy(name = action.value, validationMessage = null)
            is BlockEditorUiAction.ExerciseSelectionChanged ->
                state.copy(
                    selectedExerciseIds =
                        if (action.selected) {
                            if (action.exerciseId in state.selectedExerciseIds) {
                                state.selectedExerciseIds
                            } else {
                                state.selectedExerciseIds + action.exerciseId
                            }
                        } else {
                            state.selectedExerciseIds.filterNot { it == action.exerciseId }
                        },
                    validationMessage = null,
                )
            is BlockEditorUiAction.ValidationChanged ->
                state.copy(validationMessage = action.message)
            BlockEditorUiAction.Cleared -> BlockEditorUiState()
        }
}

sealed interface AppEffectQueueAction {
    data class Enqueue(val effect: AppEffect) : AppEffectQueueAction
    data class Consume(val id: Long) : AppEffectQueueAction
}

object AppEffectQueueReducer {
    fun reduce(
        state: AppEffectQueue,
        action: AppEffectQueueAction,
    ): AppEffectQueue =
        when (action) {
            is AppEffectQueueAction.Enqueue ->
                state.copy(
                    nextId = state.nextId + 1,
                    pending = state.pending + QueuedAppEffect(state.nextId, action.effect),
                )
            is AppEffectQueueAction.Consume ->
                state.copy(pending = state.pending.filterNot { it.id == action.id })
        }
}
