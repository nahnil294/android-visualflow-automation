package com.nahnil.visualflow

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Path
import android.os.Build
import android.util.DisplayMetrics
import android.view.Display
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.inputmethod.InputMethodManager
import androidx.annotation.RequiresApi
import com.nahnil.visualflow.core.engine.EngineConfig
import com.nahnil.visualflow.core.engine.EngineHost
import com.nahnil.visualflow.core.engine.ForegroundTracker
import com.nahnil.visualflow.core.engine.LogEntry
import com.nahnil.visualflow.core.engine.WorkflowEngine
import com.nahnil.visualflow.core.geometry.DevicePoint
import com.nahnil.visualflow.core.matching.NccImageMatcher
import com.nahnil.visualflow.core.ports.Frame
import com.nahnil.visualflow.core.ports.FrameSource
import com.nahnil.visualflow.core.ports.InputInjector
import com.nahnil.visualflow.core.ports.ScreenInfo
import com.nahnil.visualflow.core.ports.ScreenSize
import com.nahnil.visualflow.core.ports.SystemMonotonicClock
import com.nahnil.visualflow.core.ports.TemplateStore
import com.nahnil.visualflow.core.storage.FileWorkflowRepository
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.coroutines.resume
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/**
 * Owns the engine for now: this one service is the [FrameSource] (takeScreenshot, API 30+),
 * the [InputInjector] (dispatchGesture), the foreground-app source (window-change events),
 * and the host that runs workflows. Whether a separate foreground service is also needed is
 * decided after the device spike (does this service survive on vendor ROMs?).
 *
 * The engine only sees the core interfaces, so replacing any of these parts later (for
 * example capturing with MediaProjection) does not touch the engine.
 */
class VisualFlowAccessibilityService : AccessibilityService(), FrameSource, InputInjector {

    private val captureExecutor: ExecutorService = Executors.newSingleThreadExecutor()
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val foregroundTracker = ForegroundTracker(ignoredPackages = this::ignoredPackages)

    @Volatile
    private var lastFrameSize: ScreenSize? = null

    val repository: FileWorkflowRepository
        get() = appRepository

    val host: EngineHost by lazy {
        EngineHost(repository, serviceScope, this::createEngine)
    }

