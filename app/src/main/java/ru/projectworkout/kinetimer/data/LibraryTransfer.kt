package ru.projectworkout.kinetimer.data

import java.util.UUID
import ru.projectworkout.kinetimer.domain.model.Exercise
import ru.projectworkout.kinetimer.domain.model.LibraryRecordOrigin
import ru.projectworkout.kinetimer.domain.model.WorkoutBlock

data class LibrarySnapshot(
    val exercises: List<Exercise>,
    val blocks: List<WorkoutBlock>,
)

interface LibraryImportStore {
    fun snapshot(): LibrarySnapshot

    fun applyImport(
        exercises: List<Exercise>,
        blocks: List<WorkoutBlock>,
        replaceExerciseIds: Set<String>,
        replaceBlockIds: Set<String>,
    )
}

enum class LibraryRecordType {
    Exercise,
    Block,
}

data class ImportCandidate(
    val id: String,
    val name: String,
    val similarityPercent: Int,
)

data class ImportConflict(
    val type: LibraryRecordType,
    val importedId: String,
    val importedName: String,
    val candidates: List<ImportCandidate>,
)

data class ImportPreview(
    val document: LibraryExchangeDocument,
    val conflicts: List<ImportConflict>,
    val identicalExercises: Int,
    val identicalBlocks: Int,
)

sealed interface ImportConflictChoice {
    data object Copy : ImportConflictChoice

    data class Replace(val candidateId: String) : ImportConflictChoice
}

data class ImportChoices(
    val exercises: Map<String, ImportConflictChoice> = emptyMap(),
    val blocks: Map<String, ImportConflictChoice> = emptyMap(),
)

data class ImportSummary(
    val importedExercises: Int,
    val importedBlocks: Int,
    val skippedExercises: Int,
    val skippedBlocks: Int,
)

