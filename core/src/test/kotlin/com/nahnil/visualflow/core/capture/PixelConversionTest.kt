package com.nahnil.visualflow.core.capture

import java.nio.ByteBuffer
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class PixelConversionTest {
    private fun argb(r: Int, g: Int, b: Int) = (0xFF shl 24) or (r shl 16) or (g shl 8) or b

    @Test
    fun convertsByteOrderAndForcesOpaqueAlpha() {
        // pixel 0: R=1 G=2 B=3 A=4, pixel 1: R=255 G=128 B=0 A=0 (alpha must not matter)
        val bytes = byteArrayOf(1, 2, 3, 4, -1, -128, 0, 0)
        val out = rgbaToArgb(ByteBuffer.wrap(bytes), width = 2, height = 1, rowStride = 8)
        assertEquals(argb(1, 2, 3), out[0])
        assertEquals(argb(255, 128, 0), out[1])
    }

    @Test
    fun skipsPaddingAtTheEndOfEachRow() {
        val bytes = byteArrayOf(
            10, 20, 30, -1, 40, 50, 60, -1, 9, 9, 9, 9, // row 0 + 4 bytes padding
            70, 80, 90, -1, 100, 110, 120, -1, 9, 9, 9, 9, // row 1 + 4 bytes padding
        )
        val out = rgbaToArgb(ByteBuffer.wrap(bytes), width = 2, height = 2, rowStride = 12)
        assertContentEquals(
            intArrayOf(argb(10, 20, 30), argb(40, 50, 60), argb(70, 80, 90), argb(100, 110, 120)),
            out,
        )
    }

    @Test
    fun ignoresTheBuffersCurrentPosition() {
        val bytes = byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8)
        val buffer = ByteBuffer.wrap(bytes)
        buffer.position(5)
        val out = rgbaToArgb(buffer, width = 2, height = 1, rowStride = 8)
        assertEquals(argb(1, 2, 3), out[0])
        assertEquals(argb(5, 6, 7), out[1])
    }

    @Test
    fun rejectsInconsistentSizes() {
        val buffer = ByteBuffer.wrap(ByteArray(16))
        assertFailsWith<IllegalArgumentException> { rgbaToArgb(buffer, 0, 1, 4) }
        assertFailsWith<IllegalArgumentException> { rgbaToArgb(buffer, 2, 1, rowStride = 4) }
    }
}
