package com.costafotiadis.deckard.accessibility

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import android.os.Build
import android.view.SurfaceControl
import androidx.annotation.ChecksSdkIntAtLeast
import androidx.annotation.RequiresApi
import com.costafotiadis.logging.logDebug
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * A picture of a window that lies over it, so that nobody has to watch what goes on in there. It is a part of
 * that window: it goes when the window does, and Deckard is still on top. Before Android 14 a service can't do
 * that, and an app can say no to pictures of itself. Then there is nothing over the window. The part of it above
 * [from] is left as it is, such as a video that goes on playing.
 */
internal class Still(private val service: AccessibilityService, private val windowId: Int, private val from: Int = 0) {

    private var picture: SurfaceControl? = null

    suspend fun show() {
        if (!isPossible) return
        val shot = takePicture() ?: return
        val surface = SurfaceControl.Builder().setName("Deckard's still")
            .setBufferSize(shot.hardwareBuffer.width, shot.hardwareBuffer.height).setOpaque(true).build()
        picture = surface
        service.attachAccessibilityOverlayToWindow(windowId, surface)
        suspendCancellableCoroutine { continuation ->
            SurfaceControl.Transaction().setBuffer(surface, shot.hardwareBuffer).setVisibility(surface, true)
                .setCrop(surface, Rect(0, from, shot.hardwareBuffer.width, shot.hardwareBuffer.height))
                .addTransactionCommittedListener(Dispatchers.Default.asExecutor()) { continuation.resume(Unit) }
                .apply()
        }
    }

    fun remove() {
        val surface = picture ?: return
        picture = null
        SurfaceControl.Transaction().reparent(surface, null).apply()
        surface.release()
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private suspend fun takePicture(): AccessibilityService.ScreenshotResult? = suspendCancellableCoroutine { continuation ->
        val callback = object : AccessibilityService.TakeScreenshotCallback {
            override fun onSuccess(result: AccessibilityService.ScreenshotResult) = continuation.resume(result)
            override fun onFailure(error: Int) {
                logDebug { "no picture of the window: $error" }
                continuation.resume(null)
            }
        }
        service.takeScreenshotOfWindow(windowId, Dispatchers.Default.asExecutor(), callback)
    }

    companion object {
        /** Whether this phone has a way to put a picture over a window. */
        @get:ChecksSdkIntAtLeast(api = Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
        val isPossible: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE
    }
}
