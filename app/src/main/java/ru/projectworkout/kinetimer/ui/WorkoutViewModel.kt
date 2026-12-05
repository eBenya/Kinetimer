package ru.projectworkout.kinetimer.ui

import android.app.Application
import android.database.sqlite.SQLiteException
import androidx.appcompat.app.AppCompatDelegate
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.core.os.LocaleListCompat
import java.util.UUID
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ru.projectworkout.kinetimer.R
import ru.projectworkout.kinetimer.data.AppSettingsRepository
import ru.projectworkout.kinetimer.data.ExerciseInUseException
import ru.projectworkout.kinetimer.data.GitHubUpdateRepository
import ru.projectworkout.kinetimer.data.LibraryExchangeCodec
import ru.projectworkout.kinetimer.data.LibraryRecordType
import ru.projectworkout.kinetimer.data.LibraryTransfer
import ru.projectworkout.kinetimer.data.WorkoutLibraryDatabase
import ru.projectworkout.kinetimer.domain.model.AppSettings
import ru.projectworkout.kinetimer.domain.model.Exercise
import ru.projectworkout.kinetimer.domain.model.UpdateState
import ru.projectworkout.kinetimer.domain.model.WorkoutBlock
import ru.projectworkout.kinetimer.domain.model.WorkoutUiState
import ru.projectworkout.kinetimer.domain.workout.WorkoutAction
import ru.projectworkout.kinetimer.domain.workout.WorkoutSession
import ru.projectworkout.kinetimer.domain.workout.WorkoutStateMachine
import ru.projectworkout.kinetimer.domain.workout.WorkoutTiming

class WorkoutViewModel(application: Application) : AndroidViewModel(application) {
    private val database = WorkoutLibraryDatabase(application)
    private val libraryTransfer = LibraryTransfer(database)
    private val settingsRepository = AppSettingsRepository(application)
    private val updateRepository = GitHubUpdateRepository(application)
    val appVersion: String = updateRepository.currentVersion()

    private val _settingsState = MutableStateFlow(SettingsUiState(settingsRepository.load()))
    val settingsState: StateFlow<SettingsUiState> = _settingsState.asStateFlow()

    private val _navigationState = MutableStateFlow(AppNavigationState())
    val navigationState: StateFlow<AppNavigationState> = _navigationState.asStateFlow()

    private val _workoutSession = MutableStateFlow(WorkoutSession())
    val workoutSession: StateFlow<WorkoutSession> = _workoutSession.asStateFlow()

    private val _libraryState = MutableStateFlow(LibraryUiState())
    val libraryState: StateFlow<LibraryUiState> = _libraryState.asStateFlow()

    private val _exerciseEditorState = MutableStateFlow(ExerciseEditorUiState())
    val exerciseEditorState: StateFlow<ExerciseEditorUiState> = _exerciseEditorState.asStateFlow()

    private val _blockEditorState = MutableStateFlow(BlockEditorUiState())
    val blockEditorState: StateFlow<BlockEditorUiState> = _blockEditorState.asStateFlow()

    private val _importExportState = MutableStateFlow(ImportExportUiState())
    val importExportState: StateFlow<ImportExportUiState> = _importExportState.asStateFlow()

    private val _appEffectQueue = MutableStateFlow(AppEffectQueue())
    val appEffectQueue: StateFlow<AppEffectQueue> = _appEffectQueue.asStateFlow()

    private var timerJob: Job? = null
    private var nextExportRequestId = 1L

    init {
        refreshLibrary()
    }

