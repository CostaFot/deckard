package com.costafotiadis.deckard.mascot

import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.os.IBinder
import android.os.SystemClock
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.lifecycle.HasDefaultViewModelProviderFactory
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.costafotiadis.common.coroutine.DispatcherProvider
import com.costafotiadis.deckard.R
import com.costafotiadis.deckard.accessibility.ReadScreen
import com.costafotiadis.deckard.accessibility.ScreenBox
import com.costafotiadis.deckard.accessibility.TrustedWindows
import com.costafotiadis.deckard.di.PickedPostScreenText
import com.costafotiadis.deckard.mascot.DeckardOverlayService.Companion.detectText
import com.costafotiadis.deckard.net.ServiceFailure
import com.costafotiadis.deckard.pencil.LEAST_MARKED
import com.costafotiadis.deckard.pencil.MarkedPart
import com.costafotiadis.deckard.slop.DetectSlopUseCase
import com.costafotiadis.deckard.slop.ScreenReadResult
import com.costafotiadis.deckard.slop.ScreenTextReader
import com.costafotiadis.deckard.slop.SlopCheck
import com.costafotiadis.deckard.slop.SlopLabel
import com.costafotiadis.logging.logDebug
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Has Deckard live over every app. His hat waits at the left edge of the screen ([HatView]) until a **double
 * tap** calls him. Then the text is copied out of the app in front and the post in it is found (the
 * `@PickedPostScreenText` [ScreenTextReader]) and judged ([DetectSlopUseCase]), while he comes out, climbs up behind
 * the post and marks it up ([VisitOnScreen]). He goes when he is sent away, and when the page moves under him.
 *
 * Text can also be judged **without reading the screen**: [detectText] (driven by the share-sheet
 * [com.costafotiadis.deckard.ui.activity.ShareTextActivity]) hands him text that somebody already has, and he
 * says at the edge of the screen what he thinks of it. That starts the service if it has to.
 *
 * An overlay service has no bind callbacks and no decor view, so it drives its own
 * [LifecycleRegistry] to RESUMED and sets the view-tree owners directly on each overlay view — both
 * required for Compose to compose and recompose.
 *
 * Requires the draw-over-apps permission (checked here), which is what the hat is shown with. What lies over the
 * whole screen during a visit is a window of the accessibility service instead ([TrustedWindows]), which has
 * to be on for reading the screen anyway. Started/stopped from the setup screen; runs as a plain started service.
 */
