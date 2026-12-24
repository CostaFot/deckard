package com.costafotiadis.deckard.mascot

import android.annotation.SuppressLint
import android.content.Context
import android.view.GestureDetector
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import androidx.compose.ui.geometry.Offset
import com.costafotiadis.deckard.accessibility.Swipe

/**
 * A place to tap, with nothing to see in it: what somebody taps there is drawn in another window, one that takes no
 * touches. The first tap of a double one counts as a tap as well, so that nothing has to wait for a second. A swipe
 * that begins here was meant for the app underneath, and [onSwiped] is to see to it that it gets there.
 */
@SuppressLint("ViewConstructor")
internal class TapTarget(
    context: Context,
    onTapped: () -> Unit,
    private val onSwiped: (Swipe) -> Unit,
    private val onDoubleTapped: () -> Unit = {},
) : View(context) {

    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private var down = Offset.Zero

    private val taps = GestureDetector(
        context,
        object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent) = true
            override fun onSingleTapUp(e: MotionEvent) = performClick()
            override fun onDoubleTap(e: MotionEvent): Boolean {
                performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                onDoubleTapped()
                return true
            }
        },
    )

    init {
        setOnClickListener { onTapped() }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val at = Offset(event.rawX, event.rawY)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> down = at
            MotionEvent.ACTION_UP -> if ((at - down).getDistance() > slop) onSwiped(Swipe(down, at, event.eventTime - event.downTime))
        }
        return taps.onTouchEvent(event)
    }
}
