package com.nahnil.visualflow.core.editor

import com.nahnil.visualflow.core.geometry.NormalizedPoint
import com.nahnil.visualflow.core.geometry.NormalizedRect
import com.nahnil.visualflow.core.ports.Frame
import com.nahnil.visualflow.core.ports.crop
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

val WHOLE_SCREEN = NormalizedRect(0.0, 0.0, 1.0, 1.0)

/** Smaller selections (fraction of the screen) are treated as an accidental touch. */
const val MIN_SELECTION = 0.01

/** A reference image smaller than this (pixels) cannot be matched reliably. */
const val MIN_TEMPLATE_PIXELS = 12

/** The rectangle spanned by two drag points in any direction, or null when too small to be deliberate. */
fun selectionToRect(a: NormalizedPoint, b: NormalizedPoint): NormalizedRect? {
    val left = min(a.x, b.x).coerceIn(0.0, 1.0)
    val right = max(a.x, b.x).coerceIn(0.0, 1.0)
    val top = min(a.y, b.y).coerceIn(0.0, 1.0)
    val bottom = max(a.y, b.y).coerceIn(0.0, 1.0)
    if (right - left < MIN_SELECTION || bottom - top < MIN_SELECTION) return null
    return NormalizedRect(left, top, right, bottom)
}

/** Grows the rectangle by the given margins on every side, never past the screen edges. */
fun NormalizedRect.expand(marginX: Double, marginY: Double): NormalizedRect = NormalizedRect(
    (left - marginX).coerceAtLeast(0.0),
    (top - marginY).coerceAtLeast(0.0),
    (right + marginX).coerceAtMost(1.0),
    (bottom + marginY).coerceAtMost(1.0),
)

/** Cuts [rect] out of the frame. The result is always inside the frame and at least 1x1 pixel. */
fun Frame.cropNormalized(rect: NormalizedRect): Frame {
    val x0 = floor(rect.left * width).toInt().coerceIn(0, width - 1)
    val y0 = floor(rect.top * height).toInt().coerceIn(0, height - 1)
    val x1 = ceil(rect.right * width).toInt().coerceIn(x0 + 1, width)
    val y1 = ceil(rect.bottom * height).toInt().coerceIn(y0 + 1, height)
    return crop(x0, y0, x1 - x0, y1 - y0)
}

/**
 * False for an image that is (almost) one flat colour: it carries nothing to recognise and
 * the matcher would never accept it. Measured as the standard deviation of brightness.
 */
fun Frame.hasEnoughDetail(minStdDev: Double = 3.0): Boolean {
    var sum = 0.0
    var sumSq = 0.0
    for (p in argb) {
        val r = (p shr 16) and 0xFF
        val g = (p shr 8) and 0xFF
        val b = p and 0xFF
        val luma = ((r * 299 + g * 587 + b * 114) / 1000).toDouble()
        sum += luma
        sumSq += luma * luma
    }
    val n = argb.size.toDouble()
    val mean = sum / n
    val variance = (sumSq / n - mean * mean).coerceAtLeast(0.0)
    return sqrt(variance) >= minStdDev
}
