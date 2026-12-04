package ru.projectworkout.kinetimer.data

import ru.projectworkout.kinetimer.domain.model.Exercise
import ru.projectworkout.kinetimer.domain.model.MovementPhase
import ru.projectworkout.kinetimer.domain.model.WorkoutBlock

data class LibraryExchangeDocument(
    val exercises: List<Exercise>,
    val blocks: List<WorkoutBlock>,
    val formatVersion: Int = CURRENT_VERSION,
) {
    companion object {
        const val CURRENT_VERSION = 1
    }
}

object LibraryExchangeCodec {
    fun encode(document: LibraryExchangeDocument): String {
        validate(document)
        return buildString {
            append("{\"format\":\"kinetimer-library\",\"version\":")
            append(document.formatVersion)
            append(",\"exercises\":[")
            document.exercises.forEachIndexed { index, exercise ->
                if (index > 0) append(',')
                append("{\"id\":")
                appendJsonString(exercise.id)
                append(",\"name\":")
                appendJsonString(exercise.name)
                append(",\"technique\":")
                appendJsonArray(exercise.technique)
                append(",\"sets\":")
                append(exercise.sets)
                append(",\"repetitions\":")
                append(exercise.repetitions)
                append(",\"phases\":[")
                exercise.phases.forEachIndexed { phaseIndex, phase ->
                    if (phaseIndex > 0) append(',')
                    append("{\"title\":")
                    appendJsonString(phase.title)
                    append(",\"durationSeconds\":")
                    append(phase.durationSeconds)
                    append('}')
                }
                append("]}")
            }
            append("],\"blocks\":[")
            document.blocks.forEachIndexed { index, block ->
                if (index > 0) append(',')
                append("{\"id\":")
                appendJsonString(block.id)
                append(",\"name\":")
                appendJsonString(block.name)
                append(",\"exerciseIds\":")
                appendJsonArray(block.exerciseIds)
                append('}')
            }
            append("]}")
        }
    }

    fun decode(json: String): LibraryExchangeDocument {
        val root = JsonReader(json).read().asObject()
        require(root.required("format").asString() == "kinetimer-library") { "Unsupported library document format." }
        val version = root.required("version").asInt()
        require(version == LibraryExchangeDocument.CURRENT_VERSION) { "Unsupported library document version: $version." }
        val exercises =
            root.required("exercises").asArray().map { value ->
                val exercise = value.asObject()
                Exercise(
                    id = exercise.required("id").asString(),
                    name = exercise.required("name").asString(),
                    technique = exercise.required("technique").asArray().map(JsonValue::asString),
                    sets = exercise.required("sets").asInt(),
                    repetitions = exercise.required("repetitions").asInt(),
                    phases =
                        exercise.required("phases").asArray().map { phaseValue ->
                            val phase = phaseValue.asObject()
                            MovementPhase(
                                title = phase.required("title").asString(),
                                durationSeconds = phase.required("durationSeconds").asInt(),
                            )
                        },
                )
            }
        val blocks =
            root.required("blocks").asArray().map { value ->
                val block = value.asObject()
                WorkoutBlock(
                    id = block.required("id").asString(),
                    name = block.required("name").asString(),
                    exerciseIds = block.required("exerciseIds").asArray().map(JsonValue::asString),
                )
            }
        return LibraryExchangeDocument(exercises, blocks, version).also(::validate)
    }

    fun validate(document: LibraryExchangeDocument) {
        require(document.formatVersion == LibraryExchangeDocument.CURRENT_VERSION) {
            "Unsupported library document version: ${document.formatVersion}."
        }
        require(document.exercises.map(Exercise::id).distinct().size == document.exercises.size) {
            "Exercise IDs must be unique."
        }
        require(document.blocks.map(WorkoutBlock::id).distinct().size == document.blocks.size) {
            "Block IDs must be unique."
        }
        document.exercises.forEach { exercise ->
            require(exercise.id.isNotBlank()) { "Exercise ID is required." }
            require(exercise.name.isNotBlank()) { "Exercise name is required." }
            require(exercise.sets > 0 && exercise.repetitions > 0) { "Exercise counts must be positive." }
            require(exercise.phases.isNotEmpty()) { "An exercise needs at least one phase." }
            require(exercise.phases.all { it.title.isNotBlank() && it.durationSeconds > 0 }) {
                "Each phase needs a title and positive duration."
            }
        }
        val exerciseIds = document.exercises.mapTo(mutableSetOf(), Exercise::id)
        document.blocks.forEach { block ->
            require(block.id.isNotBlank()) { "Block ID is required." }
            require(block.name.isNotBlank()) { "Block name is required." }
            require(block.exerciseIds.isNotEmpty()) { "A block needs at least one exercise." }
            require(block.exerciseIds.distinct().size == block.exerciseIds.size) {
                "An exercise cannot appear twice in a block."
            }
            require(block.exerciseIds.all(exerciseIds::contains)) { "A block references a missing exercise." }
        }
    }

    private fun StringBuilder.appendJsonArray(values: List<String>) {
        append('[')
        values.forEachIndexed { index, value ->
            if (index > 0) append(',')
            appendJsonString(value)
        }
        append(']')
    }

    private fun StringBuilder.appendJsonString(value: String) {
        append('"')
        value.forEach { char ->
            when (char) {
                '"' -> append("\\\"")
                '\\' -> append("\\\\")
                '\b' -> append("\\b")
                '\u000C' -> append("\\f")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> if (char < ' ') append("\\u%04x".format(char.code)) else append(char)
            }
        }
        append('"')
    }
}

