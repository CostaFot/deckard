package com.costafotiadis.deckard.accessibility

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.os.Build
import android.os.SystemClock
import android.view.Display
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import androidx.core.content.ContextCompat
import androidx.core.graphics.scale
import com.costafotiadis.common.FlagProvider
import com.costafotiadis.common.di.ApplicationCoroutineScope
import com.costafotiadis.logging.logDebug
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import javax.inject.Inject
import kotlin.coroutines.resume

/**
 * The app's eyes on the screen. It does two things only an `AccessibilityService` can do, each
 * registered with the on-demand bridge the rest of the app drives it through:
 *
 * 1. **Text** — copies every piece of text the window in front exposes ([ScreenTextCapturer]), and the
 *    rest of a web page or of a long post when somebody wants that too ([WindowReader], [LongPost]).
 *    Telling the post from the buttons is left to [postByRules] in the few apps there are rules for,
 *    and to [com.costafotiadis.deckard.slop.PostPicker] in all the others.
 * 2. **Screenshots** — a JPEG of the display ([ScreenshotCapturer]) for the on-device OCR readers.
 *
 * It reads nothing until it is asked, and the only events it ever listens to are the ones of a list it
 * is scrolling. What a person types is never read: password and editable fields are skipped. The user
 * must enable it under Settings → Accessibility.
 */
@AndroidEntryPoint
class DeckardAccessibilityService : AccessibilityService() {

    @Inject
    lateinit var screenshotCapturer: ScreenshotCapturer

    @Inject
    lateinit var screenTextCapturer: ScreenTextCapturer

    @Inject
    lateinit var flagProvider: FlagProvider

    @Inject
    @ApplicationCoroutineScope
    lateinit var scope: CoroutineScope

