package com.nahnil.visualflow.core.model

import com.nahnil.visualflow.core.geometry.NormalizedPoint

enum class Severity { ERROR, WARNING }

data class ValidationIssue(
    val severity: Severity,
    val nodeId: String?,
    val message: String,
)

/** Static checks run before a workflow is allowed to start (VALIDATING state). */
object WorkflowValidator {

    fun validate(workflow: Workflow): List<ValidationIssue> {
        val issues = mutableListOf<ValidationIssue>()

        fun addError(nodeId: String?, message: String) {
            issues += ValidationIssue(Severity.ERROR, nodeId, message)
        }

        fun addWarning(nodeId: String?, message: String) {
            issues += ValidationIssue(Severity.WARNING, nodeId, message)
        }

        fun checkPoint(nodeId: String, point: NormalizedPoint, label: String) {
            if (!point.isValid) addError(nodeId, "$label is outside the screen (must be 0..1)")
        }

        fun checkDuration(nodeId: String, ms: Long, label: String) {
            if (ms <= 0L) addError(nodeId, "$label must be greater than 0 ms")
        }

        fun checkCondition(nodeId: String, condition: Condition) {
            when (condition) {
                is Condition.ImageVisible -> {
                    if (condition.templateId.isBlank()) {
                        addError(nodeId, "Image condition has no reference image")
                    }
                    if (!(condition.threshold > 0.0 && condition.threshold <= 1.0)) {
                        addError(nodeId, "Match threshold must be greater than 0 and at most 1")
                    }
                    if (!condition.region.isValid) {
                        addError(nodeId, "Search region is invalid")
                    }
                }
            }
        }

        if (workflow.id.isBlank()) addError(null, "Workflow id is empty")
        if (workflow.schemaVersion > WORKFLOW_SCHEMA_VERSION) {
            addError(
                null,
                "Workflow schema ${workflow.schemaVersion} is newer than supported ($WORKFLOW_SCHEMA_VERSION)",
            )
        }
        if (workflow.limits.maxDurationMs <= 0L || workflow.limits.maxActions <= 0) {
            addError(null, "Run limits must be positive")
        }
        if (workflow.nodes.isEmpty()) {
            addError(null, "Workflow has no steps")
            return issues
        }

        val ids = workflow.nodes.map { it.id }
        ids.groupingBy { it }.eachCount().filterValues { it > 1 }.keys
            .forEach { addError(it, "Duplicate node id") }
        val idSet = ids.toSet()

        val start = workflow.startNodeId
        if (start == null) {
            addError(null, "Workflow has no start node")
        } else if (start !in idSet) {
            addError(null, "Start node '$start' does not exist")
        }

        workflow.edges.forEach { edge ->
            if (edge.from !in idSet) addError(null, "Edge starts at unknown node '${edge.from}'")
            if (edge.to !in idSet) addError(null, "Edge ends at unknown node '${edge.to}'")
        }

        workflow.nodes.forEach { node ->
            val id = node.id
            if (node.timeoutMs <= 0L) addError(id, "Timeout must be greater than 0 ms")
            if (node.maxRetries < 0) addError(id, "Retry count cannot be negative")
            node.precondition?.let { checkCondition(id, it) }
            node.verifyAfter?.let { checkCondition(id, it) }

            when (val action = node.action) {
                Action.DoNothing -> Unit
                Action.TapLastMatch -> Unit
                is Action.Tap -> checkPoint(id, action.at, "Tap point")
                is Action.DoubleTap -> checkPoint(id, action.at, "Double-tap point")
                is Action.LongPress -> {
                    checkPoint(id, action.at, "Long-press point")
                    checkDuration(id, action.durationMs, "Long-press duration")
                }
                is Action.Swipe -> {
                    checkPoint(id, action.from, "Swipe start")
                    checkPoint(id, action.to, "Swipe end")
                    checkDuration(id, action.durationMs, "Swipe duration")
                }
                is Action.Drag -> {
                    checkPoint(id, action.from, "Drag start")
                    checkPoint(id, action.to, "Drag end")
                    checkDuration(id, action.durationMs, "Drag duration")
                }
                is Action.Wait -> checkDuration(id, action.durationMs, "Wait")
                is Action.WaitUntil -> checkCondition(id, action.condition)
                is Action.Check -> checkCondition(id, action.condition)
            }

            val outgoing = workflow.edges.filter { it.from == id }
            outgoing.groupBy { it.branch }.forEach { (branch, list) ->
                if (list.size > 1) addError(id, "More than one outgoing edge for branch $branch")
            }
            val branches = outgoing.map { it.branch }.toSet()
            if (node.action is Action.Check) {
                if (Branch.NEXT in branches) addError(id, "A check step must use ON_TRUE/ON_FALSE, not NEXT")
                val hasTrue = Branch.ON_TRUE in branches
                val hasFalse = Branch.ON_FALSE in branches
                if (!hasTrue && !hasFalse) {
                    addError(id, "A check step needs at least one of ON_TRUE / ON_FALSE")
                } else if (!hasTrue) {
                    addWarning(id, "Run ends when the condition is true (no ON_TRUE edge)")
                } else if (!hasFalse) {
                    addWarning(id, "Run ends when the condition is false (no ON_FALSE edge)")
                }
            } else if (Branch.ON_TRUE in branches || Branch.ON_FALSE in branches) {
                addError(id, "Only a check step can use ON_TRUE/ON_FALSE edges")
            }
        }

        if (start != null && start in idSet) {
            val next = workflow.edges.groupBy({ it.from }, { it.to })
            val seen = mutableSetOf(start)
            val queue = ArrayDeque(listOf(start))
            while (queue.isNotEmpty()) {
                val current = queue.removeFirst()
                next[current].orEmpty().forEach { target ->
                    if (seen.add(target)) queue.add(target)
                }
            }
            workflow.nodes.filter { it.id !in seen }
                .forEach { addWarning(it.id, "Step is not reachable from the start step") }
        }

        return issues
    }
}