private sealed interface JsonValue {
    data class ObjectValue(val values: Map<String, JsonValue>) : JsonValue
    data class ArrayValue(val values: List<JsonValue>) : JsonValue
    data class StringValue(val value: String) : JsonValue
    data class NumberValue(val value: String) : JsonValue
    data object OtherValue : JsonValue
}

private fun JsonValue.asObject(): Map<String, JsonValue> =
    (this as? JsonValue.ObjectValue)?.values ?: throw IllegalArgumentException("Expected a JSON object.")

private fun JsonValue.asArray(): List<JsonValue> =
    (this as? JsonValue.ArrayValue)?.values ?: throw IllegalArgumentException("Expected a JSON array.")

private fun JsonValue.asString(): String =
    (this as? JsonValue.StringValue)?.value ?: throw IllegalArgumentException("Expected a JSON string.")

private fun JsonValue.asInt(): Int =
    (this as? JsonValue.NumberValue)?.value?.toIntOrNull()
        ?: throw IllegalArgumentException("Expected an integer.")

private fun Map<String, JsonValue>.required(key: String): JsonValue =
    get(key) ?: throw IllegalArgumentException("Missing required field: $key.")

private class JsonReader(private val source: String) {
    private var position = 0

    fun read(): JsonValue {
        val value = readValue()
        skipWhitespace()
        require(position == source.length) { "Unexpected content after JSON document." }
        return value
    }

    private fun readValue(): JsonValue {
        skipWhitespace()
        require(position < source.length) { "Unexpected end of JSON document." }
        return when (source[position]) {
            '{' -> readObject()
            '[' -> readArray()
            '"' -> JsonValue.StringValue(readString())
            in '0'..'9', '-' -> readNumber()
            't' -> readLiteral("true")
            'f' -> readLiteral("false")
            'n' -> readLiteral("null")
            else -> throw IllegalArgumentException("Invalid JSON value at position $position.")
        }
    }

    private fun readObject(): JsonValue.ObjectValue {
        position++
        skipWhitespace()
        val values = linkedMapOf<String, JsonValue>()
        if (consume('}')) return JsonValue.ObjectValue(values)
        do {
            skipWhitespace()
            require(position < source.length && source[position] == '"') { "Expected a JSON object key." }
            val key = readString()
            require(!values.containsKey(key)) { "Duplicate JSON object key: $key." }
            skipWhitespace()
            require(consume(':')) { "Expected ':' after JSON object key." }
            values[key] = readValue()
            skipWhitespace()
            if (consume('}')) return JsonValue.ObjectValue(values)
        } while (consume(','))
        throw IllegalArgumentException("Expected ',' or '}' in JSON object.")
    }

    private fun readArray(): JsonValue.ArrayValue {
        position++
        skipWhitespace()
        val values = mutableListOf<JsonValue>()
        if (consume(']')) return JsonValue.ArrayValue(values)
        do {
            values += readValue()
            skipWhitespace()
            if (consume(']')) return JsonValue.ArrayValue(values)
        } while (consume(','))
        throw IllegalArgumentException("Expected ',' or ']' in JSON array.")
    }

    private fun readString(): String {
        require(consume('"')) { "Expected a JSON string." }
        val result = StringBuilder()
        while (position < source.length) {
            val char = source[position++]
            when (char) {
                '"' -> return result.toString()
                '\\' -> {
                    require(position < source.length) { "Incomplete JSON escape." }
                    when (val escaped = source[position++]) {
                        '"', '\\', '/' -> result.append(escaped)
                        'b' -> result.append('\b')
                        'f' -> result.append('\u000C')
                        'n' -> result.append('\n')
                        'r' -> result.append('\r')
                        't' -> result.append('\t')
                        'u' -> {
                            require(position + 4 <= source.length) { "Incomplete Unicode escape." }
                            val code = source.substring(position, position + 4).toIntOrNull(16)
                                ?: throw IllegalArgumentException("Invalid Unicode escape.")
                            result.append(code.toChar())
                            position += 4
                        }
                        else -> throw IllegalArgumentException("Invalid JSON escape.")
                    }
                }
                else -> {
                    require(char >= ' ') { "Unescaped control character in JSON string." }
                    result.append(char)
                }
            }
        }
        throw IllegalArgumentException("Unterminated JSON string.")
    }

    private fun readNumber(): JsonValue.NumberValue {
        val start = position
        if (source[position] == '-') position++
        require(position < source.length && source[position] in '0'..'9') { "Invalid JSON number." }
        if (source[position] == '0') {
            position++
        } else {
            while (position < source.length && source[position] in '0'..'9') position++
        }
        require(position >= source.length || source[position] !in ".eE") { "Expected an integer." }
        return JsonValue.NumberValue(source.substring(start, position))
    }

    private fun readLiteral(expected: String): JsonValue {
        require(source.startsWith(expected, position)) { "Invalid JSON literal." }
        position += expected.length
        return JsonValue.OtherValue
    }

    private fun skipWhitespace() {
        while (position < source.length && source[position] in " \n\r\t") position++
    }

    private fun consume(char: Char): Boolean {
        if (position < source.length && source[position] == char) {
            position++
            return true
        }
        return false
    }
}