    /**
     * Debug builds only: saves what a summon would read right now to [DUMP_FILE] in the app's private
     * files, which is how a screen becomes a test case (`scripts/deckard read`). Only a sender
     * holding `DUMP`, which is adb and not another app, can set it off.
     */
    private val dumpReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            scope.launch(Dispatchers.Default) { dumpScreen() }
        }
    }
    private var dumpRegistered = false

    private val isScrolling = MutableStateFlow(false)

    @Volatile
    private var scrolling: LiveList? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        if (flagProvider.isDebugEnabled && !dumpRegistered) {
            ContextCompat.registerReceiver(
                this,
                dumpReceiver,
                IntentFilter(ACTION_DUMP_SCREEN),
                Manifest.permission.DUMP,
                null,
                ContextCompat.RECEIVER_EXPORTED,
            )
            dumpRegistered = true
        }
        logDebug { "accessibility service connected" }
        screenshotCapturer.setHandler(::captureScreenshot)
        screenTextCapturer.setHandler(::captureScreenText)
    }

    override fun onDestroy() {
        if (dumpRegistered) unregisterReceiver(dumpReceiver)
        screenshotCapturer.setHandler(null)
        screenTextCapturer.setHandler(null)
        super.onDestroy()
    }

    /** Only comes while a post is being scrolled ([readLong]). */
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event?.let { scrolling?.onScrolled(it) }
    }

    override fun onInterrupt() = Unit

    /**
     * Copy the text out of the app window in front, or null when there isn't one to read. What was scrolled for
     * the last one has to be back where it was first.
     */
    private suspend fun captureScreenText(): ScreenText? = withContext(Dispatchers.Default) {
        isScrolling.first { !it }
        val window = readWindow() ?: return@withContext null
        val screen = screenText(window.nodes)
        val rest = PageReader { isEnough -> withContext(Dispatchers.Default) { window.readOnUntil(isEnough) } }
        val long = screen.post?.list?.let { list -> PostReader { withContext(Dispatchers.Default) { readLong(window.nodeAt(list), window.nodes.bottomInSightOf(list)) } } }
        screen.copy(rest = rest.takeIf { window.hasPage }, long = long)
    }

    /**
     * All of the post in the middle of the [list], which is scrolled for it under a picture of the window. The
     * text is handed over as soon as it is there, and the list goes back while Pangram has a look at it.
     */
    private suspend fun readLong(node: AccessibilityNodeInfo, bottom: Int): RulesPost? {
        val display = getSystemService(WindowManager::class.java).maximumWindowMetrics.bounds
        val list = LiveList(this, node, display.width(), display.height(), bottom, ::forgetLastRead)
        val first = list.read() ?: return null
        val post = LongPost(list, first, entry = redditEntry(first.pieces, display.centerY()) ?: return null)
        val still = Still(this, node.windowId)
        val start = SystemClock.elapsedRealtime()
        isScrolling.value = true
        scrolling = list
        listenTo(AccessibilityEvent.TYPE_VIEW_SCROLLED)
        try {
            still.show()
            val pieces = withTimeoutOrNull(MAX_SCROLL_MILLIS) { post.read() }
            logDebug { "${pieces?.size} pieces of a long post in ${SystemClock.elapsedRealtime() - start} ms" }
            if (pieces == null) return null
            return redditPostIn(pieces)
        } catch (gone: ListGoneException) {
            return null
        } finally {
            scope.launch(Dispatchers.Default) {
                try {
                    withTimeoutOrNull(MAX_BACK_MILLIS) { post.goBack() }
                    delay(FRAME_MILLIS)
                } catch (gone: ListGoneException) {
                    logDebug { "the list was gone" }
                } finally {
                    logDebug { "back after ${SystemClock.elapsedRealtime() - start} ms" }
                    still.remove()
                    listenTo(0)
                    scrolling = null
                    isScrolling.value = false
                }
            }
        }
    }

    private fun listenTo(events: Int) {
        serviceInfo = serviceInfo.apply { eventTypes = events }
    }

    private suspend fun WindowReader.readOnUntil(isEnough: () -> Boolean): WebPage {
        val context = currentCoroutineContext()
        val start = SystemClock.elapsedRealtime()
        readOn { isEnough() || !context.isActive }
        logDebug { "${nodes.nodes.size} nodes after reading on for ${SystemClock.elapsedRealtime() - start} ms" }
        return WebPage(nodes)
    }

    private suspend fun dumpScreen() {
        val window = readWindow() ?: return
        window.readOn { false }
        openFileOutput(DUMP_FILE, MODE_PRIVATE).use { it.write(Json.encodeToString(window.nodes).toByteArray()) }
    }

    /**
     * Everything the app in front says about its screen, bars and all, since that is what node bounds
     * are measured against. A web page can take a few tries to say anything
     * ([ScreenNodes.isWaitingForPage]), so it gets [PAGE_WAIT_MILLIS] to.
     */
    private suspend fun readWindow(): WindowReader? {
        val start = SystemClock.elapsedRealtime()
        while (true) {
            val root = frontWindowRoot() ?: return null
            val display = getSystemService(WindowManager::class.java).maximumWindowMetrics.bounds
            val window = WindowReader(root, display.width(), display.height())
            val screen = window.nodes
            val took = SystemClock.elapsedRealtime() - start
            if (!screen.isWaitingForPage() || took > PAGE_WAIT_MILLIS) {
                logDebug { "${screen.nodes.size} nodes of ${screen.app} in $took ms" }
                return window
            }
            delay(PAGE_POLL_MILLIS)
        }
    }

    /**
     * The root of the app window being used. Asked of the window list rather than
     * `rootInActiveWindow`, which is Deckard himself whenever he is already on screen: his overlays
     * are system windows and the list tells the two apart.
     */
    private fun frontWindowRoot(): AccessibilityNodeInfo? {
        forgetLastRead()
        val apps = windows.filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
        val front = apps.firstOrNull { it.isFocused } ?: apps.maxByOrNull { it.layer }
        return front?.root
    }

    /**
     * Android keeps the nodes it has handed a service and only drops them when an event says they
     * changed. This service asks for no events, so without this a summon gets the screen from the
     * last one. Handing the service its own info back is what empties the cache before API 33.
     */
    private fun forgetLastRead() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            clearCache()
        } else {
            serviceInfo = serviceInfo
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
        const val PAGE_WAIT_MILLIS = 5_000L
        const val MAX_SCROLL_MILLIS = 12_000L
        const val MAX_BACK_MILLIS = 20_000L
        const val FRAME_MILLIS = 32L
        const val PAGE_POLL_MILLIS = 100L
        const val ACTION_DUMP_SCREEN = "com.costafotiadis.deckard.action.DUMP_SCREEN"
        const val DUMP_FILE = "screen.json"
    }
}
