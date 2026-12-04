package ru.projectworkout.kinetimer.ui.screens

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ru.projectworkout.kinetimer.R
import ru.projectworkout.kinetimer.data.ImportConflict
import ru.projectworkout.kinetimer.data.ImportConflictChoice
import ru.projectworkout.kinetimer.data.LibraryRecordType
import ru.projectworkout.kinetimer.domain.model.Exercise
import ru.projectworkout.kinetimer.domain.model.WorkoutBlock
import ru.projectworkout.kinetimer.ui.ExportRequestMode
import ru.projectworkout.kinetimer.ui.ImportExportUiState

@Composable
fun ImportExportScreen(
    exercises: List<Exercise>,
    blocks: List<WorkoutBlock>,
    state: ImportExportUiState,
    onSelectionChanged: (LibraryRecordType, String, Boolean) -> Unit,
    onExport: (ExportRequestMode) -> Unit,
    onExportRequestHandled: () -> Unit,
    onImportJsonSelected: (String) -> Unit,
    onChoiceChanged: (LibraryRecordType, String, ImportConflictChoice, Boolean) -> Unit,
    onConfirmImport: () -> Unit,
    onCancelImport: () -> Unit,
    onError: (Int) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pendingSaveJson by remember { mutableStateOf<String?>(null) }
    var applyToRemaining by remember(state.preview) { mutableStateOf(false) }

    val saveLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
            val json = pendingSaveJson
            pendingSaveJson = null
            if (uri != null && json != null) {
                scope.launch {
                    try {
                        withContext(Dispatchers.IO) {
                            val output = context.contentResolver.openOutputStream(uri)
                                ?: throw IOException("Could not open the selected destination.")
                            output.bufferedWriter(Charsets.UTF_8).use { it.write(json) }
                        }
                    } catch (exception: IOException) {
                        onError(R.string.error_save_export)
                    } catch (exception: SecurityException) {
                        onError(R.string.error_save_export)
                    }
                }
            }
        }

    val importLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            if (uri != null) {
                scope.launch {
                    try {
                        val json =
                            withContext(Dispatchers.IO) {
                                val input = context.contentResolver.openInputStream(uri)
                                    ?: throw IOException("Could not open the selected file.")
                                input.bufferedReader(Charsets.UTF_8).use { it.readText() }
                            }
                        onImportJsonSelected(json)
                    } catch (exception: IOException) {
                        onError(R.string.error_import_export)
                    } catch (exception: SecurityException) {
                        onError(R.string.error_import_export)
                    }
                }
            }
        }

    LaunchedEffect(state.exportRequest?.id) {
        val request = state.exportRequest ?: return@LaunchedEffect
        try {
            when (request.mode) {
                ExportRequestMode.Save -> {
                    pendingSaveJson = request.json
                    saveLauncher.launch("kinetimer-library.json")
                }
                ExportRequestMode.Share -> {
                    val file =
                        withContext(Dispatchers.IO) {
                            val directory = File(context.cacheDir, "exports")
                            if (!directory.exists() && !directory.mkdirs()) {
                                throw IOException("Could not create export cache directory.")
                            }
                            File(directory, "kinetimer-library-${request.id}.json").apply {
                                writeText(request.json, Charsets.UTF_8)
                            }
                        }
                    val uri =
                        FileProvider.getUriForFile(
                            context,
                            "${context.packageName}.fileprovider",
                            file,
                        )
                    val shareIntent =
                        Intent(Intent.ACTION_SEND).apply {
                            type = "application/json"
                            putExtra(Intent.EXTRA_STREAM, uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                    context.startActivity(Intent.createChooser(shareIntent, context.getString(R.string.import_export_share)))
                }
            }
        } catch (exception: IOException) {
            onError(R.string.error_share_export)
        } catch (exception: SecurityException) {
            onError(R.string.error_share_export)
        } catch (exception: ActivityNotFoundException) {
            onError(R.string.error_share_export)
        } catch (exception: IllegalArgumentException) {
            onError(R.string.error_share_export)
        } finally {
            onExportRequestHandled()
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TextButton(onClick = onBack) { Text(stringResource(R.string.import_export_back)) }
        Text(
            stringResource(R.string.import_export_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
        )
        Text(stringResource(R.string.import_export_description))

        OutlinedButton(
            onClick = {
                exercises.forEach { onSelectionChanged(LibraryRecordType.Exercise, it.id, true) }
                blocks.forEach { onSelectionChanged(LibraryRecordType.Block, it.id, true) }
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.import_export_select_all))
        }

        Text(stringResource(R.string.import_export_exercises), style = MaterialTheme.typography.titleLarge)
        exercises.forEach { exercise ->
            SelectionRow(
                title = localizedExerciseName(exercise),
                selected = exercise.id in state.selectedExerciseIds,
                onSelected = { onSelectionChanged(LibraryRecordType.Exercise, exercise.id, it) },
            )
        }

        Text(stringResource(R.string.import_export_blocks), style = MaterialTheme.typography.titleLarge)
        blocks.forEach { block ->
            SelectionRow(
                title = localizedBlockName(block),
                selected = block.id in state.selectedBlockIds,
                onSelected = { onSelectionChanged(LibraryRecordType.Block, block.id, it) },
            )
        }

        val hasSelection = state.selectedExerciseIds.isNotEmpty() || state.selectedBlockIds.isNotEmpty()
        OutlinedButton(
            onClick = { onExport(ExportRequestMode.Share) },
            enabled = hasSelection,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.import_export_share))
        }
        OutlinedButton(
            onClick = { onExport(ExportRequestMode.Save) },
            enabled = hasSelection,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.import_export_save))
        }
        Button(
            onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.import_export_import))
        }

        state.errorMessage?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
        state.importSummary?.let {
            Text(
                stringResource(
                    R.string.import_export_success,
                    it.importedExercises,
                    it.importedBlocks,
                ),
                color = MaterialTheme.colorScheme.primary,
            )
        }

        state.preview?.let { preview ->
            val alreadyPresent = preview.identicalExercises + preview.identicalBlocks
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.import_export_preview), style = MaterialTheme.typography.titleLarge)
                    Text(
                        stringResource(
                            R.string.import_export_summary,
                            preview.document.exercises.size,
                            preview.document.blocks.size,
                            alreadyPresent,
                        ),
                    )
                }
            }
            if (preview.conflicts.isNotEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = applyToRemaining,
                        onCheckedChange = { applyToRemaining = it },
                    )
                    Text(stringResource(R.string.import_export_apply_remaining))
                }
                preview.conflicts.forEach { conflict ->
                    ConflictCard(
                        conflict = conflict,
                        selectedChoice =
                            when (conflict.type) {
                                LibraryRecordType.Exercise -> state.choices.exercises[conflict.importedId]
                                LibraryRecordType.Block -> state.choices.blocks[conflict.importedId]
                            },
                        onChoice = { choice ->
                            onChoiceChanged(conflict.type, conflict.importedId, choice, applyToRemaining)
                        },
                    )
                }
            }
            val choicesComplete =
                preview.conflicts.all { conflict ->
                    when (conflict.type) {
                        LibraryRecordType.Exercise -> conflict.importedId in state.choices.exercises
                        LibraryRecordType.Block -> conflict.importedId in state.choices.blocks
                    }
                }
            Button(
                onClick = onConfirmImport,
                enabled = choicesComplete,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.import_export_confirm))
            }
            TextButton(onClick = onCancelImport) {
                Text(stringResource(R.string.import_export_cancel))
            }
        }
    }
}

