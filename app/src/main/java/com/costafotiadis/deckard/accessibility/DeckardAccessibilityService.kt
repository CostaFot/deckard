package com.costafotiadis.deckard.accessibility

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Build
import android.os.SystemClock
import android.text.Spanned
import android.text.style.LocaleSpan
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import javax.inject.Inject
import kotlin.coroutines.resume

/**
 * The app's eyes on the screen. It does two things only an `AccessibilityService` can do, each
 * registered with the on-demand bridge the rest of the app drives it through:
 *
 * 1. **Text** — copies every piece of text the window in front exposes ([ScreenTextCapturer]).
 *    Telling the post from the buttons is left to [postByRules] in the few apps there are rules for,
 *    and to [com.costafotiadis.deckard.slop.PostPicker] in all the others.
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

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    /** Copy the text out of the app window in front, or null when there isn't one to read. */
    private suspend fun captureScreenText(): ScreenText? = withContext(Dispatchers.Default) {
        screenNodes()?.let(::screenText)
    }

    private suspend fun dumpScreen() {
        val nodes = screenNodes() ?: return
        openFileOutput(DUMP_FILE, MODE_PRIVATE).use { it.write(Json.encodeToString(nodes).toByteArray()) }
    }

    /**
     * Everything the app in front says about its screen, bars and all, since that is what node bounds
     * are measured against. A web page can take a few tries to say anything
     * ([ScreenNodes.isWaitingForPage]), so it gets [PAGE_WAIT_MILLIS] to.
     */
    private suspend fun screenNodes(): ScreenNodes? {
        val start = SystemClock.elapsedRealtime()
        while (true) {
            val root = frontWindowRoot() ?: return null
            val display = getSystemService(WindowManager::class.java).maximumWindowMetrics.bounds
            val app = root.packageName?.toString().orEmpty()
            val nodes = mutableListOf<NodeText>()
            copyTexts(root, depth = 0, unseen = 0, end = display.bottom, into = nodes)
            copyLeftOut(app, root, end = display.bottom, into = nodes)
            val screen = ScreenNodes(app, display.width(), display.height(), nodes)
            val took = SystemClock.elapsedRealtime() - start
            if (!screen.isWaitingForPage() || took > PAGE_WAIT_MILLIS) {
                logDebug { "${nodes.size} nodes of $app in $took ms" }
                return screen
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

    /**
     * Copies [node] and what is under it, parents first. A web page exposes all of itself, however
     * long, so the parts that are out of sight are not walked: everything past the [end] of the
     * screen, and anything more than [MAX_UNSEEN] forks into something that cannot be seen. It can't
     * stop at the first such box, because pages wrap text you can see in boxes with no height, and
     * those count as out of sight. [unseen] is how many forks it is into one. A box with one child is
     * not a fork: Bluesky puts its feed inside a run of nine, and they cost next to nothing to walk.
     */
    private fun copyTexts(node: AccessibilityNodeInfo, depth: Int, unseen: Int, end: Int, into: MutableList<NodeText>) {
        if (into.size >= MAX_NODES || depth > MAX_DEPTH) return
        val bounds = Rect().also(node::getBoundsInScreen)
        val seen = node.isVisibleToUser
        into += NodeText(
            type = node.className?.toString(),
            text = node.text?.toString(),
            description = node.contentDescription?.toString(),
            left = bounds.left,
            top = bounds.top,
            right = bounds.right,
            bottom = bounds.bottom,
            depth = depth,
            readable = seen && !node.isPassword && !node.isEditable,
            scrolls = node.isScrollable,
            withLanguage = node.text?.partWithLanguage() ?: node.contentDescription?.partWithLanguage(),
        )
        if (!seen && (unseen == MAX_UNSEEN || bounds.top >= end)) return
        val children = if (seen && node.childCount >= LONG_LIST) inSight(node, bounds, end) else (0 until node.childCount).asSequence()
        val unseenInside = if (seen) 0 else unseen + if (node.childCount > 1) 1 else 0
        for (child in children.mapNotNull(node::getChild)) {
            copyTexts(child, depth + 1, unseenInside, end, into)
        }
    }

    /** The part of this text from the first word to the last that the app names the language of ([NodeText.withLanguage]). */
    private fun CharSequence.partWithLanguage(): String? {
        val text = this as? Spanned ?: return null
        val spans = text.getSpans(0, text.length, LocaleSpan::class.java).ifEmpty { return null }
        return text.substring(spans.minOf(text::getSpanStart), spans.maxOf(text::getSpanEnd))
    }

    /** Adds the page [app] keeps out of what it exposes ([viewLeftOutBy]), unless it is there already. */
    private fun copyLeftOut(app: String, root: AccessibilityNodeInfo, end: Int, into: MutableList<NodeText>) {
        val view = viewLeftOutBy(app) ?: return
        if (into.any { it.type == WEB_PAGE && it.readable }) return
        root.findAccessibilityNodeInfosByViewId(view).filter { it.isVisibleToUser }
            .forEach { copyTexts(it, depth = 1, unseen = 0, end, into) }
    }

    /**
     * The children of a long [list] that are on the screen, by index. Every child asked for is a trip
     * to the other app, and a page of comments can have thousands side by side: walking them all took
     * eight seconds. They run down the page in order, so the first one in sight can be searched for.
     * The [bounds] of the list only say where to look as far as the [end] of the screen: Chrome cuts
     * them off there, and Firefox gives the whole length of the page.
     */
    private fun inSight(list: AccessibilityNodeInfo, bounds: Rect, end: Int): Sequence<Int> {
        val top = bounds.top.coerceAtLeast(0)
        val bottom = bounds.bottom.coerceAtMost(end)
        fun unseenAt(index: Int, where: (Rect) -> Boolean): Boolean {
            val child = list.getChild(index) ?: return false
            return !child.isVisibleToUser && where(Rect().also(child::getBoundsInScreen))
        }

        val first = firstIndexWhere(list.childCount) { index -> !unseenAt(index) { it.bottom <= top } }
        return ((first - LIST_MARGIN).coerceAtLeast(0) until list.childCount).asSequence()
            .takeWhile { index -> !unseenAt(index) { it.top >= bottom } }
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
        const val MAX_DEPTH = 100
        const val MAX_UNSEEN = 3
        const val LONG_LIST = 40
        const val LIST_MARGIN = 3
        const val PAGE_WAIT_MILLIS = 5_000L
        const val PAGE_POLL_MILLIS = 100L
        const val ACTION_DUMP_SCREEN = "com.costafotiadis.deckard.action.DUMP_SCREEN"
        const val DUMP_FILE = "screen.json"
    }
}
