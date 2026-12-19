package com.nahnil.visualflow

import android.accessibilityservice.AccessibilityService
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView

enum class OverlayMode { NONE, CAPTURE, CAPTURED, RUN }

class OverlayAction(val label: String, val onClick: () -> Unit)

/**
 * A small floating panel drawn over other apps. It is added through the Accessibility service
 * with TYPE_ACCESSIBILITY_OVERLAY, so the user does not have to grant "draw over other apps".
 * Drag the title row to move it. All window work happens on the main thread.
 *
 * The panel is part of the screen, so it would appear in screenshots: callers hide it with
 * [setVisible] around a capture.
 */
class OverlayController(private val service: AccessibilityService) {
    private val main = Handler(Looper.getMainLooper())
    private val windowManager: WindowManager = service.getSystemService(WindowManager::class.java)
    private var panel: LinearLayout? = null
    private var lastX = 24
    private var lastY = 160

    @Volatile
    var mode: OverlayMode = OverlayMode.NONE
        private set

    fun show(mode: OverlayMode, title: String, actions: List<OverlayAction>) {
        main.post { showNow(mode, title, actions) }
    }

    /** Shows the run controls unless a capture panel is up. */
    fun showRunIfIdle(title: String, actions: List<OverlayAction>) {
        main.post {
            if (mode == OverlayMode.NONE || mode == OverlayMode.RUN) showNow(OverlayMode.RUN, title, actions)
        }
    }

    fun hideRunIfShown() {
        main.post { if (mode == OverlayMode.RUN) removeNow() }
    }

    fun hideCaptureModes() {
        main.post { if (mode == OverlayMode.CAPTURE || mode == OverlayMode.CAPTURED) removeNow() }
    }

    fun hide() {
        main.post { removeNow() }
    }

    /** Invisible (but still in place) while a screenshot is taken. */
    fun setVisible(visible: Boolean) {
        main.post { panel?.visibility = if (visible) View.VISIBLE else View.INVISIBLE }
    }

    private fun showNow(newMode: OverlayMode, title: String, actions: List<OverlayAction>) {
        removeNow()
        val density = service.resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()

        val root = LinearLayout(service).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(0xE6202020.toInt())
                cornerRadius = dp(10).toFloat()
            }
            setPadding(dp(8), dp(6), dp(8), dp(8))
        }
        val titleView = TextView(service).apply {
            text = title
            setTextColor(Color.WHITE)
            textSize = 12f
            setPadding(0, 0, 0, dp(6))
        }
        root.addView(titleView)

        val row = LinearLayout(service).apply { orientation = LinearLayout.HORIZONTAL }
        for (action in actions) {
            val button = TextView(service).apply {
                text = action.label
                setTextColor(Color.WHITE)
                textSize = 13f
                setPadding(dp(12), dp(8), dp(12), dp(8))
                background = GradientDrawable().apply {
                    setColor(0xFF3F51B5.toInt())
                    cornerRadius = dp(6).toFloat()
                }
                isClickable = true
                setOnClickListener { action.onClick() }
            }
            val spacing = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { rightMargin = dp(6) }
            row.addView(button, spacing)
        }
        root.addView(row)

        val layout = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = lastX
            y = lastY
        }

        var startX = 0
        var startY = 0
        var touchX = 0f
        var touchY = 0f
        titleView.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = layout.x
                    startY = layout.y
                    touchX = event.rawX
                    touchY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    layout.x = startX + (event.rawX - touchX).toInt()
                    layout.y = startY + (event.rawY - touchY).toInt()
                    lastX = layout.x
                    lastY = layout.y
                    windowManager.updateViewLayout(root, layout)
                    true
                }
                else -> false
            }
        }

        try {
            windowManager.addView(root, layout)
            panel = root
            mode = newMode
        } catch (e: Exception) {
            panel = null
            mode = OverlayMode.NONE
        }
    }

    private fun removeNow() {
        val current = panel
        if (current != null) {
            try {
                windowManager.removeView(current)
            } catch (e: Exception) {
                // Already gone.
            }
        }
        panel = null
        mode = OverlayMode.NONE
    }
}
