package ru.projectworkout.kinetimer.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import ru.projectworkout.kinetimer.domain.model.Exercise
import ru.projectworkout.kinetimer.domain.model.MovementPhase
import ru.projectworkout.kinetimer.domain.model.WorkoutBlock

class LibraryExchangeCodecTest {
    @Test
    fun roundTripPreservesExerciseParametersAndOrderedBlockReferences() {
        val document =
            LibraryExchangeDocument(
                exercises =
                    listOf(
                        Exercise(
                            id = "exercise-a",
                            name = "Slow \"squat\"\n",
                            technique = listOf("Keep balance\\", "Breathe\nslowly"),
                            sets = 3,
                            repetitions = 8,
                            phases = listOf(MovementPhase("Lower", 4), MovementPhase("Rise", 2)),
                        ),
                        Exercise(
                            id = "exercise-b",
                            name = "Hold",
                            technique = emptyList(),
                            sets = 2,
                            repetitions = 1,
                            phases = listOf(MovementPhase("Pause", 5)),
                        ),
                    ),
                blocks = listOf(WorkoutBlock("block-a", "Routine", listOf("exercise-b", "exercise-a"))),
            )

        assertEquals(document, LibraryExchangeCodec.decode(LibraryExchangeCodec.encode(document)))
    }

    @Test
    fun rejectsUnsupportedVersionsAndMissingExerciseReferences() {
        assertThrows(IllegalArgumentException::class.java) {
            LibraryExchangeCodec.decode("""{"format":"kinetimer-library","version":2,"exercises":[],"blocks":[]}""")
        }
        assertThrows(IllegalArgumentException::class.java) {
            LibraryExchangeCodec.decode(
                """{"format":"kinetimer-library","version":1,"exercises":[],"blocks":[{"id":"b","name":"B","exerciseIds":["missing"]}]}""",
            )
        }
    }
}
