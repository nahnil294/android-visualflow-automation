package com.nahnil.visualflow.core.matching

import com.nahnil.visualflow.core.geometry.NormalizedPoint
import com.nahnil.visualflow.core.geometry.NormalizedRect
import com.nahnil.visualflow.core.ports.Frame
import com.nahnil.visualflow.core.ports.ImageMatcher
import com.nahnil.visualflow.core.ports.MatchResult
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Reference matcher for the M1 spike: zero-mean normalized cross-correlation (NCC) on
 * grayscale, pure Kotlin, no native libraries.
 *
 * - Both images are box-downscaled by the same integer factor so the frame is about
 *   [targetWidth] pixels wide (speed).
 * - Invariant to uniform brightness/contrast changes.
 * - NOT invariant to scale or rotation: a template cut on one screen resolution will not
 *   match a frame from a different resolution. Multi-scale / OpenCV is a later step.
 * - Only top-left positions where the whole template fits inside [searchRegion] are tried.
 */
class NccImageMatcher(private val targetWidth: Int = 270) : ImageMatcher {

    override fun match(
        frame: Frame,
        template: Frame,
        searchRegion: NormalizedRect,
        threshold: Double,
    ): MatchResult {
        val none = MatchResult(0.0, false, null)
        if (!searchRegion.isValid) return none

        val factor = max(1, frame.width / targetWidth)
        val image = Gray.of(frame, factor)
        val tpl = Gray.of(template, factor)
        if (tpl.width < 2 || tpl.height < 2) return none
        if (tpl.width > image.width || tpl.height > image.height) return none

        val left = floor(searchRegion.left * image.width).toInt()
        val top = floor(searchRegion.top * image.height).toInt()
        val right = ceil(searchRegion.right * image.width).toInt().coerceAtMost(image.width)
        val bottom = ceil(searchRegion.bottom * image.height).toInt().coerceAtMost(image.height)
        val maxX = right - tpl.width
        val maxY = bottom - tpl.height
        if (maxX < left || maxY < top) return none

        val n = tpl.width * tpl.height
        var tplMean = 0.0
        for (v in tpl.data) tplMean += v
        tplMean /= n
        val centered = DoubleArray(n) { tpl.data[it] - tplMean }
        var tplEnergy = 0.0
        for (v in centered) tplEnergy += v * v
        if (tplEnergy < FLAT_EPS) return none // a flat template carries no information

        val integral = Integral(image)
        var bestScore = -2.0
        var bestX = left
        var bestY = top
        for (y in top..maxY) {
            for (x in left..maxX) {
                val sum = integral.sum(x, y, tpl.width, tpl.height)
                val sumSq = integral.sumSq(x, y, tpl.width, tpl.height)
                val imageEnergy = sumSq - sum * sum / n
                if (imageEnergy < FLAT_EPS) continue
                var cross = 0.0
                var k = 0
                for (j in 0 until tpl.height) {
                    val rowStart = (y + j) * image.width + x
                    for (i in 0 until tpl.width) {
                        cross += centered[k] * image.data[rowStart + i]
                        k++
                    }
                }
                val score = cross / sqrt(tplEnergy * imageEnergy)
                if (score > bestScore) {
                    bestScore = score
                    bestX = x
                    bestY = y
                }
            }
        }
        if (bestScore < -1.5) return none

        val score = bestScore.coerceIn(-1.0, 1.0)
        val centerX = (bestX + tpl.width / 2.0) / image.width
        val centerY = (bestY + tpl.height / 2.0) / image.height
        return MatchResult(score, score >= threshold, NormalizedPoint(centerX, centerY))
    }

    private companion object {
        const val FLAT_EPS = 1e-3
    }
}

private class Gray(val width: Int, val height: Int, val data: DoubleArray) {
    companion object {
        fun of(frame: Frame, factor: Int): Gray {
            val w = frame.width / factor
            val h = frame.height / factor
            if (w < 1 || h < 1) return Gray(0, 0, DoubleArray(0))
            val out = DoubleArray(w * h)
            val area = (factor * factor).toDouble()
            for (y in 0 until h) {
                for (x in 0 until w) {
                    var sum = 0
                    for (dy in 0 until factor) {
                        val row = (y * factor + dy) * frame.width + x * factor
                        for (dx in 0 until factor) {
                            val p = frame.argb[row + dx]
                            val r = (p shr 16) and 0xFF
                            val g = (p shr 8) and 0xFF
                            val b = p and 0xFF
                            sum += (r * 299 + g * 587 + b * 114) / 1000
                        }
                    }
                    out[y * w + x] = sum / area
                }
            }
            return Gray(w, h, out)
        }
    }
}

/** Summed-area tables of the image and of its squares, for O(1) window statistics. */
private class Integral(image: Gray) {
    private val stride = image.width + 1
    private val sums = DoubleArray(stride * (image.height + 1))
    private val squares = DoubleArray(stride * (image.height + 1))

    init {
        for (y in 0 until image.height) {
            var rowSum = 0.0
            var rowSq = 0.0
            for (x in 0 until image.width) {
                val v = image.data[y * image.width + x]
                rowSum += v
                rowSq += v * v
                sums[(y + 1) * stride + x + 1] = sums[y * stride + x + 1] + rowSum
                squares[(y + 1) * stride + x + 1] = squares[y * stride + x + 1] + rowSq
            }
        }
    }

    fun sum(x: Int, y: Int, w: Int, h: Int): Double = rect(sums, x, y, w, h)

    fun sumSq(x: Int, y: Int, w: Int, h: Int): Double = rect(squares, x, y, w, h)

    private fun rect(table: DoubleArray, x: Int, y: Int, w: Int, h: Int): Double =
        table[(y + h) * stride + x + w] - table[y * stride + x + w] -
            table[(y + h) * stride + x] + table[y * stride + x]
}
