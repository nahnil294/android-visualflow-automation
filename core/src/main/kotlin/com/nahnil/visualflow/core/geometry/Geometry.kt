package com.nahnil.visualflow.core.geometry

import kotlin.math.floor
import kotlin.math.min
import kotlinx.serialization.Serializable

/**
 * The three coordinate spaces and the ONLY allowed conversions between them:
 *
 *  - view space:       pixels inside the on-screen preview widget (touch input)
 *  - normalized space: 0.0..1.0 relative to the captured frame (what workflows store)
 *  - device space:     integer pixels of the real screen (what gestures use)
 *
 * Never pass a value from one space to code expecting another.
 */

/** Position inside the captured frame, 0.0..1.0 on both axes, origin top-left. */
@Serializable
data class NormalizedPoint(val x: Double, val y: Double) {
    val isValid: Boolean get() = x in 0.0..1.0 && y in 0.0..1.0
}

/** Axis-aligned region in normalized space. */
@Serializable
data class NormalizedRect(
    val left: Double,
    val top: Double,
    val right: Double,
    val bottom: Double,
) {
    val isValid: Boolean
        get() = left in 0.0..1.0 && right in 0.0..1.0 &&
            top in 0.0..1.0 && bottom in 0.0..1.0 &&
            left < right && top < bottom
}

/** Pixel position on the real device screen. */
data class DevicePoint(val x: Int, val y: Int)

/** Touch position inside the preview widget, in view pixels. */
data class ViewPoint(val x: Double, val y: Double)

/**
 * Maps a preview widget that shows the captured frame with "fit" scaling
 * (aspect ratio preserved, centered, letterbox/pillarbox bars) to normalized space.
 *
 * Touches on the bars return null instead of a clamped point, so the user can
 * never pick a coordinate that is not on the captured screen.
 */
class PreviewTransform(
    frameWidth: Int,
    frameHeight: Int,
    viewWidth: Double,
    viewHeight: Double,
) {
    init {
        require(frameWidth > 0 && frameHeight > 0) { "Frame size must be positive" }
        require(viewWidth > 0.0 && viewHeight > 0.0) { "View size must be positive" }
    }

    private val scale = min(viewWidth / frameWidth, viewHeight / frameHeight)
    private val contentWidth = frameWidth * scale
    private val contentHeight = frameHeight * scale
    private val offsetX = (viewWidth - contentWidth) / 2.0
    private val offsetY = (viewHeight - contentHeight) / 2.0

    fun viewToNormalized(point: ViewPoint): NormalizedPoint? {
        val nx = (point.x - offsetX) / contentWidth
        val ny = (point.y - offsetY) / contentHeight
        if (nx < -EDGE_EPSILON || nx > 1.0 + EDGE_EPSILON) return null
        if (ny < -EDGE_EPSILON || ny > 1.0 + EDGE_EPSILON) return null
        return NormalizedPoint(nx.coerceIn(0.0, 1.0), ny.coerceIn(0.0, 1.0))
    }

    fun normalizedToView(point: NormalizedPoint): ViewPoint =
        ViewPoint(offsetX + point.x * contentWidth, offsetY + point.y * contentHeight)

    /** Like [viewToNormalized], but a point outside the frame snaps to the nearest edge (for drag selection). */
    fun viewToNormalizedClamped(point: ViewPoint): NormalizedPoint = NormalizedPoint(
        ((point.x - offsetX) / contentWidth).coerceIn(0.0, 1.0),
        ((point.y - offsetY) / contentHeight).coerceIn(0.0, 1.0),
    )

    private companion object {
        // Absorbs floating-point error at the exact edge of the frame.
        const val EDGE_EPSILON = 1e-9
    }
}

/**
 * Converts a normalized point to device pixels. [deviceWidth]/[deviceHeight] must be
 * the CURRENT orientation's size. The result is floored and clamped to the screen.
 */
fun NormalizedPoint.toDevice(deviceWidth: Int, deviceHeight: Int): DevicePoint {
    require(deviceWidth > 0 && deviceHeight > 0) { "Device size must be positive" }
    val px = floor(x * deviceWidth).toInt().coerceIn(0, deviceWidth - 1)
    val py = floor(y * deviceHeight).toInt().coerceIn(0, deviceHeight - 1)
    return DevicePoint(px, py)
}
