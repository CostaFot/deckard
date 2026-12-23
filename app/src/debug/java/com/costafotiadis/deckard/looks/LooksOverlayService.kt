package com.costafotiadis.deckard.looks

import android.annotation.SuppressLint
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.IBinder
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.AbstractComposeView
import androidx.compose.ui.platform.AndroidUiDispatcher
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.costafotiadis.design.theme.AppTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Puts a [Look] over the app in front with the windows the real thing would have: a small one at the
 * left edge that is always there and takes the double tap, one over the whole screen that takes no
 * touches and exists only while a run does, and small invisible ones over whatever in it can be tapped.
 */
class LooksOverlayService :
    Service(),
    LifecycleOwner,
    SavedStateRegistryOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    override val lifecycle: Lifecycle get() = lifecycleRegistry

    private val savedStateRegistryController = SavedStateRegistryController.create(this)
    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateRegistryController.savedStateRegistry

    private val scope = CoroutineScope(AndroidUiDispatcher.Main + SupervisorJob())
    private val stage = Stage.current
    private val windowManager by lazy { getSystemService(WindowManager::class.java) }

    private var tab: View? = null
    private var overlay: View? = null
    private val hitViews = mutableMapOf<String, View>()
    private var clock: Job? = null

    private fun dp(value: Float): Int = (value * resources.displayMetrics.density).toInt()

    private fun params(width: Int, height: Int, extraFlags: Int = 0) = LayoutParams(
        width,
        height,
        LayoutParams.TYPE_APPLICATION_OVERLAY,
        LayoutParams.FLAG_NOT_FOCUSABLE or
            LayoutParams.FLAG_NOT_TOUCH_MODAL or
            LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            extraFlags,
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        layoutInDisplayCutoutMode = LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
    }

    override fun onCreate() {
        super.onCreate()
        savedStateRegistryController.performRestore(null)
        lifecycleRegistry.currentState = Lifecycle.State.RESUMED

        val tabView = OverlayView(this) {
            val view = LocalView.current
            Box(
                Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onDoubleTap = {
                                view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                                summon(Run())
                            },
                        )
                    },
            ) {
                key(stage.look) { stage.look.ui.Tab(stage) }
            }
        }.also(::own)
        tab = tabView
        windowManager.addView(
            tabView,
            params(dp(TAB_WIDTH.value), dp(TAB_HEIGHT.value)).apply {
                gravity = Gravity.START or Gravity.CENTER_VERTICAL
            },
        )
        scope.launch { snapshotFlow { stage.hits.toMap() }.collect(::placeHits) }
    }

    private fun own(view: View) {
        view.setViewTreeLifecycleOwner(this)
        view.setViewTreeSavedStateRegistryOwner(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_RUN -> summon(
                Run(
                    speed = intent.getFloatExtra(EXTRA_SPEED, 1f),
                    holdAt = intent.getFloatExtra(EXTRA_HOLD, Stage.NEVER),
                    openAt = intent.getFloatExtra(EXTRA_OPEN, Stage.NEVER),
                    closeAt = intent.getFloatExtra(EXTRA_CLOSE, Stage.NEVER),
                    stamped = intent.getBooleanExtra(EXTRA_STAMP, false),
                ),
            )

            ACTION_CLEAR -> clear()
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun summon(run: Run) {
        clear()
        stage.now = 0f
        stage.openedAt = run.openAt
        stage.closedAt = run.closeAt
        stage.running = true
        val view = OverlayView(this) {
            key(stage.look) { stage.look.ui.Overlay(stage) }
            if (run.stamped) TimeStamp(stage)
        }.also(::own)
        overlay = view
        windowManager.addView(
            view,
            params(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT, LayoutParams.FLAG_NOT_TOUCHABLE),
        )
        tab?.let { front ->
            val at = front.layoutParams
            windowManager.removeViewImmediate(front)
            windowManager.addView(front, at)
        }
        clock = scope.launch {
            var last = withFrameNanos { it }
            while (isActive && stage.sinceClosed < CLOSING_TAKES) {
                val frame = withFrameNanos { it }
                stage.now = (stage.now + (frame - last) / 1_000_000f * run.speed).coerceAtMost(run.holdAt)
                last = frame
            }
            clear()
        }
    }

    private fun clear() {
        clock?.cancel()
        clock = null
        stage.running = false
        stage.hits.clear()
        overlay?.let { runCatching { windowManager.removeViewImmediate(it) } }
        overlay = null
    }

    private fun placeHits(hits: Map<String, Hit>) {
        (hitViews.keys - hits.keys).forEach { gone ->
            hitViews.remove(gone)?.let { runCatching { windowManager.removeViewImmediate(it) } }
        }
        hits.forEach { (name, hit) ->
            val at = params(hit.rect.width.toInt(), hit.rect.height.toInt()).apply {
                x = hit.rect.left.toInt()
                y = hit.rect.top.toInt()
            }
            val placed = hitViews[name]
            if (placed == null) {
                val view = HitView(this) { stage.hits[name]?.onTap?.invoke() }
                hitViews[name] = view
                windowManager.addView(view, at)
            } else {
                windowManager.updateViewLayout(placed, at)
            }
        }
    }

    override fun onDestroy() {
        clear()
        placeHits(emptyMap())
        tab?.let { runCatching { windowManager.removeViewImmediate(it) } }
        lifecycleRegistry.currentState = Lifecycle.State.DESTROYED
        scope.cancel()
        super.onDestroy()
    }

    /** How one run is to go: at which [speed], where it stops, and what happens by itself. */
    private data class Run(
        val speed: Float = 1f,
        val holdAt: Float = Stage.NEVER,
        val openAt: Float = Stage.NEVER,
        val closeAt: Float = Stage.NEVER,
        val stamped: Boolean = false,
    )

    companion object {
        private const val ACTION_RUN = "looks.run"
        private const val ACTION_CLEAR = "looks.clear"
        private const val EXTRA_SPEED = "speed"
        private const val EXTRA_HOLD = "hold"
        private const val EXTRA_OPEN = "open"
        private const val EXTRA_CLOSE = "close"
        private const val EXTRA_STAMP = "stamp"
        private const val CLOSING_TAKES = 700f

        /** Put the edge tab up, with nothing else over the app. */
        fun idle(context: Context) {
            context.startService(Intent(context, LooksOverlayService::class.java).setAction(ACTION_CLEAR))
        }

        /** Start a run the way a script wants it. */
        fun run(context: Context, speed: Float, holdAt: Float, openAt: Float, closeAt: Float, stamped: Boolean) {
            context.startService(
                Intent(context, LooksOverlayService::class.java)
                    .setAction(ACTION_RUN)
                    .putExtra(EXTRA_SPEED, speed)
                    .putExtra(EXTRA_HOLD, holdAt)
                    .putExtra(EXTRA_OPEN, openAt)
                    .putExtra(EXTRA_CLOSE, closeAt)
                    .putExtra(EXTRA_STAMP, stamped),
            )
        }

        /** Take everything down, the edge tab with it. */
        fun stop(context: Context) {
            context.stopService(Intent(context, LooksOverlayService::class.java))
        }
    }
}

/** The clock written into the top left corner as a colour, so a recording knows which moment it caught. */
@Composable
private fun TimeStamp(stage: Stage) {
    Canvas(Modifier.fillMaxSize()) {
        drawRect(Color(0xFF000000 or stage.now.toLong().coerceIn(0, 0xFFFFFF)), size = Size(4.dp.toPx(), 4.dp.toPx()))
    }
}

/** Hosts a composition in an overlay window. */
@SuppressLint("ViewConstructor")
private class OverlayView(context: Context, private val body: @Composable () -> Unit) :
    AbstractComposeView(context) {

    @Composable
    override fun Content() = AppTheme(content = body)
}

/** An invisible rectangle that takes taps for something drawn in a window that cannot. */
@SuppressLint("ViewConstructor")
private class HitView(context: Context, private val onTap: () -> Unit) : View(context) {

    init {
        setOnClickListener { onTap() }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_UP) performClick()
        return true
    }
}
