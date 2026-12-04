package ru.projectworkout.kinetimer.domain.workout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.projectworkout.kinetimer.domain.model.Exercise
import ru.projectworkout.kinetimer.domain.model.MovementPhase
import ru.projectworkout.kinetimer.domain.model.WorkoutRestKind
import ru.projectworkout.kinetimer.domain.model.WorkoutUiState

class WorkoutStateMachineTest {
    @Test
    fun startWorkoutCountsDownBeforeExerciseBegins() {
        val exercise =
            Exercise(
                id = "hold",
                name = "Hold",
                technique = emptyList(),
                sets = 1,
                repetitions = 1,
                phases = listOf(MovementPhase("Hold", 3)),
            )
        val timing = WorkoutTiming(preparationSeconds = 2, setRestSeconds = 60, exerciseRestSeconds = 90)

        val started =
            WorkoutStateMachine.reduce(
                session = WorkoutSession(),
                action = WorkoutAction.Start(listOf(exercise)),
                timing = timing,
            )

        val preparing = started.uiState as? WorkoutUiState.Preparing
        assertTrue(preparing != null)
        assertEquals(2, preparing?.secondsLeft)

        val oneSecondLeft =
            WorkoutStateMachine.reduce(started, WorkoutAction.Tick, timing)
        assertEquals(1, (oneSecondLeft.uiState as WorkoutUiState.Preparing).secondsLeft)

        val exercising =
            WorkoutStateMachine.reduce(oneSecondLeft, WorkoutAction.Tick, timing)
        assertTrue(exercising.uiState is WorkoutUiState.Exercising)
        assertEquals(3, (exercising.uiState as WorkoutUiState.Exercising).secondsLeft)
    }

    @Test
    fun tickMovesToTheNextPhaseWhenCurrentPhaseEnds() {
        val exercise =
            Exercise(
                id = "two-phases",
                name = "Two phases",
                technique = emptyList(),
                sets = 1,
                repetitions = 1,
                phases =
                    listOf(
                        MovementPhase("First", 1),
                        MovementPhase("Second", 4),
                    ),
            )
        val timing = WorkoutTiming(preparationSeconds = 0, setRestSeconds = 60, exerciseRestSeconds = 90)
        val started =
            WorkoutStateMachine.reduce(
                session = WorkoutSession(),
                action = WorkoutAction.Start(listOf(exercise)),
                timing = timing,
            )

        val next = WorkoutStateMachine.reduce(started, WorkoutAction.Tick, timing)

        val state = next.uiState as WorkoutUiState.Exercising
        assertEquals(1, state.phaseNumber)
        assertEquals("Second", state.phase.title)
        assertEquals(4, state.secondsLeft)
        assertEquals(1, state.phaseTransitionCount)
    }

    @Test
    fun repetitionsSetsAndSetRestAdvanceUntilWorkoutFinishes() {
        val exercise =
            exercise("two-sets").copy(
                sets = 2,
                repetitions = 2,
            )
        val timing = WorkoutTiming(preparationSeconds = 0, setRestSeconds = 1, exerciseRestSeconds = 90)
        val started =
            WorkoutStateMachine.reduce(
                session = WorkoutSession(),
                action = WorkoutAction.Start(listOf(exercise)),
                timing = timing,
            )
        val secondRepetition = WorkoutStateMachine.reduce(started, WorkoutAction.Tick, timing)
        assertEquals(2, (secondRepetition.uiState as WorkoutUiState.Exercising).repetitionNumber)

        val setRest = WorkoutStateMachine.reduce(secondRepetition, WorkoutAction.Tick, timing)
        assertEquals(WorkoutRestKind.Set, (setRest.uiState as WorkoutUiState.Resting).restKind)
        assertEquals(1, (setRest.uiState as WorkoutUiState.Resting).secondsLeft)

        val secondSet = WorkoutStateMachine.reduce(setRest, WorkoutAction.Tick, timing)
        assertEquals(2, (secondSet.uiState as WorkoutUiState.Exercising).setNumber)
        val finalRepetition = WorkoutStateMachine.reduce(secondSet, WorkoutAction.Tick, timing)
        assertEquals(2, (finalRepetition.uiState as WorkoutUiState.Exercising).repetitionNumber)
        val finished = WorkoutStateMachine.reduce(finalRepetition, WorkoutAction.Tick, timing)
        assertEquals(WorkoutUiState.Finished, finished.uiState)
    }

