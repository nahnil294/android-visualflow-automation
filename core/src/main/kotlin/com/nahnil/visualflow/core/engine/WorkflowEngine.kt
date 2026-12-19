package com.nahnil.visualflow.core.engine

import com.nahnil.visualflow.core.geometry.DevicePoint
import com.nahnil.visualflow.core.geometry.NormalizedPoint
import com.nahnil.visualflow.core.geometry.toDevice
import com.nahnil.visualflow.core.model.Action
import com.nahnil.visualflow.core.model.Branch
import com.nahnil.visualflow.core.model.Condition
import com.nahnil.visualflow.core.model.Node
import com.nahnil.visualflow.core.model.Severity
import com.nahnil.visualflow.core.model.Workflow
import com.nahnil.visualflow.core.model.WorkflowValidator
import com.nahnil.visualflow.core.ports.Clock
import com.nahnil.visualflow.core.ports.ForegroundMonitor
import com.nahnil.visualflow.core.ports.FrameSource
import com.nahnil.visualflow.core.ports.ImageMatcher
import com.nahnil.visualflow.core.ports.InputInjector
import com.nahnil.visualflow.core.ports.ScreenInfo
import com.nahnil.visualflow.core.ports.TemplateStore
import com.nahnil.visualflow.core.runtime.RunController
import com.nahnil.visualflow.core.runtime.RunEvent
import com.nahnil.visualflow.core.runtime.RunState
import java.util.Locale
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Runs one [Workflow] at a time. Pure Kotlin: everything platform-specific comes in
 * through the ports, so the whole engine is unit-tested with fakes and virtual time.
 *
 * Semantics (see docs/ENGINE.md):
 *  - precondition: polled until true or the node timeout, otherwise the step fails
 *  - verifyAfter:  polled after the action until true or the node timeout, otherwise the step fails
 *  - a failed step is retried [Node.maxRetries] times (the action is performed again each time),
 *    then follows its ON_FAILURE edge if there is one, otherwise the run fails
 *  - the run fails when RunLimits are exceeded (paused time is not counted)
 *  - when the workflow has a targetPackage and another app is in front, the run pauses by
 *    itself and resumes when the target app is back
 */
