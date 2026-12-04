package ru.projectworkout.kinetimer.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import ru.projectworkout.kinetimer.domain.model.AppDestination
import ru.projectworkout.kinetimer.domain.model.AppSettings
import ru.projectworkout.kinetimer.domain.model.Exercise
import ru.projectworkout.kinetimer.domain.model.MovementPhase
import ru.projectworkout.kinetimer.domain.model.UpdateState
import ru.projectworkout.kinetimer.domain.model.WorkoutBlock

class AppUiStateReducerTest {
    @Test
    fun workoutNavigationRequiresActiveSession() {
        val inactive =
            AppNavigationReducer.reduce(
                AppNavigationState(),
                AppNavigationAction.StartWorkout(workoutActive = false),
            )

        assertEquals(AppDestination.Home, inactive.destination)
        assertEquals(false, inactive.workoutActive)

        val active =
            AppNavigationReducer.reduce(
                inactive,
                AppNavigationAction.StartWorkout(workoutActive = true),
            )

        assertEquals(AppDestination.Workout, active.destination)
        assertEquals(true, active.workoutActive)
    }

    @Test
    fun finishingWorkoutReturnsHomeAndClearsActiveFlag() {
        val next =
            AppNavigationReducer.reduce(
                AppNavigationState(AppDestination.Workout, workoutActive = true),
                AppNavigationAction.FinishWorkout,
            )

        assertEquals(AppDestination.Home, next.destination)
        assertEquals(false, next.workoutActive)
    }

    @Test
    fun editorNavigationKeepsSelectedIdInDestination() {
        val exerciseNext =
            AppNavigationReducer.reduce(
                AppNavigationState(),
                AppNavigationAction.OpenExerciseEditor("exercise-2"),
            )
        val blockNext =
            AppNavigationReducer.reduce(
                exerciseNext,
                AppNavigationAction.OpenBlockEditor("block-3"),
            )

        assertEquals(AppDestination.ExerciseEditor("exercise-2"), exerciseNext.destination)
        assertEquals(AppDestination.BlockEditor("block-3"), blockNext.destination)
    }

    @Test
    fun importExportIsReachableAsADestination() {
        val next =
            AppNavigationReducer.reduce(
                AppNavigationState(destination = AppDestination.Settings),
                AppNavigationAction.OpenImportExport,
            )

        assertEquals(AppDestination.ImportExport, next.destination)
        val back = AppNavigationReducer.reduce(next, AppNavigationAction.CloseImportExport)

        assertEquals(AppDestination.Settings, back.destination)
    }

    @Test
    fun appEffectsAreConsumedOnce() {
        val withEffect =
            AppEffectQueueReducer.reduce(
                AppEffectQueue(),
                AppEffectQueueAction.Enqueue(AppEffect.OpenRelease("https://example.test")),
            )

        assertEquals(1, withEffect.pending.size)

        val consumed =
            AppEffectQueueReducer.reduce(
                withEffect,
                AppEffectQueueAction.Consume(withEffect.pending.single().id),
            )

        assertEquals(0, consumed.pending.size)
        assertEquals(consumed, AppEffectQueueReducer.reduce(consumed, AppEffectQueueAction.Consume(999)))
    }

    @Test
    fun libraryRefreshReplacesBothCollectionsAndRetainsVisibleMessage() {
        val existingExercise = exercise("existing")
        val existingBlock = block("existing-block", existingExercise.id)
        val refreshedExercise = exercise("refreshed")
        val refreshedBlock = block("refreshed-block", refreshedExercise.id)
        val state =
            LibraryUiState(
                exercises = listOf(existingExercise),
                blocks = listOf(existingBlock),
                message = 101,
            )

        val next =
            LibraryUiReducer.reduce(
                state,
                LibraryUiAction.Loaded(
                    exercises = listOf(refreshedExercise),
                    blocks = listOf(refreshedBlock),
                ),
            )

        assertEquals(listOf(refreshedExercise), next.exercises)
        assertEquals(listOf(refreshedBlock), next.blocks)
        assertEquals(101, next.message)
    }

    @Test
    fun showingLibraryMessageKeepsExistingData() {
        val savedExercise = exercise("saved")
        val savedBlock = block("saved-block", savedExercise.id)
        val state =
            LibraryUiState(
                exercises = listOf(savedExercise),
                blocks = listOf(savedBlock),
            )

        val next = LibraryUiReducer.reduce(state, LibraryUiAction.MessageShown(202))

        assertEquals(202, next.message)
        assertEquals(listOf(savedExercise), next.exercises)
        assertEquals(listOf(savedBlock), next.blocks)
    }