    fun onAction(action: AppAction) {
        when (action) {
            AppAction.OpenExerciseLibrary -> {
                clearMessage()
                clearEditorDrafts()
                updateNavigation(AppNavigationAction.OpenLibrary)
            }

            AppAction.OpenSettings -> {
                clearMessage()
                clearEditorDrafts()
                updateNavigation(AppNavigationAction.OpenSettings)
            }

            AppAction.OpenImportExport -> {
                clearMessage()
                clearEditorDrafts()
                updateImportExport(ImportExportUiAction.Cancelled)
                updateNavigation(AppNavigationAction.OpenImportExport)
            }

            AppAction.CloseImportExport -> {
                updateImportExport(ImportExportUiAction.Cancelled)
                updateNavigation(AppNavigationAction.CloseImportExport)
            }
            is AppAction.OpenBlockPreview -> {
                clearMessage()
                updateNavigation(AppNavigationAction.OpenBlockPreview(action.blockId))
            }

            is AppAction.ImportExportSelectionChanged ->
                updateImportExport(
                    ImportExportUiAction.SelectionChanged(action.type, action.id, action.selected),
                )
            is AppAction.ImportExportExportRequested -> requestLibraryExport(action.mode)
            AppAction.ImportExportExportHandled ->
                updateImportExport(ImportExportUiAction.ExportRequestHandled)
            is AppAction.ImportExportJsonSelected -> previewLibraryImport(action.json)
            is AppAction.ImportExportChoiceChanged ->
                updateImportExport(
                    ImportExportUiAction.ChoiceChanged(
                        action.type,
                        action.importedId,
                        action.choice,
                        action.applyToRemaining,
                    ),
                )
            AppAction.ImportExportConfirmed -> confirmLibraryImport()
            AppAction.ImportExportCancelled ->
                updateImportExport(ImportExportUiAction.Cancelled)
            is AppAction.ImportExportErrorShown ->
                updateImportExport(ImportExportUiAction.ErrorShown(action.message))

            AppAction.CreateExercise -> {
                clearMessage()
                initializeExerciseEditor(exerciseId = null)
                updateNavigation(AppNavigationAction.OpenExerciseEditor(exerciseId = null))
            }

            is AppAction.EditExercise -> {
                clearMessage()
                initializeExerciseEditor(action.exerciseId)
                updateNavigation(AppNavigationAction.OpenExerciseEditor(action.exerciseId))
            }

            AppAction.CreateBlock -> {
                clearMessage()
                initializeBlockEditor(blockId = null)
                updateNavigation(AppNavigationAction.OpenBlockEditor(blockId = null))
            }

            is AppAction.EditBlock -> {
                clearMessage()
                initializeBlockEditor(action.blockId)
                updateNavigation(AppNavigationAction.OpenBlockEditor(action.blockId))
            }

            AppAction.CloseBlockEditor -> {
                clearMessage()
                clearEditorDrafts()
                updateNavigation(AppNavigationAction.CloseBlockEditor)
            }

            AppAction.GoHome -> {
                clearMessage()
                clearEditorDrafts()
                updateNavigation(AppNavigationAction.GoHome)
            }

            AppAction.ClearMessage -> clearMessage()
            AppAction.SaveExerciseDraft -> saveExerciseDraft()
            is AppAction.ExerciseNameChanged ->
                updateExerciseEditor(ExerciseEditorUiAction.NameChanged(action.value))
            is AppAction.ExerciseTechniqueChanged ->
                updateExerciseEditor(ExerciseEditorUiAction.TechniqueChanged(action.value))
            is AppAction.ExerciseSetsChanged ->
                updateExerciseEditor(ExerciseEditorUiAction.SetsChanged(action.value))
            is AppAction.ExerciseRepetitionsChanged ->
                updateExerciseEditor(ExerciseEditorUiAction.RepetitionsChanged(action.value))
            is AppAction.ExercisePhaseTitleChanged ->
                updateExerciseEditor(ExerciseEditorUiAction.PhaseTitleChanged(action.index, action.value))
            is AppAction.ExercisePhaseSecondsChanged ->
                updateExerciseEditor(ExerciseEditorUiAction.PhaseSecondsChanged(action.index, action.value))
            is AppAction.ExercisePhaseRemoved ->
                updateExerciseEditor(ExerciseEditorUiAction.PhaseRemoved(action.index))
            AppAction.ExercisePhaseAdded ->
                updateExerciseEditor(ExerciseEditorUiAction.PhaseAdded())
            is AppAction.DeleteExercise -> deleteExercise(action.exerciseId)
            AppAction.SaveBlockDraft -> saveBlockDraft()
            is AppAction.BlockNameChanged ->
                updateBlockEditor(BlockEditorUiAction.NameChanged(action.value))
            is AppAction.BlockExerciseSelectionChanged ->
                updateBlockEditor(
                    BlockEditorUiAction.ExerciseSelectionChanged(action.exerciseId, action.selected),
                )
            is AppAction.DeleteBlock -> deleteBlock(action.blockId)
            is AppAction.StartWorkout -> startWorkout(action.blockId)
            AppAction.PauseWorkout -> pauseWorkout()
            AppAction.ResumeWorkout -> resumeWorkout()
            AppAction.CancelWorkoutResume -> cancelWorkoutResume()
            is AppAction.SelectNextWorkoutExercise ->
                dispatchWorkout(WorkoutAction.SelectNextExercise(action.exerciseId))
            AppAction.SkipWorkoutRest -> skipWorkoutRest()
            AppAction.FinishWorkout -> finishWorkout()
            is AppAction.SettingsChanged -> updateSettings(action.settings)
            AppAction.CheckForUpdates -> checkForUpdates()
            AppAction.InstallUpdate -> installUpdate()
            is AppAction.OpenRelease -> openRelease(action.url)
        }
    }