    @Test
    fun selectedNextExerciseMovesToFrontOfUpcomingQueue() {
        val exercises = listOf(exercise("first"), exercise("second"), exercise("third"))
        val timing = WorkoutTiming(preparationSeconds = 0, setRestSeconds = 60, exerciseRestSeconds = 90)
        val started =
            WorkoutStateMachine.reduce(
                session = WorkoutSession(),
                action = WorkoutAction.Start(exercises),
                timing = timing,
            )
        val resting = WorkoutStateMachine.reduce(started, WorkoutAction.Tick, timing)

        assertTrue(resting.uiState is WorkoutUiState.Resting)
        assertEquals(
            WorkoutRestKind.Exercise,
            (resting.uiState as WorkoutUiState.Resting).restKind,
        )

        val selected =
            WorkoutStateMachine.reduce(
                resting,
                WorkoutAction.SelectNextExercise("third"),
                timing,
            )
        val continued = WorkoutStateMachine.reduce(selected, WorkoutAction.SkipRest, timing)

        assertEquals(listOf("first", "third", "second"), continued.exercises.map(Exercise::id))
        assertEquals("third", (continued.uiState as WorkoutUiState.Exercising).exercise.id)
    }

    @Test
    fun restContinuesInRoutineOrderWithoutChangingSelection() {
        val exercises = listOf(exercise("first"), exercise("second"), exercise("third"))
        val timing = WorkoutTiming(preparationSeconds = 0, setRestSeconds = 60, exerciseRestSeconds = 90)
        val started =
            WorkoutStateMachine.reduce(
                session = WorkoutSession(),
                action = WorkoutAction.Start(exercises),
                timing = timing,
            )
        val resting = WorkoutStateMachine.reduce(started, WorkoutAction.Tick, timing)
        val continued = WorkoutStateMachine.reduce(resting, WorkoutAction.SkipRest, timing)

        assertEquals(listOf("first", "second", "third"), continued.exercises.map(Exercise::id))
        assertEquals("second", (continued.uiState as WorkoutUiState.Exercising).exercise.id)
    }

    @Test
    fun selectingFirstUpcomingExerciseAtRestMovesItToFrontWithoutChangingOthers() {
        val exercises = listOf(exercise("first"), exercise("second"), exercise("third"))
        val timing = WorkoutTiming(preparationSeconds = 0, setRestSeconds = 60, exerciseRestSeconds = 90)
        val started =
            WorkoutStateMachine.reduce(
                session = WorkoutSession(),
                action = WorkoutAction.Start(exercises),
                timing = timing,
            )
        val resting = WorkoutStateMachine.reduce(started, WorkoutAction.Tick, timing)
        val selected =
            WorkoutStateMachine.reduce(resting, WorkoutAction.SelectNextExercise("second"), timing)
        val continued = WorkoutStateMachine.reduce(selected, WorkoutAction.SkipRest, timing)

        assertEquals(listOf("first", "second", "third"), continued.exercises.map(Exercise::id))
        assertEquals("second", (continued.uiState as WorkoutUiState.Exercising).exercise.id)
    }

