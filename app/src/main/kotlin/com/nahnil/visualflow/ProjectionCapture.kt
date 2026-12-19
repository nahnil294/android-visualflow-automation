package com.nahnil.visualflow

import android.content.Context
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.DisplayMetrics
import android.view.WindowManager
import com.nahnil.visualflow.core.capture.rgbaToArgb
import com.nahnil.visualflow.core.ports.Frame
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/**
 * Screen capture through MediaProjection: the fallback for Android below 11 (where
 * AccessibilityService.takeScreenshot does not exist) and for when it fails.
 *
 * It only works while the user has granted the capture permission and [ProjectionService]
 * is running (Android requires a foreground service for it). A virtual display only produces
 * a new image when the screen changes, so [capture] waits briefly for one and otherwise
 * returns the last frame, which is still correct for an unchanged screen.
 */
object ProjectionCapture {
    /** Waiting for the very first image after permission is granted. */
    private const val FIRST_WAIT_MS = 1500L

    /** Once an image exists, "no new image" simply means the screen has not changed. */
    private const val FRESH_WAIT_MS = 150L
    private const val RETRY_MS = 30L

    private val mutableActive = MutableStateFlow(false)
    val active: StateFlow<Boolean> = mutableActive.asStateFlow()

    private val lock = Any()
    private var appContext: Context? = null
    private var projection: MediaProjection? = null
    private var reader: ImageReader? = null
    private var display: VirtualDisplay? = null
    private var width = 0
    private var height = 0
    private var lastFrame: Frame? = null

    fun start(context: Context, mediaProjection: MediaProjection, onStopped: () -> Unit) {
        synchronized(lock) {
            stopLocked()
            appContext = context.applicationContext
            projection = mediaProjection
            // Android 14 requires a callback to be registered before the virtual display exists.
            mediaProjection.registerCallback(
                object : MediaProjection.Callback() {
                    override fun onStop() {
                        stop()
                        onStopped()
                    }
                },
                Handler(Looper.getMainLooper()),
            )
            buildDisplayLocked()
            mutableActive.value = true
        }
    }

    fun stop() {
        synchronized(lock) { stopLocked() }
    }

    /** The current screen, or null when capture is not granted or no image arrived in time. */
    suspend fun capture(): Frame? {
        val haveFrame = synchronized(lock) { lastFrame != null }
        val deadline = SystemClock.elapsedRealtime() + if (haveFrame) FRESH_WAIT_MS else FIRST_WAIT_MS
        var frame: Frame? = null
        while (frame == null && mutableActive.value && SystemClock.elapsedRealtime() < deadline) {
            frame = withContext(Dispatchers.Default) { synchronized(lock) { grabLocked() } }
            if (frame == null) delay(RETRY_MS)
        }
        return frame ?: synchronized(lock) { lastFrame }
    }

    private fun grabLocked(): Frame? {
        val context = appContext ?: return null
        if (projection == null) return null
        val metrics = realMetrics(context)
        if (metrics.widthPixels != width || metrics.heightPixels != height) {
            resizeLocked(metrics)
            return null
        }
        val image = reader?.acquireLatestImage() ?: return null
        try {
            val plane = image.planes[0]
            val frame = Frame(
                image.width,
                image.height,
                rgbaToArgb(plane.buffer, image.width, image.height, plane.rowStride, plane.pixelStride),
            )
            lastFrame = frame
            return frame
        } finally {
            image.close()
        }
    }

    private fun buildDisplayLocked() {
        val context = appContext ?: return
        val proj = projection ?: return
        val metrics = realMetrics(context)
        width = metrics.widthPixels
        height = metrics.heightPixels
        val newReader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
        reader = newReader
        display = proj.createVirtualDisplay(
            "VisualFlowCapture",
            width,
            height,
            metrics.densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            newReader.surface,
            null,
            null,
        )
        lastFrame = null
    }

    /**
     * The screen rotated or changed size. Android 14 forbids creating a second virtual
     * display on the same projection, so the existing one is resized and re-pointed.
     */
    private fun resizeLocked(metrics: DisplayMetrics) {
        val existing = display
        if (existing == null) {
            buildDisplayLocked()
            return
        }
        width = metrics.widthPixels
        height = metrics.heightPixels
        val newReader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
        existing.resize(width, height, metrics.densityDpi)
        existing.surface = newReader.surface
        reader?.close()
        reader = newReader
        lastFrame = null
    }

    private fun stopLocked() {
        display?.release()
        display = null
        reader?.close()
        reader = null
        val stopping = projection
        projection = null
        lastFrame = null
        mutableActive.value = false
        try {
            stopping?.stop()
        } catch (e: Exception) {
            // Already stopped by the system.
        }
    }

    private fun realMetrics(context: Context): DisplayMetrics {
        val windowManager = context.getSystemService(WindowManager::class.java)
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        windowManager.defaultDisplay.getRealMetrics(metrics)
        return metrics
    }
}

/** True when some capture method can work right now (takeScreenshot or a granted projection). */
fun canCaptureNow(): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.R || ProjectionCapture.active.value

/** What to tell the user when a capture did not work. */
fun captureFailureHint(): String =
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R && !ProjectionCapture.active.value) {
        "Android dưới 11 cần cấp quyền chụp màn hình: vào màn hình chính và bấm \"Cấp quyền chụp màn hình\"."
    } else {
        "Không chụp được màn hình. Kiểm tra dịch vụ Accessibility đang bật, hoặc cấp lại quyền chụp màn hình."
    }
