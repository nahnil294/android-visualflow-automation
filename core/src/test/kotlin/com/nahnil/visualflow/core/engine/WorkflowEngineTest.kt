@file:OptIn(ExperimentalCoroutinesApi::class)

package com.nahnil.visualflow.core.engine

import com.nahnil.visualflow.core.geometry.DevicePoint
import com.nahnil.visualflow.core.geometry.NormalizedPoint
import com.nahnil.visualflow.core.geometry.NormalizedRect
import com.nahnil.visualflow.core.model.Action
import com.nahnil.visualflow.core.model.Branch
import com.nahnil.visualflow.core.model.Condition
import com.nahnil.visualflow.core.model.Edge
import com.nahnil.visualflow.core.model.Node
import com.nahnil.visualflow.core.model.RunLimits
import com.nahnil.visualflow.core.model.Workflow
import com.nahnil.visualflow.core.ports.Clock
import com.nahnil.visualflow.core.ports.ForegroundMonitor
import com.nahnil.visualflow.core.ports.Frame
import com.nahnil.visualflow.core.ports.FrameSource
import com.nahnil.visualflow.core.ports.ImageMatcher
import com.nahnil.visualflow.core.ports.InputInjector
import com.nahnil.visualflow.core.ports.MatchResult
import com.nahnil.visualflow.core.ports.ScreenInfo
import com.nahnil.visualflow.core.ports.ScreenSize
import com.nahnil.visualflow.core.ports.TemplateStore
import com.nahnil.visualflow.core.runtime.RunState
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest

private class FakeInput(var accept: Boolean = true) : InputInjector {
    val taps = mutableListOf<DevicePoint>()
    var tapCalls = 0

    override suspend fun tap(at: DevicePoint): Boolean {
        tapCalls++
        if (accept) taps += at
        return accept
    }

    override suspend fun longPress(at: DevicePoint, durationMs: Long): Boolean = accept

    override suspend fun swipe(from: DevicePoint, to: DevicePoint, durationMs: Long): Boolean = accept

    override suspend fun drag(from: DevicePoint, to: DevicePoint, durationMs: Long): Boolean = accept
}

private class FakeFrames(private val available: Boolean) : FrameSource {
    override suspend fun capture(): Frame? = if (available) Frame(4, 4, IntArray(16)) else null
}

private class FakeMatcher(private val matched: () -> Boolean) : ImageMatcher {
    override fun match(
        frame: Frame,
        template: Frame,
        searchRegion: NormalizedRect,
        threshold: Double,
    ): MatchResult {
        val m = matched()
        return MatchResult(if (m) 1.0 else 0.0, m, if (m) NormalizedPoint(0.5, 0.5) else null)
    }
}

private class FakeTemplates(private val known: Set<String>) : TemplateStore {
    override fun load(templateId: String): Frame? =
        if (templateId in known) Frame(2, 2, IntArray(4)) else null
}

private class Harness(
    scheduler: TestCoroutineScheduler,
    matched: () -> Boolean = { false },
    templates: Set<String> = setOf("tpl"),
    framesAvailable: Boolean = true,
    private val foregroundPackage: () -> String? = { null },
) {
    val input = FakeInput()
    private val frames = FakeFrames(framesAvailable)
    private val matcher = FakeMatcher(matched)
    private val templateStore = FakeTemplates(templates)
    private val clock = Clock { scheduler.currentTime }

    fun engine(config: EngineConfig = EngineConfig()) = WorkflowEngine(
        frames = frames,
        matcher = matcher,
        input = input,
        templates = templateStore,
        screen = ScreenInfo { ScreenSize(1000, 2000) },
        foreground = ForegroundMonitor { foregroundPackage() },
        clock = clock,
        config = config,
        matcherContext = EmptyCoroutineContext,
    )
}

class WorkflowEngineTest {
    private val center = NormalizedPoint(0.5, 0.5)
    private val condition = Condition.ImageVisible("tpl", NormalizedRect(0.0, 0.0, 1.0, 1.0), 0.9)

    private fun linear(vararg nodes: Node, limits: RunLimits = RunLimits(), targetPackage: String? = null) =
        Workflow(
            id = "w",
            name = "test",
            targetPackage = targetPackage,
            startNodeId = nodes.first().id,
            nodes = nodes.toList(),
            edges = nodes.toList().zipWithNext { a, b -> Edge(a.id, b.id) },
            limits = limits,
        )

    @Test
    fun sequentialTapsAreConvertedToDevicePixels() = runTest {
        val h = Harness(testScheduler)
        val wf = linear(Node("n1", Action.Tap(center)), Node("n2", Action.Tap(NormalizedPoint(0.25, 0.75))))
        val result = h.engine().run(wf)
        assertEquals(RunState.COMPLETED, result.state)
        assertEquals(listOf(DevicePoint(500, 1000), DevicePoint(250, 1500)), h.input.taps)
        assertEquals(2, result.actionsExecuted)
    }