    @Test
    fun selectingLaterExerciseOnPauseSkipsInterruptedExerciseAndUsesRemainingOrder() {
        val exercises = listOf(exercise("first"), exercise("second"), exercise("third"), exercise("fourth"))
        val timing = WorkoutTiming(preparationSeconds = 2, setRestSeconds = 60, exerciseRestSeconds = 90)
        val started =
            WorkoutStateMachine.reduce(
                session = WorkoutSession(),
                action = WorkoutAction.Start(exercises),
                timing = timing.copy(preparationSeconds = 0),
            )
        val paused =
            WorkoutStateMachine.reduce(started, WorkoutAction.Pause, timing)

        val selected =
            WorkoutStateMachine.reduce(
                paused,
                WorkoutAction.SelectNextExercise("fourth"),
                timing,
            )
        val resumed =
            WorkoutStateMachine.reduce(selected, WorkoutAction.Resume, timing)

        assertEquals(listOf("fourth", "second", "third"), resumed.exercises.map(Exercise::id))
        val countdown = resumed.uiState as WorkoutUiState.Paused
        assertEquals("fourth", countdown.workoutState.exercise.id)
        assertEquals(0, countdown.workoutState.exerciseIndex)

        val firstTick = WorkoutStateMachine.reduce(resumed, WorkoutAction.Tick, timing)
        val finalTick = WorkoutStateMachine.reduce(firstTick, WorkoutAction.Tick, timing)
        assertEquals("fourth", (finalTick.uiState as WorkoutUiState.Exercising).exercise.id)
    }

    @Test
    fun selectingNearestUpcomingExerciseAfterProgressSkipsPastExercisesAndPreservesOrder() {
        val exercises =
            listOf(
                exercise("completed"),
                exercise("interrupted"),
                exercise("nearest"),
                exercise("following"),
            )
        val timing = WorkoutTiming(preparationSeconds = 0, setRestSeconds = 60, exerciseRestSeconds = 0)
        val started =
            WorkoutStateMachine.reduce(
                session = WorkoutSession(),
                action = WorkoutAction.Start(exercises),
                timing = timing,
            )
        val rest = WorkoutStateMachine.reduce(started, WorkoutAction.Tick, timing)
        val interrupted = WorkoutStateMachine.reduce(rest, WorkoutAction.SkipRest, timing)
        val paused = WorkoutStateMachine.reduce(interrupted, WorkoutAction.Pause, timing)
        val selected =
            WorkoutStateMachine.reduce(paused, WorkoutAction.SelectNextExercise("nearest"), timing)
        val resumed = WorkoutStateMachine.reduce(selected, WorkoutAction.Resume, timing)

        assertEquals(listOf("nearest", "following"), resumed.exercises.map(Exercise::id))
        assertEquals("nearest", (resumed.uiState as WorkoutUiState.Exercising).exercise.id)
        assertEquals(0, (resumed.uiState as WorkoutUiState.Exercising).exerciseIndex)
    }

    @Test
    fun selectingLaterExerciseAfterProgressKeepsOnlyUnstartedExercisesInOrder() {
        val exercises =
            listOf(
                exercise("completed"),
                exercise("interrupted"),
                exercise("nearest"),
                exercise("selected"),
                exercise("following"),
            )
        val timing = WorkoutTiming(preparationSeconds = 0, setRestSeconds = 60, exerciseRestSeconds = 0)
        val started =
            WorkoutStateMachine.reduce(
                session = WorkoutSession(),
                action = WorkoutAction.Start(exercises),
                timing = timing,
            )
        val rest = WorkoutStateMachine.reduce(started, WorkoutAction.Tick, timing)
        val interrupted = WorkoutStateMachine.reduce(rest, WorkoutAction.SkipRest, timing)
        val paused = WorkoutStateMachine.reduce(interrupted, WorkoutAction.Pause, timing)
        val selected =
            WorkoutStateMachine.reduce(
                paused,
                WorkoutAction.SelectNextExercise("selected"),
                timing,
            )

        val resumed = WorkoutStateMachine.reduce(selected, WorkoutAction.Resume, timing)

        assertEquals(listOf("selected", "nearest", "following"), resumed.exercises.map(Exercise::id))
        val active = resumed.uiState as WorkoutUiState.Exercising
        assertEquals("selected", active.exercise.id)
        assertEquals(0, active.exerciseIndex)
    }

