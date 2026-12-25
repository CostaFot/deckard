package com.costafotiadis.deckard.mascot

import android.animation.ValueAnimator
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.MonotonicFrameClock
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * His hat on its way out of sight and back to the edge of the screen. [away] is 0 while it waits there and 1 once it is gone.
 *
 * It moves by the [clock] and does not wait for the screen to ask for a picture, as an animation of Compose does. A Samsung
 * holds those back for as long as nothing of an app can be seen, and does not ask again when that is over. The hat
 * would stay away until somebody opened the app.
 */
internal class HatMotion(private val clock: MonotonicFrameClock = SteadyClock()) {

    private val way = Animatable(0f)

    val away: Float get() = way.value

    /** Has the hat go where it belongs now that it [isOut] or not. It is simply there on a phone that is told to do without animations. */
    suspend fun go(isOut: Boolean, isAnimated: Boolean = ValueAnimator.areAnimatorsEnabled()) {
        val target = if (isOut) 1f else 0f
        if (!isAnimated) return way.snapTo(target)
        withContext(clock) {
            way.animateTo(target, if (isOut) tween(durationMillis = 150) else spring(dampingRatio = 0.6f, stiffness = 260f))
        }
    }
}

/** Frames that come at the same pace whatever the screen does. [nanos] is what time it is. */
internal class SteadyClock(private val nanos: () -> Long = System::nanoTime) : MonotonicFrameClock {

    override suspend fun <R> withFrameNanos(onFrame: (frameTimeNanos: Long) -> R): R {
        delay(FRAME_MILLIS)
        return onFrame(nanos())
    }

    private companion object {
        const val FRAME_MILLIS = 16L
    }
}
