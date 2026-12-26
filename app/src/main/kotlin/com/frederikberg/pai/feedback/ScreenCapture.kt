package com.frederikberg.pai.feedback

import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.Window
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred
import java.io.ByteArrayOutputStream

/** A picture of the app's own window as it is on screen now; nothing outside the app is in it. */
object ScreenCapture {
    private const val QUALITY = 85

    /**
     * Copies the last frame [window] drew, so a caller that is composing the next screen still gets the one before.
     * Answers a JPEG, or null where the window cannot be copied.
     */
    fun of(window: Window): Deferred<ByteArray?> {
        val result = CompletableDeferred<ByteArray?>()
        val view = window.peekDecorView()
        if (view == null || view.width == 0 || view.height == 0) {
            result.complete(null)
            return result
        }
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        runCatching {
            PixelCopy.request(window, bitmap, { status ->
                val bytes =
                    if (status == PixelCopy.SUCCESS) {
                        ByteArrayOutputStream().use {
                            bitmap.compress(Bitmap.CompressFormat.JPEG, QUALITY, it)
                            it.toByteArray()
                        }
                    } else {
                        null
                    }
                result.complete(bytes)
            }, Handler(Looper.getMainLooper()))
        }.onFailure { result.complete(null) }
        return result
    }
}