    val overlay: OverlayController by lazy { OverlayController(this) }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        // Show the floating Stop / Pause controls for as long as a workflow is running.
        serviceScope.launch {
            host.status.map { it.state.isActive }.distinctUntilChanged().collect { active ->
                if (active) showRunOverlay() else overlay.hideRunIfShown()
            }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val e = event ?: return
        if (e.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            foregroundTracker.onWindowChanged(e.packageName?.toString())
        }
    }

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        if (instance === this) instance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        serviceScope.cancel()
        captureExecutor.shutdown()
        super.onDestroy()
    }

    // ---- floating overlay ----

    /** Shows the floating "Chụp" button; the screenshot is handed to the editor via [CaptureInbox]. */
    fun startOverlayCapture() {
        CaptureInbox.clear()
        showCapturePanel("Chuyển đến màn hình cần chụp, rồi bấm Chụp.")
    }

    fun hideCaptureOverlay() = overlay.hideCaptureModes()

    private fun showCapturePanel(title: String) {
        overlay.show(
            OverlayMode.CAPTURE,
            title,
            listOf(
                OverlayAction("Chụp") { captureFromOverlay() },
                OverlayAction("Hủy") { overlay.hide() },
            ),
        )
    }

    private fun captureFromOverlay() {
        serviceScope.launch {
            // The panel is part of the screen: hide it, let the screen redraw, then capture.
            overlay.setVisible(false)
            delay(OVERLAY_HIDE_MS)
            val frame = capture()
            if (frame == null) {
                showCapturePanel("Không chụp được. Thử lại?")
                return@launch
            }
            CaptureInbox.deliver(frame)
            overlay.show(
                OverlayMode.CAPTURED,
                "Đã chụp. Mở VisualFlow để khoanh vùng.",
                listOf(
                    OverlayAction("Mở VisualFlow") { openApp() },
                    OverlayAction("Hủy") {
                        CaptureInbox.clear()
                        overlay.hide()
                    },
                ),
            )
            // Best effort: Android may refuse to start an activity from the background,
            // which is why the panel above also has an explicit button.
            openApp()
        }
    }

    private fun showRunOverlay() {
        overlay.showRunIfIdle(
            "VisualFlow đang chạy",
            listOf(
                OverlayAction("Dừng") { host.stop() },
                OverlayAction("Tạm dừng / Tiếp tục") { if (!host.pause()) host.resume() },
            ),
        )
    }

    private fun openApp() {
        try {
            startActivity(
                Intent(this, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT),
            )
        } catch (e: Exception) {
            // Blocked from the background; the user taps "Mở VisualFlow" instead.
        }
    }

    // ---- engine wiring ----

    private fun createEngine(
        templates: TemplateStore,
        config: EngineConfig,
        onLog: (LogEntry) -> Unit,
    ): WorkflowEngine = WorkflowEngine(
        frames = this,
        matcher = NccImageMatcher(),
        input = this,
        templates = templates,
        screen = ScreenInfo { lastFrameSize ?: realScreenSize() },
        foreground = foregroundTracker,
        clock = SystemMonotonicClock,
        config = config,
        onLog = onLog,
    )

    /** Windows that are not "an app the user switched to": system UI and the keyboard. */
    private fun ignoredPackages(): Set<String> {
        val keyboards = getSystemService(InputMethodManager::class.java)
            ?.enabledInputMethodList
            ?.map { it.packageName }
            .orEmpty()
        return ALWAYS_IGNORED + keyboards
    }

    /** Used only until the first screenshot tells us the real size. */
    private fun realScreenSize(): ScreenSize {
        val windowManager = getSystemService(WindowManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.maximumWindowMetrics.bounds
            return ScreenSize(bounds.width(), bounds.height())
        }
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        windowManager.defaultDisplay.getRealMetrics(metrics)
        return ScreenSize(metrics.widthPixels, metrics.heightPixels)
    }

    // ---- FrameSource ----

    /**
     * takeScreenshot (Android 11+) first; if it is unavailable or fails, the MediaProjection
     * capture the user granted (the only option below Android 11).
     */
    override suspend fun capture(): Frame? {
        var frame: Frame? = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            frame = withContext(Dispatchers.Main) { captureOnR() }
        }
        if (frame == null) frame = ProjectionCapture.capture()
        if (frame != null) lastFrameSize = ScreenSize(frame.width, frame.height)
        return frame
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

    // A drag is dispatched like a swipe for now. Differentiate later if a game needs it.
    override suspend fun drag(from: DevicePoint, to: DevicePoint, durationMs: Long): Boolean =
        dispatch(linePath(from, to), durationMs)

    private fun pointPath(p: DevicePoint) = Path().apply { moveTo(p.x.toFloat(), p.y.toFloat()) }

    private fun linePath(from: DevicePoint, to: DevicePoint) = Path().apply {
        moveTo(from.x.toFloat(), from.y.toFloat())
        lineTo(to.x.toFloat(), to.y.toFloat())
    }

    /** Gestures are dispatched from the main thread, as the Accessibility APIs expect. */
    private suspend fun dispatch(path: Path, durationMs: Long): Boolean =
        withContext(Dispatchers.Main) {
            suspendCancellableCoroutine<Boolean> { cont ->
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
        }

    companion object {
        private const val TAP_DURATION_MS = 50L
        private const val OVERLAY_HIDE_MS = 300L
        private val ALWAYS_IGNORED = setOf("com.android.systemui", "android")

        /** Non-null only while the user has the service enabled and connected. */
        @Volatile
        var instance: VisualFlowAccessibilityService? = null
            private set
    }
}