    private fun updateSettings(settings: AppSettings) {
        val languageChanged = _settingsState.value.settings.language != settings.language
        settingsRepository.save(settings)
        _settingsState.value =
            SettingsUiReducer.reduce(
                _settingsState.value,
                SettingsUiAction.SettingsChanged(settings),
            )
        if (languageChanged) {
            AppCompatDelegate.setApplicationLocales(
                LocaleListCompat.forLanguageTags(settings.language.preferenceValue),
            )
        }
    }

    private fun updateImportExport(action: ImportExportUiAction) {
        _importExportState.value = ImportExportUiReducer.reduce(_importExportState.value, action)
    }

    private fun requestLibraryExport(mode: ExportRequestMode) {
        val state = _importExportState.value
        viewModelScope.launch {
            try {
                val json =
                    withContext(Dispatchers.IO) {
                        val document =
                            libraryTransfer.export(
                                exerciseIds = state.selectedExerciseIds,
                                blockIds = state.selectedBlockIds,
                            )
                        LibraryExchangeCodec.encode(document)
                    }
                val request =
                    ExportRequest(
                        id = nextExportRequestId++,
                        mode = mode,
                        json = json,
                    )
                updateImportExport(ImportExportUiAction.ExportReady(request))
            } catch (exception: IllegalArgumentException) {
                updateImportExport(ImportExportUiAction.ErrorShown(R.string.error_import_export))
            } catch (exception: SQLiteException) {
                updateImportExport(ImportExportUiAction.ErrorShown(R.string.error_import_export))
            }
        }
    }

    private fun previewLibraryImport(json: String) {
        updateImportExport(ImportExportUiAction.Cancelled)
        viewModelScope.launch {
            try {
                val preview =
                    withContext(Dispatchers.IO) {
                        val document = LibraryExchangeCodec.decode(json)
                        libraryTransfer.preview(
                            document,
                            _settingsState.value.settings.importSimilarityThreshold,
                        )
                    }
                updateImportExport(ImportExportUiAction.PreviewReady(preview))
            } catch (exception: IllegalArgumentException) {
                updateImportExport(ImportExportUiAction.ErrorShown(R.string.error_import_export))
            } catch (exception: SQLiteException) {
                updateImportExport(ImportExportUiAction.ErrorShown(R.string.error_import_export))
            }
        }
    }