    @Test
    fun resumeWithoutChangingSelectionContinuesInterruptedExercise() {
        val exercises = listOf(exercise("first"), exercise("second"), exercise("third"))
        val timing = WorkoutTiming(preparationSeconds = 0, setRestSeconds = 60, exerciseRestSeconds = 90)
        val started =
            WorkoutStateMachine.reduce(
                session = WorkoutSession(),
                action = WorkoutAction.Start(exercises),
                timing = timing,
            )
        val paused = WorkoutStateMachine.reduce(started, WorkoutAction.Pause, timing)
        val resumed = WorkoutStateMachine.reduce(paused, WorkoutAction.Resume, timing)

        assertEquals(listOf("first", "second", "third"), resumed.exercises.map(Exercise::id))
        assertEquals("first", (resumed.uiState as WorkoutUiState.Exercising).exercise.id)
        assertEquals(0, (resumed.uiState as WorkoutUiState.Exercising).exerciseIndex)
    }

    @Test
    fun exerciseRestStopsAtZeroUntilUserContinues() {
        val timing = WorkoutTiming(preparationSeconds = 0, setRestSeconds = 60, exerciseRestSeconds = 1)
        val started =
            WorkoutStateMachine.reduce(
                session = WorkoutSession(),
                action = WorkoutAction.Start(listOf(exercise("first"), exercise("second"))),
                timing = timing,
            )
        val resting = WorkoutStateMachine.reduce(started, WorkoutAction.Tick, timing)
        val complete = WorkoutStateMachine.reduce(resting, WorkoutAction.Tick, timing)
        val stillComplete = WorkoutStateMachine.reduce(complete, WorkoutAction.Tick, timing)

        assertEquals(0, (complete.uiState as WorkoutUiState.Resting).secondsLeft)
        assertEquals(complete, stillComplete)
    }

    @Test
    fun pauseAndResumePreserveRemainingTimeAndUsePreparationCountdown() {
        val first = exercise("first").copy(phases = listOf(MovementPhase("Hold", 5)), repetitions = 2)
        val second = exercise("second")
        val timing = WorkoutTiming(preparationSeconds = 2, setRestSeconds = 60, exerciseRestSeconds = 90)
        val started =
            WorkoutStateMachine.reduce(
                session = WorkoutSession(),
                action = WorkoutAction.Start(listOf(first, second)),
                timing = timing.copy(preparationSeconds = 0),
            )
        val oneSecondElapsed = WorkoutStateMachine.reduce(started, WorkoutAction.Tick, timing)
        val paused = WorkoutStateMachine.reduce(oneSecondElapsed, WorkoutAction.Pause, timing)

        assertEquals(4, (paused.uiState as WorkoutUiState.Paused).workoutState.secondsLeft)

        val resuming = WorkoutStateMachine.reduce(paused, WorkoutAction.Resume, timing)
        assertEquals(2, (resuming.uiState as WorkoutUiState.Paused).resumeSecondsLeft)
        val countdown = WorkoutStateMachine.reduce(resuming, WorkoutAction.Tick, timing)
        val resumed = WorkoutStateMachine.reduce(countdown, WorkoutAction.Tick, timing)

        assertEquals(4, (resumed.uiState as WorkoutUiState.Exercising).secondsLeft)
    }

    @Test
    fun cancelResumeStopsCountdownAndFinishClearsSession() {
        val timing = WorkoutTiming(preparationSeconds = 2, setRestSeconds = 60, exerciseRestSeconds = 90)
        val started =
            WorkoutStateMachine.reduce(
                session = WorkoutSession(),
                action = WorkoutAction.Start(listOf(exercise("first"))),
                timing = timing.copy(preparationSeconds = 0),
            )
        val paused = WorkoutStateMachine.reduce(started, WorkoutAction.Pause, timing)
        val resuming = WorkoutStateMachine.reduce(paused, WorkoutAction.Resume, timing)
        val cancelled = WorkoutStateMachine.reduce(resuming, WorkoutAction.CancelResume, timing)

        assertEquals(null, (cancelled.uiState as WorkoutUiState.Paused).resumeSecondsLeft)

        val finished = WorkoutStateMachine.reduce(cancelled, WorkoutAction.Finish, timing)
        assertEquals(WorkoutSession(), finished)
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
}
