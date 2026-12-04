package ru.projectworkout.kinetimer.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import ru.projectworkout.kinetimer.data.ImportCandidate
import ru.projectworkout.kinetimer.data.ImportConflict
import ru.projectworkout.kinetimer.data.ImportConflictChoice
import ru.projectworkout.kinetimer.data.ImportPreview
import ru.projectworkout.kinetimer.data.LibraryExchangeDocument
import ru.projectworkout.kinetimer.data.LibraryRecordType

class ImportExportUiReducerTest {
    @Test
    fun filePreviewWaitsForConfirmationAndCopyCanApplyToRemainingConflicts() {
        val preview =
            ImportPreview(
                document = LibraryExchangeDocument(emptyList(), emptyList()),
                conflicts =
                    listOf(
                        ImportConflict(
                            LibraryRecordType.Exercise,
                            "exercise-a",
                            "Squat",
                            listOf(ImportCandidate("local-a", "Squat", 100)),
                        ),
                        ImportConflict(
                            LibraryRecordType.Exercise,
                            "exercise-b",
                            "Lunge",
                            listOf(ImportCandidate("local-b", "Lunge", 100)),
                        ),
                    ),
                identicalExercises = 0,
                identicalBlocks = 0,
            )

        var state =
            ImportExportUiReducer.reduce(
                ImportExportUiState(),
                ImportExportUiAction.PreviewReady(preview),
            )
        assertEquals(preview, state.preview)

        state =
            ImportExportUiReducer.reduce(
                state,
                ImportExportUiAction.ChoiceChanged(
                    LibraryRecordType.Exercise,
                    "exercise-a",
                    ImportConflictChoice.Copy,
                    applyToRemaining = true,
                ),
            )

        assertEquals(ImportConflictChoice.Copy, state.choices.exercises["exercise-a"])
        assertEquals(ImportConflictChoice.Copy, state.choices.exercises["exercise-b"])
        assertEquals(preview, state.preview)
    }
}
