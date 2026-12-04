package ru.projectworkout.kinetimer.ui

import ru.projectworkout.kinetimer.domain.model.AppSettings
import ru.projectworkout.kinetimer.domain.model.AppDestination
import ru.projectworkout.kinetimer.domain.model.Exercise
import ru.projectworkout.kinetimer.domain.model.UpdateState
import ru.projectworkout.kinetimer.domain.model.WorkoutBlock
import ru.projectworkout.kinetimer.domain.model.MovementPhase

data class AppNavigationState(
    val destination: AppDestination = AppDestination.Home,
    val workoutActive: Boolean = false,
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

data class ExercisePhaseDraft(
    val title: String = "",
    val seconds: String = "",
)

data class ExerciseEditorUiState(
    val exerciseId: String? = null,
    val name: String = "",
    val technique: String = "",
    val sets: String = "3",
    val repetitions: String = "12",
    val phases: List<ExercisePhaseDraft> = emptyList(),
    val validationMessage: Int? = null,
) {
    fun toExercise(): Exercise? {
        val setCount = sets.toIntOrNull()
        val repetitionCount = repetitions.toIntOrNull()
        val parsedPhases =
            phases.mapNotNull { draft ->
                val duration = draft.seconds.toIntOrNull()
                if (draft.title.isBlank() || duration == null || duration <= 0) {
                    null
                } else {
                    MovementPhase(draft.title.trim(), duration)
                }
            }
        if (
            name.isBlank() ||
            setCount == null ||
            setCount <= 0 ||
            repetitionCount == null ||
            repetitionCount <= 0 ||
            phases.isEmpty() ||
            parsedPhases.size != phases.size
        ) {
            return null
        }
        return Exercise(
            id = exerciseId.orEmpty(),
            name = name.trim(),
            technique = technique.lines().map(String::trim).filter(String::isNotEmpty),
            sets = setCount,
            repetitions = repetitionCount,
            phases = parsedPhases,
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
