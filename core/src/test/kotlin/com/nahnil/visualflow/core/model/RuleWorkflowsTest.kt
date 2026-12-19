package com.nahnil.visualflow.core.model

import com.nahnil.visualflow.core.geometry.NormalizedPoint
import com.nahnil.visualflow.core.geometry.NormalizedRect
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RuleWorkflowsTest {
    private fun cond(id: String) = Condition.ImageVisible(id, NormalizedRect(0.0, 0.0, 1.0, 1.0), 0.9)

    private fun twoRules() = RuleSet(
        rules = listOf(
            Rule("Collect reward", cond("reward"), listOf(Action.TapLastMatch)),
            Rule("Close popup", cond("close"), listOf(Action.TapLastMatch, Action.Wait(500L), Action.Tap(NormalizedPoint(0.5, 0.9)))),
        ),
        idleDelayMs = 2_000L,
    )

    @Test
    fun buildProducesAValidWorkflowWithTheDocumentedShape() {
        val wf = RuleWorkflows.build("w", "Idle", twoRules())
        assertEquals(emptyList(), WorkflowValidator.validate(wf))
        assertEquals("r1_check", wf.startNodeId)
        // r1_check, r1_a1, r2_check, r2_a1..a3, idle
        assertEquals(
            listOf("r1_check", "r1_a1", "r2_check", "r2_a1", "r2_a2", "r2_a3", "idle"),
            wf.nodes.map { it.id },
        )
        assertTrue(Edge("r1_check", "r1_a1", Branch.ON_TRUE) in wf.edges)
        assertTrue(Edge("r1_check", "r2_check", Branch.ON_FALSE) in wf.edges)
        assertTrue(Edge("r2_check", "idle", Branch.ON_FALSE) in wf.edges)
        assertTrue(Edge("r2_a3", "idle") in wf.edges)
        assertTrue(Edge("idle", "r1_check") in wf.edges)
        assertEquals(2_000L, (wf.nodes.last().action as Action.Wait).durationMs)
        assertEquals("Collect reward", wf.nodes.first().label)
    }

    @Test
    fun parseRecoversTheRuleSetExactly() {
        val original = twoRules()
        val wf = RuleWorkflows.build(
            "w",
            "Idle",
            original,
            targetPackage = "com.game",
            limits = RunLimits(maxDurationMs = 5_000L, maxActions = 9),
        )
        assertEquals(original, RuleWorkflows.parse(wf))
    }

    @Test
    fun parseRefusesGraphsThatAreNotExactlyARuleWorkflow() {
        val wf = RuleWorkflows.build("w", "Idle", twoRules())
        assertNull(RuleWorkflows.parse(wf.copy(edges = wf.edges.drop(1))))
        assertNull(RuleWorkflows.parse(wf.copy(startNodeId = "r2_check")))
        assertNull(RuleWorkflows.parse(wf.copy(nodes = wf.nodes + Node("extra", Action.DoNothing))))
        assertNull(RuleWorkflows.parse(Workflows.sequential("w", "n", listOf(Action.Wait(100L)))))
    }

    @Test
    fun anEditedStepParametersStillParsesAsLongAsTheShapeIsTheSame() {
        val original = twoRules()
        val edited = original.copy(
            rules = original.rules.map { it.copy(actions = listOf(Action.Tap(NormalizedPoint(0.1, 0.2)))) },
        )
        val wf = RuleWorkflows.build("w", "Idle", edited)
        assertEquals(edited, RuleWorkflows.parse(wf))
    }

    @Test
    fun problemsExplainWhyARuleSetCannotBeUsed() {
        assertTrue(RuleSet(emptyList()).problems().isNotEmpty())
        assertTrue(RuleSet(listOf(Rule("a", cond("x"), emptyList()))).problems().any { it.contains("no action") })
        val withCheck = RuleSet(listOf(Rule("a", cond("x"), listOf(Action.Check(cond("y"))))))
        assertTrue(withCheck.problems().any { it.contains("Check") })
        assertTrue(RuleSet(listOf(Rule("a", cond("x"), listOf(Action.TapLastMatch))), idleDelayMs = 0L).problems().isNotEmpty())
        assertEquals(emptyList(), twoRules().problems())
    }

    @Test
    fun buildRefusesAnEmptyRuleSet() {
        assertFailsWith<IllegalArgumentException> { RuleWorkflows.build("w", "n", RuleSet(emptyList())) }
    }

    @Test
    fun tapLastMatchIsAValidStandaloneStep() {
        val wf = Workflows.sequential("w", "n", listOf(Action.TapLastMatch))
        assertEquals(emptyList(), WorkflowValidator.validate(wf))
    }

    @Test
    fun ruleWorkflowsSurviveSaveAndLoadAndStillParse() {
        val codec = WorkflowCodec()
        val wf = RuleWorkflows.build("w", "Idle ✓", twoRules(), targetPackage = "com.game")
        val loaded = assertIs<DecodeResult.Success>(codec.decode(codec.encode(wf)))
        assertEquals(wf, loaded.workflow)
        assertNotNull(RuleWorkflows.parse(loaded.workflow))
    }
}
