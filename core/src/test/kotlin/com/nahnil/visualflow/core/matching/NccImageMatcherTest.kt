package com.nahnil.visualflow.core.matching

import com.nahnil.visualflow.core.geometry.NormalizedRect
import com.nahnil.visualflow.core.ports.Frame
import com.nahnil.visualflow.core.ports.crop
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class NccImageMatcherTest {
    private val whole = NormalizedRect(0.0, 0.0, 1.0, 1.0)

    private fun gray(v: Int) = (0xFF shl 24) or (v shl 16) or (v shl 8) or v

    private fun noiseFrame(width: Int, height: Int, seed: Long): Frame {
        val random = Random(seed)
        return Frame(width, height, IntArray(width * height) { gray(random.nextInt(256)) })
    }

    @Test
    fun findsAnExactCropAtItsOriginalPosition() {
        val frame = noiseFrame(200, 120, seed = 1)
        val template = frame.crop(80, 50, 30, 20)
        val result = NccImageMatcher().match(frame, template, whole, 0.9)
        assertTrue(result.matched)
        assertTrue(result.score > 0.999, "score was ${result.score}")
        val location = assertNotNull(result.location)
        assertEquals((80 + 15) / 200.0, location.x, 1e-9)
        assertEquals((50 + 10) / 120.0, location.y, 1e-9)
    }

    @Test
    fun doesNotMatchUnrelatedContent() {
        val frame = noiseFrame(200, 120, seed = 1)
        val template = noiseFrame(200, 120, seed = 2).crop(80, 50, 30, 20)
        val result = NccImageMatcher().match(frame, template, whole, 0.9)
        assertFalse(result.matched)
        assertTrue(result.score < 0.6, "score was ${result.score}")
    }

    @Test
    fun respectsTheSearchRegion() {
        val frame = noiseFrame(200, 120, seed = 1)
        val template = frame.crop(80, 50, 30, 20)
        val leftOnly = NormalizedRect(0.0, 0.0, 0.3, 1.0) // x < 60 px, template is at x = 80
        val result = NccImageMatcher().match(frame, template, leftOnly, 0.9)
        assertFalse(result.matched)
    }

    @Test
    fun toleratesUniformBrightnessAndContrastChange() {
        val frame = noiseFrame(200, 120, seed = 1)
        val template = frame.crop(80, 50, 30, 20)
        val changed = Frame(
            200,
            120,
            IntArray(frame.argb.size) { gray(((frame.argb[it] and 0xFF) shr 1) + 40) },
        )
        val result = NccImageMatcher().match(changed, template, whole, 0.98)
        assertTrue(result.matched, "score was ${result.score}")
    }

    @Test
    fun flatTemplateIsNeverMatched() {
        val frame = noiseFrame(200, 120, seed = 1)
        val flat = Frame(10, 10, IntArray(100) { gray(128) })
        val result = NccImageMatcher().match(frame, flat, whole, 0.5)
        assertFalse(result.matched)
        assertEquals(0.0, result.score)
    }

    @Test
    fun templateLargerThanFrameIsNotMatched() {
        val frame = noiseFrame(50, 50, seed = 1)
        val template = noiseFrame(60, 60, seed = 2)
        assertFalse(NccImageMatcher().match(frame, template, whole, 0.5).matched)
    }
}
