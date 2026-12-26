package com.qscpicker

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.Toast
import kotlin.math.roundToInt

class PickerActivity : Activity() {

    private var pickerView: PickerView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0)
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        }

        val bg = NativePicker.screenshot
        if (bg == null || bg.isRecycled) {
            finishAndRemoveTask()
            return
        }

        window.attributes = window.attributes.apply {
            layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }

        val view = PickerView(this, bg)
        pickerView = view
        setContentView(view)

        window.insetsController?.apply {
            hide(WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars())
            systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    private fun copyHexAndClose(color: Int) {
        val hex = String.format("#%06X", color and 0xFFFFFF)
        getSystemService(ClipboardManager::class.java)
            .setPrimaryClip(ClipData.newPlainText("Color Hex", hex))
        if (PickerAccessibilityService.getShowToast(this)) {
            Toast.makeText(this, "Copied $hex", Toast.LENGTH_SHORT).show()
        }
        closePicker()
    }

    private fun cleanup() {
        pickerView?.release()
        pickerView = null
        NativePicker.clear()
    }

    private fun closePicker() {
        cleanup()
        finishAndRemoveTask()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }

    override fun onStop() {
        super.onStop()
        if (!isFinishing) closePicker()
    }

    override fun onDestroy() {
        cleanup()
        super.onDestroy()
    }

    private inner class PickerView(
        context: Context,
        private val screenshot: Bitmap,
    ) : View(context) {

        private val density = resources.displayMetrics.density
        private val loupeSizePx = (168f * density).roundToInt().coerceAtLeast(168)
        private val loupeRadius = loupeSizePx / 2f
        private val fingerOffsetPx = 12f * density
        private val edgeMarginPx = 10f * density

        private val loupeBitmap = Bitmap.createBitmap(loupeSizePx, loupeSizePx, Bitmap.Config.ARGB_8888)
        private val destRect = Rect()

        private var isTouching = false
        private var touchX = 0f
        private var touchY = 0f
        private var pickedColor = 0xFF000000.toInt()

        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    isTouching = true
                    updateTouch(event)
                    invalidate()
                    return true
                }

                MotionEvent.ACTION_MOVE -> {
                    if (isTouching) {
                        updateTouch(event)
                        invalidate()
                    }
                    return true
                }

                MotionEvent.ACTION_UP -> {
                    if (isTouching) {
                        updateTouch(event)
                        isTouching = false
                        copyHexAndClose(pickedColor)
                    } else {
                        closePicker()
                    }
                    return true
                }

                MotionEvent.ACTION_CANCEL -> {
                    isTouching = false
                    closePicker()
                    return true
                }
            }
            return super.onTouchEvent(event)
        }

        private fun updateTouch(event: MotionEvent) {
            touchX = event.x
            touchY = event.y
            val sampleX = (event.x * screenshot.width / width.coerceAtLeast(1))
                .roundToInt()
                .coerceIn(0, screenshot.width - 1)
            val sampleY = (event.y * screenshot.height / height.coerceAtLeast(1))
                .roundToInt()
                .coerceIn(0, screenshot.height - 1)
            pickedColor = NativePicker.renderLoupe(
                screenshot, loupeBitmap, sampleX, sampleY, INNER_ZOOM_CELLS, OUTER_ZOOM_CELLS
            )
        }

        override fun onDraw(canvas: Canvas) {
            if (!screenshot.isRecycled) {
                destRect.set(0, 0, width, height)
                canvas.drawBitmap(screenshot, null, destRect, null)
            }
            if (!isTouching || loupeBitmap.isRecycled) return

            val aboveY = touchY - loupeRadius - fingerOffsetPx
            val centerY = if (aboveY - loupeRadius >= edgeMarginPx) {
                aboveY
            } else {
                (touchY + loupeRadius + fingerOffsetPx)
                    .coerceAtMost(height - loupeRadius - edgeMarginPx)
            }
            val centerX = touchX.coerceIn(
                loupeRadius + edgeMarginPx,
                (width - loupeRadius - edgeMarginPx).coerceAtLeast(loupeRadius),
            )

            canvas.drawBitmap(loupeBitmap, centerX - loupeRadius, centerY - loupeRadius, null)
        }

        fun release() {
            if (!loupeBitmap.isRecycled) loupeBitmap.recycle()
        }
    }

    companion object {
        private const val INNER_ZOOM_CELLS = 9
        private const val OUTER_ZOOM_CELLS = 29
    }
}
