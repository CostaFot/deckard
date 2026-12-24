package com.costafotiadis.deckard.mascot

import android.view.View
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import com.costafotiadis.deckard.accessibility.ScreenPoint
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * Lets somebody show him which text they mean, in one of the [windows] over the whole screen. It opens while they hold
 * his hat, and they can go on from there without lifting their finger, or lift it and then draw. A circle
 * round the text will do, and so will a tap on it. [aim] is the point they mean.
 *
 * It takes every touch meanwhile, so there have to be ways out of it, and each of them is [onCalledOff]: going back, a tap
 * on his hat, and doing nothing at all. What goes on underneath is for whoever opened it to watch, and to [clear] it.
 *
 * A stroke that begins at the edge of the screen is the back gesture, and Android asks nobody about that. So once the
 * finger is up the window has the focus, or going back would leave the app with the text.
 */
internal class CircleOnScreen(private val windows: OverlayWindows, own: (View) -> Unit, private val onCalledOff: () -> Unit) {

    private val page = windows.page
    private val line = DrawnLine(windows.density)
    private val pointed = CompletableDeferred<ScreenPoint>()
    private var isOver by mutableStateOf(false)
    private val view = OverlayView(windows.context, onBack = onCalledOff) {
        CirclePage(line, page, windows.barAtTop, isOver, onEnd = ::end, onGone = windows::clear)
        LaunchedEffect(line.isHeld) {
            if (line.isHeld) return@LaunchedEffect
            delay(WAITS)
            if (isOpen) onCalledOff()
        }
    }

    init {
        windows.put(view.also(own), page, isTouchable = true)
    }

    /** What they point at, once they have. It is cancelled when they never do. */
    val aim: Deferred<ScreenPoint> get() = pointed

    /** Whether they still have to. */
    val isOpen: Boolean get() = pointed.isActive

    /** The finger that holds his hat is [at] this point on the screen. */
    fun holdHat(at: Offset) = line.begin(at, isFromHat = true)

    /** The finger that held his hat has moved to this point. */
    fun goOnTo(at: Offset) = line.goOnTo(at)

    /** The finger that held his hat is up. With nothing drawn, or a line that Android [isCutShort], what counts is what they draw next. */
    fun letGo(isCutShort: Boolean) {
        if (isCutShort) line.startOver() else end()
        if (isOpen) windows.put(view, page, isTouchable = true, takesFocus = true)
    }

    /** Takes it off the screen, whatever has come of it. */
    fun clear() {
        pointed.cancel()
        windows.clear()
    }

    private fun end() {
        if (!isOpen) return
        val isTap = !line.hasBegun
        val at = line.end() ?: return
        if (isTap && at in hatArea(page, windows.density)) return onCalledOff()
        isOver = true
        windows.put(view, page, isTouchable = false)
        pointed.complete(ScreenPoint(at.x.roundToInt(), at.y.roundToInt()))
    }

    private companion object {
        const val WAITS = 15_000L
    }
}
