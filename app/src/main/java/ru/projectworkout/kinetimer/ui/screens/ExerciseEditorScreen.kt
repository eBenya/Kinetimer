package ru.projectworkout.kinetimer.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import ru.projectworkout.kinetimer.R
import ru.projectworkout.kinetimer.ui.AppAction
import ru.projectworkout.kinetimer.ui.ExerciseEditorUiState

@Composable
fun ExerciseEditorScreen(
    state: ExerciseEditorUiState,
    message: Int?,
    onAction: (AppAction) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TextButton(onClick = { onAction(AppAction.OpenExerciseLibrary) }) {
            Text(stringResource(R.string.common_back_exercises))
        }
        Text(
            stringResource(if (state.exerciseId == null) R.string.exercise_create_title else R.string.exercise_edit_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
        )
        OutlinedTextField(
            value = state.name,
            onValueChange = { onAction(AppAction.ExerciseNameChanged(it)) },
            label = { Text(stringResource(R.string.common_name)) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )
        OutlinedTextField(
            value = state.technique,
            onValueChange = { onAction(AppAction.ExerciseTechniqueChanged(it)) },
            label = { Text(stringResource(R.string.exercise_technique_label)) },
            modifier = Modifier.fillMaxWidth(),
            minLines = 3,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(
                value = state.sets,
                onValueChange = { onAction(AppAction.ExerciseSetsChanged(it)) },
                label = { Text(stringResource(R.string.exercise_sets_label)) },
                modifier = Modifier.weight(1f),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
            )
            OutlinedTextField(
                value = state.repetitions,
                onValueChange = { onAction(AppAction.ExerciseRepetitionsChanged(it)) },
                label = { Text(stringResource(R.string.exercise_repetitions_label)) },
                modifier = Modifier.weight(1f),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
            )
        }
        Text(stringResource(R.string.exercise_phases_title), style = MaterialTheme.typography.titleLarge)
        state.phases.forEachIndexed { index, phase ->
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = phase.title,
                    onValueChange = { onAction(AppAction.ExercisePhaseTitleChanged(index, it)) },
                    label = { Text(stringResource(R.string.exercise_phase_label, index + 1)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = phase.seconds,
                        onValueChange = { onAction(AppAction.ExercisePhaseSecondsChanged(index, it)) },
                        label = { Text(stringResource(R.string.exercise_phase_duration)) },
                        modifier = Modifier.weight(1f),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                    )
                    if (state.phases.size > 1) {
                        TextButton(onClick = { onAction(AppAction.ExercisePhaseRemoved(index)) }) {
                            Text(stringResource(R.string.exercise_phase_delete))
                        }
                    }
                }
            }
        }
        OutlinedButton(
            onClick = { onAction(AppAction.ExercisePhaseAdded) },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.exercise_phase_add))
        }

        state.validationMessage?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
        message?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
        Button(
            onClick = { onAction(AppAction.SaveExerciseDraft) },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.exercise_save))
        }
    }
}
