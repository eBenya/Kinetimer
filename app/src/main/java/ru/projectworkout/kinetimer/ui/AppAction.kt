package ru.projectworkout.kinetimer.ui

import ru.projectworkout.kinetimer.domain.model.AppSettings
import ru.projectworkout.kinetimer.domain.model.Exercise
import ru.projectworkout.kinetimer.data.ImportConflictChoice
import ru.projectworkout.kinetimer.data.LibraryRecordType

sealed interface AppAction {
    data object OpenExerciseLibrary : AppAction

    data object OpenSettings : AppAction

    data object OpenImportExport : AppAction

    data object CloseImportExport : AppAction

    data class ImportExportSelectionChanged(
        val type: LibraryRecordType,
        val id: String,
        val selected: Boolean,
    ) : AppAction

    data class ImportExportExportRequested(val mode: ExportRequestMode) : AppAction

    data object ImportExportExportHandled : AppAction

    data class ImportExportJsonSelected(val json: String) : AppAction

    data class ImportExportChoiceChanged(
        val type: LibraryRecordType,
        val importedId: String,
        val choice: ImportConflictChoice,
        val applyToRemaining: Boolean = false,
    ) : AppAction

    data object ImportExportConfirmed : AppAction

    data object ImportExportCancelled : AppAction

    data class ImportExportErrorShown(val message: Int) : AppAction

    data object CreateExercise : AppAction

    data class EditExercise(val exerciseId: String) : AppAction

    data object CreateBlock : AppAction

    data class EditBlock(val blockId: String) : AppAction

    data object GoHome : AppAction

    data object ClearMessage : AppAction

    data object SaveExerciseDraft : AppAction

    data class ExerciseNameChanged(val value: String) : AppAction

    data class ExerciseTechniqueChanged(val value: String) : AppAction

    data class ExerciseSetsChanged(val value: String) : AppAction

    data class ExerciseRepetitionsChanged(val value: String) : AppAction

    data class ExercisePhaseTitleChanged(val index: Int, val value: String) : AppAction

    data class ExercisePhaseSecondsChanged(val index: Int, val value: String) : AppAction

    data class ExercisePhaseRemoved(val index: Int) : AppAction

    data object ExercisePhaseAdded : AppAction

    data class DeleteExercise(val exerciseId: String) : AppAction

    data object SaveBlockDraft : AppAction

    data class BlockNameChanged(val value: String) : AppAction

    data class BlockExerciseSelectionChanged(val exerciseId: String, val selected: Boolean) : AppAction

    data class DeleteBlock(val blockId: String) : AppAction

    data class StartWorkout(val blockId: String) : AppAction

    data object PauseWorkout : AppAction

    data object ResumeWorkout : AppAction

    data object CancelWorkoutResume : AppAction

    data class SelectNextWorkoutExercise(val exerciseId: String) : AppAction

    data object SkipWorkoutRest : AppAction

    data object FinishWorkout : AppAction

    data class SettingsChanged(val settings: AppSettings) : AppAction

    data object CheckForUpdates : AppAction

    data object InstallUpdate : AppAction

    data class OpenRelease(val url: String) : AppAction

    data class OpenBlockPreview(val blockId: String) : AppAction

    data object CloseBlockEditor : AppAction
}
