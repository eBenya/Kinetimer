package ru.projectworkout.kinetimer.domain.workout

import ru.projectworkout.kinetimer.domain.model.Exercise
import ru.projectworkout.kinetimer.domain.model.WorkoutRestKind
import ru.projectworkout.kinetimer.domain.model.WorkoutUiState

data class WorkoutSession(
    val exercises: List<Exercise> = emptyList(),
    val uiState: WorkoutUiState? = null,
)

data class WorkoutTiming(
    val preparationSeconds: Int,
    val setRestSeconds: Int,
    val exerciseRestSeconds: Int,
)

sealed interface WorkoutAction {
    data class Start(val exercises: List<Exercise>) : WorkoutAction

    data object Tick : WorkoutAction

    data object Pause : WorkoutAction

    data object Resume : WorkoutAction

    data object CancelResume : WorkoutAction

    data class SelectNextExercise(val exerciseId: String) : WorkoutAction

    data object SkipRest : WorkoutAction

    data object Finish : WorkoutAction
}

object WorkoutStateMachine {
    fun reduce(
        session: WorkoutSession,
        action: WorkoutAction,
        timing: WorkoutTiming,
    ): WorkoutSession =
        when (action) {
            is WorkoutAction.Start -> start(action.exercises, timing)
            WorkoutAction.Tick -> tick(session, timing)
            WorkoutAction.Pause -> pause(session)
            WorkoutAction.Resume -> resume(session, timing)
            WorkoutAction.CancelResume -> cancelResume(session)
            is WorkoutAction.SelectNextExercise -> selectNextExercise(session, action.exerciseId)
            WorkoutAction.SkipRest -> skipRest(session, timing)
            WorkoutAction.Finish -> WorkoutSession()
        }

    private fun start(
        exercises: List<Exercise>,
        timing: WorkoutTiming,
    ): WorkoutSession {
        require(exercises.isNotEmpty())
        val session = WorkoutSession(exercises = exercises.toList())
        val exerciseState = exerciseState(session, exerciseIndex = 0, setNumber = 1)
        return prepare(session, exerciseState, timing.preparationSeconds)
    }

    private fun tick(
        session: WorkoutSession,
        timing: WorkoutTiming,
    ): WorkoutSession =
        when (val state = session.uiState) {
            is WorkoutUiState.Preparing ->
                if (state.secondsLeft > 1) {
                    session.copy(uiState = state.copy(secondsLeft = state.secondsLeft - 1))
                } else {
                    session.copy(uiState = state.exerciseState)
                }

            is WorkoutUiState.Exercising -> tickExercise(session, state, timing)
            is WorkoutUiState.Resting -> tickRest(session, state)
            is WorkoutUiState.Paused -> tickResumeCountdown(session, state)

            else -> session
        }

    private fun tickExercise(
        session: WorkoutSession,
        state: WorkoutUiState.Exercising,
        timing: WorkoutTiming,
    ): WorkoutSession {
        if (state.secondsLeft > 1) {
            return session.copy(uiState = state.copy(secondsLeft = state.secondsLeft - 1))
        }
        if (state.phaseNumber < state.exercise.phases.lastIndex) {
            val nextPhaseNumber = state.phaseNumber + 1
            val nextPhase = state.exercise.phases[nextPhaseNumber]
            return session.copy(
                uiState =
                    state.copy(
                        phaseNumber = nextPhaseNumber,
                        phase = nextPhase,
                        secondsLeft = nextPhase.durationSeconds,
                        phaseTransitionCount = state.phaseTransitionCount + 1,
                    ),
            )
        }
        if (state.repetitionNumber < state.exercise.repetitions) {
            val firstPhase = state.exercise.phases.first()
            return session.copy(
                uiState =
                    state.copy(
                        repetitionNumber = state.repetitionNumber + 1,
                        phaseNumber = 0,
                        phase = firstPhase,
                        secondsLeft = firstPhase.durationSeconds,
                        phaseTransitionCount = state.phaseTransitionCount + 1,
                    ),
            )
        }
        if (state.setNumber < state.exercise.sets) {
            return startRest(
                session = session,
                seconds = timing.setRestSeconds,
                nextExerciseIndex = state.exerciseIndex,
                nextSetNumber = state.setNumber + 1,
                restKind = WorkoutRestKind.Set,
            )
        }
        if (state.exerciseIndex < session.exercises.lastIndex) {
            return startRest(
                session = session,
                seconds = timing.exerciseRestSeconds,
                nextExerciseIndex = state.exerciseIndex + 1,
                nextSetNumber = 1,
                restKind = WorkoutRestKind.Exercise,
                requiresConfirmation = true,
            )
        }
        return session.copy(uiState = WorkoutUiState.Finished)
    }

