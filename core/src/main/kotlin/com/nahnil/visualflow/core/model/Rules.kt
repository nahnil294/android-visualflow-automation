package com.nahnil.visualflow.core.model

/** "When this image is visible, do these actions." The usual shape of an idle-game script. */
data class Rule(
    val name: String,
    val condition: Condition.ImageVisible,
    val actions: List<Action>,
)

/**
 * A list of rules checked in order, over and over: the first rule whose image is visible
 * runs its actions, then the script waits [idleDelayMs] and starts again from the first rule.
 */
data class RuleSet(
    val rules: List<Rule>,
    val idleDelayMs: Long = DEFAULT_IDLE_DELAY_MS,
) {
    /** Human-readable reasons the rule set cannot be turned into a workflow (empty when fine). */
    fun problems(): List<String> {
        val out = mutableListOf<String>()
        if (rules.isEmpty()) out += "Add at least one rule"
        if (idleDelayMs <= 0L) out += "The idle delay must be greater than 0 ms"
        rules.forEachIndexed { index, rule ->
            val label = "Rule ${index + 1}" + if (rule.name.isNotBlank()) " (${rule.name})" else ""
            if (rule.actions.isEmpty()) out += "$label has no action"
            if (rule.actions.any { it is Action.Check }) out += "$label cannot contain a Check step"
        }
        return out
    }

    companion object {
        const val DEFAULT_IDLE_DELAY_MS = 1_000L
    }
}

/**
 * Rules are a VIEW of the canonical graph, like the step list: [build] turns a rule set into a
 * [Workflow] and [parse] recovers it. There is no second copy of the data.
 *
 * Graph shape, for rules 1..n:
 *
 *   r1_check --ON_TRUE--> r1_a1 -> r1_a2 -> ... -> idle
 *       \--ON_FALSE--> r2_check --ON_TRUE--> r2_a1 -> ... -> idle
 *                          \--ON_FALSE--> ... -> rN_check --ON_FALSE--> idle
 *   idle (Wait idleDelayMs) -> r1_check
 *
 * Node ids follow this naming; [parse] relies on it and refuses any graph that [build]
 * would not have produced exactly.
 */
object RuleWorkflows {
    const val IDLE_ID = "idle"
    private const val FIRST_CHECK_ID = "r1_check"

    /** Idle scripts run for hours: a looser default than the general 1 hour / 10,000 actions. */
    val DEFAULT_LIMITS = RunLimits(maxDurationMs = 8L * 60L * 60L * 1000L, maxActions = 100_000)

    fun build(
        id: String,
        name: String,
        ruleSet: RuleSet,
        targetPackage: String? = null,
        limits: RunLimits = DEFAULT_LIMITS,
    ): Workflow {
        require(ruleSet.rules.isNotEmpty()) { "A rule workflow needs at least one rule" }
        val rules = ruleSet.rules
        val nodes = mutableListOf<Node>()
        val edges = mutableListOf<Edge>()

        rules.forEachIndexed { index, rule ->
            val n = index + 1
            val checkId = "r${n}_check"
            val nextCheckId = if (index + 1 < rules.size) "r${n + 1}_check" else IDLE_ID
            val actionIds = rule.actions.indices.map { "r${n}_a${it + 1}" }

            nodes += Node(checkId, Action.Check(rule.condition), label = rule.name)
            rule.actions.forEachIndexed { j, action -> nodes += Node(actionIds[j], action) }

            edges += Edge(checkId, actionIds.firstOrNull() ?: IDLE_ID, Branch.ON_TRUE)
            edges += Edge(checkId, nextCheckId, Branch.ON_FALSE)
            actionIds.forEachIndexed { j, actionId ->
                edges += Edge(actionId, actionIds.getOrNull(j + 1) ?: IDLE_ID)
            }
        }
        nodes += Node(IDLE_ID, Action.Wait(ruleSet.idleDelayMs))
        edges += Edge(IDLE_ID, FIRST_CHECK_ID)

        return Workflow(
            id = id,
            name = name,
            targetPackage = targetPackage,
            startNodeId = FIRST_CHECK_ID,
            nodes = nodes,
            edges = edges,
            limits = limits,
        )
    }

    /** The rule set behind [workflow], or null when it is not exactly a rule workflow. */
    fun parse(workflow: Workflow): RuleSet? {
        val byId = workflow.nodes.associateBy { it.id }
        val idle = byId[IDLE_ID] ?: return null
        val wait = idle.action as? Action.Wait ?: return null

        val rules = mutableListOf<Rule>()
        var n = 1
        while (true) {
            val check = byId["r${n}_check"] ?: break
            val checkAction = check.action as? Action.Check ?: return null
            val condition = checkAction.condition as? Condition.ImageVisible ?: return null
            val actions = mutableListOf<Action>()
            var j = 1
            while (true) {
                val node = byId["r${n}_a$j"] ?: break
                actions += node.action
                j++
            }
            rules += Rule(check.label ?: "", condition, actions)
            n++
        }
        if (rules.isEmpty()) return null

        val ruleSet = RuleSet(rules, wait.durationMs)
        val rebuilt = try {
            build(workflow.id, workflow.name, ruleSet, workflow.targetPackage, workflow.limits)
        } catch (e: IllegalArgumentException) {
            return null
        }
        return if (rebuilt == workflow.copy(schemaVersion = rebuilt.schemaVersion)) ruleSet else null
    }
}
