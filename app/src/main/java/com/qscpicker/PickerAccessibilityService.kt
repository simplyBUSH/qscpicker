package com.qscpicker

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.widget.Toast

class PickerAccessibilityService : AccessibilityService() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var isCapturing = false

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Not used; service only takes temporary in-memory screenshots on demand
    }

    override fun onInterrupt() {
        // Not used
    }

    override fun onDestroy() {
        if (instance === this) {
            instance = null
        }
        super.onDestroy()
    }

    fun startCapture(dismissNotificationShade: Boolean) {
        if (isCapturing) return
        isCapturing = true

        if (dismissNotificationShade && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE)
        }

        // Configurable delay so the notification shade finishes collapsing before capture
        val delayMs = if (dismissNotificationShade) {
            getQsDelayMs(this).toLong()
        } else {
            150L
        }
        mainHandler.postDelayed({ captureNow() }, delayMs)
    }

    private fun captureNow() {
        takeScreenshot(
            Display.DEFAULT_DISPLAY,
            mainExecutor,
            object : TakeScreenshotCallback {
                override fun onSuccess(screenshot: ScreenshotResult) {
                    isCapturing = false
                    val hwBitmap = Bitmap.wrapHardwareBuffer(
                        screenshot.hardwareBuffer,
                        screenshot.colorSpace,
                    )
                    val swBitmap = hwBitmap?.copy(Bitmap.Config.ARGB_8888, false)
                    hwBitmap?.recycle()
                    screenshot.hardwareBuffer.close()

                    if (swBitmap == null) {
                        Toast.makeText(
                            this@PickerAccessibilityService,
                            "Failed to capture screen",
                            Toast.LENGTH_SHORT,
                        ).show()
                        return
                    }
                    NativePicker.setScreenshot(swBitmap)

                    val intent = Intent(
                        this@PickerAccessibilityService,
                        PickerActivity::class.java,
                    ).apply {
                        addFlags(
                            Intent.FLAG_ACTIVITY_NEW_TASK or
                                Intent.FLAG_ACTIVITY_NO_ANIMATION or
                                Intent.FLAG_ACTIVITY_CLEAR_TOP
                        )
                    }
                    startActivity(intent)
                }

                override fun onFailure(errorCode: Int) {
                    isCapturing = false
                    val message = if (errorCode == ERROR_TAKE_SCREENSHOT_INTERVAL_TIME_SHORT) {
                        "Wait a second and tap again"
                    } else {
                        "Screenshot failed (code $errorCode)"
                    }
                    Toast.makeText(this@PickerAccessibilityService, message, Toast.LENGTH_SHORT).show()
                }
            },
        )
    }

    companion object {
        private const val PREFS_NAME = "qscpicker_prefs"
        private const val KEY_QS_DELAY_MS = "qs_delay_ms"
        private const val KEY_SHOW_TOAST = "show_toast"
        private const val MIN_QS_DELAY_MS = 100
        private const val MAX_QS_DELAY_MS = 2000
        private const val DEFAULT_QS_DELAY_MS = 600

        @Volatile
        var instance: PickerAccessibilityService? = null
            private set

        fun getQsDelayMs(context: android.content.Context): Int {
            return context
                .getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                .getInt(KEY_QS_DELAY_MS, DEFAULT_QS_DELAY_MS)
                .coerceIn(MIN_QS_DELAY_MS, MAX_QS_DELAY_MS)
        }

        fun setQsDelayMs(context: android.content.Context, delayMs: Int) {
            val clamped = delayMs.coerceIn(MIN_QS_DELAY_MS, MAX_QS_DELAY_MS)
            context
                .getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                .edit()
                .putInt(KEY_QS_DELAY_MS, clamped)
                .apply()
        }

        fun getShowToast(context: android.content.Context): Boolean {
            return context
                .getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                .getBoolean(KEY_SHOW_TOAST, true)
        }

        fun setShowToast(context: android.content.Context, show: Boolean) {
            context
                .getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_SHOW_TOAST, show)
                .apply()
        }
    }
}