    private fun tickRest(
        session: WorkoutSession,
        state: WorkoutUiState.Resting,
    ): WorkoutSession {
        if (state.requiresConfirmation && state.secondsLeft <= 1) {
            return session.copy(uiState = state.copy(secondsLeft = 0))
        }
        if (state.secondsLeft > 1) {
            return session.copy(uiState = state.copy(secondsLeft = state.secondsLeft - 1))
        }
        return showExercise(session, state.nextExerciseIndex, state.nextSetNumber)
    }

    private fun tickResumeCountdown(
        session: WorkoutSession,
        state: WorkoutUiState.Paused,
    ): WorkoutSession {
        val secondsLeft = state.resumeSecondsLeft ?: return session
        return if (secondsLeft > 1) {
            session.copy(uiState = state.copy(resumeSecondsLeft = secondsLeft - 1))
        } else {
            session.copy(uiState = state.workoutState)
        }
    }

    private fun pause(session: WorkoutSession): WorkoutSession {
        val exerciseState =
            when (val state = session.uiState) {
                is WorkoutUiState.Exercising -> state
                is WorkoutUiState.Preparing -> state.exerciseState
                else -> return session
            }
        val upcoming = session.exercises.drop(exerciseState.exerciseIndex + 1)
        return session.copy(
            uiState =
                WorkoutUiState.Paused(
                    workoutState = exerciseState,
                    upcomingExercises = upcoming,
                    selectedNextExerciseId = upcoming.firstOrNull()?.id,
                ),
        )
    }

    private fun resume(
        session: WorkoutSession,
        timing: WorkoutTiming,
    ): WorkoutSession {
        val state = session.uiState as? WorkoutUiState.Paused ?: return session
        if (state.resumeSecondsLeft != null) return session
        if (!state.nextExerciseSelectionChanged) {
            return if (timing.preparationSeconds == 0) {
                session.copy(uiState = state.workoutState)
            } else {
                session.copy(uiState = state.copy(resumeSecondsLeft = timing.preparationSeconds))
            }
        }
        val reordered =
            reorderAfterInterruptedExercise(
                exercises = session.exercises,
                interruptedExerciseIndex = state.workoutState.exerciseIndex,
                selectedExerciseId = state.selectedNextExerciseId,
            )
        val selectedSession =
            reordered?.let { session.copy(exercises = it) }
                ?: return session
        val exerciseState = exerciseState(selectedSession, exerciseIndex = 0, setNumber = 1)
        return if (timing.preparationSeconds == 0) {
            selectedSession.copy(uiState = exerciseState)
        } else {
            selectedSession.copy(
                uiState =
                    state.copy(
                        workoutState = exerciseState,
                        resumeSecondsLeft = timing.preparationSeconds,
                    ),
            )
        }
    }

    private fun cancelResume(session: WorkoutSession): WorkoutSession {
        val state = session.uiState as? WorkoutUiState.Paused ?: return session
        if (state.resumeSecondsLeft == null) return session
        return session.copy(uiState = state.copy(resumeSecondsLeft = null))
    }

    private fun startRest(
        session: WorkoutSession,
        seconds: Int,
        nextExerciseIndex: Int,
        nextSetNumber: Int,
        restKind: WorkoutRestKind,
        requiresConfirmation: Boolean = false,
    ): WorkoutSession {
        if (seconds == 0 && !requiresConfirmation) {
            return showExercise(session, nextExerciseIndex, nextSetNumber)
        }
        val upcoming = if (requiresConfirmation) session.exercises.drop(nextExerciseIndex) else emptyList()
        return session.copy(
            uiState =
                WorkoutUiState.Resting(
                    secondsLeft = seconds.coerceAtLeast(0),
                    nextExerciseIndex = nextExerciseIndex,
                    nextSetNumber = nextSetNumber,
                    restKind = restKind,
                    upcomingExercises = upcoming,
                    selectedNextExerciseId = upcoming.firstOrNull()?.id,
                    requiresConfirmation = requiresConfirmation,
                ),
        )
    }

