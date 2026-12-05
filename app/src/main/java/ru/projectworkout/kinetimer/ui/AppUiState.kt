package ru.projectworkout.kinetimer.ui

import ru.projectworkout.kinetimer.domain.model.AppSettings
import ru.projectworkout.kinetimer.domain.model.AppDestination
import ru.projectworkout.kinetimer.domain.model.Exercise
import ru.projectworkout.kinetimer.domain.model.UpdateState
import ru.projectworkout.kinetimer.domain.model.WorkoutBlock
import ru.projectworkout.kinetimer.domain.model.MovementPhase
import ru.projectworkout.kinetimer.data.ImportChoices
import ru.projectworkout.kinetimer.data.ImportPreview
import ru.projectworkout.kinetimer.data.ImportSummary

data class AppNavigationState(
    val destination: AppDestination = AppDestination.Home,
    val workoutActive: Boolean = false,
    val importExportReturnDestination: AppDestination = AppDestination.Home,
    val blockEditorReturnDestination: AppDestination = AppDestination.Home,
)

data class LibraryUiState(
    val exercises: List<Exercise> = emptyList(),
    val blocks: List<WorkoutBlock> = emptyList(),
    val message: Int? = null,
)

data class SettingsUiState(
    val settings: AppSettings,
    val updateState: UpdateState = UpdateState.Idle,
)

data class ImportExportUiState(
    val selectedExerciseIds: Set<String> = emptySet(),
    val selectedBlockIds: Set<String> = emptySet(),
    val preview: ImportPreview? = null,
    val choices: ImportChoices = ImportChoices(),
    val exportRequest: ExportRequest? = null,
    val importSummary: ImportSummary? = null,
    val errorMessage: Int? = null,
)

enum class ExportRequestMode {
    Share,
    Save,
}

data class ExportRequest(
    val id: Long,
    val mode: ExportRequestMode,
    val json: String,
)

data class ExercisePhaseDraft(
    val title: String = "",
    val seconds: String = "",
)

sealed interface ExerciseDraftResult {
    data class Valid(val exercise: Exercise) : ExerciseDraftResult

    data class Invalid(val reason: Reason) : ExerciseDraftResult

    enum class Reason {
        Name,
        Sets,
        Repetitions,
        Phases,
    }
}

data class ExerciseEditorUiState(
    val exerciseId: String? = null,
    val name: String = "",
    val technique: String = "",
    val sets: String = "3",
    val repetitions: String = "12",
    val phases: List<ExercisePhaseDraft> = emptyList(),
    val validationMessage: Int? = null,
) {
    fun toExercise(): Exercise? =
        (toExerciseResult() as? ExerciseDraftResult.Valid)?.exercise

    fun toExerciseResult(): ExerciseDraftResult {
        val setCount = sets.toIntOrNull()
        val repetitionCount = repetitions.toIntOrNull()
        if (name.isBlank()) return ExerciseDraftResult.Invalid(ExerciseDraftResult.Reason.Name)
        if (setCount == null || setCount <= 0) return ExerciseDraftResult.Invalid(ExerciseDraftResult.Reason.Sets)
        if (repetitionCount == null || repetitionCount <= 0) {
            return ExerciseDraftResult.Invalid(ExerciseDraftResult.Reason.Repetitions)
        }

        val parsedPhases =
            phases.mapNotNull { draft ->
                val duration = draft.seconds.toIntOrNull()
                if (draft.title.isBlank() || duration == null || duration <= 0) {
                    null
                } else {
                    MovementPhase(draft.title.trim(), duration)
                }
            }
        if (phases.isEmpty() || parsedPhases.size != phases.size) {
            return ExerciseDraftResult.Invalid(ExerciseDraftResult.Reason.Phases)
        }
        return ExerciseDraftResult.Valid(
            Exercise(
                id = exerciseId.orEmpty(),
                name = name.trim(),
                technique = technique.lines().map(String::trim).filter(String::isNotEmpty),
                sets = setCount,
                repetitions = repetitionCount,
                phases = parsedPhases,
            ),
        )
    }
}

data class BlockEditorUiState(
    val blockId: String? = null,
    val name: String = "",
    val selectedExerciseIds: List<String> = emptyList(),
    val validationMessage: Int? = null,
)

sealed interface AppEffect {
    data class OpenRelease(val url: String) : AppEffect
    data class OpenInstaller(val apkPath: String) : AppEffect
    data class PlayTone(val tone: ToneKind) : AppEffect
}

enum class ToneKind {
    Phase,
    Countdown,
}

data class QueuedAppEffect(
    val id: Long,
    val effect: AppEffect,
)

data class AppEffectQueue(
    val nextId: Long = 1,
    val pending: List<QueuedAppEffect> = emptyList(),
)
