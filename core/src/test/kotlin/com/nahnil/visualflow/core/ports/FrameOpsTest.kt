package com.nahnil.visualflow.core.ports

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class FrameOpsTest {
    private val frame = Frame(4, 3, IntArray(12) { it })

    @Test
    fun cropCopiesTheRightPixels() {
        val c = frame.crop(1, 1, 2, 2)
        assertEquals(2, c.width)
        assertEquals(2, c.height)
        assertContentEquals(intArrayOf(5, 6, 9, 10), c.argb)
    }

    @Test
    fun cropOutsideTheFrameThrows() {
        assertFailsWith<IllegalArgumentException> { frame.crop(3, 0, 2, 2) }
        assertFailsWith<IllegalArgumentException> { frame.crop(0, 0, 0, 1) }
    }
}
