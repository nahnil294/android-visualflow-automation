package com.nahnil.visualflow.core.storage

import com.nahnil.visualflow.core.ports.Frame
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class FrameCodecTest {
    private val frame = Frame(3, 2, intArrayOf(0xFF000000.toInt(), 1, 2, -1, 0x7F123456, 42))

    @Test
    fun roundTripKeepsEveryPixel() {
        val decoded = assertNotNull(FrameCodec.decode(FrameCodec.encode(frame)))
        assertEquals(3, decoded.width)
        assertEquals(2, decoded.height)
        assertContentEquals(frame.argb, decoded.argb)
    }

    @Test
    fun wrongMagicIsRejected() {
        val bytes = FrameCodec.encode(frame)
        bytes[0] = 0
        assertNull(FrameCodec.decode(bytes))
    }

    @Test
    fun truncatedOrPaddedDataIsRejected() {
        val bytes = FrameCodec.encode(frame)
        assertNull(FrameCodec.decode(bytes.copyOf(bytes.size - 1)))
        assertNull(FrameCodec.decode(bytes.copyOf(bytes.size + 4)))
        assertNull(FrameCodec.decode(ByteArray(5)))
    }

    @Test
    fun absurdDimensionsAreRejectedWithoutAllocating() {
        val bytes = FrameCodec.encode(frame)
        // Overwrite width with a huge value (bytes 4..7).
        bytes[4] = 0x7F
        bytes[5] = 0xFF.toByte()
        bytes[6] = 0xFF.toByte()
        bytes[7] = 0xFF.toByte()
        assertNull(FrameCodec.decode(bytes))
    }
}
