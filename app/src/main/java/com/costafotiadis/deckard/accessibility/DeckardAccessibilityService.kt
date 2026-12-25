package com.costafotiadis.deckard.accessibility

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.SystemClock
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import androidx.core.content.ContextCompat
import com.costafotiadis.common.FlagProvider
import com.costafotiadis.common.di.ApplicationCoroutineScope
import com.costafotiadis.deckard.mascot.DeckardOverlayService
import com.costafotiadis.deckard.mascot.DutyStore
import com.costafotiadis.logging.logDebug
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject

/**
 * The app's eyes on the screen. It copies every piece of text the window in front exposes, and the rest of
 * a web page or of a long post when somebody wants that too ([WindowReader], [LongPost]). Only an
 * `AccessibilityService` can do that, and the rest of the app asks it to through [ScreenTextCapturer].
 * Telling the post from the buttons is left to [postByRules] in the few apps there are rules for, and to
 * [com.costafotiadis.deckard.slop.PostPicker] in all the others.
 *
 * It reads nothing until it is asked, and it only listens to apps while it scrolls a list in one ([LiveList]),
 * while there is something on the screen that has to go when the app moves on ([ScreenInFront]), and for the moment
 * it takes to get a text out of one that only talks to a screen reader. What a
 * person types is never read: password and editable fields are skipped. The user must enable it under
 * Settings → Accessibility.
 */
@AndroidEntryPoint
class DeckardAccessibilityService : AccessibilityService() {

    @Inject
    lateinit var screenTextCapturer: ScreenTextCapturer

    @Inject
    lateinit var trustedWindows: TrustedWindows

    @Inject
    lateinit var dutyStore: DutyStore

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

    @Volatile
    private var isExploring = false

    /** When the last list that was scrolled was back, on the clock events are dated by. */
    @Volatile
    private var backAt = 0L

    private val events = MutableSharedFlow<AccessibilityEvent>(extraBufferCapacity = 16, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    private val watchers = AtomicInteger()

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
        screenTextCapturer.setHandler(::captureScreenText)
        trustedWindows.setHost(this)
        bringBackDeckard()
    }

    /**
     * Has him out again after a restart of the phone or an update of the app. Android has this service back by itself
     * then, and forgets about his. Some phones may not want one started from here, and that must not take this one down.
     */
    private fun bringBackDeckard() {
        if (!dutyStore.isOnDuty || DeckardOverlayService.isRunning.value) return
        try {
            DeckardOverlayService.start(this)
        } catch (refused: IllegalStateException) {
            logDebug { "he could not be brought back: $refused" }
        }
    }

    override fun onDestroy() {
        if (dumpRegistered) unregisterReceiver(dumpReceiver)
        screenTextCapturer.setHandler(null)
        trustedWindows.setHost(null)
        super.onDestroy()
    }

