package com.nahnil.visualflow.core.editor

import com.nahnil.visualflow.core.geometry.NormalizedRect
import com.nahnil.visualflow.core.model.Action
import com.nahnil.visualflow.core.model.Rule
import com.nahnil.visualflow.core.model.RuleSet

/** Immutable edit operations, so the UI keeps one value and never mutates a list in place. */

fun RuleSet.addRule(rule: Rule): RuleSet = copy(rules = rules + rule)

fun RuleSet.removeRule(index: Int): RuleSet {
    require(index in rules.indices) { "No rule at $index" }
    return copy(rules = rules.filterIndexed { i, _ -> i != index })
}

fun RuleSet.moveRule(from: Int, to: Int): RuleSet {
    require(from in rules.indices && to in rules.indices) { "Cannot move rule $from to $to" }
    val list = rules.toMutableList()
    val rule = list.removeAt(from)
    list.add(to, rule)
    return copy(rules = list)
}

fun RuleSet.updateRule(index: Int, transform: (Rule) -> Rule): RuleSet {
    require(index in rules.indices) { "No rule at $index" }
    return copy(rules = rules.mapIndexed { i, rule -> if (i == index) transform(rule) else rule })
}

fun Rule.withAction(action: Action): Rule = copy(actions = actions + action)

fun Rule.withoutAction(index: Int): Rule {
    require(index in actions.indices) { "No action at $index" }
    return copy(actions = actions.filterIndexed { i, _ -> i != index })
}

fun Rule.withActionAt(index: Int, action: Action): Rule {
    require(index in actions.indices) { "No action at $index" }
    return copy(actions = actions.mapIndexed { i, old -> if (i == index) action else old })
}

fun Rule.withThreshold(threshold: Double): Rule = copy(condition = condition.copy(threshold = threshold))

fun Rule.withRegion(region: NormalizedRect): Rule = copy(condition = condition.copy(region = region))