    @Test
    fun clearingLibraryMessagePreservesLoadedCollections() {
        val savedExercise = exercise("saved")
        val savedBlock = block("saved-block", savedExercise.id)
        val state =
            LibraryUiState(
                exercises = listOf(savedExercise),
                blocks = listOf(savedBlock),
                message = 303,
            )

        val next = LibraryUiReducer.reduce(state, LibraryUiAction.ClearMessage)

        assertNull(next.message)
        assertEquals(listOf(savedExercise), next.exercises)
        assertEquals(listOf(savedBlock), next.blocks)
    }

    @Test
    fun changingSettingsRetainsUpdateState() {
        val state =
            SettingsUiState(
                settings = AppSettings(soundEnabled = true),
                updateState = UpdateState.Checking,
            )
        val changedSettings = AppSettings(soundEnabled = false, keepScreenOnDuringWorkout = false)

        val next =
            SettingsUiReducer.reduce(
                state,
                SettingsUiAction.SettingsChanged(changedSettings),
            )

        assertEquals(changedSettings, next.settings)
        assertEquals(UpdateState.Checking, next.updateState)
    }

    @Test
    fun changingUpdateStateRetainsUserSettings() {
        val settings = AppSettings(soundEnabled = false, keepScreenOnDuringWorkout = false)
        val state = SettingsUiState(settings = settings)
        val updateState = UpdateState.Error(messageResId = 303)

        val next =
            SettingsUiReducer.reduce(
                state,
                SettingsUiAction.UpdateStateChanged(updateState),
            )

        assertEquals(settings, next.settings)
        assertEquals(updateState, next.updateState)
    }

    @Test
    fun exerciseEditorInitializationCopiesExerciseAndPhases() {
        val saved = exercise("exercise-1")
        val next =
            ExerciseEditorUiReducer.reduce(
                ExerciseEditorUiState(),
                ExerciseEditorUiAction.Initialized(
                    exerciseId = saved.id,
                    exercise = saved,
                    defaultPhaseTitle = "Default",
                ),
            )

        assertEquals(saved.id, next.exerciseId)
        assertEquals(saved.name, next.name)
        assertEquals("1", next.sets)
        assertEquals("1", next.repetitions)
        assertEquals(listOf(ExercisePhaseDraft("Hold", "1")), next.phases)
        assertNull(next.validationMessage)
    }

    @Test
    fun exerciseEditorChangesFieldsAndFiltersNumericInput() {
        var state = ExerciseEditorUiState()
        state =
            ExerciseEditorUiReducer.reduce(
                state,
                ExerciseEditorUiAction.Initialized(
                    exerciseId = null,
                    exercise = null,
                    defaultPhaseTitle = "Default",
                ),
            )
        state =
            ExerciseEditorUiReducer.reduce(
                state,
                ExerciseEditorUiAction.NameChanged("Push-up"),
            )
        state =
            ExerciseEditorUiReducer.reduce(
                state,
                ExerciseEditorUiAction.SetsChanged("2x"),
            )
        state =
            ExerciseEditorUiReducer.reduce(
                state,
                ExerciseEditorUiAction.RepetitionsChanged("15"),
            )
        state =
            ExerciseEditorUiReducer.reduce(
                state,
                ExerciseEditorUiAction.PhaseAdded(),
            )

        assertEquals("Push-up", state.name)
        assertEquals("2", state.sets)
        assertEquals("15", state.repetitions)
        assertEquals(2, state.phases.size)
    }

    @Test
    fun exerciseEditorFormsValidExerciseFromDraft() {
        val state =
            ExerciseEditorUiState(
                exerciseId = "exercise-1",
                name = " Push-up ",
                technique = " Keep\nStraight ",
                sets = "3",
                repetitions = "12",
                phases = listOf(ExercisePhaseDraft("Down", "3")),
            )

        val exercise = state.toExercise()

        assertEquals("exercise-1", exercise?.id)
        assertEquals("Push-up", exercise?.name)
        assertEquals(listOf("Keep", "Straight"), exercise?.technique)
        assertEquals(3, exercise?.sets)
        assertEquals(12, exercise?.repetitions)
        assertEquals(listOf(MovementPhase("Down", 3)), exercise?.phases)
    }

