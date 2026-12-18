package com.nahnil.visualflow.core.geometry

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PreviewTransformTest {
    private val eps = 1e-9

    @Test
    fun exactFitMapsCenterToCenter() {
        val t = PreviewTransform(1080, 2400, 540.0, 1200.0)
        val p = t.viewToNormalized(ViewPoint(270.0, 600.0))!!
        assertEquals(0.5, p.x, eps)
        assertEquals(0.5, p.y, eps)
    }

    @Test
    fun pillarboxBarsReturnNullAndContentEdgesMapToZeroAndOne() {
        // Frame 1000x2000 in a 1000x1000 view: scale 0.5, content 500x1000, bars 250 px each side.
        val t = PreviewTransform(1000, 2000, 1000.0, 1000.0)
        assertNull(t.viewToNormalized(ViewPoint(100.0, 500.0)))
        assertNull(t.viewToNormalized(ViewPoint(800.0, 500.0)))
        val topLeft = t.viewToNormalized(ViewPoint(250.0, 0.0))!!
        assertEquals(0.0, topLeft.x, eps)
        assertEquals(0.0, topLeft.y, eps)
        val bottomRight = t.viewToNormalized(ViewPoint(750.0, 1000.0))!!
        assertEquals(1.0, bottomRight.x, eps)
        assertEquals(1.0, bottomRight.y, eps)
    }

    @Test
    fun letterboxBarsReturnNull() {
        // Frame 2000x1000 in a 1000x1000 view: content 1000x500, bars 250 px top and bottom.
        val t = PreviewTransform(2000, 1000, 1000.0, 1000.0)
        assertNull(t.viewToNormalized(ViewPoint(500.0, 100.0)))
        val p = t.viewToNormalized(ViewPoint(500.0, 250.0))!!
        assertEquals(0.5, p.x, eps)
        assertEquals(0.0, p.y, eps)
    }

    @Test
    fun roundTripViewToNormalizedToView() {
        val t = PreviewTransform(1080, 2400, 411.0, 731.0)
        val original = NormalizedPoint(0.37, 0.81)
        val view = t.normalizedToView(original)
        val back = t.viewToNormalized(view)!!
        assertEquals(original.x, back.x, eps)
        assertEquals(original.y, back.y, eps)
    }

    @Test
    fun normalizedToDeviceFloorsAndClamps() {
        assertEquals(DevicePoint(540, 1200), NormalizedPoint(0.5, 0.5).toDevice(1080, 2400))
        assertEquals(DevicePoint(0, 0), NormalizedPoint(0.0, 0.0).toDevice(1080, 2400))
        assertEquals(DevicePoint(1079, 2399), NormalizedPoint(1.0, 1.0).toDevice(1080, 2400))
        assertEquals(DevicePoint(1078, 2397), NormalizedPoint(0.999, 0.999).toDevice(1080, 2400))
    }
}
