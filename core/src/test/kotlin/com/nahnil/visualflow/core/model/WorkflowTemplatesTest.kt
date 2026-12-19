package com.nahnil.visualflow.core.model

import com.nahnil.visualflow.core.geometry.NormalizedPoint
import com.nahnil.visualflow.core.geometry.NormalizedRect
import kotlin.test.Test
import kotlin.test.assertEquals

class WorkflowTemplatesTest {
    private fun cond(id: String) = Condition.ImageVisible(id, NormalizedRect(0.0, 0.0, 1.0, 1.0), 0.9)

    @Test
    fun collectsEveryImageReference() {
        val wf = Workflow(
            id = "w",
            name = "n",
            startNodeId = "a",
            nodes = listOf(
                Node("a", Action.WaitUntil(cond("one"))),
                Node("b", Action.Check(cond("two"))),
                Node("c", Action.Tap(NormalizedPoint(0.5, 0.5)), precondition = cond("three"), verifyAfter = cond("four")),
                Node("d", Action.Wait(100L)),
                Node("e", Action.Check(cond("one"))),
            ),
        )
        assertEquals(setOf("one", "two", "three", "four"), wf.templateIds())
    }

    @Test
    fun workflowWithoutImagesHasNone() {
        assertEquals(emptySet(), Workflows.sequential("w", "n", listOf(Action.Wait(100L))).templateIds())
    }
}
