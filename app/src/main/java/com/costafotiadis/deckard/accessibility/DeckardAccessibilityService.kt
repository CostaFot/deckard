package com.costafotiadis.deckard.accessibility

import android.accessibilityservice.AccessibilityService
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.SystemClock
import android.view.Display
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import androidx.core.graphics.scale
import com.costafotiadis.logging.logDebug
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import javax.inject.Inject
import kotlin.coroutines.resume

/**
 * The app's eyes on the screen. It does two things only an `AccessibilityService` can do, each
 * registered with the on-demand bridge the rest of the app drives it through:
 *
 * 1. **Text** — copies every piece of text the window in front exposes ([ScreenTextCapturer]). It
 *    makes no attempt to tell the post from the buttons; that is
 *    [com.costafotiadis.deckard.slop.PostPicker]'s job, and the reason no app needs code of its own.
 * 2. **Screenshots** — a JPEG of the display ([ScreenshotCapturer]) for the on-device OCR readers.
 *
 * It listens to no events and reads nothing until it is asked. What a person types is never read:
 * password and editable fields are skipped. The user must enable it under Settings → Accessibility.
 */
@AndroidEntryPoint
class DeckardAccessibilityService : AccessibilityService() {

    @Inject
    lateinit var screenshotCapturer: ScreenshotCapturer

    @Inject
    lateinit var screenTextCapturer: ScreenTextCapturer

    override fun onServiceConnected() {
        super.onServiceConnected()
        logDebug { "accessibility service connected" }
        screenshotCapturer.setHandler(::captureScreenshot)
        screenTextCapturer.setHandler(::captureScreenText)
    }

    override fun onDestroy() {
        screenshotCapturer.setHandler(null)
        screenTextCapturer.setHandler(null)
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    /** Copy the text out of the app window in front, or null when there isn't one to read. */
    private suspend fun captureScreenText(): ScreenText? = withContext(Dispatchers.Default) {
        val start = SystemClock.elapsedRealtime()
        val root = frontWindowRoot() ?: return@withContext null
        val nodes = mutableListOf<NodeText>()
        copyTexts(root, depth = 0, into = nodes)
        val screen = screenText(nodes, height = displayHeight())
        logDebug {
            "screen: ${screen.items.size} texts from ${nodes.size} nodes of ${root.packageName} " +
                "in ${SystemClock.elapsedRealtime() - start} ms"
        }
        screen
    }

    /**
     * The root of the app window being used. Asked of the window list rather than
     * `rootInActiveWindow`, which is Deckard himself whenever he is already on screen: his overlays
     * are system windows and the list tells the two apart.
     */
    private fun frontWindowRoot(): AccessibilityNodeInfo? {
        val apps = windows.filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
        val front = apps.firstOrNull { it.isFocused } ?: apps.maxByOrNull { it.layer }
        return front?.root
    }

    /** The whole display, system bars included, which is what node bounds are measured against. */
    private fun displayHeight(): Int =
        getSystemService(WindowManager::class.java).maximumWindowMetrics.bounds.height()

    private fun copyTexts(node: AccessibilityNodeInfo, depth: Int, into: MutableList<NodeText>) {
        if (into.size >= MAX_NODES || depth > MAX_DEPTH) return
        val bounds = Rect().also(node::getBoundsInScreen)
        into += NodeText(
            text = node.text?.toString(),
            description = node.contentDescription?.toString(),
            top = bounds.top,
            bottom = bounds.bottom,
            readable = node.isVisibleToUser && !node.isPassword && !node.isEditable,
        )
        for (i in 0 until node.childCount) {
            node.getChild(i)?.let { copyTexts(it, depth + 1, into) }
        }
    }

    /** Capture the current display as a downscaled JPEG (null on failure). */
    private suspend fun captureScreenshot(): ByteArray? = withContext(Dispatchers.IO) {
        val result = awaitScreenshot() ?: return@withContext null
        return@withContext encodeJpeg(result)
    }

    private suspend fun awaitScreenshot(): ScreenshotResult? =
        suspendCancellableCoroutine { continuation ->
            takeScreenshot(
                Display.DEFAULT_DISPLAY,
                Dispatchers.IO.asExecutor(),
                object : TakeScreenshotCallback {
                    override fun onSuccess(result: ScreenshotResult) {
                        if (continuation.isActive) continuation.resume(result)
                    }

                    override fun onFailure(errorCode: Int) {
                        logDebug { "takeScreenshot failed: $errorCode" }
                        if (continuation.isActive) continuation.resume(null)
                    }
                },
            )
        }

    private fun encodeJpeg(result: ScreenshotResult): ByteArray? {
        val buffer = result.hardwareBuffer
        return buffer.use { buffer ->
            val hardware = Bitmap.wrapHardwareBuffer(buffer, result.colorSpace) ?: return null
            val software = hardware.copy(Bitmap.Config.ARGB_8888, false)
            val scaled = downscale(software, MAX_SCREENSHOT_DIM)
            ByteArrayOutputStream().use { out ->
                scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
                out.toByteArray()
            }
        }
    }

    private fun downscale(bitmap: Bitmap, maxDimension: Int): Bitmap {
        val largest = maxOf(bitmap.width, bitmap.height)
        if (largest <= maxDimension) return bitmap
        val scale = maxDimension.toFloat() / largest
        return bitmap.scale((bitmap.width * scale).toInt(), (bitmap.height * scale).toInt())
    }

    private companion object {
        const val MAX_SCREENSHOT_DIM = 1024
        const val JPEG_QUALITY = 85
        const val MAX_NODES = 4_000
        const val MAX_DEPTH = 60
    }
}
