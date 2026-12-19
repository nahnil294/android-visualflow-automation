package com.nahnil.visualflow.core.editor

import com.nahnil.visualflow.core.geometry.NormalizedPoint
import com.nahnil.visualflow.core.geometry.NormalizedRect
import com.nahnil.visualflow.core.ports.Frame
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RegionMathTest {
    private val eps = 1e-9

    @Test
    fun selectionWorksInEitherDragDirection() {
        val forward = selectionToRect(NormalizedPoint(0.2, 0.3), NormalizedPoint(0.6, 0.7))
        val backward = selectionToRect(NormalizedPoint(0.6, 0.7), NormalizedPoint(0.2, 0.3))
        assertEquals(NormalizedRect(0.2, 0.3, 0.6, 0.7), forward)
        assertEquals(forward, backward)
    }

    @Test
    fun tinySelectionsAreRejectedAsAccidents() {
        assertNull(selectionToRect(NormalizedPoint(0.5, 0.5), NormalizedPoint(0.505, 0.9)))
        assertNull(selectionToRect(NormalizedPoint(0.5, 0.5), NormalizedPoint(0.5, 0.5)))
    }

    @Test
    fun selectionIsKeptInsideTheScreen() {
        val rect = assertNotNull(selectionToRect(NormalizedPoint(-0.5, 0.2), NormalizedPoint(1.5, 0.4)))
        assertEquals(0.0, rect.left, eps)
        assertEquals(1.0, rect.right, eps)
    }

    @Test
    fun expandGrowsAndStopsAtTheScreenEdges() {
        val grown = NormalizedRect(0.05, 0.05, 0.2, 0.2).expand(0.1, 0.1)
        assertEquals(0.0, grown.left, eps)
        assertEquals(0.0, grown.top, eps)
        assertEquals(0.3, grown.right, eps)
        assertEquals(0.3, grown.bottom, eps)
        val big = NormalizedRect(0.5, 0.5, 0.95, 0.95).expand(0.2, 0.2)
        assertEquals(1.0, big.right, eps)
        assertEquals(1.0, big.bottom, eps)
    }

    @Test
    fun cropNormalizedCutsTheRightPixels() {
        val frame = Frame(80, 200, IntArray(80 * 200) { it })
        val crop = frame.cropNormalized(NormalizedRect(0.125, 0.25, 0.375, 0.5))
        assertEquals(20, crop.width)
        assertEquals(50, crop.height)
        assertEquals(50 * 80 + 10, crop.argb.first())
        assertEquals(99 * 80 + 29, crop.argb.last())
    }

    @Test
    fun cropNormalizedIsNeverEmptyAndStaysInsideTheFrame() {
        val frame = Frame(10, 10, IntArray(100))
        val tiny = frame.cropNormalized(NormalizedRect(0.55, 0.55, 0.551, 0.551))
        assertEquals(1, tiny.width)
        assertEquals(1, tiny.height)
        val whole = frame.cropNormalized(WHOLE_SCREEN)
        assertEquals(10, whole.width)
        assertEquals(10, whole.height)
    }

    @Test
    fun flatImagesHaveNoDetailButTexturedOnesDo() {
        assertFalse(Frame(8, 8, IntArray(64) { 0xFF808080.toInt() }).hasEnoughDetail())
        val random = Random(7)
        val noise = Frame(8, 8, IntArray(64) { val g = random.nextInt(256); (0xFF shl 24) or (g shl 16) or (g shl 8) or g })
        assertTrue(noise.hasEnoughDetail())
        val twoTone = Frame(8, 8, IntArray(64) { if (it % 8 < 4) 0xFF000000.toInt() else 0xFFFFFFFF.toInt() })
        assertTrue(twoTone.hasEnoughDetail())
    }
}