    private fun confirmLibraryImport() {
        val state = _importExportState.value
        val preview = state.preview ?: return
        val allConflictsResolved =
            preview.conflicts.all { conflict ->
                when (conflict.type) {
                    LibraryRecordType.Exercise ->
                        conflict.importedId in state.choices.exercises
                    LibraryRecordType.Block ->
                        conflict.importedId in state.choices.blocks
                }
            }
        if (!allConflictsResolved) return

        viewModelScope.launch {
            try {
                val (summary, snapshot) =
                    withContext(Dispatchers.IO) {
                        val result =
                            libraryTransfer.import(
                                document = preview.document,
                                similarityThreshold = _settingsState.value.settings.importSimilarityThreshold,
                                choices = state.choices,
                            )
                        result to database.snapshot()
                    }
                _libraryState.value =
                    LibraryUiReducer.reduce(
                        _libraryState.value,
                        LibraryUiAction.Loaded(snapshot.exercises, snapshot.blocks),
                    )
                updateImportExport(ImportExportUiAction.ImportFinished)
                _importExportState.value = _importExportState.value.copy(importSummary = summary)
            } catch (exception: IllegalArgumentException) {
                updateImportExport(ImportExportUiAction.ErrorShown(R.string.error_import_export))
            } catch (exception: IllegalStateException) {
                updateImportExport(ImportExportUiAction.ErrorShown(R.string.error_import_export))
            } catch (exception: SQLiteException) {
                updateImportExport(ImportExportUiAction.ErrorShown(R.string.error_import_export))
            }
        }
    }

    private fun checkForUpdates() {
        val updateState = _settingsState.value.updateState
        if (updateState is UpdateState.Checking || updateState is UpdateState.Downloading) return
        setUpdateState(UpdateState.Checking)
        viewModelScope.launch {
            try {
                val release = withContext(Dispatchers.IO) { updateRepository.fetchLatestRelease() }
                val currentVersion = updateRepository.currentVersion()
                val versionComparison = compareVersions(release.tag, currentVersion)
                setUpdateState(
                    UpdateState.Result(
                        currentVersion = currentVersion,
                        release = release,
                        updateAvailable =
                            versionComparison?.let { it > 0 }
                                ?: !release.tag.equals(currentVersion, ignoreCase = true),
                        versionComparable = versionComparison != null,
                    ),
                )
            } catch (exception: java.io.IOException) {
                setUpdateState(UpdateState.Error(R.string.error_check_updates))
            } catch (exception: org.json.JSONException) {
                setUpdateState(UpdateState.Error(R.string.error_update_server_response))
            } catch (exception: SecurityException) {
                setUpdateState(UpdateState.Error(R.string.error_update_connection))
            }
        }
    }

    private fun installUpdate() {
        val result =
            when (val state = _settingsState.value.updateState) {
                is UpdateState.Result -> state
                is UpdateState.InstallPermissionRequired -> state.result
                else -> return
            }
        if (!result.updateAvailable || _settingsState.value.updateState is UpdateState.Downloading) return
        setUpdateState(UpdateState.Downloading)
        viewModelScope.launch {
            try {
                val apk = withContext(Dispatchers.IO) { updateRepository.downloadApk(result.release) }
                enqueueAppEffect(AppEffect.OpenInstaller(apk.absolutePath))
                setUpdateState(result)
            } catch (exception: java.io.IOException) {
                setUpdateState(UpdateState.Error(R.string.error_download_update))
            } catch (exception: SecurityException) {
                setUpdateState(UpdateState.Error(R.string.error_open_installer))
            } catch (exception: android.content.ActivityNotFoundException) {
                setUpdateState(UpdateState.Error(R.string.error_no_installer))
            }
        }
    }

    private fun openRelease(url: String) {
        enqueueAppEffect(AppEffect.OpenRelease(url))
    }

    fun handleAppEffect(effect: AppEffect) {
        when (effect) {
            is AppEffect.OpenRelease -> openReleasePlatform(effect.url)
            is AppEffect.OpenInstaller -> openInstallerPlatform(effect.apkPath)
            is AppEffect.PlayTone -> Unit
        }
    }

    fun consumeAppEffect(id: Long) {
        _appEffectQueue.value =
            AppEffectQueueReducer.reduce(_appEffectQueue.value, AppEffectQueueAction.Consume(id))
    }

    private fun openReleasePlatform(url: String) {
        try {
            val intent =
                android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            getApplication<Application>().startActivity(intent)
        } catch (exception: android.content.ActivityNotFoundException) {
            setUpdateState(UpdateState.Error(R.string.error_open_release))
        }
    }