class LibraryTransfer(
    private val store: LibraryImportStore,
    private val idGenerator: () -> String = { UUID.randomUUID().toString() },
) {
    fun export(
        exerciseIds: Set<String>,
        blockIds: Set<String>,
    ): LibraryExchangeDocument {
        require(exerciseIds.isNotEmpty() || blockIds.isNotEmpty()) { "Select at least one library item." }
        val library = store.snapshot()
        require(exerciseIds.all { id -> library.exercises.any { it.id == id } }) { "An exercise selection no longer exists." }
        require(blockIds.all { id -> library.blocks.any { it.id == id } }) { "A block selection no longer exists." }

        val selectedBlocks = library.blocks.filter { it.id in blockIds }
        val includedExerciseIds = linkedSetOf<String>()
        library.exercises.filter { it.id in exerciseIds }.forEach { includedExerciseIds += it.id }
        selectedBlocks.forEach { block -> includedExerciseIds.addAll(block.exerciseIds) }
        val exercisesById = library.exercises.associateBy(Exercise::id)
        val exercises =
            includedExerciseIds.map { id ->
                exercisesById[id] ?: throw IllegalArgumentException("A selected block references a missing exercise.")
            }
        return LibraryExchangeDocument(exercises, selectedBlocks).also(LibraryExchangeCodec::validate)
    }

    fun preview(
        document: LibraryExchangeDocument,
        similarityThreshold: Int,
    ): ImportPreview {
        require(similarityThreshold in 0..100) { "Similarity threshold must be between 0 and 100." }
        LibraryExchangeCodec.validate(document)
        val library = store.snapshot()
        val exerciseById = library.exercises.associateBy(Exercise::id)
        val incomingExerciseById = document.exercises.associateBy(Exercise::id)
        val blockById = library.blocks.associateBy(WorkoutBlock::id)
        val conflicts = mutableListOf<ImportConflict>()
        var identicalExercises = 0
        var identicalBlocks = 0

        document.exercises.forEach { incoming ->
            val sameId = exerciseById[incoming.id]
            if (sameId != null && sameId.semanticEquals(incoming)) {
                identicalExercises++
            } else {
                val candidates = library.exercises.matchingCandidates(incoming.name, similarityThreshold)
                if (candidates.isNotEmpty()) {
                    conflicts += ImportConflict(LibraryRecordType.Exercise, incoming.id, incoming.name, candidates)
                }
            }
        }
        document.blocks.forEach { incoming ->
            val sameId = blockById[incoming.id]
            val dependenciesAreIdentical =
                incoming.exerciseIds.all { exerciseId ->
                    val local = exerciseById[exerciseId]
                    val imported = incomingExerciseById.getValue(exerciseId)
                    local != null && local.semanticEquals(imported)
                }
            if (sameId != null && sameId.semanticEquals(incoming) && dependenciesAreIdentical) {
                identicalBlocks++
            } else {
                val candidates = library.blocks.matchingCandidates(incoming.name, similarityThreshold)
                if (candidates.isNotEmpty()) {
                    conflicts += ImportConflict(LibraryRecordType.Block, incoming.id, incoming.name, candidates)
                }
            }
        }
        return ImportPreview(document, conflicts, identicalExercises, identicalBlocks)
    }

    fun import(
        document: LibraryExchangeDocument,
        similarityThreshold: Int,
        choices: ImportChoices = ImportChoices(),
    ): ImportSummary {
        val preview = preview(document, similarityThreshold)
        val library = store.snapshot()
        val exerciseById = library.exercises.associateBy(Exercise::id)
        val blockById = library.blocks.associateBy(WorkoutBlock::id)
        val conflictByKey = preview.conflicts.associateBy { it.type to it.importedId }
        val usedExerciseIds = exerciseById.keys.toMutableSet()
        val usedBlockIds = blockById.keys.toMutableSet()
        val exerciseIdMap = mutableMapOf<String, String>()
        val importedExercises = mutableListOf<Exercise>()
        val replaceExerciseIds = mutableSetOf<String>()
        val claimedExerciseReplacements = mutableSetOf<String>()
        var skippedExercises = 0

        document.exercises.forEach { incoming ->
            val sameId = exerciseById[incoming.id]
            if (sameId != null && sameId.semanticEquals(incoming)) {
                exerciseIdMap[incoming.id] = sameId.id
                skippedExercises++
                return@forEach
            }
            val choice = choices.exercises[incoming.id]
            val targetId =
                resolveTarget(
                    conflictByKey[LibraryRecordType.Exercise to incoming.id],
                    choice,
                )
            val newId =
                targetId ?: if (
                    sameId == null &&
                    conflictByKey[LibraryRecordType.Exercise to incoming.id] == null &&
                    incoming.id !in usedExerciseIds
                ) {
                    incoming.id
                } else {
                    freshId(usedExerciseIds)
                }
            usedExerciseIds += newId
            if (targetId != null) {
                require(claimedExerciseReplacements.add(targetId)) {
                    "A local exercise cannot be replaced by multiple imported exercises."
                }
                replaceExerciseIds += targetId
            }
            exerciseIdMap[incoming.id] = newId
            importedExercises += incoming.copy(id = newId, origin = LibraryRecordOrigin.Imported)
        }

        val importedBlocks = mutableListOf<WorkoutBlock>()
        val replaceBlockIds = mutableSetOf<String>()
        val claimedBlockReplacements = mutableSetOf<String>()
        var skippedBlocks = 0
        document.blocks.forEach { incoming ->
            val mappedExerciseIds = incoming.exerciseIds.map { exerciseIdMap.getValue(it) }
            val sameId = blockById[incoming.id]
            if (sameId != null && sameId.semanticEquals(incoming.copy(exerciseIds = mappedExerciseIds))) {
                skippedBlocks++
                return@forEach
            }
            val choice = choices.blocks[incoming.id]
            val conflict = conflictByKey[LibraryRecordType.Block to incoming.id]
            val targetId = resolveTarget(conflict, choice)
            val newId =
                targetId ?: if (sameId == null && conflict == null && incoming.id !in usedBlockIds) {
                    incoming.id
                } else {
                    freshId(usedBlockIds)
                }
            usedBlockIds += newId
            if (targetId != null) {
                require(claimedBlockReplacements.add(targetId)) {
                    "A local block cannot be replaced by multiple imported blocks."
                }
                replaceBlockIds += targetId
            }
            importedBlocks +=
                incoming.copy(
                    id = newId,
                    exerciseIds = mappedExerciseIds,
                    origin = LibraryRecordOrigin.Imported,
                )
        }

        store.applyImport(importedExercises, importedBlocks, replaceExerciseIds, replaceBlockIds)
        return ImportSummary(importedExercises.size, importedBlocks.size, skippedExercises, skippedBlocks)
    }

    private fun resolveTarget(
        conflict: ImportConflict?,
        choice: ImportConflictChoice?,
    ): String? {
        if (conflict == null) {
            require(choice == null) { "A conflict choice was supplied for a record without matching candidates." }
            return null
        }
        val resolvedChoice = requireNotNull(choice) { "A choice is required for a matching library record." }
        return when (resolvedChoice) {
            ImportConflictChoice.Copy -> null
            is ImportConflictChoice.Replace -> {
                require(conflict.candidates.any { it.id == resolvedChoice.candidateId }) {
                    "The replacement candidate is not available."
                }
                resolvedChoice.candidateId
            }
        }
    }

    private fun freshId(used: Set<String>): String {
        var id: String
        do {
            id = idGenerator()
            require(id.isNotBlank()) { "Generated library ID cannot be blank." }
        } while (id in used)
        return id
    }
}

