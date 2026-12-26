package com.qscpicker

import android.graphics.Bitmap

object NativePicker {
    init {
        System.loadLibrary("qscpicker")
    }

    @Volatile
    var screenshot: Bitmap? = null
        private set

    fun setScreenshot(bitmap: Bitmap) {
        clear()
        screenshot = bitmap
    }

    fun clear() {
        screenshot?.let { if (!it.isRecycled) it.recycle() }
        screenshot = null
    }

    external fun renderLoupe(
        srcBitmap: Bitmap,
        outBitmap: Bitmap,
        centerX: Int,
        centerY: Int,
        innerCells: Int,
        outerCells: Int,
    ): Int
}