    /**
     * Only comes while a post is being scrolled ([readLong]) or somebody wants to know what [changes]. A list says
     * a little late that it has scrolled, so what comes right after that is still the end of it.
     */
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val list = scrolling
        if (list != null) {
            list.onScrolled(event)
        } else if (!isScrolling.value && event.eventTime > backAt + LATE_MILLIS) {
            events.tryEmit(AccessibilityEvent(event))
        }
    }

    /** What the app in front says it has scrolled or changed. It is only asked to while somebody listens. */
    fun changes(): Flow<AccessibilityEvent> = events
        .onStart {
            watchers.incrementAndGet()
            listen()
        }
        .onCompletion {
            watchers.decrementAndGet()
            listen()
        }

    /** Waits for a list that is being scrolled to be back where it was. */
    suspend fun awaitBack() {
        isScrolling.first { !it }
    }

    /** Whether no other app has been opened since this [window] was read, not even one that leaves some of it to be seen. */
    internal fun isInUse(window: WindowReader): Boolean =
        windows.none { it.type == AccessibilityWindowInfo.TYPE_APPLICATION && it.isFocused && it.id != window.id }

    /** The same window as it is now, or null when it is gone. */
    internal fun readAgain(window: WindowReader): WindowReader? {
        forgetLastRead()
        val root = windows.firstOrNull { it.id == window.id }?.root ?: return null
        val display = getSystemService(WindowManager::class.java).maximumWindowMetrics.bounds
        return WindowReader(root, display.width(), display.height())
    }

    /** Does this [swipe] again, for an app that missed it because something of his was in the way. */
    internal suspend fun repeat(swipe: Swipe) {
        if (!isScrolling.value) perform(swipe.stroke())
    }

    override fun onInterrupt() = Unit

    /**
     * Copy the text out of the app window in front, or null when there isn't one to read. What was scrolled for
     * the last one has to be back where it was first. With an [aim] that is only taken later, what there is so far is
     * handed over at once. A post that was cut short is opened, and never before it is known to be the one that is meant.
     */
    private suspend fun captureScreenText(aim: Deferred<ScreenPoint>?): ScreenText? = withContext(Dispatchers.Default) {
        awaitBack()
        val window = readWindow() ?: return@withContext null
        val inFront = ScreenInFront(this@DeckardAccessibilityService, window)
        if (aim == null) return@withContext wholeTextOf(window, inFront)
        val screen = textOf(window, inFront)
        val aimed = scope.async(Dispatchers.Default) {
            window.pointedAt = aim.await()
            wholeTextOf(window, inFront)
        }
        screen.copy(aimed = aimed::await)
    }

    /** The text of this [window], with the post that is meant opened if there is a link to the rest of it, and heard if it is hidden. */
    private suspend fun wholeTextOf(window: WindowReader, inFront: ScreenInFront): ScreenText {
        val screen = textOf(window, inFront)
        screen.post?.hidden?.let { return if (hear(window, it, inFront)) textOf(window, inFront) else screen }
        val node = screen.post?.more ?: return screen
        val opened = openRest(window, node, inFront) ?: return screen
        return textOf(opened, inFront)
    }

    /**
     * Follows the link to the rest that the [node] with this number ends in, touching nothing else on the screen, and reads the
     * [window] again once all of the text is there. Null when that did not open.
     */
    private suspend fun openRest(window: WindowReader, node: Int, inFront: ScreenInFront): WindowReader? {
        val cutShort = window.nodeAt(node)
        val link = cutShort.text?.linkToRest()?.second ?: return null
        val known = window.texts.firstOrNull { it.node == cutShort } ?: return null
        val start = SystemClock.elapsedRealtime()
        return unnoticed {
            link.onClick(View(this))
            val opened = withTimeoutOrNull(MAX_OPEN_MILLIS) { awaitOpened(window, known) }
            logDebug { "the rest of a post ${if (opened == null) "did not open" else "was there"} after ${SystemClock.elapsedRealtime() - start} ms" }
            opened?.also {
                it.pointedAt = window.pointedAt
                inFront.follow(it)
            }
        }
    }

    /** Does something in the app in front that must not be taken for somebody else doing it. */
    private suspend fun <T> unnoticed(change: suspend () -> T): T {
        isScrolling.value = true
        try {
            return change()
        } finally {
            backAt = SystemClock.uptimeMillis()
            isScrolling.value = false
        }
    }

    /**
     * Finds out what is in the [node] with this number, which the app only says while somebody feels their way over the screen with
     * a screen reader. This is one for as long as it takes, a few tenths of a second, and what it heard goes into the [window]. False
     * when nothing was said.
     */
    private suspend fun hear(window: WindowReader, node: Int, inFront: ScreenInFront): Boolean {
        val box = window.nodeAt(node).box()
        val start = SystemClock.elapsedRealtime()
        return unnoticed {
            val heard = try {
                explore(true)
                withTimeoutOrNull(MAX_HEAR_MILLIS) { awaitSaid(window, box) }?.let { it to it.node.lines() }
            } finally {
                explore(false)
            }
            logDebug { "${heard?.first?.text?.length} letters and ${heard?.second?.size} lines of a hidden post after ${SystemClock.elapsedRealtime() - start} ms" }
            heard?.let { (said, lines) ->
                window.fill(node, said.text)
                inFront.remember(LiveText(window.nodeAt(node), said.text, box), lines)
            }
            heard != null
        }
    }

    /** What the app says in this [box] of the [window] once it says anything there, or null when the window is gone. */
    private suspend fun awaitSaid(window: WindowReader, box: ScreenBox): LiveText? {
        while (true) {
            delay(FRAME_MILLIS)
            val now = readAgain(window) ?: return null
            now.texts.firstOrNull { it.box.left == box.left && it.box.top == box.top && it.box.right == box.right }?.let { return it }
        }
    }

    private fun explore(isOn: Boolean) {
        isExploring = isOn
        listen()
    }

    /**
     * The [window] as it is once the text that was [cutShort] no longer is and has stopped growing, or null when the window is gone.
     * X puts a new node there for it, so it is known by how it starts and where.
     */
    private suspend fun awaitOpened(window: WindowReader, cutShort: LiveText): WindowReader? {
        val start = cutShort.text.take(LETTERS_TO_KNOW_IT_BY)
        var last: ScreenBox? = null
        while (true) {
            delay(FRAME_MILLIS)
            val now = readAgain(window) ?: return null
            val whole = now.texts.firstOrNull {
                it.box.left == cutShort.box.left && it.box.top == cutShort.box.top && it.text.startsWith(start) && it.node.text?.linkToRest() == null
            }
            if (whole != null && whole.box == last) return now
            last = whole?.box
        }
    }

    private fun textOf(window: WindowReader, inFront: ScreenInFront): ScreenText {
        val screen = screenText(window.nodes)
        val rest = PageReader { isEnough -> withContext(Dispatchers.Default) { window.readOnUntil(isEnough) } }
        val long = screen.post?.list?.let { list -> PostReader { withContext(Dispatchers.Default) { readLong(window.nodeAt(list), window.nodes.bottomInSightOf(list), window.middle.y) } } }
        return screen.copy(
            rest = rest.takeIf { window.hasPage },
            long = long,
            isLongInSight = !Still.isPossible,
            video = videoIn(window),
            screen = inFront,
        )
    }

    private fun videoIn(window: WindowReader): VideoInFront? {
        val screen = window.nodes.videoScreen()?.takeIf { it !is VideoScreen.OtherPanel } ?: return null
        val place = (screen as? VideoScreen.Page)?.let(window.nodes::placeOf)
        return VideoInFront(place, isInSight = !Still.isPossible) { enough -> withContext(Dispatchers.Default) { readScript(window, screen, enough) } }
    }

    /**
     * All of the post in the [list][node] that is [middle] pixels down, which is scrolled for it under a picture of the window. The
     * text is handed over as soon as it is there, and the list goes back while Pangram has a look at it.
     */
    private suspend fun readLong(node: AccessibilityNodeInfo, bottom: Int, middle: Int): RulesPost? {
        val display = getSystemService(WindowManager::class.java).maximumWindowMetrics.bounds
        val list = LiveList(this, node, display.width(), display.height(), bottom, ::forgetLastRead)
        val first = list.read() ?: return null
        val post = LongPost(list, first, entry = redditEntry(first.pieces, middle) ?: return null)
        scrolling = list
        return underStill(Still(this, node.windowId), goBack = post::goBack) {
            val start = SystemClock.elapsedRealtime()
            val pieces = withTimeoutOrNull(MAX_SCROLL_MILLIS) { post.read() }
            logDebug { "${pieces?.size} pieces of a long post in ${SystemClock.elapsedRealtime() - start} ms" }
            pieces?.let(::redditPostIn)
        }
    }

    /**
     * What is said in the video in front, out of its transcript, which is opened and closed again for it. The video itself goes on
     * playing next to the picture of the rest.
     */
    private suspend fun readScript(window: WindowReader, screen: VideoScreen, enough: Int): VideoScript {
        val script = ScriptReader(LiveVideo(this, window), screen)
        return underStill(Still(this, window.id, from = window.nodes.bottomOfVideo()), goBack = script::goBack) {
            val start = SystemClock.elapsedRealtime()
            script.read(enough).also { logDebug { "${(it as? VideoScript.Found)?.text?.length} letters of a script in ${SystemClock.elapsedRealtime() - start} ms" } }
        } ?: VideoScript.OutOfReach
    }

    /**
     * Does what [read] does in the app in front behind a [still] of it, and has everything there [go back][goBack] to where it was
     * once that is done, which nobody waits for. Null when the app went away meanwhile.
     */
    private suspend fun <T> underStill(still: Still, goBack: suspend () -> Unit, read: suspend () -> T?): T? {
        val start = SystemClock.elapsedRealtime()
        isScrolling.value = true
        listen()
        try {
            still.show()
            return read()
        } catch (gone: ListGoneException) {
            return null
        } finally {
            scope.launch(Dispatchers.Default) {
                try {
                    withTimeoutOrNull(MAX_BACK_MILLIS) { goBack() }
                    delay(FRAME_MILLIS)
                } catch (gone: ListGoneException) {
                    logDebug { "the list was gone" }
                } finally {
                    logDebug { "back after ${SystemClock.elapsedRealtime() - start} ms" }
                    still.remove()
                    backAt = SystemClock.uptimeMillis()
                    scrolling = null
                    listen()
                    isScrolling.value = false
                }
            }
        }
    }

    /**
     * Has Android pass on no more of what apps say than somebody here is waiting for. It only lets a service that listens to
     * something have people explore by touch.
     */
    @Synchronized
    private fun listen() {
        val events = when {
            watchers.get() > 0 -> CHANGES
            scrolling != null || isExploring -> AccessibilityEvent.TYPE_VIEW_SCROLLED
            else -> 0
        }
        serviceInfo = (serviceInfo ?: return).apply {
            eventTypes = events
            flags = if (isExploring) flags or EXPLORE_BY_TOUCH else flags and EXPLORE_BY_TOUCH.inv()
        }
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

    private companion object {
        const val PAGE_WAIT_MILLIS = 5_000L
        const val MAX_SCROLL_MILLIS = 12_000L
        const val MAX_BACK_MILLIS = 20_000L
        const val MAX_OPEN_MILLIS = 1_500L
        const val MAX_HEAR_MILLIS = 1_500L
        const val EXPLORE_BY_TOUCH = AccessibilityServiceInfo.FLAG_REQUEST_TOUCH_EXPLORATION_MODE
        const val LETTERS_TO_KNOW_IT_BY = 60
        const val FRAME_MILLIS = 32L
        const val LATE_MILLIS = 250L
        const val CHANGES = AccessibilityEvent.TYPE_VIEW_SCROLLED or AccessibilityEvent.TYPE_WINDOWS_CHANGED or
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED or AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
        const val PAGE_POLL_MILLIS = 100L
        const val ACTION_DUMP_SCREEN = "com.costafotiadis.deckard.action.DUMP_SCREEN"
        const val DUMP_FILE = "screen.json"
    }
}