private fun Exercise.semanticEquals(other: Exercise): Boolean =
    copy(origin = LibraryRecordOrigin.CreatedByUser) == other.copy(origin = LibraryRecordOrigin.CreatedByUser)

private fun WorkoutBlock.semanticEquals(other: WorkoutBlock): Boolean =
    id == other.id && name == other.name && exerciseIds == other.exerciseIds

@JvmName("exerciseMatchingCandidates")
private fun List<Exercise>.matchingCandidates(name: String, threshold: Int): List<ImportCandidate> =
    mapNotNull { local ->
        val similarity = nameSimilarity(name, local.name)
        if (similarity >= threshold) ImportCandidate(local.id, local.name, similarity) else null
    }.sortedWith(compareByDescending<ImportCandidate> { it.similarityPercent }.thenBy { it.name.lowercase() })

@JvmName("blockMatchingCandidates")
private fun List<WorkoutBlock>.matchingCandidates(name: String, threshold: Int): List<ImportCandidate> =
    mapNotNull { local ->
        val similarity = nameSimilarity(name, local.name)
        if (similarity >= threshold) ImportCandidate(local.id, local.name, similarity) else null
    }.sortedWith(compareByDescending<ImportCandidate> { it.similarityPercent }.thenBy { it.name.lowercase() })

private fun nameSimilarity(left: String, right: String): Int {
    val first = left.lowercase().filter(Char::isLetterOrDigit)
    val second = right.lowercase().filter(Char::isLetterOrDigit)
    if (first.isEmpty() || second.isEmpty()) return 0
    val previous = IntArray(second.length + 1) { it }
    for (row in first.indices) {
        var diagonal = previous[0]
        previous[0] = row + 1
        for (column in second.indices) {
            val above = previous[column + 1]
            previous[column + 1] =
                minOf(
                    previous[column + 1] + 1,
                    previous[column] + 1,
                    diagonal + if (first[row] == second[column]) 0 else 1,
                )
            diagonal = above
        }
    }
    val longest = maxOf(first.length, second.length)
    return ((longest - previous[second.length]) * 100.0 / longest).toInt()
}
