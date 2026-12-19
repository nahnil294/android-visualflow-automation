package com.nahnil.visualflow.core.editor

import com.nahnil.visualflow.core.geometry.NormalizedRect
import com.nahnil.visualflow.core.model.Action
import com.nahnil.visualflow.core.model.Condition
import com.nahnil.visualflow.core.model.Rule
import com.nahnil.visualflow.core.model.RuleSet
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class RuleEditingTest {
    private fun rule(name: String) =
        Rule(name, Condition.ImageVisible("img-$name", NormalizedRect(0.0, 0.0, 1.0, 1.0), 0.9), listOf(Action.TapLastMatch))

    private val base = RuleSet(listOf(rule("a"), rule("b"), rule("c")))

    @Test
    fun addAppendsAtTheEnd() {
        assertEquals(listOf("a", "b", "c", "d"), base.addRule(rule("d")).rules.map { it.name })
    }

    @Test
    fun removeDropsOnlyTheChosenRule() {
        assertEquals(listOf("a", "c"), base.removeRule(1).rules.map { it.name })
        assertFailsWith<IllegalArgumentException> { base.removeRule(3) }
    }

    @Test
    fun moveReordersRules() {
        assertEquals(listOf("b", "c", "a"), base.moveRule(0, 2).rules.map { it.name })
        assertEquals(listOf("c", "a", "b"), base.moveRule(2, 0).rules.map { it.name })
        assertFailsWith<IllegalArgumentException> { base.moveRule(0, 5) }
    }

    @Test
    fun updateChangesOnlyTheChosenRule() {
        val updated = base.updateRule(1) { it.copy(name = "B!") }
        assertEquals(listOf("a", "B!", "c"), updated.rules.map { it.name })
        assertEquals(base.rules[0], updated.rules[0])
    }

    @Test
    fun ruleActionEditing() {
        val wait = Action.Wait(500L)
        val r = rule("a").withAction(wait)
        assertEquals(listOf(Action.TapLastMatch, wait), r.actions)
        assertEquals(listOf(wait), r.withoutAction(0).actions)
        assertEquals(
            listOf(Action.TapLastMatch, Action.Wait(750L)),
            r.withActionAt(1, Action.Wait(750L)).actions,
        )
        assertFailsWith<IllegalArgumentException> { r.withoutAction(2) }
    }

    @Test
    fun thresholdAndRegionEditsKeepTheImage() {
        val r = rule("a").withThreshold(0.8).withRegion(NormalizedRect(0.1, 0.1, 0.5, 0.5))
        assertEquals(0.8, r.condition.threshold)
        assertEquals(NormalizedRect(0.1, 0.1, 0.5, 0.5), r.condition.region)
        assertEquals("img-a", r.condition.templateId)
    }
}
