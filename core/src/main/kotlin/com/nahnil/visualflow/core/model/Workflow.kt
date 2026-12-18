package com.nahnil.visualflow.core.model

import com.nahnil.visualflow.core.geometry.NormalizedPoint
import com.nahnil.visualflow.core.geometry.NormalizedRect

/** Bump when the stored shape changes, and add a migration. */
const val WORKFLOW_SCHEMA_VERSION = 1

/**
 * The single canonical workflow model. A step-by-step editor is just a view of a
 * linear graph (see [Workflows.sequential]); a node editor edits the same data.
 */
data class Workflow(
    val id: String,
    val name: String,
    val schemaVersion: Int = WORKFLOW_SCHEMA_VERSION,
    /** App this workflow is written for; the runtime pauses if another app is in front. */
    val targetPackage: String? = null,
    val startNodeId: String? = null,
    val nodes: List<Node> = emptyList(),
    val edges: List<Edge> = emptyList(),
    val limits: RunLimits = RunLimits(),
)

/** Hard safety caps so a broken workflow cannot run forever. */
data class RunLimits(
    val maxDurationMs: Long = 60L * 60L * 1000L,
    val maxActions: Int = 10_000,
)

data class Node(
    val id: String,
    val action: Action,
    val timeoutMs: Long = 10_000L,
    val maxRetries: Int = 0,
    /** Must hold before [action] runs. */
    val precondition: Condition? = null,
    /** Must hold after [action] ran, otherwise the step counts as failed. */
    val verifyAfter: Condition? = null,
)

/** Which outgoing edge the runtime follows. */
enum class Branch { NEXT, ON_TRUE, ON_FALSE, ON_FAILURE }

data class Edge(val from: String, val to: String, val branch: Branch = Branch.NEXT)

sealed interface Condition {
    /** Reference image [templateId] is visible inside [region] with score >= [threshold]. */
    data class ImageVisible(
        val templateId: String,
        val region: NormalizedRect,
        val threshold: Double,
    ) : Condition
    // Later: NodeText/NodeId (accessibility tree), TimeOfDay, ...
}

sealed interface Action {
    data object DoNothing : Action
    data class Tap(val at: NormalizedPoint) : Action
    data class DoubleTap(val at: NormalizedPoint) : Action
    data class LongPress(val at: NormalizedPoint, val durationMs: Long) : Action
    data class Swipe(val from: NormalizedPoint, val to: NormalizedPoint, val durationMs: Long) : Action
    data class Drag(val from: NormalizedPoint, val to: NormalizedPoint, val durationMs: Long) : Action
    data class Wait(val durationMs: Long) : Action

    /** Polls [condition] until true or the node's timeout elapses. */
    data class WaitUntil(val condition: Condition) : Action

    /** Evaluates [condition] once and follows ON_TRUE or ON_FALSE. */
    data class Check(val condition: Condition) : Action
}

object Workflows {
    /** Builds a linear workflow n1 -> n2 -> ... from a list of actions. */
    fun sequential(
        id: String,
        name: String,
        actions: List<Action>,
        targetPackage: String? = null,
    ): Workflow {
        val nodes = actions.mapIndexed { index, action -> Node(id = "n${index + 1}", action = action) }
        val edges = nodes.zipWithNext { a, b -> Edge(a.id, b.id) }
        return Workflow(
            id = id,
            name = name,
            targetPackage = targetPackage,
            startNodeId = nodes.firstOrNull()?.id,
            nodes = nodes,
            edges = edges,
        )
    }
}