@AndroidEntryPoint
class DeckardOverlayService :
    android.app.Service(),
    LifecycleOwner,
    ViewModelStoreOwner,
    HasDefaultViewModelProviderFactory,
    SavedStateRegistryOwner {

    @Inject
    @PickedPostScreenText
    lateinit var screenTextReader: ScreenTextReader

    @Inject
    lateinit var detectSlopUseCase: DetectSlopUseCase

    @Inject
    lateinit var dispatcherProvider: DispatcherProvider

    @Inject
    lateinit var trustedWindows: TrustedWindows

    private val lifecycleRegistry = LifecycleRegistry(this)
    override val lifecycle: Lifecycle get() = lifecycleRegistry

    override val viewModelStore: ViewModelStore = ViewModelStore()

    @Inject
    lateinit var overlayViewModelFactory: OverlayViewModelFactory

    /** Hand the overlay composition our singleton-graph-backed factory, so `viewModel()` resolves DI'd VMs. */
    override val defaultViewModelProviderFactory: ViewModelProvider.Factory
        get() = overlayViewModelFactory

    private val savedStateRegistryController = SavedStateRegistryController.create(this)
    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateRegistryController.savedStateRegistry

    private val scope by lazy { CoroutineScope(dispatcherProvider.ui + SupervisorJob()) }

    private val windowManager by lazy { getSystemService(WindowManager::class.java) }

    private var hat: HatView? = null
    private var visit: VisitOnScreen? = null
    private var visiting: Job? = null

    /** He does not wait on a screen that is off, where he would be lying over the lock screen next. */
    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            visiting?.cancel()
        }
    }

    override fun onCreate() {
        super.onCreate()
        savedStateRegistryController.performRestore(null)
        lifecycleRegistry.currentState = Lifecycle.State.RESUMED

        if (!Settings.canDrawOverlays(this)) {
            logDebug { "deckard: no draw-over permission, stopping" }
            stopSelf()
            return
        }

        hat = HatView(this, ::summon, ::startLoop, { x, y -> loop?.drawTo(x, y) }, { loop?.lift(fromHat = true) }).also(::own)
        windowManager.addView(hat, hatParams())
        ContextCompat.registerReceiver(this, screenOffReceiver, IntentFilter(Intent.ACTION_SCREEN_OFF), ContextCompat.RECEIVER_NOT_EXPORTED)

        isRunning = true
        logDebug { "his hat is at the edge" }
    }

    private fun hatParams() = WindowManager.LayoutParams(
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.TRANSLUCENT,
    ).apply { gravity = Gravity.LEFT or Gravity.CENTER_VERTICAL }

    /** Make the service the owner of [view]'s tree so Compose can find a lifecycle / saved state. */
    private fun own(view: View) {
        view.setViewTreeLifecycleOwner(this)
        view.setViewTreeViewModelStoreOwner(this)
        view.setViewTreeSavedStateRegistryOwner(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_DETECT_TEXT) {
            intent.getStringExtra(EXTRA_TEXT)?.takeIf { it.isNotBlank() }?.let(::judgeShared)
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    /** On a screen of another size, nothing he has drawn is where it belongs. */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (visit?.isOnThisScreen == false) visiting?.cancel()
    }

    /** He finds the post in the middle of the screen and judges it. */
    private fun summon() = visit(ReadMethod.Screen) { readScreenAndJudge() }

    private var loop: LoopView? = null

    /** Spike for COS-456: he judges the text that somebody draws a circle around. The screen is read and asked about meanwhile. */
    private fun startLoop() {
        val host = trustedWindows.host.value ?: return
        val aim = CompletableDeferred<ScreenBox>()
        val windows = OverlayWindows(host, isTrusted = true)
        heldAt = SystemClock.uptimeMillis()
        loop = LoopView(host) {
            logDebug { "loop: drawn after ${sinceHeld()} ms" }
            windows.clear()
            loop = null
            aim.complete(it)
        }.also { windows.put(it, windows.page, isTouchable = true, takesFocus = true) }
        visit(ReadMethod.Screen, aim) { readScreenAndJudge(aim) }
        aim.invokeOnCompletion { loop = null }
        scope.launch {
            delay(LOOP_WAITS)
            if (!aim.isCompleted) {
                windows.clear()
                visiting?.cancel()
            }
        }
    }

    private var heldAt = 0L
    private fun sinceHeld() = SystemClock.uptimeMillis() - heldAt

    /** He judges a [text] that somebody brought him, and the screen is not read at all. */
    private fun judgeShared(text: String) = visit(ReadMethod.SharedText) {
        comeOut()
        answer(judge(text))
    }

    /**
     * One visit of his, for as long as he stays: [goAbout] is what he does meanwhile, up to giving an answer and
     * keeping an eye on the page after that. A new one ends the one there is. Without a key to have anything judged
     * with he says so instead, before the screen is read or a word of it is sent anywhere.
     *
     * However it ends, the `finally` takes everything of him off the screen, which is the only reason a window
     * that nobody can touch is safe to put over all of it. It also ends when the accessibility service goes that
     * his windows are from: Android has taken them down then.
     */
    private fun visit(how: ReadMethod, aim: Deferred<ScreenBox>? = null, goAbout: suspend VisitOnScreen.() -> Unit) {
        val last = visiting
        visiting = scope.launch {
            last?.cancelAndJoin()
            if (aim == null) hat?.isWorn = true
            val trusted = trustedWindows.host.value
            val windows = OverlayWindows(trusted ?: this@DeckardOverlayService, isTrusted = trusted != null)
            val visit = VisitOnScreen(how, windows, ::own, ::openAnalysis, ::copyLink, swipe = { trusted?.repeat(it) }, onCalled = ::summon)
            this@DeckardOverlayService.visit = visit
            try {
                coroutineScope {
                    launch {
                        aim?.await()
                        hat?.isWorn = true
                    }
                    launch { if (detectSlopUseCase.isReady) visit.goAbout() else visit.answer(setback(ServiceFailure.NoKey)) }
                    launch {
                        trustedWindows.host.first { trusted != null && it !== trusted }
                        this@coroutineScope.cancel()
                    }
                    visit.stayUntilGone()
                    cancel()
                }
            } finally {
                visit.clear()
                this@DeckardOverlayService.visit = null
                hat?.isWorn = false
            }
        }
    }

    /**
     * Read the screen, then judge what comes back. He stays out of sight until the reader reports it is done with
     * the screen itself: he would otherwise be part of what it reads. From then on somebody has to watch whether the
     * page moves, and goes on doing that until the visit is over.
     */
    private suspend fun VisitOnScreen.readScreenAndJudge(aim: Deferred<ScreenBox>? = null) = coroutineScope {
        if (aim == null) heldAt = SystemClock.uptimeMillis()
        launch { detectSlopUseCase.prepare() }
        var screen: ReadScreen? = null
        val result = screenTextReader.read(aim, onPostFound = {
            logDebug { "loop: post found after ${sinceHeld()} ms at ${it.text}" }
            found(it)
        }) { read ->
            comeOut()
            screen = read
            launch {
                read?.awaitMoved { place?.text }
                if (read != null) moved()
            }
        }
        logDebug { "loop: text ready after ${sinceHeld()} ms: ${(result as? ScreenReadResult.Text)?.value?.replace('\n', ' ')?.let { it.take(70) + " … " + it.takeLast(40) }}" }
        when (result) {
            is ScreenReadResult.Unavailable -> answer(Answer.Setback(NoVerdict.CouldNotRead(result.reason)))
            is ScreenReadResult.Text -> answer(judge(result.value) { parts -> partsOnScreen(parts, screen) })
        }
    }

    /** Which part of the text he is at was written by whom, as far as it can be told. */
    private suspend fun VisitOnScreen.partsOnScreen(parts: List<TextPart>, screen: ReadScreen?): List<MarkedPart> {
        val area = place?.text ?: return emptyList()
        val lines = screen?.linesIn(area).orEmpty()
        return parts.on(lines, least = LEAST_MARKED * resources.displayMetrics.density)
            .also { logDebug { "${it.size} parts to mark on ${lines.size} lines" } }
    }

    /** What the detector makes of [text], and of a mixture where on the screen which part of it is. */
    private suspend fun judge(text: String, partsOnScreen: suspend (List<TextPart>) -> List<MarkedPart> = { emptyList() }): Answer {
        logDebug { "slop: judging ${text.length} chars" }
        return when (val check = detectSlopUseCase(text)) {
            is SlopCheck.Judged -> {
                val isMixture = check.verdict.label == SlopLabel.ASSISTED && check.verdict.parts.distinctBy { it.label }.size > 1
                Answer.Judged(check.verdict, if (isMixture) partsOnScreen(check.verdict.parts) else emptyList())
            }

            SlopCheck.NotEnoughText -> Answer.Setback(NoVerdict.NotEnoughText)
            is SlopCheck.Failed -> setback(check.why)
        }
    }

    private fun setback(why: ServiceFailure) = Answer.Setback(NoVerdict.DetectorFailed(why))

    private fun openAnalysis(url: String) {
        runCatching {
            startActivity(
                Intent(Intent.ACTION_VIEW, url.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }

    private fun copyLink(url: String) {
        getSystemService(ClipboardManager::class.java)
            ?.setPrimaryClip(ClipData.newPlainText(getString(R.string.said_clip_label), url))
    }

    override fun onDestroy() {
        if (isRunning) unregisterReceiver(screenOffReceiver)
        isRunning = false
        scope.cancel()
        visit?.clear()
        hat?.let { runCatching { windowManager.removeView(it) } }
        hat = null
        lifecycleRegistry.currentState = Lifecycle.State.DESTROYED
        viewModelStore.clear()
        super.onDestroy()
    }

    companion object {
        private const val ACTION_DETECT_TEXT = "com.costafotiadis.deckard.action.DETECT_TEXT"
        private const val LOOP_WAITS = 15_000L
        private const val EXTRA_TEXT = "com.costafotiadis.deckard.extra.TEXT"

        /** True while the overlay is up; read by the setup screen to drive the start/stop toggle. */
        @Volatile
        var isRunning: Boolean = false
            private set

        fun start(context: Context) {
            context.startService(Intent(context, DeckardOverlayService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, DeckardOverlayService::class.java))
        }

        /**
         * Judge [text] directly (e.g. text shared into the app via the share sheet) and have Deckard say what
         * came of it. Starts the service if it isn't already up, so a share calls him by itself. Requires the
         * draw-over-apps permission; no accessibility/screen read is involved.
         */
        fun detectText(context: Context, text: String) {
            context.startService(
                Intent(context, DeckardOverlayService::class.java)
                    .setAction(ACTION_DETECT_TEXT)
                    .putExtra(EXTRA_TEXT, text),
            )
        }
    }
}
