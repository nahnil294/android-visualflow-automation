package com.nahnil.visualflow.core.storage

import com.nahnil.visualflow.core.ports.Frame
import java.nio.ByteBuffer

/**
 * Lossless binary format for reference images, independent of Android's Bitmap/PNG:
 * magic "VFT1", width, height (big-endian ints), then width*height ARGB ints.
 */
object FrameCodec {
    private const val MAGIC = 0x56465431 // "VFT1"
    private const val HEADER_BYTES = 12
    private const val MAX_PIXELS = 4_000_000L

    fun encode(frame: Frame): ByteArray {
        val buffer = ByteBuffer.allocate(HEADER_BYTES + frame.argb.size * 4)
        buffer.putInt(MAGIC)
        buffer.putInt(frame.width)
        buffer.putInt(frame.height)
        buffer.asIntBuffer().put(frame.argb)
        return buffer.array()
    }

    /** Returns null for anything that is not a well-formed image (corrupt or hostile file). */
    fun decode(bytes: ByteArray): Frame? {
        if (bytes.size < HEADER_BYTES) return null
        val buffer = ByteBuffer.wrap(bytes)
        if (buffer.getInt() != MAGIC) return null
        val width = buffer.getInt()
        val height = buffer.getInt()
        if (width <= 0 || height <= 0) return null
        val pixels = width.toLong() * height
        if (pixels > MAX_PIXELS) return null
        if (bytes.size.toLong() != HEADER_BYTES + pixels * 4) return null
        val argb = IntArray(pixels.toInt())
        buffer.asIntBuffer().get(argb)
        return Frame(width, height, argb)
    }
}