    @Test
    fun doubleTapSendsTwoTapsWithAGap() = runTest {
        val h = Harness(testScheduler)
        val result = h.engine().run(linear(Node("n1", Action.DoubleTap(center))))
        assertEquals(RunState.COMPLETED, result.state)
        assertEquals(2, h.input.taps.size)
        assertEquals(80L, result.elapsedMs)
    }

    @Test
    fun waitUntilContinuesWhenTheImageAppears() = runTest {
        val h = Harness(testScheduler, matched = { testScheduler.currentTime >= 1200L })
        val wf = linear(Node("n1", Action.WaitUntil(condition), timeoutMs = 10_000L), Node("n2", Action.Tap(center)))
        val result = h.engine().run(wf)
        assertEquals(RunState.COMPLETED, result.state)
        assertEquals(1, h.input.taps.size)
        assertEquals(1500L, result.elapsedMs) // polls at 0, 500, 1000, 1500
    }

    @Test
    fun waitUntilTimeoutFailsTheRun() = runTest {
        val h = Harness(testScheduler)
        val wf = linear(Node("n1", Action.WaitUntil(condition), timeoutMs = 1_000L), Node("n2", Action.Tap(center)))
        val result = h.engine().run(wf)
        assertEquals(RunState.FAILED, result.state)
        assertTrue(result.reason!!.contains("Timed out"), result.reason)
        assertEquals(0, h.input.tapCalls)
    }

    @Test
    fun onFailureEdgeIsFollowedInsteadOfFailingTheRun() = runTest {
        val h = Harness(testScheduler)
        val wf = Workflow(
            id = "w",
            name = "t",
            startNodeId = "wait",
            nodes = listOf(
                Node("wait", Action.WaitUntil(condition), timeoutMs = 500L),
                Node("recover", Action.Tap(center)),
            ),
            edges = listOf(Edge("wait", "recover", Branch.ON_FAILURE)),
        )
        val result = h.engine().run(wf)
        assertEquals(RunState.COMPLETED, result.state)
        assertEquals(1, h.input.taps.size)
    }

    @Test
    fun checkFollowsTheTrueBranchWhenTheImageIsVisible() = runTest {
        val h = Harness(testScheduler, matched = { true })
        val result = h.engine().run(branching())
        assertEquals(RunState.COMPLETED, result.state)
        assertEquals(listOf(DevicePoint(250, 500)), h.input.taps)
    }

    @Test
    fun checkFollowsTheFalseBranchWhenTheImageIsMissing() = runTest {
        val h = Harness(testScheduler, matched = { false })
        val result = h.engine().run(branching())
        assertEquals(RunState.COMPLETED, result.state)
        assertEquals(listOf(DevicePoint(750, 1500)), h.input.taps)
    }

    private fun branching() = Workflow(
        id = "w",
        name = "t",
        startNodeId = "check",
        nodes = listOf(
            Node("check", Action.Check(condition)),
            Node("yes", Action.Tap(NormalizedPoint(0.25, 0.25))),
            Node("no", Action.Tap(NormalizedPoint(0.75, 0.75))),
        ),
        edges = listOf(
            Edge("check", "yes", Branch.ON_TRUE),
            Edge("check", "no", Branch.ON_FALSE),
        ),
    )

    @Test
    fun rejectedGestureIsRetriedThenFailsTheRun() = runTest {
        val h = Harness(testScheduler)
        h.input.accept = false
        val result = h.engine().run(linear(Node("n1", Action.Tap(center), maxRetries = 2)))
        assertEquals(RunState.FAILED, result.state)
        assertEquals(3, h.input.tapCalls)
        assertEquals(3, result.actionsExecuted)
        assertTrue(result.reason!!.contains("rejected"), result.reason)
    }

    @Test
    fun dryRunSendsNothingButCountsActions() = runTest {
        val h = Harness(testScheduler)
        val result = h.engine(EngineConfig(dryRun = true)).run(linear(Node("n1", Action.Tap(center))))
        assertEquals(RunState.COMPLETED, result.state)
        assertEquals(0, h.input.tapCalls)
        assertEquals(1, result.actionsExecuted)
        assertTrue(result.log.any { it.message.contains("dry-run") })
    }

    @Test
    fun maxActionsStopsALoopingWorkflow() = runTest {
        val h = Harness(testScheduler)
        val wf = Workflow(
            id = "w",
            name = "loop",
            startNodeId = "n1",
            nodes = listOf(Node("n1", Action.Tap(center))),
            edges = listOf(Edge("n1", "n1")),
            limits = RunLimits(maxActions = 5),
        )
        val result = h.engine().run(wf)
        assertEquals(RunState.FAILED, result.state)
        assertEquals(5, h.input.tapCalls)
        assertTrue(result.reason!!.contains("Maximum number of actions"), result.reason)
    }

