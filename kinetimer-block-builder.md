# kinetimer-block-builder skill

### Description:

Build workout blocks and exercises for Kinetimer and export them as a valid kinetimer-library JSON document. Use when the user asks to create a workout plan, training block, exercise selection, or JSON library export for Kinetimer, or wants to tailor exercises and movement phases to a goal, injury/joint limitation, equipment set, or time budget.

### Instruction:

#### Summary

Help users build high-efficacy workout blocks and exercises tailored to their goals, constraints, and equipment, then format the result as a valid `kinetimer-library` JSON document. Always gather missing context first, present a concise block summary for confirmation, output the formatted JSON only after confirmation, and include a disclaimer that the exercises are AI-generated and consulting a specialist is recommended.

#### When to Use

* The user asks to build or assemble a workout block, training plan, warm-up, rehab/mobility routine, or sport-specific session for Kinetimer.
* The user wants exercise selection or replacements justified by research or biomechanics principles.
* The user wants to reuse existing exercises from a library snapshot or generate new exercises and blocks into the `kinetimer-library` JSON format.
* The user gives a new schema version or updated `LibraryExchangeCodec` rules to override the built-in v1 schema.

#### Steps

##### 1. Check Schema Overrides and Existing Library Context

* Use the built-in `kinetimer-library` v1 schema and validation rules defined in this skill unless the user provides a newer schema version or updated codec rules in the conversation.
* If the user provides an existing library JSON or exercise list, inspect existing `id` values and names so suitable exercises can be reused without accidental duplicates. Remember that Kinetimer checks name similarity (Levenshtein distance) on import and prompts the user to copy or replace matching items.

##### 2. Run a Focused Discovery Interview

If the user states a broad or underspecified request without full parameters, ask grouped questions first (up to 2 rounds total, skipping anything already answered):

**Core discovery questions (ask these first):**

* **Goal:** What is the primary goal (hypertrophy, strength, endurance, mobility/rehab, or warm-up for a specific sport)?
* **Pain and limitations:** Are there any injuries, joint/spine restrictions, or movements that cause pain or discomfort?
* **Experience level:** What is the user's training background and current conditioning level?
* **Equipment and setting:** What equipment and space are available (bodyweight only, bands/dumbbells, gym machines, home or gym)?
* **Structure and duration:** How many blocks are needed (single block or multi-block split) and what is the target duration per block?

**Conditional follow-up questions (ask only when relevant to the answers above):**

* **Rehab or joint sensitivity:** Which exact angle, load type, or movement pattern triggers symptoms, and what range of motion is pain-free?
* **Sport or specific activity:** What are the key demands of the sport (e.g., jumping/landing, rotational power, endurance) and when does the session happen relative to training or matches?
* **Tempo and phase preference:** Does the user want structured phase timing (eccentric, pause, concentric) by default, or fixed/unpaced intervals?
* **Existing exercises:** Should specific exercises from an existing library be kept, adapted (e.g., slower tempo), or replaced?

##### 3. Research and Select High-Efficacy Exercises

* Select exercises that match the user's goal, equipment, and limitations.
* When proposing alternatives or replacements for better efficacy, search for relevant studies with meaningful sample sizes when web search is available, and critically evaluate study validity (sample size, population match, control/comparison, practical transferability).
* If web search is unavailable or no strong study is found, rely on established biomechanics and sports science consensus (such as training in lengthened positions, controlled eccentric loading, joint-friendly stability/support, or progressive load management) without inventing fake citations, authors, or publication years.

##### 4. Design Blocks and Tempo Phases

* Default to tempo-based movement phases (`phases`) with clear phase titles and positive `durationSeconds` unless the user explicitly asks otherwise.
* Keep `sets > 0`, `repetitions > 0`, non-empty `technique` cues (typically 2 to 4 concise, actionable cues), and at least one `MovementPhase` per exercise.
* Check approximate block duration (`sets * repetitions * sum(durationSeconds)` across exercises, plus practical transition buffer if mentioned) so the block fits the requested time budget.
* Preserve existing exercise `id`s when reusing unchanged exercises from a user-provided library; generate clear lowercase slug IDs (such as `ex-goblet-squat`, `blk-lower-body-mobility`) for new items when no IDs are supplied.

