package ru.projectworkout.kinetimer.ui

import ru.projectworkout.kinetimer.domain.model.AppSettings
import ru.projectworkout.kinetimer.domain.model.Exercise

sealed interface AppAction {
    data object OpenExerciseLibrary : AppAction

    data object OpenSettings : AppAction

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
}
