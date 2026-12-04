package ru.projectworkout.kinetimer.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ru.projectworkout.kinetimer.R
import ru.projectworkout.kinetimer.domain.model.Exercise
import ru.projectworkout.kinetimer.ui.AppAction
import ru.projectworkout.kinetimer.ui.BlockEditorUiState

@Composable
fun BlockEditorScreen(
    state: BlockEditorUiState,
    exercises: List<Exercise>,
    message: Int?,
    onAction: (AppAction) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TextButton(onClick = { onAction(AppAction.GoHome) }) {
            Text(stringResource(R.string.common_back_home))
        }
        Text(
            stringResource(if (state.blockId == null) R.string.block_create_title else R.string.block_edit_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
        )
        OutlinedTextField(
            value = state.name,
            onValueChange = { onAction(AppAction.BlockNameChanged(it)) },
            label = { Text(stringResource(R.string.block_name_label)) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )
        Text(stringResource(R.string.block_select_exercises))
        if (exercises.isEmpty()) {
            Text(stringResource(R.string.block_library_empty))
        } else {
            exercises.forEach { exercise ->
                val selected = exercise.id in state.selectedExerciseIds
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = selected,
                        onCheckedChange = { checked ->
                            onAction(AppAction.BlockExerciseSelectionChanged(exercise.id, checked))
                        },
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            localizedExerciseName(exercise),
                            fontWeight = FontWeight.Medium,
                        )
                        Text(stringResource(R.string.exercise_sets_reps, exercise.sets, exercise.repetitions))
                    }
                    if (selected) {
                        Text(
                            "${state.selectedExerciseIds.indexOf(exercise.id) + 1}",
                            modifier = Modifier.padding(horizontal = 12.dp),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }
        state.validationMessage?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
        message?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
        Button(
            onClick = { onAction(AppAction.SaveBlockDraft) },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.block_save))
        }
    }
}
