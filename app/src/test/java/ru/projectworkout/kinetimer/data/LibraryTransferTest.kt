package ru.projectworkout.kinetimer.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Test
import ru.projectworkout.kinetimer.domain.model.Exercise
import ru.projectworkout.kinetimer.domain.model.LibraryRecordOrigin
import ru.projectworkout.kinetimer.domain.model.MovementPhase
import ru.projectworkout.kinetimer.domain.model.WorkoutBlock

class LibraryTransferTest {
    @Test
    fun replacingExerciseKeepsLocalIdAndRetargetsImportedBlockInOneStoreWrite() {
        val local = exercise("local-id", "Squat")
        val store = MemoryLibraryStore(listOf(local), emptyList())
        val transfer = LibraryTransfer(store)
        val document =
            LibraryExchangeDocument(
                exercises = listOf(exercise("incoming-id", "squat")),
                blocks = listOf(WorkoutBlock("incoming-block", "Routine", listOf("incoming-id"))),
            )
        val preview = transfer.preview(document, similarityThreshold = 80)

        assertEquals(1, preview.conflicts.size)
        assertEquals("local-id", preview.conflicts.single().candidates.single().id)
        assertTrue(preview.conflicts.single().candidates.single().similarityPercent >= 80)

        transfer.import(
            document,
            similarityThreshold = 80,
            choices = ImportChoices(exercises = mapOf("incoming-id" to ImportConflictChoice.Replace("local-id"))),
        )

        assertEquals(
            listOf(exercise("local-id", "squat", origin = LibraryRecordOrigin.Imported)),
            store.snapshot.exercises,
        )
        assertEquals(
            listOf(WorkoutBlock("incoming-block", "Routine", listOf("local-id"), LibraryRecordOrigin.Imported)),
            store.snapshot.blocks,
        )
        assertEquals(1, store.commits)
    }

    @Test
    fun importingTheSameUnchangedDocumentAgainDoesNotCreateAnotherCopy() {
        val incoming = exercise("source-exercise", "Slow squat")
        val document =
            LibraryExchangeDocument(
                exercises = listOf(incoming),
                blocks = listOf(WorkoutBlock("source-block", "Routine", listOf("source-exercise"))),
            )
        val store = MemoryLibraryStore(emptyList(), emptyList())
        val transfer = LibraryTransfer(store)

        transfer.import(document, similarityThreshold = 80)
        val secondImport = transfer.import(document, similarityThreshold = 80)

        assertEquals(1, store.snapshot.exercises.size)
        assertEquals("source-exercise", store.snapshot.exercises.single().id)
        assertEquals(LibraryRecordOrigin.Imported, store.snapshot.exercises.single().origin)
        assertEquals(1, store.snapshot.blocks.size)
        assertEquals("source-block", store.snapshot.blocks.single().id)
        assertEquals(LibraryRecordOrigin.Imported, store.snapshot.blocks.single().origin)
        assertEquals(1, secondImport.skippedExercises)
        assertEquals(1, secondImport.skippedBlocks)
    }

    @Test
    fun copyingFuzzyMatchedExerciseRetargetsImportedBlockToTheNewId() {
        val local = exercise("local-id", "Slow squat")
        val incoming = exercise("source-id", "slow squat").copy(sets = 4)
        val store = MemoryLibraryStore(listOf(local), emptyList())
        val generatedIds = listOf("copied-exercise").iterator()
        val transfer = LibraryTransfer(store) { generatedIds.next() }
        val document =
            LibraryExchangeDocument(
                exercises = listOf(incoming),
                blocks = listOf(WorkoutBlock("source-block", "Routine", listOf("source-id"))),
            )

        transfer.import(
            document,
            similarityThreshold = 80,
            choices = ImportChoices(exercises = mapOf("source-id" to ImportConflictChoice.Copy)),
        )

        assertEquals(
            listOf(
                local,
                incoming.copy(id = "copied-exercise", origin = LibraryRecordOrigin.Imported),
            ),
            store.snapshot.exercises,
        )
        assertEquals(
            listOf(WorkoutBlock("source-block", "Routine", listOf("copied-exercise"), LibraryRecordOrigin.Imported)),
            store.snapshot.blocks,
        )
    }

    @Test
    fun similarConflictsMustBeResolvedBeforeAnyWrite() {
        val store = MemoryLibraryStore(listOf(exercise("local-id", "Slow squat")), emptyList())
        val transfer = LibraryTransfer(store)
        val document =
            LibraryExchangeDocument(
                exercises = listOf(exercise("source-id", "slow squat")),
                blocks = emptyList(),
            )

        assertThrows(IllegalArgumentException::class.java) {
            transfer.import(document, similarityThreshold = 80)
        }

        assertEquals(0, store.commits)
        assertEquals(listOf("local-id"), store.snapshot.exercises.map(Exercise::id))
    }

    @Test
    fun invalidReferencesDoNotWriteAnyPartOfTheImport() {
        val store = MemoryLibraryStore(emptyList(), emptyList())
        val transfer = LibraryTransfer(store)
        val invalidDocument =
            LibraryExchangeDocument(
                exercises = emptyList(),
                blocks = listOf(WorkoutBlock("block", "Routine", listOf("missing-exercise"))),
            )

        assertThrows(IllegalArgumentException::class.java) {
            transfer.import(invalidDocument, similarityThreshold = 80)
        }

        assertEquals(0, store.commits)
        assertTrue(store.snapshot.exercises.isEmpty())
        assertTrue(store.snapshot.blocks.isEmpty())
    }

    @Test
    fun exportingASelectedBlockIncludesItsExercisesOnceInBlockOrder() {
        val first = exercise("first", "First")
        val second = exercise("second", "Second")
        val third = exercise("third", "Third")
        val store =
            MemoryLibraryStore(
                listOf(first, second, third),
                listOf(
                    WorkoutBlock("selected", "Selected", listOf("second", "first")),
                    WorkoutBlock("other", "Other", listOf("third")),
                ),
            )

        val document = LibraryTransfer(store).export(exerciseIds = emptySet(), blockIds = setOf("selected"))

        assertEquals(listOf("second", "first"), document.exercises.map(Exercise::id))
        assertEquals(listOf("selected"), document.blocks.map(WorkoutBlock::id))
        assertEquals(listOf("second", "first"), document.blocks.single().exerciseIds)
    }

    private fun exercise(
        id: String,
        name: String,
        origin: LibraryRecordOrigin = LibraryRecordOrigin.CreatedByUser,
    ) =
        Exercise(
            id = id,
            name = name,
            technique = listOf("Stay controlled"),
            sets = 3,
            repetitions = 8,
            phases = listOf(MovementPhase("Lower", 2)),
            origin = origin,
        )

    private class MemoryLibraryStore(
        exercises: List<Exercise>,
        blocks: List<WorkoutBlock>,
    ) : LibraryImportStore {
        var snapshot = LibrarySnapshot(exercises, blocks)
            private set
        var commits = 0
            private set

        override fun snapshot() = snapshot

        override fun applyImport(
            exercises: List<Exercise>,
            blocks: List<WorkoutBlock>,
            replaceExerciseIds: Set<String>,
            replaceBlockIds: Set<String>,
        ) {
            commits++
            snapshot =
                LibrarySnapshot(
                    exercises = snapshot.exercises.filterNot { it.id in replaceExerciseIds } + exercises,
                    blocks = snapshot.blocks.filterNot { it.id in replaceBlockIds } + blocks,
                )
        }
    }
}
