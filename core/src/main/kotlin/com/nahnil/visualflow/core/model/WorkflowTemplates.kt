package com.nahnil.visualflow.core.model

/** Ids of every reference image the workflow depends on (conditions, preconditions, checks). */
fun Workflow.templateIds(): Set<String> {
    val ids = linkedSetOf<String>()

    fun add(condition: Condition?) {
        when (condition) {
            is Condition.ImageVisible -> ids.add(condition.templateId)
            null -> Unit
        }
    }

    nodes.forEach { node ->
        add(node.precondition)
        add(node.verifyAfter)
        when (val action = node.action) {
            is Action.WaitUntil -> add(action.condition)
            is Action.Check -> add(action.condition)
            else -> Unit
        }
    }
    return ids
}
