package com.nahnil.visualflow.core.editor

import com.nahnil.visualflow.core.storage.SafeIds
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class IdsTest {
    @Test
    fun nextTemplateIdFillsTheFirstGap() {
        assertEquals("img1", nextTemplateId(emptySet()))
        assertEquals("img3", nextTemplateId(setOf("img1", "img2")))
        assertEquals("img1", nextTemplateId(setOf("img2")))
    }

    @Test
    fun nextTemplateIdIsAlwaysASafeFileName() {
        assertTrue(SafeIds.isSafe(nextTemplateId(setOf("img1", "img2"))))
    }

    @Test
    fun generatedWorkflowIdsAreSafeAndDistinct() {
        val ids = List(200) { WorkflowIds.generate() }
        assertTrue(ids.all { SafeIds.isSafe(it) })
        assertEquals(200, ids.toSet().size)
    }
}
