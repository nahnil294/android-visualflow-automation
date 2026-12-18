package com.nahnil.visualflow.core.ports

import com.nahnil.visualflow.core.geometry.DevicePoint
import com.nahnil.visualflow.core.geometry.NormalizedPoint
import com.nahnil.visualflow.core.geometry.NormalizedRect

/**
 * Interfaces the engine depends on. Android (and later ADB/Windows) provide the
 * implementations, so the engine stays testable and platform-neutral.
 */

/** One captured screen frame in ARGB, row-major. */
class Frame(val width: Int, val height: Int, val argb: IntArray) {
    init {
        require(width > 0 && height > 0) { "Frame size must be positive" }
        require(argb.size == width * height) { "Pixel count does not match frame size" }
    }
}

interface FrameSource {
    /** Returns the current screen, or null if capture is unavailable right now. */
    suspend fun capture(): Frame?
}

data class MatchResult(
    val score: Double,
    val matched: Boolean,
    val location: NormalizedPoint?,
)

interface ImageMatcher {
    fun match(
        frame: Frame,
        template: Frame,
        searchRegion: NormalizedRect,
        threshold: Double,
    ): MatchResult
}

/** Delivers gestures to the device. Each call returns whether it was dispatched. */
interface InputInjector {
    suspend fun tap(at: DevicePoint): Boolean
    suspend fun longPress(at: DevicePoint, durationMs: Long): Boolean
    suspend fun swipe(from: DevicePoint, to: DevicePoint, durationMs: Long): Boolean
    suspend fun drag(from: DevicePoint, to: DevicePoint, durationMs: Long): Boolean
}
