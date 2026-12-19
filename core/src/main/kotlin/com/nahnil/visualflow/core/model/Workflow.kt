package com.nahnil.visualflow.core.model

import com.nahnil.visualflow.core.geometry.NormalizedPoint
import com.nahnil.visualflow.core.geometry.NormalizedRect
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Bump when the stored shape changes, and add a migration + test (see docs/STORAGE.md). */
const val WORKFLOW_SCHEMA_VERSION = 1

/**
 * The single canonical workflow model. A step-by-step editor is just a view of a
 * linear graph (see [Workflows.sequential]); a node editor edits the same data.
 *
 * STORAGE RULE: property names and every @SerialName below are part of the saved file
 * format. Never rename them; change the shape only with a schema version bump.
 */
@Serializable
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
@Serializable
data class RunLimits(
    val maxDurationMs: Long = 60L * 60L * 1000L,
    val maxActions: Int = 10_000,
)

@Serializable
data class Node(
    val id: String,
    val action: Action,
    val timeoutMs: Long = 10_000L,
    val maxRetries: Int = 0,
    /** Must hold before [action] runs. */
    val precondition: Condition? = null,
    /** Must hold after [action] ran, otherwise the step counts as failed. */
    val verifyAfter: Condition? = null,
    /** Optional human-readable name shown by editors. */
    val label: String? = null,
)

/** Which outgoing edge the runtime follows. */
@Serializable
enum class Branch { NEXT, ON_TRUE, ON_FALSE, ON_FAILURE }

@Serializable
data class Edge(val from: String, val to: String, val branch: Branch = Branch.NEXT)

@Serializable
sealed interface Condition {
    /** Reference image [templateId] is visible inside [region] with score >= [threshold]. */
    @Serializable
    @SerialName("image_visible")
    data class ImageVisible(
        val templateId: String,
        val region: NormalizedRect,
        val threshold: Double,
    ) : Condition
    // Later: NodeText/NodeId (accessibility tree), TimeOfDay, ...
}

@Serializable
sealed interface Action {
    @Serializable
    @SerialName("do_nothing")
    data object DoNothing : Action

    /** Taps the centre of the most recent successful image match (where the image was found). */
    @Serializable
    @SerialName("tap_last_match")
    data object TapLastMatch : Action

    @Serializable
    @SerialName("tap")
    data class Tap(val at: NormalizedPoint) : Action

    @Serializable
    @SerialName("double_tap")
    data class DoubleTap(val at: NormalizedPoint) : Action

    @Serializable
    @SerialName("long_press")
    data class LongPress(val at: NormalizedPoint, val durationMs: Long) : Action

    @Serializable
    @SerialName("swipe")
    data class Swipe(val from: NormalizedPoint, val to: NormalizedPoint, val durationMs: Long) : Action

    @Serializable
    @SerialName("drag")
    data class Drag(val from: NormalizedPoint, val to: NormalizedPoint, val durationMs: Long) : Action

    @Serializable
    @SerialName("wait")
    data class Wait(val durationMs: Long) : Action

    /** Polls [condition] until true or the node's timeout elapses. */
    @Serializable
    @SerialName("wait_until")
    data class WaitUntil(val condition: Condition) : Action

    /** Evaluates [condition] once and follows ON_TRUE or ON_FALSE. */
    @Serializable
    @SerialName("check")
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
