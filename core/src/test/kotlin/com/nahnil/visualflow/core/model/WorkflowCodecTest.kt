package com.nahnil.visualflow.core.model

import com.nahnil.visualflow.core.geometry.NormalizedPoint
import com.nahnil.visualflow.core.geometry.NormalizedRect
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

class WorkflowCodecTest {
    private val codec = WorkflowCodec()

    private fun rich(): Workflow {
        val cond = Condition.ImageVisible("tpl-1", NormalizedRect(0.1, 0.2, 0.8, 0.9), 0.85)
        val p = NormalizedPoint(0.25, 0.75)
        return Workflow(
            id = "wf-1",
            name = "Rich ✓ tiếng Việt",
            targetPackage = "com.example.game",
            startNodeId = "a",
            nodes = listOf(
                Node("a", Action.WaitUntil(cond), timeoutMs = 5_000L, maxRetries = 1),
                Node("b", Action.Tap(p), precondition = cond, verifyAfter = cond),
                Node("c", Action.DoubleTap(p)),
                Node("d", Action.LongPress(p, 600L)),
                Node("e", Action.Swipe(p, NormalizedPoint(0.5, 0.5), 300L)),
                Node("f", Action.Drag(p, NormalizedPoint(0.9, 0.1), 400L)),
                Node("g", Action.Wait(1_000L)),
                Node("h", Action.Check(cond)),
                Node("i", Action.DoNothing),
            ),
            edges = listOf(
                Edge("a", "b"),
                Edge("b", "c"),
                Edge("c", "d"),
                Edge("d", "e"),
                Edge("e", "f"),
                Edge("f", "g"),
                Edge("g", "h"),
                Edge("h", "i", Branch.ON_TRUE),
                Edge("h", "a", Branch.ON_FALSE),
                Edge("a", "i", Branch.ON_FAILURE),
            ),
            limits = RunLimits(maxDurationMs = 123_000L, maxActions = 77),
        )
    }

    @Test
    fun roundTripKeepsEverything() {
        val original = rich()
        val result = codec.decode(codec.encode(original))
        val ok = assertIs<DecodeResult.Success>(result)
        assertEquals(original, ok.workflow)
    }

    @Test
    fun encodedTextAlwaysCarriesTheSchemaVersionAndStableTypeNames() {
        val text = codec.encode(Workflows.sequential("w", "n", listOf(Action.Tap(NormalizedPoint(0.5, 0.5)))))
        assertTrue("\"schemaVersion\":$WORKFLOW_SCHEMA_VERSION" in text, text)
        assertTrue("\"type\":\"tap\"" in text, text)
    }

    @Test
    fun fileFromANewerAppIsRefused() {
        val text = codec.encode(rich()).replace("\"schemaVersion\":1", "\"schemaVersion\":99")
        val failure = assertIs<DecodeResult.Failure>(codec.decode(text))
        assertTrue(failure.message.contains("newer"), failure.message)
    }

    @Test
    fun garbageIsReportedNotThrown() {
        assertIs<DecodeResult.Failure>(codec.decode("not json {"))
        assertIs<DecodeResult.Failure>(codec.decode("[1, 2, 3]"))
    }

    @Test
    fun missingSchemaVersionIsReported() {
        val failure = assertIs<DecodeResult.Failure>(codec.decode("{\"id\":\"x\",\"name\":\"y\"}"))
        assertTrue(failure.message.contains("schemaVersion"), failure.message)
    }

    @Test
    fun unknownActionTypeIsReported() {
        val text = codec.encode(Workflows.sequential("w", "n", listOf(Action.Tap(NormalizedPoint(0.5, 0.5)))))
            .replace("\"type\":\"tap\"", "\"type\":\"teleport\"")
        assertIs<DecodeResult.Failure>(codec.decode(text))
    }

    @Test
    fun olderFilesAreMigratedStepByStep() {
        val v1Text = codec.encode(rich())
        val upgrading = WorkflowCodec(
            currentVersion = 2,
            migrations = mapOf(
                1 to { obj: JsonObject -> JsonObject(obj + ("name" to JsonPrimitive("migrated"))) },
            ),
        )
        val ok = assertIs<DecodeResult.Success>(upgrading.decode(v1Text))
        assertEquals("migrated", ok.workflow.name)
        assertEquals(2, ok.workflow.schemaVersion)
    }

    @Test
    fun missingMigrationStepIsReported() {
        val v1Text = codec.encode(rich())
        val broken = WorkflowCodec(
            currentVersion = 3,
            migrations = mapOf(1 to { obj: JsonObject -> obj }),
        )
        val failure = assertIs<DecodeResult.Failure>(broken.decode(v1Text))
        assertTrue(failure.message.contains("No migration from schema 2"), failure.message)
    }
}
