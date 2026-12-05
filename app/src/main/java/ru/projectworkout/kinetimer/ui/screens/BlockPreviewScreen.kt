package ru.projectworkout.kinetimer.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import ru.projectworkout.kinetimer.R
import ru.projectworkout.kinetimer.domain.model.Exercise
import ru.projectworkout.kinetimer.domain.model.LibraryRecordOrigin
import ru.projectworkout.kinetimer.domain.model.MovementPhase
import ru.projectworkout.kinetimer.domain.model.WorkoutBlock

@Composable
fun BlockPreviewScreen(
    block: WorkoutBlock?,
    exercises: List<Exercise>,
    message: Int?,
    onBack: () -> Unit,
    onStart: (String) -> Unit,
    onEdit: (String) -> Unit,
) {
    val exercisesById = remember(exercises) { exercises.associateBy(Exercise::id) }
    val blockExercises = remember(block, exercisesById) {
        block?.exerciseIds?.mapNotNull(exercisesById::get).orEmpty()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onBack) {
                Text(stringResource(R.string.back))
            }
            if (block != null) {
                TextButton(onClick = { onEdit(block.id) }) {
                    Text(stringResource(R.string.common_edit))
                }
            }
        }

        if (message != null) {
            Text(stringResource(message), color = MaterialTheme.colorScheme.error)
        }

        if (block == null) {
            Text(
                text = stringResource(R.string.error_block_not_found),
                color = MaterialTheme.colorScheme.error,
            )
            return@Column
        }

        Text(
            text = localizedBlockName(block),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = pluralStringResource(
                R.plurals.exercise_count,
                blockExercises.size,
                blockExercises.size,
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Button(
            onClick = { onStart(block.id) },
            modifier = Modifier.fillMaxWidth(),
            enabled = blockExercises.isNotEmpty(),
        ) {
            Text(stringResource(R.string.home_choose))
        }

        if (blockExercises.isEmpty()) {
            Text(
                text = stringResource(R.string.error_block_empty),
                color = MaterialTheme.colorScheme.error,
            )
        } else {
            blockExercises.forEachIndexed { index, exercise ->
                ExpandableExercisePreviewCard(
                    index = index + 1,
                    exercise = exercise,
                )
            }
        }
    }
}

@Composable
private fun ExpandableExercisePreviewCard(
    index: Int,
    exercise: Exercise,
) {
    var expanded by remember(exercise.id) { mutableStateOf(false) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded },
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "$index. ${localizedExerciseName(exercise)}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = stringResource(
                            R.string.exercise_sets_reps,
                            exercise.sets,
                            exercise.repetitions,
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = if (expanded) "▲" else "▼",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier.padding(top = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    HorizontalDivider()

                    if (exercise.phases.isNotEmpty()) {
                        Text(
                            text = stringResource(R.string.exercise_phases_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        exercise.phases.forEachIndexed { phaseIndex, phase ->
                            val durationText = stringResource(
                                R.string.duration_format,
                                phase.durationSeconds,
                                stringResource(R.string.duration_seconds_short),
                            )
                            Text(
                                text = stringResource(
                                    R.string.duration_phases,
                                    localizedExercisePhase(exercise, phaseIndex),
                                    durationText,
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }

                    if (exercise.technique.isNotEmpty()) {
                        exercise.technique.forEachIndexed { tipIndex, _ ->
                            Text(
                                text = "•  ${localizedExerciseTip(exercise, tipIndex)}",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun BlockPreviewScreenPreview() {
    val sampleExercises = listOf(
        Exercise(
            id = "ex_1",
            name = "Приседания с собственным весом",
            technique = listOf(
                "Поставьте ноги на ширине плеч",
                "Держите спину прямой, взгляд вперёд",
            ),
            sets = 3,
            repetitions = 12,
            phases = listOf(
                MovementPhase("Опускание вниз", 3),
                MovementPhase("Пауза внизу", 1),
                MovementPhase("Подъём вверх", 2),
            ),
        ),
        Exercise(
            id = "ex_2",
            name = "Подъем прямой ноги лежа",
            technique = listOf("Поднимите прямую ногу без рывка"),
            sets = 2,
            repetitions = 10,
            phases = listOf(
                MovementPhase("Подъем — медленно", 3),
                MovementPhase("Опускание — медленно", 3),
            ),
        ),
    )

    MaterialTheme {
        BlockPreviewScreen(
            block = WorkoutBlock(
                id = "custom_1",
                name = "Утренняя тренировка",
                exerciseIds = listOf("ex_1", "ex_2"),
                origin = LibraryRecordOrigin.CreatedByUser,
            ),
            exercises = sampleExercises,
            message = null,
            onBack = {},
            onStart = {},
            onEdit = {},
        )
    }
}