@Composable
private fun SelectionRow(
    title: String,
    selected: Boolean,
    onSelected: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = selected, onCheckedChange = onSelected)
        Text(title, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun ConflictCard(
    conflict: ImportConflict,
    selectedChoice: ImportConflictChoice?,
    onChoice: (ImportConflictChoice) -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                stringResource(R.string.import_export_conflict, conflict.importedName),
                style = MaterialTheme.typography.titleMedium,
            )
            conflict.candidates.forEach { candidate ->
                Text(
                    stringResource(
                        R.string.import_export_candidate,
                        candidate.name,
                        candidate.similarityPercent,
                    ),
                )
                OutlinedButton(
                    onClick = { onChoice(ImportConflictChoice.Replace(candidate.id)) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.import_export_replace, candidate.name))
                }
            }
            Button(
                onClick = { onChoice(ImportConflictChoice.Copy) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.import_export_copy))
            }
            if (selectedChoice != null) {
                val selectionLabel =
                    when (selectedChoice) {
                        ImportConflictChoice.Copy -> stringResource(R.string.import_export_copy)
                        is ImportConflictChoice.Replace ->
                            stringResource(
                                R.string.import_export_replace,
                                conflict.candidates.firstOrNull { it.id == selectedChoice.candidateId }?.name.orEmpty(),
                            )
                    }
                Text(selectionLabel, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}
