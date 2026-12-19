@file:OptIn(ExperimentalCoroutinesApi::class)

package com.nahnil.visualflow.core.engine

import com.nahnil.visualflow.core.geometry.DevicePoint
import com.nahnil.visualflow.core.geometry.NormalizedPoint
import com.nahnil.visualflow.core.geometry.NormalizedRect
import com.nahnil.visualflow.core.model.Action
import com.nahnil.visualflow.core.model.Condition
import com.nahnil.visualflow.core.model.Edge
import com.nahnil.visualflow.core.model.Node
import com.nahnil.visualflow.core.model.Rule
import com.nahnil.visualflow.core.model.RuleSet
import com.nahnil.visualflow.core.model.RuleWorkflows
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
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.runTest

private class RuleInput : InputInjector {
    val taps = mutableListOf<DevicePoint>()
    override suspend fun tap(at: DevicePoint): Boolean { taps += at; return true }
    override suspend fun longPress(at: DevicePoint, durationMs: Long): Boolean = true
    override suspend fun swipe(from: DevicePoint, to: DevicePoint, durationMs: Long): Boolean = true
    override suspend fun drag(from: DevicePoint, to: DevicePoint, durationMs: Long): Boolean = true
}

private class RuleFrames : FrameSource {
    override suspend fun capture(): Frame? = Frame(4, 4, IntArray(16))
}

/** Each template is a 1x1 image whose only pixel identifies it, so the matcher can tell them apart. */
private class RuleTemplates : TemplateStore {
    override fun load(templateId: String): Frame? = Frame(1, 1, intArrayOf(templateId.hashCode()))
}

/** [found] maps a template id to where it is "on screen"; templates not listed are never visible. */
private class RuleMatcher(found: Map<String, NormalizedPoint>) : ImageMatcher {
    private val byCode = found.mapKeys { it.key.hashCode() }

    override fun match(frame: Frame, template: Frame, searchRegion: NormalizedRect, threshold: Double): MatchResult {
        val at = byCode[template.argb[0]]
        return if (at != null) MatchResult(1.0, true, at) else MatchResult(0.0, false, null)
    }
}

class RuleEngineTest {
    private val whole = NormalizedRect(0.0, 0.0, 1.0, 1.0)
    private fun cond(id: String) = Condition.ImageVisible(id, whole, 0.9)

    private fun engine(scheduler: TestCoroutineScheduler, input: RuleInput, found: Map<String, NormalizedPoint>) =
        WorkflowEngine(
            frames = RuleFrames(),
            matcher = RuleMatcher(found),
            input = input,
            templates = RuleTemplates(),
            screen = ScreenInfo { ScreenSize(1000, 2000) },
            foreground = ForegroundMonitor { null },
            clock = Clock { scheduler.currentTime },
            matcherContext = EmptyCoroutineContext,
        )

    @Test
    fun tapLastMatchTapsWhereTheImageWasFound() = runTest {
        val input = RuleInput()
        val wf = Workflow(
            id = "w",
            name = "n",
            startNodeId = "wait",
            nodes = listOf(
                Node("wait", Action.WaitUntil(cond("btn"))),
                Node("tap", Action.TapLastMatch),
            ),
            edges = listOf(Edge("wait", "tap")),
        )
        val result = engine(testScheduler, input, mapOf("btn" to NormalizedPoint(0.75, 0.5))).run(wf)
        assertEquals(RunState.COMPLETED, result.state)
        assertEquals(listOf(DevicePoint(750, 1000)), input.taps)
    }

    @Test
    fun tapLastMatchWorksRightAfterAPrecondition() = runTest {
        val input = RuleInput()
        val wf = Workflow(
            id = "w",
            name = "n",
            startNodeId = "n1",
            nodes = listOf(Node("n1", Action.TapLastMatch, precondition = cond("btn"))),
        )
        val result = engine(testScheduler, input, mapOf("btn" to NormalizedPoint(0.25, 0.25))).run(wf)
        assertEquals(RunState.COMPLETED, result.state)
        assertEquals(listOf(DevicePoint(250, 500)), input.taps)
    }

    @Test
    fun tapLastMatchWithoutAnyMatchFailsInsteadOfTappingNowhere() = runTest {
        val input = RuleInput()
        val wf = Workflow(
            id = "w",
            name = "n",
            startNodeId = "n1",
            nodes = listOf(Node("n1", Action.TapLastMatch)),
        )
        val result = engine(testScheduler, input, emptyMap()).run(wf)
        assertEquals(RunState.FAILED, result.state)
        assertTrue(result.reason!!.contains("No image has been matched"), result.reason)
        assertEquals(emptyList(), input.taps)
    }

    @Test
    fun aRuleWorkflowSkipsRulesWhoseImageIsAbsentAndLoopsWithTheIdleDelay() = runTest {
        val input = RuleInput()
        val rules = RuleSet(
            rules = listOf(
                Rule("never visible", cond("absent"), listOf(Action.Tap(NormalizedPoint(0.1, 0.1)))),
                Rule("visible", cond("present"), listOf(Action.TapLastMatch)),
            ),
            idleDelayMs = 1_000L,
        )
        val wf = RuleWorkflows.build("w", "rules", rules, limits = RunLimits(maxActions = 2))
        val result = engine(testScheduler, input, mapOf("present" to NormalizedPoint(0.75, 0.5))).run(wf)

        // Two loops of: check rule 1 (absent), check rule 2 (present), tap where found, wait 1 s.
        assertEquals(listOf(DevicePoint(750, 1000), DevicePoint(750, 1000)), input.taps)
        assertEquals(RunState.FAILED, result.state)
        assertTrue(result.reason!!.contains("Maximum number of actions"), result.reason)
        assertEquals(2_000L, result.elapsedMs)
    }
}
