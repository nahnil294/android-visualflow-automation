package com.nahnil.visualflow.core.model

import com.nahnil.visualflow.core.geometry.NormalizedPoint
import com.nahnil.visualflow.core.geometry.NormalizedRect
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class WorkflowValidatorTest {
    private val center = NormalizedPoint(0.5, 0.5)
    private val condition = Condition.ImageVisible("tpl1", NormalizedRect(0.1, 0.1, 0.4, 0.4), 0.9)

    private fun List<ValidationIssue>.errors() = filter { it.severity == Severity.ERROR }
    private fun List<ValidationIssue>.warnings() = filter { it.severity == Severity.WARNING }

    private fun validSequential() = Workflows.sequential(
        id = "wf1",
        name = "Test",
        actions = listOf(Action.Tap(center), Action.Wait(500), Action.Tap(center)),
    )

    @Test
    fun validSequentialWorkflowHasNoIssues() {
        assertEquals(emptyList(), WorkflowValidator.validate(validSequential()))
    }

    @Test
    fun emptyWorkflowIsRejected() {
        val issues = WorkflowValidator.validate(Workflow(id = "w", name = "n"))
        assertTrue(issues.errors().isNotEmpty())
    }

    @Test
    fun missingStartNodeIsAnError() {
        val wf = validSequential().copy(startNodeId = "nope")
        assertTrue(WorkflowValidator.validate(wf).errors().any { it.message.contains("Start node") })
    }

    @Test
    fun edgeToUnknownNodeIsAnError() {
        val wf = validSequential().copy(edges = listOf(Edge("n1", "ghost")))
        assertTrue(WorkflowValidator.validate(wf).errors().any { it.message.contains("unknown node") })
    }

    @Test
    fun duplicateNodeIdsAreAnError() {
        val wf = validSequential().copy(
            nodes = listOf(Node("a", Action.DoNothing), Node("a", Action.DoNothing)),
            startNodeId = "a",
            edges = emptyList(),
        )
        assertTrue(WorkflowValidator.validate(wf).errors().any { it.message.contains("Duplicate") })
    }

    @Test
    fun outOfRangeThresholdIsAnError() {
        val bad = condition.copy(threshold = 1.5)
        val wf = Workflows.sequential("w", "n", listOf(Action.WaitUntil(bad)))
        assertTrue(WorkflowValidator.validate(wf).errors().any { it.message.contains("threshold") })
    }

    @Test
    fun nonPositiveDurationIsAnError() {
        val wf = Workflows.sequential("w", "n", listOf(Action.Wait(0)))
        assertTrue(WorkflowValidator.validate(wf).errors().isNotEmpty())
    }

    @Test
    fun pointOutsideScreenIsAnError() {
        val wf = Workflows.sequential("w", "n", listOf(Action.Tap(NormalizedPoint(1.2, 0.5))))
        assertTrue(WorkflowValidator.validate(wf).errors().isNotEmpty())
    }

    @Test
    fun branchingWorkflowWithBothBranchesIsValid() {
        val wf = Workflow(
            id = "w",
            name = "n",
            startNodeId = "check",
            nodes = listOf(
                Node("check", Action.Check(condition)),
                Node("a", Action.Tap(center)),
                Node("b", Action.DoNothing),
            ),
            edges = listOf(
                Edge("check", "a", Branch.ON_TRUE),
                Edge("check", "b", Branch.ON_FALSE),
            ),
        )
        assertEquals(emptyList(), WorkflowValidator.validate(wf).errors())
    }

    @Test
    fun checkStepWithoutBranchEdgesIsAnError() {
        val wf = Workflow(
            id = "w",
            name = "n",
            startNodeId = "check",
            nodes = listOf(Node("check", Action.Check(condition))),
        )
        assertTrue(WorkflowValidator.validate(wf).errors().isNotEmpty())
    }

    @Test
    fun twoNextEdgesFromOneNodeIsAnError() {
        val wf = Workflow(
            id = "w",
            name = "n",
            startNodeId = "n1",
            nodes = listOf(
                Node("n1", Action.DoNothing),
                Node("n2", Action.DoNothing),
                Node("n3", Action.DoNothing),
            ),
            edges = listOf(Edge("n1", "n2"), Edge("n1", "n3")),
        )
        assertTrue(WorkflowValidator.validate(wf).errors().any { it.message.contains("More than one") })
    }

    @Test
    fun unreachableStepIsOnlyAWarning() {
        val wf = validSequential().let { it.copy(nodes = it.nodes + Node("orphan", Action.DoNothing)) }
        val issues = WorkflowValidator.validate(wf)
        assertEquals(emptyList(), issues.errors())
        assertTrue(issues.warnings().any { it.nodeId == "orphan" })
    }
}
