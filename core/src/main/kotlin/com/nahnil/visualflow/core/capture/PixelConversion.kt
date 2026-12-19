package com.nahnil.visualflow.core.capture

import java.nio.ByteBuffer

/**
 * Converts a screen-capture buffer (bytes in R, G, B, A order, rows possibly padded) into
 * opaque ARGB ints, one per pixel, row-major.
 *
 * [rowStride] is the number of bytes between the starts of two rows and can be larger than
 * `width * pixelStride` because capture buffers pad their rows. Uses absolute reads, so the
 * buffer's current position does not matter. The alpha byte is ignored: some virtual
 * displays report 0, and a screen is always opaque.
 */
fun rgbaToArgb(
    source: ByteBuffer,
    width: Int,
    height: Int,
    rowStride: Int,
    pixelStride: Int = 4,
): IntArray {
    require(width > 0 && height > 0) { "Image size must be positive" }
    require(pixelStride >= 4) { "Each pixel needs 4 bytes" }
    require(rowStride >= width * pixelStride) { "Row stride is smaller than a row" }
    val out = IntArray(width * height)
    for (y in 0 until height) {
        var position = y * rowStride
        val rowStart = y * width
        for (x in 0 until width) {
            val r = source.get(position).toInt() and 0xFF
            val g = source.get(position + 1).toInt() and 0xFF
            val b = source.get(position + 2).toInt() and 0xFF
            out[rowStart + x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            position += pixelStride
        }
    }
    return out
}
