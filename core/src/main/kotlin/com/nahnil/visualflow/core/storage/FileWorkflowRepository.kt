package com.nahnil.visualflow.core.storage

import com.nahnil.visualflow.core.model.DecodeResult
import com.nahnil.visualflow.core.model.Workflow
import com.nahnil.visualflow.core.model.WorkflowCodec
import com.nahnil.visualflow.core.model.templateIds
import com.nahnil.visualflow.core.ports.Frame
import com.nahnil.visualflow.core.ports.TemplateStore
import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** Ids become file names, so they are restricted to a safe alphabet (no path tricks). */
object SafeIds {
    private val pattern = Regex("[A-Za-z0-9_-]{1,64}")

    fun isSafe(id: String): Boolean = pattern.matches(id)
}

data class WorkflowSummary(
    val id: String,
    val name: String?,
    val targetPackage: String?,
    val updatedAtMs: Long,
    /** Non-null when the saved workflow cannot be read; show it as damaged instead of hiding it. */
    val problem: String?,
)

/**
 * Stores each workflow in its own folder:
 *
 *   root/<workflowId>/workflow.json
 *   root/<workflowId>/templates/<templateId>.vft
 *
 * One folder per workflow keeps the JSON and its images together, so duplicate, delete and
 * (later) export are plain folder operations and cannot leave the two halves out of sync.
 * Pure JVM, so it is unit-tested on CI.
 */
class FileWorkflowRepository(
    private val root: File,
    private val codec: WorkflowCodec = WorkflowCodec(),
) {
    init {
        root.mkdirs()
    }

    @Synchronized
    fun list(): List<WorkflowSummary> {
        val dirs = root.listFiles()?.filter { it.isDirectory && SafeIds.isSafe(it.name) }.orEmpty()
        return dirs.map { dir ->
            val file = File(dir, WORKFLOW_FILE)
            if (!file.isFile) {
                WorkflowSummary(dir.name, null, null, dir.lastModified(), "workflow.json is missing")
            } else {
                when (val result = codec.decode(file.readText(Charsets.UTF_8))) {
                    is DecodeResult.Success -> {
                        val wf = result.workflow
                        val problem = if (wf.id != dir.name) "Workflow id does not match its folder" else null
                        WorkflowSummary(dir.name, wf.name, wf.targetPackage, file.lastModified(), problem)
                    }
                    is DecodeResult.Failure ->
                        WorkflowSummary(dir.name, null, null, file.lastModified(), result.message)
                }
            }
        }.sortedByDescending { it.updatedAtMs }
    }

    /** Null when nothing is stored under [id]. */
    @Synchronized
    fun load(id: String): DecodeResult? {
        requireSafe(id)
        val file = File(dir(id), WORKFLOW_FILE)
        if (!file.isFile) return null
        return codec.decode(file.readText(Charsets.UTF_8))
    }

    /** Writes to a temporary file first, then replaces the old one, so a crash cannot truncate it. */
    @Synchronized
    fun save(workflow: Workflow) {
        requireSafe(workflow.id)
        val dir = dir(workflow.id)
        dir.mkdirs()
        val temp = File(dir, "$WORKFLOW_FILE.tmp")
        temp.writeText(codec.encode(workflow), Charsets.UTF_8)
        moveReplacing(temp, File(dir, WORKFLOW_FILE))
    }

    /** Removes the workflow and its images. Returns false when it did not exist. */
    @Synchronized
    fun delete(id: String): Boolean {
        requireSafe(id)
        val dir = dir(id)
        if (!dir.isDirectory) return false
        return dir.deleteRecursively()
    }

    /**
     * Copies a workflow and its images under [newId]. Returns null when the source is missing
     * or unreadable, or when [newId] is already taken.
     */
    @Synchronized
    fun duplicate(id: String, newId: String, newName: String): Workflow? {
        requireSafe(id)
        requireSafe(newId)
        val source = load(id) as? DecodeResult.Success ?: return null
        val target = dir(newId)
        if (target.exists()) return null
        try {
            val sourceTemplates = templatesDir(id)
            if (sourceTemplates.isDirectory) sourceTemplates.copyRecursively(templatesDir(newId))
            val copy = source.workflow.copy(id = newId, name = newName)
            save(copy)
            return copy
        } catch (e: Exception) {
            target.deleteRecursively()
            throw e
        }
    }

    // ---- reference images ----

    /** The [TemplateStore] the engine uses to run [workflowId]. */
    fun templates(workflowId: String): TemplateStore {
        requireSafe(workflowId)
        return TemplateStore { templateId -> loadTemplate(workflowId, templateId) }
    }

    @Synchronized
    fun saveTemplate(workflowId: String, templateId: String, frame: Frame) {
        requireSafe(workflowId)
        requireSafe(templateId)
        val dir = templatesDir(workflowId)
        dir.mkdirs()
        val temp = File(dir, "$templateId$TEMPLATE_EXT.tmp")
        temp.writeBytes(FrameCodec.encode(frame))
        moveReplacing(temp, File(dir, templateId + TEMPLATE_EXT))
    }

    /** Null when the image is missing, corrupt, or the id is unsafe (never throws for bad ids). */
    @Synchronized
    fun loadTemplate(workflowId: String, templateId: String): Frame? {
        requireSafe(workflowId)
        if (!SafeIds.isSafe(templateId)) return null
        val file = File(templatesDir(workflowId), templateId + TEMPLATE_EXT)
        if (!file.isFile) return null
        return FrameCodec.decode(file.readBytes())
    }

    @Synchronized
    fun deleteTemplate(workflowId: String, templateId: String): Boolean {
        requireSafe(workflowId)
        requireSafe(templateId)
        return File(templatesDir(workflowId), templateId + TEMPLATE_EXT).delete()
    }

    /** Deletes images no step of the workflow refers to. Returns how many were removed. */
    @Synchronized
    fun pruneTemplates(workflowId: String): Int {
        val loaded = load(workflowId) as? DecodeResult.Success ?: return 0
        val referenced = loaded.workflow.templateIds()
        val files = templatesDir(workflowId).listFiles().orEmpty()
        var removed = 0
        for (file in files) {
            if (!file.name.endsWith(TEMPLATE_EXT)) continue
            if (file.name.removeSuffix(TEMPLATE_EXT) !in referenced && file.delete()) removed++
        }
        return removed
    }

    // ---- helpers ----

    private fun dir(id: String) = File(root, id)

    private fun templatesDir(id: String) = File(dir(id), TEMPLATES_DIR)

    private fun requireSafe(id: String) {
        require(SafeIds.isSafe(id)) { "Unsafe id: '$id' (allowed: letters, digits, _ and -, up to 64)" }
    }

    private fun moveReplacing(from: File, to: File) {
        try {
            Files.move(
                from.toPath(),
                to.toPath(),
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING,
            )
        } catch (e: AtomicMoveNotSupportedException) {
            Files.move(from.toPath(), to.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }

    private companion object {
        const val WORKFLOW_FILE = "workflow.json"
        const val TEMPLATES_DIR = "templates"
        const val TEMPLATE_EXT = ".vft"
    }
}
