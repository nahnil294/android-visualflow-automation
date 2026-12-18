package com.nahnil.visualflow

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Path
import android.os.Build
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import androidx.annotation.RequiresApi
import com.nahnil.visualflow.core.geometry.DevicePoint
import com.nahnil.visualflow.core.ports.Frame
import com.nahnil.visualflow.core.ports.FrameSource
import com.nahnil.visualflow.core.ports.InputInjector
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * M1 spike: one service that is both the [FrameSource] (takeScreenshot, API 30+) and the
 * [InputInjector] (dispatchGesture). The real runtime will live in a foreground service
 * and use this service only through the two interfaces.
 */
class VisualFlowAccessibilityService : AccessibilityService(), FrameSource, InputInjector {

    private val captureExecutor: ExecutorService = Executors.newSingleThreadExecutor()

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        if (instance === this) instance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        captureExecutor.shutdown()
        super.onDestroy()
    }

    // ---- FrameSource ----

    override suspend fun capture(): Frame? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        return captureOnR()
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private suspend fun captureOnR(): Frame? = suspendCancellableCoroutine { cont ->
        takeScreenshot(
            Display.DEFAULT_DISPLAY,
            captureExecutor,
            object : AccessibilityService.TakeScreenshotCallback {
                override fun onSuccess(screenshot: AccessibilityService.ScreenshotResult) {
                    val frame = try {
                        toFrame(screenshot)
                    } catch (t: Throwable) {
                        null
                    }
                    if (cont.isActive) cont.resume(frame)
                }

                override fun onFailure(errorCode: Int) {
                    if (cont.isActive) cont.resume(null)
                }
            },
        )
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun toFrame(result: AccessibilityService.ScreenshotResult): Frame? {
        val buffer = result.hardwareBuffer
        try {
            val hardware = Bitmap.wrapHardwareBuffer(buffer, result.colorSpace) ?: return null
            val software = hardware.copy(Bitmap.Config.ARGB_8888, false)
            hardware.recycle()
            if (software == null) return null
            val w = software.width
            val h = software.height
            val pixels = IntArray(w * h)
            software.getPixels(pixels, 0, w, 0, 0, w, h)
            software.recycle()
            return Frame(w, h, pixels)
        } finally {
            buffer.close()
        }
    }

    // ---- InputInjector ----

    override suspend fun tap(at: DevicePoint): Boolean = dispatch(pointPath(at), TAP_DURATION_MS)

    override suspend fun longPress(at: DevicePoint, durationMs: Long): Boolean =
        dispatch(pointPath(at), durationMs)

    override suspend fun swipe(from: DevicePoint, to: DevicePoint, durationMs: Long): Boolean =
        dispatch(linePath(from, to), durationMs)

    // Spike: a drag is dispatched like a swipe. Differentiate later if a game needs it.
    override suspend fun drag(from: DevicePoint, to: DevicePoint, durationMs: Long): Boolean =
        dispatch(linePath(from, to), durationMs)

    private fun pointPath(p: DevicePoint) = Path().apply { moveTo(p.x.toFloat(), p.y.toFloat()) }

    private fun linePath(from: DevicePoint, to: DevicePoint) = Path().apply {
        moveTo(from.x.toFloat(), from.y.toFloat())
        lineTo(to.x.toFloat(), to.y.toFloat())
    }

    private suspend fun dispatch(path: Path, durationMs: Long): Boolean =
        suspendCancellableCoroutine { cont ->
            val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs)
            val gesture = GestureDescription.Builder().addStroke(stroke).build()
            val accepted = dispatchGesture(
                gesture,
                object : AccessibilityService.GestureResultCallback() {
                    override fun onCompleted(gestureDescription: GestureDescription?) {
                        if (cont.isActive) cont.resume(true)
                    }

                    override fun onCancelled(gestureDescription: GestureDescription?) {
                        if (cont.isActive) cont.resume(false)
                    }
                },
                null,
            )
            if (!accepted && cont.isActive) cont.resume(false)
        }

    companion object {
        private const val TAP_DURATION_MS = 50L

        /** Non-null only while the user has the service enabled and connected. */
        @Volatile
        var instance: VisualFlowAccessibilityService? = null
            private set
    }
}