    private fun openInstallerPlatform(apkPath: String) {
        val apk = File(apkPath)
        try {
            if (!updateRepository.openInstaller(apk)) {
                val result = (_settingsState.value.updateState as? UpdateState.Result)
                if (result != null) {
                    setUpdateState(
                        UpdateState.InstallPermissionRequired(
                            result = result,
                            messageResId = R.string.error_update_install_permission,
                        ),
                    )
                }
            }
        } catch (exception: SecurityException) {
            setUpdateState(UpdateState.Error(R.string.error_open_installer))
        } catch (exception: android.content.ActivityNotFoundException) {
            setUpdateState(UpdateState.Error(R.string.error_no_installer))
        }
    }

    private fun setUpdateState(updateState: UpdateState) {
        _settingsState.value =
            SettingsUiReducer.reduce(
                _settingsState.value,
                SettingsUiAction.UpdateStateChanged(updateState),
            )
    }

    private fun initializeExerciseEditor(exerciseId: String?) {
        val exercise = _libraryState.value.exercises.firstOrNull { it.id == exerciseId }
        _exerciseEditorState.value =
            ExerciseEditorUiReducer.reduce(
                _exerciseEditorState.value,
                ExerciseEditorUiAction.Initialized(
                    exerciseId = exerciseId,
                    exercise = exercise,
                    defaultPhaseTitle = getApplication<Application>().getString(R.string.exercise_default_phase),
                ),
            )
    }

    private fun initializeBlockEditor(blockId: String?) {
        val block = _libraryState.value.blocks.firstOrNull { it.id == blockId }
        _blockEditorState.value =
            BlockEditorUiReducer.reduce(
                _blockEditorState.value,
                BlockEditorUiAction.Initialized(blockId = blockId, block = block),
            )
    }

    private fun updateExerciseEditor(action: ExerciseEditorUiAction) {
        _exerciseEditorState.value = ExerciseEditorUiReducer.reduce(_exerciseEditorState.value, action)
    }

    private fun updateBlockEditor(action: BlockEditorUiAction) {
        _blockEditorState.value = BlockEditorUiReducer.reduce(_blockEditorState.value, action)
    }

    private fun updateNavigation(action: AppNavigationAction) {
        _navigationState.value = AppNavigationReducer.reduce(_navigationState.value, action)
    }

    private fun clearEditorDrafts() {
        _exerciseEditorState.value =
            ExerciseEditorUiReducer.reduce(_exerciseEditorState.value, ExerciseEditorUiAction.Cleared)
        _blockEditorState.value =
            BlockEditorUiReducer.reduce(_blockEditorState.value, BlockEditorUiAction.Cleared)
    }

    private fun saveExerciseDraft() {
        val draft = _exerciseEditorState.value
        val result = draft.toExerciseResult()
        val validationMessage = when (result) {
            is ExerciseDraftResult.Valid -> null
            is ExerciseDraftResult.Invalid ->
                when (result.reason) {
                    ExerciseDraftResult.Reason.Name -> R.string.exercise_validation_name
                    ExerciseDraftResult.Reason.Sets -> R.string.exercise_validation_sets
                    ExerciseDraftResult.Reason.Repetitions -> R.string.exercise_validation_repetitions
                    ExerciseDraftResult.Reason.Phases -> R.string.exercise_validation_phases
                }
        }
        updateExerciseEditor(ExerciseEditorUiAction.ValidationChanged(validationMessage))
        if (result !is ExerciseDraftResult.Valid) return

        val exercise = result.exercise.copy(id = draft.exerciseId ?: "custom-${UUID.randomUUID()}")
        performDatabaseOperation(
            operation = { database.saveExercise(exercise) },
            onSuccess = {
                clearEditorDrafts()
                updateNavigation(AppNavigationAction.OpenLibrary)
            },
        )
    }

    private fun deleteExercise(exerciseId: String) {
        performDatabaseOperation(operation = { database.deleteExercise(exerciseId) })
    }