class WorkflowEngine(
    private val frames: FrameSource,
    private val matcher: ImageMatcher,
    private val input: InputInjector,
    private val templates: TemplateStore,
    private val screen: ScreenInfo,
    private val foreground: ForegroundMonitor,
    private val clock: Clock,
    private val config: EngineConfig = EngineConfig(),
    private val matcherContext: CoroutineContext = Dispatchers.Default,
    private val onLog: (LogEntry) -> Unit = {},
) {
    val controller = RunController()

    // Per-run state. Only the coroutine inside run() touches it, and the controller
    // guarantees only one run is active at a time.
    private lateinit var workflow: Workflow
    private var startMs = 0L
    private var pausedMs = 0L
    private var actions = 0
    private var captureFailures = 0
    private var lastMatch: NormalizedPoint? = null
    private val log = ArrayDeque<LogEntry>()

    @Volatile
    private var autoPaused = false

    /** User pause. Overrides any automatic pause: the run stays paused until [resume]. */
    fun pause(): Boolean {
        autoPaused = false
        return controller.dispatch(RunEvent.PAUSE)
    }

    fun resume(): Boolean {
        autoPaused = false
        return controller.dispatch(RunEvent.RESUME)
    }

    fun stop(): Boolean = controller.dispatch(RunEvent.STOP)

    suspend fun run(workflow: Workflow): RunResult {
        if (!controller.tryStart()) {
            return RunResult(controller.state, "A run is already active", 0, 0L, emptyList())
        }
        this.workflow = workflow
        log.clear()
        actions = 0
        captureFailures = 0
        lastMatch = null
        pausedMs = 0L
        autoPaused = false
        startMs = clock.nowMs()
        note("Run started: ${workflow.name}")

        val errors = WorkflowValidator.validate(workflow).filter { it.severity == Severity.ERROR }
        if (errors.isNotEmpty()) {
            controller.dispatch(RunEvent.VALIDATION_FAILED)
            return finish("Validation failed: " + errors.joinToString("; ") { it.message })
        }
        controller.dispatch(RunEvent.VALIDATION_OK)

        return try {
            execute()
            controller.dispatch(RunEvent.ALL_STEPS_DONE)
            finish(null)
        } catch (e: RunStopped) {
            finish("Stopped by request")
        } catch (e: RunFailure) {
            controller.dispatch(RunEvent.STEP_FAILED)
            finish(e.reason)
        } catch (e: CancellationException) {
            controller.dispatch(RunEvent.STOP)
            throw e
        } catch (e: Exception) {
            controller.dispatch(RunEvent.STEP_FAILED)
            finish("Unexpected error: ${e.javaClass.simpleName}: ${e.message}")
        }
    }

    // ---- main loop ----

    private suspend fun execute() {
        val nodes = workflow.nodes.associateBy { it.id }
        var currentId: String? = workflow.startNodeId
        while (currentId != null) {
            val node = nodes.getValue(currentId)
            checkpoint()
            note("Step ${node.id}: ${node.action::class.simpleName}")
            val outcome = runWithRetries(node)
            currentId = nextNodeId(node, outcome)
        }
    }

    private fun nextNodeId(node: Node, outcome: Outcome): String? = when (outcome) {
        is Outcome.Done -> edgeTarget(node.id, outcome.branch)
        is Outcome.Failed -> {
            val target = edgeTarget(node.id, Branch.ON_FAILURE)
                ?: throw RunFailure("Step ${node.id} failed: ${outcome.reason}")
            note("Step ${node.id} failed (${outcome.reason}); following ON_FAILURE")
            target
        }
    }

    private fun edgeTarget(from: String, branch: Branch): String? =
        workflow.edges.firstOrNull { it.from == from && it.branch == branch }?.to

    private suspend fun runWithRetries(node: Node): Outcome {
        var last: Outcome.Failed? = null
        for (attempt in 0..node.maxRetries) {
            if (attempt > 0) note("Retry $attempt of ${node.maxRetries} for step ${node.id}")
            when (val outcome = runOnce(node)) {
                is Outcome.Done -> return outcome
                is Outcome.Failed -> last = outcome
            }
        }
        return last ?: Outcome.Failed("Step did not run")
    }

    private suspend fun runOnce(node: Node): Outcome {
        val precondition = node.precondition
        if (precondition != null) {
            controller.dispatch(RunEvent.WAIT_STARTED)
            val held = pollUntil(precondition, node.timeoutMs)
            controller.dispatch(RunEvent.WAIT_ENDED)
            if (!held) return Outcome.Failed("Precondition not met within ${node.timeoutMs} ms")
        }

        val outcome = perform(node)
        if (outcome is Outcome.Failed) return outcome

        val verify = node.verifyAfter
        if (verify != null) {
            controller.dispatch(RunEvent.VERIFY_STARTED)
            val verified = pollUntil(verify, node.timeoutMs)
            controller.dispatch(RunEvent.VERIFY_ENDED)
            if (!verified) return Outcome.Failed("Verification failed within ${node.timeoutMs} ms")
        }
        return outcome
    }

    private suspend fun perform(node: Node): Outcome {
        val size = screen.screenSize()
        fun dev(p: NormalizedPoint): DevicePoint = p.toDevice(size.width, size.height)

        return when (val action = node.action) {
            Action.DoNothing -> Outcome.Done(Branch.NEXT)

            Action.TapLastMatch -> {
                val found = lastMatch
                if (found == null) {
                    Outcome.Failed("No image has been matched yet")
                } else {
                    val at = dev(found)
                    gesture("tap match ${at.x},${at.y}") { input.tap(at) }
                }
            }

            is Action.Tap -> {
                val at = dev(action.at)
                gesture("tap ${at.x},${at.y}") { input.tap(at) }
            }

            is Action.DoubleTap -> {
                val at = dev(action.at)
                gesture("double tap ${at.x},${at.y}") {
                    val first = input.tap(at)
                    delay(config.doubleTapGapMs)
                    val second = input.tap(at)
                    first && second
                }
            }

            is Action.LongPress -> {
                val at = dev(action.at)
                gesture("long press ${at.x},${at.y} for ${action.durationMs} ms") {
                    input.longPress(at, action.durationMs)
                }
            }

            is Action.Swipe -> {
                val from = dev(action.from)
                val to = dev(action.to)
                gesture("swipe ${from.x},${from.y} to ${to.x},${to.y}") {
                    input.swipe(from, to, action.durationMs)
                }
            }

            is Action.Drag -> {
                val from = dev(action.from)
                val to = dev(action.to)
                gesture("drag ${from.x},${from.y} to ${to.x},${to.y}") {
                    input.drag(from, to, action.durationMs)
                }
            }

            is Action.Wait -> {
                interruptibleDelay(action.durationMs)
                Outcome.Done(Branch.NEXT)
            }

            is Action.WaitUntil -> {
                controller.dispatch(RunEvent.WAIT_STARTED)
                val met = pollUntil(action.condition, node.timeoutMs)
                controller.dispatch(RunEvent.WAIT_ENDED)
                if (met) {
                    Outcome.Done(Branch.NEXT)
                } else {
                    Outcome.Failed("Timed out after ${node.timeoutMs} ms waiting for the condition")
                }
            }

            is Action.Check -> when (evaluate(action.condition)) {
                true -> Outcome.Done(Branch.ON_TRUE)
                false -> Outcome.Done(Branch.ON_FALSE)
                null -> Outcome.Failed("Screen capture unavailable")
            }
        }
    }

    private suspend fun gesture(description: String, send: suspend () -> Boolean): Outcome {
        if (actions >= workflow.limits.maxActions) throw RunFailure("Maximum number of actions reached")
        actions++
        if (config.dryRun) {
            note("[dry-run] $description")
            return Outcome.Done(Branch.NEXT)
        }
        val accepted = send()
        if (!accepted) return Outcome.Failed("Gesture rejected by the system: $description")
        note(description)
        return Outcome.Done(Branch.NEXT)
    }

    // ---- conditions ----

    /** Returns true/false, or null when no screen frame was available this time. */
    private suspend fun evaluate(condition: Condition): Boolean? = when (condition) {
        is Condition.ImageVisible -> {
            val frame = frames.capture()
            if (frame == null) {
                captureFailures++
                if (captureFailures >= config.maxConsecutiveCaptureFailures) {
                    throw RunFailure("Screen capture failed $captureFailures times in a row")
                }
                null
            } else {
                captureFailures = 0
                val template = templates.load(condition.templateId)
                    ?: throw RunFailure("Reference image '${condition.templateId}' not found")
                val result = withContext(matcherContext) {
                    matcher.match(frame, template, condition.region, condition.threshold)
                }
                if (result.matched) result.location?.let { lastMatch = it }
                if (result.matched || config.verbose) {
                    note(
                        "Image '${condition.templateId}': score " +
                            String.format(Locale.US, "%.3f", result.score) +
                            ", matched=${result.matched}",
                    )
                }
                result.matched
            }
        }
    }

    private suspend fun pollUntil(condition: Condition, timeoutMs: Long): Boolean {
        val start = clock.nowMs()
        while (true) {
            checkpoint()
            if (evaluate(condition) == true) return true
            val remaining = timeoutMs - (clock.nowMs() - start)
            if (remaining <= 0L) return false
            delay(min(config.pollIntervalMs, remaining))
        }
    }

    private suspend fun interruptibleDelay(totalMs: Long) {
        val end = clock.nowMs() + totalMs
        while (true) {
            checkpoint()
            val remaining = end - clock.nowMs()
            if (remaining <= 0L) return
            delay(min(config.waitSliceMs, remaining))
        }
    }

    // ---- control: stop, pause, foreground guard, limits ----

    private suspend fun checkpoint() {
        while (true) {
            if (controller.state == RunState.STOPPED) throw RunStopped()
            guardForeground()
            if (controller.state == RunState.PAUSED) {
                val before = clock.nowMs()
                delay(config.pauseRecheckMs)
                pausedMs += clock.nowMs() - before
                continue
            }
            break
        }
        val activeMs = clock.nowMs() - startMs - pausedMs
        if (activeMs > workflow.limits.maxDurationMs) throw RunFailure("Maximum run time reached")
    }

    private fun guardForeground() {
        val target = workflow.targetPackage ?: return
        val front = foreground.currentPackage() ?: return
        if (front != target) {
            if (controller.dispatch(RunEvent.PAUSE)) {
                autoPaused = true
                note("Paused: $front is in front, expected $target")
            }
        } else if (autoPaused && controller.state == RunState.PAUSED) {
            if (controller.dispatch(RunEvent.RESUME)) {
                autoPaused = false
                note("Resumed: $target is back in front")
            }
        }
    }

    // ---- helpers ----

    private fun note(message: String) {
        val entry = LogEntry(clock.nowMs() - startMs, message)
        if (log.size >= config.maxLogEntries) log.removeFirst()
        log.addLast(entry)
        onLog(entry)
    }

    private fun finish(reason: String?): RunResult {
        note("Run ended: ${controller.state}" + (reason?.let { " ($it)" } ?: ""))
        return RunResult(controller.state, reason, actions, clock.nowMs() - startMs, log.toList())
    }

    private sealed interface Outcome {
        data class Done(val branch: Branch) : Outcome
        data class Failed(val reason: String) : Outcome
    }

    private class RunStopped : RuntimeException()

    private class RunFailure(val reason: String) : RuntimeException(reason)
}
