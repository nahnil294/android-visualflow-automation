package com.nahnil.visualflow.core.model

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

sealed interface DecodeResult {
    data class Success(val workflow: Workflow) : DecodeResult
    data class Failure(val message: String) : DecodeResult
}

/**
 * Reads and writes workflows as JSON text. Decoding never throws: it returns a [DecodeResult].
 *
 * Older files are upgraded one schema version at a time through [migrations]
 * (key = the version a step upgrades FROM). A file written by a newer app is refused.
 * Decoding does not validate the workflow; run [WorkflowValidator] afterwards.
 */
class WorkflowCodec(
    private val currentVersion: Int = WORKFLOW_SCHEMA_VERSION,
    private val migrations: Map<Int, (JsonObject) -> JsonObject> = emptyMap(),
) {
    // encodeDefaults: schemaVersion and other defaults MUST be written to the file.
    private val json = Json { encodeDefaults = true }

    fun encode(workflow: Workflow): String = json.encodeToString(Workflow.serializer(), workflow)

    fun decode(text: String): DecodeResult {
        val element = try {
            json.parseToJsonElement(text)
        } catch (e: SerializationException) {
            return DecodeResult.Failure("Not valid JSON: ${e.message}")
        }
        val root = element as? JsonObject
            ?: return DecodeResult.Failure("A workflow must be a JSON object")
        var version = (root["schemaVersion"] as? JsonPrimitive)?.intOrNull
            ?: return DecodeResult.Failure("Missing or invalid schemaVersion")
        if (version < 1) return DecodeResult.Failure("Invalid schemaVersion $version")
        if (version > currentVersion) {
            return DecodeResult.Failure("Workflow was saved by a newer app version (schema $version)")
        }

        var current = root
        while (version < currentVersion) {
            val step = migrations[version]
                ?: return DecodeResult.Failure("No migration from schema $version")
            current = step(current)
            version++
            current = JsonObject(current + ("schemaVersion" to JsonPrimitive(version)))
        }

        return try {
            DecodeResult.Success(json.decodeFromJsonElement(Workflow.serializer(), current))
        } catch (e: SerializationException) {
            DecodeResult.Failure("Workflow data is invalid: ${e.message}")
        } catch (e: IllegalArgumentException) {
            DecodeResult.Failure("Workflow data is invalid: ${e.message}")
        }
    }
}