    private fun selectNextExercise(
        session: WorkoutSession,
        exerciseId: String,
    ): WorkoutSession =
        when (val state = session.uiState) {
            is WorkoutUiState.Paused -> {
                if (state.resumeSecondsLeft != null || state.upcomingExercises.none { it.id == exerciseId }) {
                    session
                } else {
                    session.copy(
                        uiState =
                            state.copy(
                                selectedNextExerciseId = exerciseId,
                                nextExerciseSelectionChanged = true,
                            ),
                    )
                }
            }

            is WorkoutUiState.Resting -> {
                if (!state.requiresConfirmation || state.upcomingExercises.none { it.id == exerciseId }) {
                    session
                } else {
                    session.copy(uiState = state.copy(selectedNextExerciseId = exerciseId))
                }
            }

            else -> session
        }

    private fun skipRest(
        session: WorkoutSession,
        timing: WorkoutTiming,
    ): WorkoutSession {
        val state = session.uiState as? WorkoutUiState.Resting ?: return session
        if (!state.requiresConfirmation) {
            return showExercise(session, state.nextExerciseIndex, state.nextSetNumber)
        }
        val reordered =
            reorderExercises(
                exercises = session.exercises,
                startIndex = state.nextExerciseIndex,
                selectedExerciseId = state.selectedNextExerciseId,
            )
        val selectedSession = session.copy(exercises = reordered)
        val exerciseState = exerciseState(selectedSession, state.nextExerciseIndex, state.nextSetNumber)
        return prepare(selectedSession, exerciseState, timing.preparationSeconds)
    }

    private fun reorderExercises(
        exercises: List<Exercise>,
        startIndex: Int,
        selectedExerciseId: String?,
    ): List<Exercise> {
        if (selectedExerciseId == null) return exercises
        val selectedIndex = exercises.indexOfFirst { it.id == selectedExerciseId }
        if (selectedIndex < startIndex) return exercises
        val reordered = exercises.toMutableList()
        val selected = reordered.removeAt(selectedIndex)
        reordered.add(startIndex, selected)
        return reordered
    }

    private fun reorderAfterInterruptedExercise(
        exercises: List<Exercise>,
        interruptedExerciseIndex: Int,
        selectedExerciseId: String?,
    ): List<Exercise>? {
        val selectedIndex = selectedExerciseId?.let { id ->
            exercises.indexOfFirst { it.id == id }
        } ?: -1
        if (selectedIndex <= interruptedExerciseIndex) return null

        val selected = exercises[selectedIndex]
        val remaining =
            exercises.filterIndexed { index, _ ->
                index != interruptedExerciseIndex && index != selectedIndex
            }
        return listOf(selected) + remaining
    }

    private fun showExercise(
        session: WorkoutSession,
        exerciseIndex: Int,
        setNumber: Int,
    ): WorkoutSession =
        session.copy(uiState = exerciseState(session, exerciseIndex, setNumber))

    private fun exerciseState(
        session: WorkoutSession,
        exerciseIndex: Int,
        setNumber: Int,
    ): WorkoutUiState.Exercising {
        val exercise = session.exercises[exerciseIndex]
        val firstPhase = exercise.phases.first()
        return WorkoutUiState.Exercising(
            exercise = exercise,
            exerciseIndex = exerciseIndex,
            exerciseCount = session.exercises.size,
            setNumber = setNumber,
            repetitionNumber = 1,
            phaseNumber = 0,
            phase = firstPhase,
            secondsLeft = firstPhase.durationSeconds,
        )
    }

    private fun prepare(
        session: WorkoutSession,
        exerciseState: WorkoutUiState.Exercising,
        preparationSeconds: Int,
    ): WorkoutSession =
        if (preparationSeconds == 0) {
            session.copy(uiState = exerciseState)
        } else {
            session.copy(
                uiState =
                    WorkoutUiState.Preparing(
                        exerciseState = exerciseState,
                        secondsLeft = preparationSeconds,
                    ),
            )
        }
}
