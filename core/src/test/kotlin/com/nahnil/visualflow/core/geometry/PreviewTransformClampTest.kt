package com.nahnil.visualflow.core.geometry

import kotlin.test.Test
import kotlin.test.assertEquals

class PreviewTransformClampTest {
    // Frame 1000x2000 in a 1000x1000 view: content 500x1000, bars 250 px wide on each side.
    private val transform = PreviewTransform(1000, 2000, 1000.0, 1000.0)

    @Test
    fun pointsOutsideTheFrameSnapToTheNearestEdge() {
        assertEquals(NormalizedPoint(0.0, 0.0), transform.viewToNormalizedClamped(ViewPoint(0.0, -50.0)))
        assertEquals(NormalizedPoint(1.0, 1.0), transform.viewToNormalizedClamped(ViewPoint(900.0, 2000.0)))
    }

    @Test
    fun pointsInsideTheFrameAreUnchanged() {
        assertEquals(NormalizedPoint(0.5, 0.5), transform.viewToNormalizedClamped(ViewPoint(500.0, 500.0)))
    }
}
