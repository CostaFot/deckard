package com.costafotiadis.deckard.mascot

import android.content.Context
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import androidx.compose.ui.geometry.Rect
import com.costafotiadis.logging.logDebug
import kotlin.math.roundToInt

/**
 * Puts views over other apps, in windows of [context]. When that is an accessibility service the windows
 * are [isTrusted]: Android lets touches through one of those however much of the screen it covers. The one that is
 * put up last lies over the others.
 */
internal class OverlayWindows(val context: Context, val isTrusted: Boolean) {

    private val manager = context.getSystemService(WindowManager::class.java)
    private val views = mutableListOf<View>()

    /** How many pixels a dp is. */
    val density: Float = context.resources.displayMetrics.density

    /** All of the screen, but for the buttons at an edge of it if it has any. */
    val page: Rect
        get() = manager.maximumWindowMetrics.let { screen ->
            val buttons = screen.windowInsets.getInsets(WindowInsets.Type.tappableElement())
            Rect(
                left = buttons.left.toFloat(),
                top = 0f,
                right = (screen.bounds.width() - buttons.right).toFloat(),
                bottom = (screen.bounds.height() - buttons.bottom).toFloat(),
            )
        }

    /** How far down the screen the clock and the camera at its top reach. */
    val barAtTop: Float
        get() = manager.maximumWindowMetrics.windowInsets.getInsetsIgnoringVisibility(WindowInsets.Type.statusBars() or WindowInsets.Type.displayCutout()).top.toFloat()

    /**
     * Puts [view] over this [area] of the screen, or moves it there. Touches go through it unless it [isTouchable]. If it
     * [takesFocus] going back is about this and not about the app, which keeps its keyboard even so.
     */
    fun put(view: View, area: Rect, isTouchable: Boolean, takesFocus: Boolean = false) {
        val params = params(area.width.roundToInt(), area.height.roundToInt()).apply {
            gravity = Gravity.TOP or Gravity.LEFT
            x = area.left.roundToInt()
            y = area.top.roundToInt()
            flags = LayoutParams.FLAG_NOT_TOUCH_MODAL or LayoutParams.FLAG_LAYOUT_IN_SCREEN or LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                (if (takesFocus) LayoutParams.FLAG_ALT_FOCUSABLE_IM else LayoutParams.FLAG_NOT_FOCUSABLE) or
                if (isTouchable) 0 else LayoutParams.FLAG_NOT_TOUCHABLE
        }
        if (view in views) runCatching { manager.updateViewLayout(view, params) } else add(view, params)
    }

    /**
     * Puts [view] on the screen as big as it wants to be, with its bottom left corner at [left] and [bottom], or as
     * near to that as it fits. It is told of touches outside of it, and if it [takesFocus] going back is about this
     * and not about the app.
     */
    fun putFrom(view: View, left: Float, bottom: Float, takesFocus: Boolean) {
        val params = params(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.BOTTOM or Gravity.LEFT
            x = left.roundToInt()
            y = manager.maximumWindowMetrics.bounds.height() - bottom.roundToInt()
            flags = LayoutParams.FLAG_NOT_TOUCH_MODAL or LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                if (takesFocus) 0 else LayoutParams.FLAG_NOT_FOCUSABLE
        }
        add(view, params)
    }

    fun remove(view: View) {
        if (views.remove(view)) runCatching { manager.removeViewImmediate(view) }
    }

    fun clear() = views.toList().forEach(::remove)

    /** A window that goes by the edges of the screen, and not by those of the bars on it. */
    private fun params(width: Int, height: Int) =
        LayoutParams(width, height, if (isTrusted) LayoutParams.TYPE_ACCESSIBILITY_OVERLAY else LayoutParams.TYPE_APPLICATION_OVERLAY, 0, PixelFormat.TRANSLUCENT)
            .apply {
                title = "Deckard"
                fitInsetsTypes = 0
                layoutInDisplayCutoutMode = LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            }

    /** The one with an accessibility service behind it fails when that has just been turned off. */
    private fun add(view: View, params: LayoutParams) {
        runCatching { manager.addView(view, params) }
            .onSuccess { views += view }
            .onFailure { logDebug { "no window: $it" } }
    }
}
