package ru.projectworkout.kinetimer.ui

import android.media.AudioManager
import android.media.ToneGenerator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import ru.projectworkout.kinetimer.domain.model.AppDestination
import ru.projectworkout.kinetimer.domain.model.WorkoutUiState
import ru.projectworkout.kinetimer.ui.screens.BlockEditorScreen
import ru.projectworkout.kinetimer.ui.screens.BlockPreviewScreen
import ru.projectworkout.kinetimer.ui.screens.ExerciseEditorScreen
import ru.projectworkout.kinetimer.ui.screens.ExerciseLibraryScreen
import ru.projectworkout.kinetimer.ui.screens.FinishedScreen
import ru.projectworkout.kinetimer.ui.screens.HomeScreen
import ru.projectworkout.kinetimer.ui.screens.ImportExportScreen
import ru.projectworkout.kinetimer.ui.screens.PausedScreen
import ru.projectworkout.kinetimer.ui.screens.PreparingScreen
import ru.projectworkout.kinetimer.ui.screens.RestScreen
import ru.projectworkout.kinetimer.ui.screens.ExerciseScreen
import ru.projectworkout.kinetimer.ui.screens.SettingsScreen

@Composable
fun WorkoutApp(workoutViewModel: WorkoutViewModel = viewModel()) {
    val navigationState by workoutViewModel.navigationState.collectAsStateWithLifecycle()
    val destination = navigationState.destination
    val workoutSession by workoutViewModel.workoutSession.collectAsStateWithLifecycle()
    val workoutState = workoutSession.uiState
    val libraryState by workoutViewModel.libraryState.collectAsStateWithLifecycle()
    val settingsState by workoutViewModel.settingsState.collectAsStateWithLifecycle()
    val exerciseEditorState by workoutViewModel.exerciseEditorState.collectAsStateWithLifecycle()
    val blockEditorState by workoutViewModel.blockEditorState.collectAsStateWithLifecycle()
    val importExportState by workoutViewModel.importExportState.collectAsStateWithLifecycle()
    val appEffectQueue by workoutViewModel.appEffectQueue.collectAsStateWithLifecycle()
    val settings = settingsState.settings
    val view = LocalView.current
    val context = LocalContext.current
    val toneGenerator =
        remember(context) {
            ToneGenerator(AudioManager.STREAM_MUSIC, 35)
        }

    DisposableEffect(toneGenerator) {
        onDispose { toneGenerator.release() }
    }

    LaunchedEffect(appEffectQueue.pending) {
        appEffectQueue.pending.firstOrNull()?.let { queued ->
            when (val effect = queued.effect) {
                is AppEffect.OpenRelease,
                is AppEffect.OpenInstaller,
                -> workoutViewModel.handleAppEffect(effect)
                is AppEffect.PlayTone ->
                    when (effect.tone) {
                        ToneKind.Phase ->
                            toneGenerator.startTone(ToneGenerator.TONE_PROP_BEEP, PHASE_BEEP_MILLIS)
                        ToneKind.Countdown ->
                            toneGenerator.startTone(ToneGenerator.TONE_PROP_ACK, COUNTDOWN_TICK_MILLIS)
                    }
            }
            workoutViewModel.consumeAppEffect(queued.id)
        }
    }

    DisposableEffect(view, destination, settings.keepScreenOnDuringWorkout) {
        view.keepScreenOn = destination == AppDestination.Workout && settings.keepScreenOnDuringWorkout
        onDispose { view.keepScreenOn = false }
    }

    when (val screen = destination) {
        AppDestination.Home ->
            HomeScreen(
                blocks = libraryState.blocks,
                message = libraryState.message,
                onStartBlock = { workoutViewModel.onAction(AppAction.OpenBlockPreview(it)) },
                onCreateBlock = { workoutViewModel.onAction(AppAction.CreateBlock) },
                onEditBlock = { workoutViewModel.onAction(AppAction.EditBlock(it)) },
                onDeleteBlock = { workoutViewModel.onAction(AppAction.DeleteBlock(it)) },
                onOpenLibrary = { workoutViewModel.onAction(AppAction.OpenExerciseLibrary) },
                onOpenSettings = { workoutViewModel.onAction(AppAction.OpenSettings) },
                onOpenImportExport = { workoutViewModel.onAction(AppAction.OpenImportExport) },
                onClearMessage = { workoutViewModel.onAction(AppAction.ClearMessage) },
            )

        AppDestination.Settings ->
            SettingsScreen(
                appVersion = workoutViewModel.appVersion,
                settings = settings,
                updateState = settingsState.updateState,
                onSettingsChange = { workoutViewModel.onAction(AppAction.SettingsChanged(it)) },
                onCheckForUpdates = { workoutViewModel.onAction(AppAction.CheckForUpdates) },
                onInstallUpdate = { workoutViewModel.onAction(AppAction.InstallUpdate) },
                onOpenRelease = { workoutViewModel.onAction(AppAction.OpenRelease(it)) },
                onOpenImportExport = { workoutViewModel.onAction(AppAction.OpenImportExport) },
                onBack = { workoutViewModel.onAction(AppAction.GoHome) },
            )

        AppDestination.ImportExport ->
            ImportExportScreen(
                exercises = libraryState.exercises,
                blocks = libraryState.blocks,
                state = importExportState,
                onSelectionChanged = { type, id, selected ->
                    workoutViewModel.onAction(AppAction.ImportExportSelectionChanged(type, id, selected))
                },
                onExport = { workoutViewModel.onAction(AppAction.ImportExportExportRequested(it)) },
                onExportRequestHandled = {
                    workoutViewModel.onAction(AppAction.ImportExportExportHandled)
                },
                onImportJsonSelected = {
                    workoutViewModel.onAction(AppAction.ImportExportJsonSelected(it))
                },
                onChoiceChanged = { type, importedId, choice, applyToRemaining ->
                    workoutViewModel.onAction(
                        AppAction.ImportExportChoiceChanged(type, importedId, choice, applyToRemaining),
                    )
                },
                onConfirmImport = { workoutViewModel.onAction(AppAction.ImportExportConfirmed) },
                onCancelImport = { workoutViewModel.onAction(AppAction.ImportExportCancelled) },
                onError = { workoutViewModel.onAction(AppAction.ImportExportErrorShown(it)) },
                onBack = { workoutViewModel.onAction(AppAction.CloseImportExport) },
            )

        AppDestination.ExerciseLibrary ->
            ExerciseLibraryScreen(
                exercises = libraryState.exercises,
                message = libraryState.message,
                onCreate = { workoutViewModel.onAction(AppAction.CreateExercise) },
                onEdit = { workoutViewModel.onAction(AppAction.EditExercise(it)) },
                onDelete = { workoutViewModel.onAction(AppAction.DeleteExercise(it)) },
                onBack = { workoutViewModel.onAction(AppAction.GoHome) },
                onClearMessage = { workoutViewModel.onAction(AppAction.ClearMessage) },
            )

        is AppDestination.BlockPreview ->
            BlockPreviewScreen(
                block = libraryState.blocks.firstOrNull { it.id == screen.blockId },
                exercises = libraryState.exercises,
                message = libraryState.message,
                onBack = { workoutViewModel.onAction(AppAction.GoHome) },
                onStart = { workoutViewModel.onAction(AppAction.StartWorkout(it)) },
                onEdit = { workoutViewModel.onAction(AppAction.EditBlock(it)) },
            )

        is AppDestination.ExerciseEditor ->
            ExerciseEditorScreen(
                state = exerciseEditorState,
                message = libraryState.message,
                onAction = workoutViewModel::onAction,
            )

        is AppDestination.BlockEditor ->
            BlockEditorScreen(
                state = blockEditorState,
                exercises = libraryState.exercises,
                message = libraryState.message,
                onAction = workoutViewModel::onAction,
            )

        AppDestination.Workout ->
            when (val state = workoutState) {
                is WorkoutUiState.Preparing ->
                    PreparingScreen(
                        state = state,
                        onPause = { workoutViewModel.onAction(AppAction.PauseWorkout) },
                    )

                is WorkoutUiState.Exercising -> {
                    ExerciseScreen(
                        state = state,
                        onFinish = { workoutViewModel.onAction(AppAction.FinishWorkout) },
                        onPause = { workoutViewModel.onAction(AppAction.PauseWorkout) },
                    )
                }

                is WorkoutUiState.Resting ->
                    RestScreen(
                        state = state,
                        onSkip = { workoutViewModel.onAction(AppAction.SkipWorkoutRest) },
                        onSelectNextExercise = {
                            workoutViewModel.onAction(
                                AppAction.SelectNextWorkoutExercise(it),
                            )
                        },
                    )

                is WorkoutUiState.Paused ->
                    PausedScreen(
                        state = state,
                        onResume = { workoutViewModel.onAction(AppAction.ResumeWorkout) },
                        onCancelResume = { workoutViewModel.onAction(AppAction.CancelWorkoutResume) },
                        onSelectNextExercise = {
                            workoutViewModel.onAction(
                                AppAction.SelectNextWorkoutExercise(it),
                            )
                        },
                    )

                WorkoutUiState.Finished ->
                    FinishedScreen(
                        onReturn = { workoutViewModel.onAction(AppAction.FinishWorkout) },
                    )

                null -> Unit
            }
    }
}

private const val PHASE_BEEP_MILLIS = 120
private const val COUNTDOWN_TICK_MILLIS = 55
