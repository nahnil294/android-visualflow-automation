@file:OptIn(ExperimentalCoroutinesApi::class)

package com.nahnil.visualflow.core.engine

import com.nahnil.visualflow.core.geometry.DevicePoint
import com.nahnil.visualflow.core.geometry.NormalizedPoint
import com.nahnil.visualflow.core.geometry.NormalizedRect
import com.nahnil.visualflow.core.model.Action
import com.nahnil.visualflow.core.model.Condition
import com.nahnil.visualflow.core.model.Workflow
import com.nahnil.visualflow.core.model.Workflows
import com.nahnil.visualflow.core.ports.Clock
import com.nahnil.visualflow.core.ports.ForegroundMonitor
import com.nahnil.visualflow.core.ports.Frame
import com.nahnil.visualflow.core.ports.FrameSource
import com.nahnil.visualflow.core.ports.ImageMatcher
import com.nahnil.visualflow.core.ports.InputInjector
import com.nahnil.visualflow.core.ports.MatchResult
import com.nahnil.visualflow.core.ports.ScreenInfo
import com.nahnil.visualflow.core.ports.ScreenSize
import com.nahnil.visualflow.core.runtime.RunState
import com.nahnil.visualflow.core.storage.FileWorkflowRepository
import java.io.File
import java.nio.file.Files
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

private class StubInput : InputInjector {
    var taps = 0
    override suspend fun tap(at: DevicePoint): Boolean { taps++; return true }
    override suspend fun longPress(at: DevicePoint, durationMs: Long): Boolean = true
    override suspend fun swipe(from: DevicePoint, to: DevicePoint, durationMs: Long): Boolean = true
    override suspend fun drag(from: DevicePoint, to: DevicePoint, durationMs: Long): Boolean = true
}

private class StubFrames : FrameSource {
    override suspend fun capture(): Frame? = Frame(4, 4, IntArray(16))
}

private class StubMatcher : ImageMatcher {
    override fun match(frame: Frame, template: Frame, searchRegion: NormalizedRect, threshold: Double) =
        MatchResult(1.0, true, NormalizedPoint(0.5, 0.5))
}

class EngineHostTest {
    private val root: File = Files.createTempDirectory("vf-host").toFile()
    private val repo = FileWorkflowRepository(root)
    private val input = StubInput()
    private val center = NormalizedPoint(0.5, 0.5)

    @AfterTest
    fun cleanUp() {
        root.deleteRecursively()
    }

    private fun host(scope: CoroutineScope, scheduler: TestCoroutineScheduler) = EngineHost(
        repository = repo,
        scope = scope,
        engineFactory = { templates, config, onLog ->
            WorkflowEngine(
                frames = StubFrames(),
                matcher = StubMatcher(),
                input = input,
                templates = templates,
                screen = ScreenInfo { ScreenSize(1000, 2000) },
                foreground = ForegroundMonitor { null },
                clock = Clock { scheduler.currentTime },
                config = config,
                matcherContext = EmptyCoroutineContext,
                onLog = onLog,
            )
        },
        ioContext = EmptyCoroutineContext,
    )

    private fun saveTap(id: String = "w1") =
        repo.save(Workflows.sequential(id, "tap", listOf(Action.Tap(center))))

    private fun saveLongWait(id: String = "w1") =
        repo.save(Workflows.sequential(id, "wait", listOf(Action.Wait(60_000L))))

    @Test
    fun unknownOrUnsafeIdsAreNotFound() = runTest {
        val host = host(backgroundScope, testScheduler)
        assertEquals(StartResult.NotFound, host.start("nope"))
        assertEquals(StartResult.NotFound, host.start("../x"))
    }

    @Test
    fun damagedFileIsReportedBeforeAnythingRuns() = runTest {
        File(root, "bad").mkdirs()
        File(root, "bad/workflow.json").writeText("garbage")
        val result = host(backgroundScope, testScheduler).start("bad")
        assertIs<StartResult.Damaged>(result)
    }

    @Test
    fun invalidWorkflowIsRefusedWithReasons() = runTest {
        repo.save(Workflow(id = "empty", name = "empty"))
        val result = host(backgroundScope, testScheduler).start("empty")
        val invalid = assertIs<StartResult.Invalid>(result)
        assertTrue(invalid.problems.isNotEmpty())
        assertEquals(0, input.taps)
    }

    @Test
    fun missingReferenceImagesAreReportedUpFront() = runTest {
        val cond = Condition.ImageVisible("t1", NormalizedRect(0.0, 0.0, 1.0, 1.0), 0.9)
        repo.save(Workflows.sequential("w1", "n", listOf(Action.WaitUntil(cond))))
        val result = host(backgroundScope, testScheduler).start("w1")
        assertEquals(StartResult.MissingImages(listOf("t1")), result)
    }

    @Test
    fun aRunCompletesAndPublishesItsResult() = runTest {
        saveTap()
        val host = host(backgroundScope, testScheduler)
        assertEquals(StartResult.Started, host.start("w1"))
        runCurrent()
        val status = host.status.value
        assertEquals("w1", status.workflowId)
        assertEquals(RunState.COMPLETED, status.state)
        assertTrue(status.lastResult!!.succeeded)
        assertEquals(1, input.taps)
        assertTrue(status.log.isNotEmpty())
    }

    @Test
    fun dryRunSendsNoGestures() = runTest {
        saveTap()
        val host = host(backgroundScope, testScheduler)
        assertEquals(StartResult.Started, host.start("w1", dryRun = true))
        runCurrent()
        assertEquals(RunState.COMPLETED, host.status.value.state)
        assertEquals(0, input.taps)
        assertEquals(1, host.status.value.lastResult!!.actionsExecuted)
    }

    @Test
    fun secondStartIsRejectedWhileRunningAndAllowedAfterStop() = runTest {
        saveLongWait()
        val host = host(backgroundScope, testScheduler)
        assertEquals(StartResult.Started, host.start("w1"))
        advanceTimeBy(1_000L)
        assertEquals(RunState.RUNNING, host.status.value.state)
        assertEquals(StartResult.AlreadyRunning, host.start("w1"))

        assertTrue(host.stop())
        advanceTimeBy(1_000L)
        assertEquals(RunState.STOPPED, host.status.value.state)

        assertEquals(StartResult.Started, host.start("w1"))
        host.stop()
    }

    @Test
    fun stopWithNothingRunningReturnsFalse() = runTest {
        assertEquals(false, host(backgroundScope, testScheduler).stop())
    }
}