    @Test
    fun exerciseEditorReportsEachInvalidField() {
        val validDraft =
            ExerciseEditorUiState(
                name = "Push-up",
                phases = listOf(ExercisePhaseDraft("Down", "3")),
            )

        assertEquals(
            ExerciseDraftResult.Invalid(ExerciseDraftResult.Reason.Sets),
            validDraft.copy(sets = "0").toExerciseResult(),
        )
        assertEquals(
            ExerciseDraftResult.Invalid(ExerciseDraftResult.Reason.Repetitions),
            validDraft.copy(repetitions = "0").toExerciseResult(),
        )
        assertEquals(
            ExerciseDraftResult.Invalid(ExerciseDraftResult.Reason.Phases),
            validDraft.copy(phases = listOf(ExercisePhaseDraft("", "3"))).toExerciseResult(),
        )
    }

    @Test
    fun exerciseEditorRejectsInvalidDraft() {
        val state =
            ExerciseEditorUiState(
                name = "",
                sets = "0",
                repetitions = "12",
                phases = listOf(ExercisePhaseDraft("", "0")),
            )

        assertEquals(
            ExerciseDraftResult.Invalid(ExerciseDraftResult.Reason.Name),
            state.toExerciseResult(),
        )
        assertNull(state.toExercise())
    }

    @Test
    fun blockEditorMaintainsSelectionOrderAndClearsValidation() {
        var state =
            BlockEditorUiReducer.reduce(
                BlockEditorUiState(),
                BlockEditorUiAction.Initialized(
                    blockId = "block-1",
                    block = block("block-1", "exercise-1"),
                ),
            )
        state =
            BlockEditorUiReducer.reduce(
                state,
                BlockEditorUiAction.ExerciseSelectionChanged("exercise-2", true),
            )
        state =
            BlockEditorUiReducer.reduce(
                state,
                BlockEditorUiAction.ExerciseSelectionChanged("exercise-1", false),
            )

        assertEquals(listOf("exercise-2"), state.selectedExerciseIds)
    }

    @Test
    fun blockEditorSelectionIsIdempotent() {
        var state = BlockEditorUiState()
        state =
            BlockEditorUiReducer.reduce(
                state,
                BlockEditorUiAction.ExerciseSelectionChanged("exercise-1", true),
            )
        state =
            BlockEditorUiReducer.reduce(
                state,
                BlockEditorUiAction.ExerciseSelectionChanged("exercise-1", true),
            )

        assertEquals(listOf("exercise-1"), state.selectedExerciseIds)
    }

    @Test
    fun clearingEditorDraftsRemovesOldValues() {
        val exerciseDraft =
            ExerciseEditorUiReducer.reduce(
                ExerciseEditorUiState(
                    exerciseId = "old-exercise",
                    name = "Old",
                    phases = listOf(ExercisePhaseDraft("Hold", "3")),
                ),
                ExerciseEditorUiAction.Cleared,
            )
        val blockDraft =
            BlockEditorUiReducer.reduce(
                BlockEditorUiState(
                    blockId = "old-block",
                    name = "Old block",
                    selectedExerciseIds = listOf("exercise-1"),
                ),
                BlockEditorUiAction.Cleared,
            )

        assertEquals(ExerciseEditorUiState(), exerciseDraft)
        assertEquals(BlockEditorUiState(), blockDraft)
    }

    @Test
    fun exerciseEditorRejectsDraftWithoutPhases() {
        val state =
            ExerciseEditorUiState(
                name = "Push-up",
                sets = "3",
                repetitions = "12",
                phases = emptyList(),
            )

        assertEquals(
            ExerciseDraftResult.Invalid(ExerciseDraftResult.Reason.Phases),
            state.toExerciseResult(),
        )
    }

    @Test
    fun effectQueuePreservesIdAndConsumesOnlySelectedEffect() {
        val first =
            AppEffectQueueReducer.reduce(
                AppEffectQueue(),
                AppEffectQueueAction.Enqueue(AppEffect.PlayTone(ToneKind.Phase)),
            )
        val second =
            AppEffectQueueReducer.reduce(
                first,
                AppEffectQueueAction.Enqueue(AppEffect.PlayTone(ToneKind.Countdown)),
            )

        assertEquals(listOf(1L, 2L), second.pending.map(QueuedAppEffect::id))

        val consumed =
            AppEffectQueueReducer.reduce(
                second,
                AppEffectQueueAction.Consume(second.pending.first().id),
            )

        assertEquals(listOf(2L), consumed.pending.map(QueuedAppEffect::id))
    }

    private fun exercise(id: String) =
        Exercise(
            id = id,
            name = id,
            technique = emptyList(),
            sets = 1,
            repetitions = 1,
            phases = listOf(MovementPhase("Hold", 1)),
        )

    private fun block(
        id: String,
        exerciseId: String,
    ) = WorkoutBlock(
        id = id,
        name = id,
        exerciseIds = listOf(exerciseId),
    )
}