    private fun saveBlockDraft() {
        val draft = _blockEditorState.value
        val validationMessage =
            when {
                draft.name.isBlank() -> R.string.block_validation_name
                draft.selectedExerciseIds.isEmpty() -> R.string.block_validation_exercises
                else -> null
            }
        updateBlockEditor(BlockEditorUiAction.ValidationChanged(validationMessage))
        if (validationMessage != null) return

        val block =
            WorkoutBlock(
                id = draft.blockId ?: UUID.randomUUID().toString(),
                name = draft.name.trim(),
                exerciseIds = draft.selectedExerciseIds,
            )
        performDatabaseOperation(
            operation = { database.saveBlock(block) },
            onSuccess = {
                clearEditorDrafts()
                updateNavigation(AppNavigationAction.CloseBlockEditor)
            },
        )
    }

    private fun deleteBlock(blockId: String) {
        performDatabaseOperation(operation = { database.deleteBlock(blockId) })
    }

    private fun startWorkout(blockId: String) {
        clearMessage()
        viewModelScope.launch {
            try {
                val (block, allExercises) =
                    withContext(Dispatchers.IO) {
                        val selectedBlock = database.getBlocks().firstOrNull { it.id == blockId }
                        selectedBlock to database.getExercises().associateBy(Exercise::id)
                    }
                if (block == null) {
                    showMessage(R.string.error_block_not_found)
                    return@launch
                }
                val sequence = block.exerciseIds.mapNotNull(allExercises::get)
                if (sequence.isEmpty()) {
                    showMessage(R.string.error_block_empty)
                    return@launch
                }
                dispatchWorkout(WorkoutAction.Start(sequence))
                updateNavigation(
                    AppNavigationAction.StartWorkout(
                        workoutActive = _workoutSession.value.uiState != null,
                    ),
                )
                startTimer()
            } catch (exception: IllegalArgumentException) {
                showMessage(R.string.error_start_workout)
            } catch (exception: SQLiteException) {
                showMessage(R.string.error_read_workout)
            }
        }
    }

    private fun skipWorkoutRest() {
        timerJob?.cancel()
        val next = dispatchWorkout(WorkoutAction.SkipRest)
        if (next.uiState is WorkoutUiState.Exercising ||
            next.uiState is WorkoutUiState.Preparing ||
            next.uiState is WorkoutUiState.Resting
        ) {
            startTimer()
        }
    }

    private fun pauseWorkout() {
        timerJob?.cancel()
        dispatchWorkout(WorkoutAction.Pause)
    }

    private fun resumeWorkout() {
        val next = dispatchWorkout(WorkoutAction.Resume)
        if (next.uiState is WorkoutUiState.Paused ||
            next.uiState is WorkoutUiState.Exercising ||
            next.uiState is WorkoutUiState.Preparing
        ) {
            startTimer()
        }
    }

    private fun cancelWorkoutResume() {
        timerJob?.cancel()
        dispatchWorkout(WorkoutAction.CancelResume)
    }

    private fun finishWorkout() {
        timerJob?.cancel()
        dispatchWorkout(WorkoutAction.Finish)
        updateNavigation(AppNavigationAction.FinishWorkout)
    }

    private fun clearMessage() {
        _libraryState.value = LibraryUiReducer.reduce(_libraryState.value, LibraryUiAction.ClearMessage)
    }

    private fun showMessage(message: Int) {
        _libraryState.value = LibraryUiReducer.reduce(_libraryState.value, LibraryUiAction.MessageShown(message))
    }

    private fun enqueueAppEffect(effect: AppEffect) {
        _appEffectQueue.value =
            AppEffectQueueReducer.reduce(_appEffectQueue.value, AppEffectQueueAction.Enqueue(effect))
    }

    override fun onCleared() {
        timerJob?.cancel()
        database.close()
        super.onCleared()
    }