    @Test
    fun maxDurationStopsALongWait() = runTest {
        val h = Harness(testScheduler)
        val wf = linear(Node("n1", Action.Wait(10_000L)), limits = RunLimits(maxDurationMs = 1_000L))
        val result = h.engine().run(wf)
        assertEquals(RunState.FAILED, result.state)
        assertTrue(result.reason!!.contains("Maximum run time"), result.reason)
    }

    @Test
    fun stopEndsARunningWorkflow() = runTest {
        val h = Harness(testScheduler)
        val engine = h.engine()
        val run = async { engine.run(linear(Node("n1", Action.Wait(60_000L)))) }
        advanceTimeBy(1_000L)
        assertTrue(engine.stop())
        val result = run.await()
        assertEquals(RunState.STOPPED, result.state)
    }

    @Test
    fun aSecondRunIsRejectedWhileOneIsActive() = runTest {
        val h = Harness(testScheduler)
        val engine = h.engine()
        val first = async { engine.run(linear(Node("n1", Action.Wait(60_000L)))) }
        advanceTimeBy(100L)
        val second = engine.run(linear(Node("n1", Action.Tap(center))))
        assertTrue(second.reason!!.contains("already active"), second.reason)
        assertEquals(0, h.input.tapCalls)
        engine.stop()
        first.await()
    }

    @Test
    fun invalidWorkflowFailsValidationWithoutTouchingTheScreen() = runTest {
        val h = Harness(testScheduler)
        val result = h.engine().run(Workflow(id = "w", name = "empty"))
        assertEquals(RunState.FAILED, result.state)
        assertTrue(result.reason!!.startsWith("Validation failed"), result.reason)
        assertEquals(0, h.input.tapCalls)
    }

    @Test
    fun pausesWhenAnotherAppIsInFrontAndResumesWhenItIsBack() = runTest {
        val h = Harness(
            testScheduler,
            foregroundPackage = { if (testScheduler.currentTime in 300L until 2_000L) "other.app" else "game.app" },
        )
        val wf = linear(
            Node("n1", Action.Wait(1_000L)),
            Node("n2", Action.Tap(center)),
            targetPackage = "game.app",
        )
        val result = h.engine().run(wf)
        assertEquals(RunState.COMPLETED, result.state)
        assertEquals(1, h.input.taps.size)
        assertTrue(result.log.any { it.message.contains("Paused") })
        assertTrue(result.log.any { it.message.contains("Resumed") })
        assertEquals(2_000L, result.elapsedMs)
    }

    @Test
    fun repeatedCaptureFailuresFailTheRun() = runTest {
        val h = Harness(testScheduler, framesAvailable = false)
        val wf = linear(Node("n1", Action.WaitUntil(condition), timeoutMs = 10_000L))
        val result = h.engine(EngineConfig(maxConsecutiveCaptureFailures = 3)).run(wf)
        assertEquals(RunState.FAILED, result.state)
        assertTrue(result.reason!!.contains("Screen capture failed"), result.reason)
    }

    @Test
    fun missingReferenceImageFailsTheRun() = runTest {
        val h = Harness(testScheduler, templates = emptySet())
        val wf = linear(Node("n1", Action.WaitUntil(condition)))
        val result = h.engine().run(wf)
        assertEquals(RunState.FAILED, result.state)
        assertTrue(result.reason!!.contains("not found"), result.reason)
    }

    @Test
    fun preconditionThatHoldsLetsTheActionRun() = runTest {
        val h = Harness(testScheduler, matched = { true })
        val result = h.engine().run(linear(Node("n1", Action.Tap(center), precondition = condition)))
        assertEquals(RunState.COMPLETED, result.state)
        assertEquals(1, h.input.taps.size)
    }

    @Test
    fun preconditionThatNeverHoldsBlocksTheAction() = runTest {
        val h = Harness(testScheduler, matched = { false })
        val result = h.engine().run(
            linear(Node("n1", Action.Tap(center), timeoutMs = 500L, precondition = condition)),
        )
        assertEquals(RunState.FAILED, result.state)
        assertEquals(0, h.input.tapCalls)
    }

    @Test
    fun failedVerificationFailsTheStepAfterTheActionRan() = runTest {
        val h = Harness(testScheduler, matched = { false })
        val result = h.engine().run(
            linear(Node("n1", Action.Tap(center), timeoutMs = 500L, verifyAfter = condition)),
        )
        assertEquals(RunState.FAILED, result.state)
        assertEquals(1, h.input.tapCalls)
        assertTrue(result.reason!!.contains("Verification"), result.reason)
    }
}
