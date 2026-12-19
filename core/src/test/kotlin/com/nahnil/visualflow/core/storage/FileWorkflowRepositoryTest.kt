package com.nahnil.visualflow.core.storage

import com.nahnil.visualflow.core.geometry.NormalizedPoint
import com.nahnil.visualflow.core.geometry.NormalizedRect
import com.nahnil.visualflow.core.model.Action
import com.nahnil.visualflow.core.model.Condition
import com.nahnil.visualflow.core.model.DecodeResult
import com.nahnil.visualflow.core.model.Node
import com.nahnil.visualflow.core.model.Workflow
import com.nahnil.visualflow.core.model.WorkflowCodec
import com.nahnil.visualflow.core.model.Workflows
import com.nahnil.visualflow.core.ports.Frame
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FileWorkflowRepositoryTest {
    private val root: File = Files.createTempDirectory("vf-repo").toFile()
    private val repo = FileWorkflowRepository(root)

    @AfterTest
    fun cleanUp() {
        root.deleteRecursively()
    }

    private fun image(seed: Int) = Frame(2, 2, IntArray(4) { seed + it })

    private fun workflow(id: String = "wf1", name: String = "First", templateId: String = "t1"): Workflow {
        val cond = Condition.ImageVisible(templateId, NormalizedRect(0.0, 0.0, 1.0, 1.0), 0.9)
        return Workflows.sequential(id, name, listOf(Action.WaitUntil(cond), Action.Tap(NormalizedPoint(0.5, 0.5))))
    }

    @Test
    fun saveThenLoadRoundTrips() {
        val wf = workflow()
        repo.save(wf)
        val loaded = assertIs<DecodeResult.Success>(repo.load("wf1"))
        assertEquals(wf, loaded.workflow)
    }

    @Test
    fun loadOfAnUnknownIdIsNull() {
        assertNull(repo.load("nope"))
    }

    @Test
    fun savingAgainReplacesTheFileAndLeavesNoTempFile() {
        repo.save(workflow(name = "Old"))
        repo.save(workflow(name = "New"))
        val loaded = assertIs<DecodeResult.Success>(repo.load("wf1"))
        assertEquals("New", loaded.workflow.name)
        assertFalse(File(root, "wf1/workflow.json.tmp").exists())
    }

    @Test
    fun listShowsSavedWorkflows() {
        repo.save(workflow(id = "a", name = "Alpha"))
        repo.save(workflow(id = "b", name = "Beta"))
        val summaries = repo.list()
        assertEquals(setOf("a", "b"), summaries.map { it.id }.toSet())
        assertEquals(setOf("Alpha", "Beta"), summaries.mapNotNull { it.name }.toSet())
        assertTrue(summaries.all { it.problem == null })
    }

    @Test
    fun damagedWorkflowIsListedWithAProblemInsteadOfHidden() {
        File(root, "broken").mkdirs()
        File(root, "broken/workflow.json").writeText("garbage")
        File(root, "not safe name").mkdirs()
        val summaries = repo.list()
        assertEquals(listOf("broken"), summaries.map { it.id })
        assertNotNull(summaries.single().problem)
        assertIs<DecodeResult.Failure>(repo.load("broken"))
    }

    @Test
    fun workflowWhoseIdDoesNotMatchItsFolderIsFlagged() {
        File(root, "folder1").mkdirs()
        File(root, "folder1/workflow.json").writeText(WorkflowCodec().encode(workflow(id = "other")))
        val problem = repo.list().single().problem
        assertTrue(problem!!.contains("does not match"), problem)
    }

    @Test
    fun unsafeIdsAreRejected() {
        assertFailsWith<IllegalArgumentException> { repo.save(workflow(id = "../evil")) }
        assertFailsWith<IllegalArgumentException> { repo.save(workflow(id = "a/b")) }
        assertFailsWith<IllegalArgumentException> { repo.save(workflow(id = "")) }
        assertFailsWith<IllegalArgumentException> { repo.load("..") }
        assertFailsWith<IllegalArgumentException> { repo.delete("../x") }
        assertFailsWith<IllegalArgumentException> { repo.saveTemplate("wf1", "../x", image(0)) }
    }

    @Test
    fun templatesRoundTripThroughTheEngineStore() {
        repo.save(workflow())
        repo.saveTemplate("wf1", "t1", image(10))
        val store = repo.templates("wf1")
        assertContentEquals(image(10).argb, assertNotNull(store.load("t1")).argb)
        assertNull(store.load("missing"))
        assertNull(store.load("../../etc/passwd"))
    }

    @Test
    fun corruptTemplateFileLoadsAsNull() {
        repo.save(workflow())
        File(root, "wf1/templates").mkdirs()
        File(root, "wf1/templates/t1.vft").writeBytes(byteArrayOf(1, 2, 3))
        assertNull(repo.loadTemplate("wf1", "t1"))
    }

    @Test
    fun deleteRemovesTheWorkflowAndItsImages() {
        repo.save(workflow())
        repo.saveTemplate("wf1", "t1", image(1))
        assertTrue(repo.delete("wf1"))
        assertFalse(File(root, "wf1").exists())
        assertFalse(repo.delete("wf1"))
    }

    @Test
    fun duplicateCopiesTheWorkflowAndItsImages() {
        repo.save(workflow())
        repo.saveTemplate("wf1", "t1", image(5))
        val copy = assertNotNull(repo.duplicate("wf1", "wf2", "Copy of First"))
        assertEquals("wf2", copy.id)
        assertEquals("Copy of First", copy.name)
        assertContentEquals(image(5).argb, assertNotNull(repo.loadTemplate("wf2", "t1")).argb)
        // The original is untouched.
        assertEquals("First", (assertIs<DecodeResult.Success>(repo.load("wf1"))).workflow.name)
        assertNotNull(repo.loadTemplate("wf1", "t1"))
    }

    @Test
    fun duplicateRefusesAMissingSourceOrATakenId() {
        repo.save(workflow(id = "wf1"))
        repo.save(workflow(id = "wf2"))
        assertNull(repo.duplicate("ghost", "wf3", "x"))
        assertNull(repo.duplicate("wf1", "wf2", "x"))
    }

    @Test
    fun pruneRemovesOnlyUnreferencedImages() {
        repo.save(workflow(templateId = "t1"))
        repo.saveTemplate("wf1", "t1", image(1))
        repo.saveTemplate("wf1", "t2", image(2))
        assertEquals(1, repo.pruneTemplates("wf1"))
        assertNotNull(repo.loadTemplate("wf1", "t1"))
        assertNull(repo.loadTemplate("wf1", "t2"))
    }
}
