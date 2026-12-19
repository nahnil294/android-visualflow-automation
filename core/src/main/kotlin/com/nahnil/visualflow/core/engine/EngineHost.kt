package com.nahnil.visualflow.core.engine

import com.nahnil.visualflow.core.model.DecodeResult
import com.nahnil.visualflow.core.model.Severity
import com.nahnil.visualflow.core.model.Workflow
import com.nahnil.visualflow.core.model.WorkflowValidator
import com.nahnil.visualflow.core.model.templateIds
import com.nahnil.visualflow.core.ports.TemplateStore
import com.nahnil.visualflow.core.runtime.RunState
import com.nahnil.visualflow.core.storage.FileWorkflowRepository
import com.nahnil.visualflow.core.storage.SafeIds
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class HostStatus(
    val workflowId: String? = null,
    val state: RunState = RunState.IDLE,
    /** Most recent log lines of the current or last run. */
    val log: List<LogEntry> = emptyList(),
    val lastResult: RunResult? = null,
)

sealed interface StartResult {
    data object Started : StartResult
    data object AlreadyRunning : StartResult
    data object NotFound : StartResult
    data class Damaged(val message: String) : StartResult
    data class Invalid(val problems: List<String>) : StartResult
    data class MissingImages(val ids: List<String>) : StartResult
}

/**
 * The single place that starts, watches and stops runs, so a UI never touches the engine
 * directly. Checks everything that can be checked BEFORE the first gesture (workflow exists,
 * is readable, passes validation, all its reference images are present), then runs it in
 * [scope] and publishes live progress through [status].
 *
 * A new engine is created per run through [engineFactory], because the engine's template
 * store belongs to one workflow.
 */
class EngineHost(
    private val repository: FileWorkflowRepository,
    private val scope: CoroutineScope,
    private val engineFactory: (TemplateStore, EngineConfig, (LogEntry) -> Unit) -> WorkflowEngine,
    private val ioContext: CoroutineContext = Dispatchers.IO,
    private val maxLogLines: Int = 200,
) {
    private val lock = Any()
    private var job: Job? = null
    private var engine: WorkflowEngine? = null
    private val mutableStatus = MutableStateFlow(HostStatus())

    val status: StateFlow<HostStatus> = mutableStatus.asStateFlow()

    suspend fun start(workflowId: String, dryRun: Boolean = false): StartResult {
        if (!SafeIds.isSafe(workflowId)) return StartResult.NotFound
        val ready = when (val prepared = withContext(ioContext) { prepare(workflowId) }) {
            is Prepared.Refused -> return prepared.result
            is Prepared.Ready -> prepared
        }

        synchronized(lock) {
            if (job?.isActive == true) return StartResult.AlreadyRunning
            val newEngine = engineFactory(ready.templates, EngineConfig(dryRun = dryRun), this::onLog)
            engine = newEngine
            mutableStatus.value = HostStatus(workflowId = workflowId)
            job = scope.launch { runAndReport(newEngine, ready.workflow) }
        }
        return StartResult.Started
    }

    fun stop(): Boolean = currentEngine()?.stop() ?: false

    fun pause(): Boolean = currentEngine()?.pause() ?: false

    fun resume(): Boolean = currentEngine()?.resume() ?: false

    private fun currentEngine(): WorkflowEngine? = synchronized(lock) { engine }

    private fun onLog(entry: LogEntry) {
        mutableStatus.update { it.copy(log = (it.log + entry).takeLast(maxLogLines)) }
    }

    private suspend fun runAndReport(engine: WorkflowEngine, workflow: Workflow) = coroutineScope {
        val watcher = launch {
            engine.controller.stateFlow.collect { state ->
                mutableStatus.update { it.copy(state = state) }
            }
        }
        try {
            val result = engine.run(workflow)
            mutableStatus.update { it.copy(state = result.state, lastResult = result) }
        } finally {
            watcher.cancel()
        }
    }

    private fun prepare(id: String): Prepared {
        val loaded = repository.load(id) ?: return Prepared.Refused(StartResult.NotFound)
        val workflow = when (loaded) {
            is DecodeResult.Failure -> return Prepared.Refused(StartResult.Damaged(loaded.message))
            is DecodeResult.Success -> loaded.workflow
        }
        val errors = WorkflowValidator.validate(workflow).filter { it.severity == Severity.ERROR }
        if (errors.isNotEmpty()) {
            return Prepared.Refused(StartResult.Invalid(errors.map { it.message }))
        }
        val missing = workflow.templateIds().filter { repository.loadTemplate(id, it) == null }
        if (missing.isNotEmpty()) return Prepared.Refused(StartResult.MissingImages(missing))
        return Prepared.Ready(workflow, repository.templates(id))
    }

    private sealed interface Prepared {
        class Ready(val workflow: Workflow, val templates: TemplateStore) : Prepared
        class Refused(val result: StartResult) : Prepared
    }
}