    private fun refreshLibrary() {
        viewModelScope.launch {
            try {
                val (loadedExercises, loadedBlocks) =
                    withContext(Dispatchers.IO) {
                        database.getExercises() to database.getBlocks()
                    }
                _libraryState.value =
                    LibraryUiReducer.reduce(
                        _libraryState.value,
                        LibraryUiAction.Loaded(
                            exercises = loadedExercises,
                            blocks = loadedBlocks,
                        ),
                    )
            } catch (exception: SQLiteException) {
                showMessage(R.string.error_load_library)
            }
        }
    }

    private fun performDatabaseOperation(
        operation: suspend () -> Unit,
        onSuccess: () -> Unit = {},
    ) {
        clearMessage()
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { operation() }
                val (loadedExercises, loadedBlocks) =
                    withContext(Dispatchers.IO) {
                        database.getExercises() to database.getBlocks()
                    }
                _libraryState.value =
                    LibraryUiReducer.reduce(
                        _libraryState.value,
                        LibraryUiAction.Loaded(
                            exercises = loadedExercises,
                            blocks = loadedBlocks,
                        ),
                    )
                onSuccess()
            } catch (exception: ExerciseInUseException) {
                showMessage(R.string.error_exercise_in_use)
            } catch (exception: IllegalArgumentException) {
                showMessage(R.string.error_check_input)
            } catch (exception: IllegalStateException) {
                showMessage(R.string.error_action_unavailable)
            } catch (exception: SQLiteException) {
                showMessage(R.string.error_save_data)
            }
        }
    }

    private fun startTimer() {
        timerJob?.cancel()
        timerJob =
            viewModelScope.launch {
                while (true) {
                    delay(1_000)
                    when (val state = dispatchWorkout(WorkoutAction.Tick).uiState) {
                        null, WorkoutUiState.Finished -> return@launch
                        is WorkoutUiState.Paused ->
                            if (state.resumeSecondsLeft == null) return@launch
                        is WorkoutUiState.Resting ->
                            if (state.requiresConfirmation && state.secondsLeft == 0) return@launch
                        else -> Unit
                    }
                }
            }
    }

    private fun dispatchWorkout(action: WorkoutAction): WorkoutSession {
        val previous = _workoutSession.value.uiState
        val next =
            WorkoutStateMachine.reduce(
                session = _workoutSession.value,
                action = action,
                timing =
                    WorkoutTiming(
                        preparationSeconds = _settingsState.value.settings.preparationSeconds,
                        setRestSeconds = _settingsState.value.settings.setRestSeconds,
                        exerciseRestSeconds = _settingsState.value.settings.exerciseRestSeconds,
                    ),
            )
        _workoutSession.value = next
        if (_settingsState.value.settings.soundEnabled) {
            val nextState = next.uiState
            if (nextState is WorkoutUiState.Exercising) {
                val phaseChanged =
                    previous is WorkoutUiState.Exercising &&
                        nextState.phaseTransitionCount > previous.phaseTransitionCount
                if (phaseChanged) {
                    enqueueAppEffect(AppEffect.PlayTone(ToneKind.Phase))
                } else if (nextState.secondsLeft in 1..3) {
                    enqueueAppEffect(AppEffect.PlayTone(ToneKind.Countdown))
                }
            }
        }
        return next
    }

    private fun compareVersions(
        releaseTag: String,
        currentVersion: String,
    ): Int? {
        val releaseNumbers = releaseTag.removePrefix("v").removePrefix("V").numericVersionParts()
        val currentNumbers = currentVersion.removePrefix("v").removePrefix("V").numericVersionParts()
        if (releaseNumbers == null || currentNumbers == null) return null
        val partCount = maxOf(releaseNumbers.size, currentNumbers.size)
        for (index in 0 until partCount) {
            val releasePart = releaseNumbers.getOrElse(index) { 0 }
            val currentPart = currentNumbers.getOrElse(index) { 0 }
            if (releasePart != currentPart) return releasePart.compareTo(currentPart)
        }
        return 0
    }
    private fun String.numericVersionParts(): List<Int>? {
        if (!matches(Regex("\\d+(\\.\\d+)*"))) return null
        return split('.').map(String::toInt)
    }

}