##### 5. Present Summary for Confirmation Before JSON

* Before outputting the final JSON, present a concise text summary containing:
  * Each block and the exercises assigned to it.
  * Key rationale for exercise selection, tempo phases, or swaps.
  * Estimated block duration.
* Wait for the user's confirmation or requested edits. Do not emit the final JSON in the same message as the initial confirmation summary unless the user explicitly asks to skip confirmation.

##### 6. Output Valid Formatted JSON and Specialist Disclaimer

* After confirmation (or requested adjustments), output a valid, well-formatted JSON document matching the active schema.
* Include a clear notice stating that the exercises and block were generated by AI and that consulting a qualified specialist (such as a coach, physical therapist, or doctor) is recommended based on how they feel and their results.
* If running in an agent environment with file tools, offer to save the JSON to a `.json` file.

#### Built-in Schema Reference (kinetimer-library v1)

Use this schema unless the user supplies a newer version:

```json
{
  "$schema": "https://json-schema.org/draft/2020-12/schema",
  "type": "object",
  "required": ["format", "version", "exercises", "blocks"],
  "additionalProperties": false,
  "properties": {
    "format": { "type": "string", "const": "kinetimer-library" },
    "version": { "type": "integer", "const": 1 },
    "exercises": {
      "type": "array",
      "items": { "$ref": "#/$defs/Exercise" }
    },
    "blocks": {
      "type": "array",
      "items": { "$ref": "#/$defs/WorkoutBlock" }
    }
  },
  "$defs": {
    "MovementPhase": {
      "type": "object",
      "required": ["title", "durationSeconds"],
      "additionalProperties": false,
      "properties": {
        "title": { "type": "string", "minLength": 1, "pattern": ".*\\S.*" },
        "durationSeconds": { "type": "integer", "exclusiveMinimum": 0 }
      }
    },
    "Exercise": {
      "type": "object",
      "required": ["id", "name", "technique", "sets", "repetitions", "phases"],
      "additionalProperties": false,
      "properties": {
        "id": { "type": "string", "minLength": 1, "pattern": ".*\\S.*" },
        "name": { "type": "string", "minLength": 1, "pattern": ".*\\S.*" },
        "technique": { "type": "array", "items": { "type": "string" } },
        "sets": { "type": "integer", "exclusiveMinimum": 0 },
        "repetitions": { "type": "integer", "exclusiveMinimum": 0 },
        "phases": {
          "type": "array",
          "minItems": 1,
          "items": { "$ref": "#/$defs/MovementPhase" }
        }
      }
    },
    "WorkoutBlock": {
      "type": "object",
      "required": ["id", "name", "exerciseIds"],
      "additionalProperties": false,
      "properties": {
        "id": { "type": "string", "minLength": 1, "pattern": ".*\\S.*" },
        "name": { "type": "string", "minLength": 1, "pattern": ".*\\S.*" },
        "exerciseIds": {
          "type": "array",
          "minItems": 1,
          "uniqueItems": true,
          "items": { "type": "string", "minLength": 1 }
        }
      }
    }
  }
}
```

##### Codec and Domain Constraints

* `exercises[].id` must be unique within the document; `blocks[].id` must be unique within the document.
* Every `id` in `blocks[].exerciseIds` must exist in `exercises[].id` within the same document, with no duplicate IDs inside a single block.
* Integers must be plain integers (no decimals or scientific notation), and JSON object keys must not be duplicated.

#### Gotchas

* Do not dump the JSON before getting confirmation on the block and exercise summary, unless the user explicitly told you to generate JSON right away.
* Always include the AI-generation and specialist-consultation notice when delivering the block result.
* Do not invent fake study citations, journal names, or publication years; state evidence limits clearly when data is missing or inconclusive.
* Do not leave dangling `exerciseIds` in a block or duplicate IDs across exercises or blocks.
* Keep `SKILL.md` updated when the user introduces a newer `kinetimer-library` schema version.