package com.costafotiadis.deckard.mascot

import android.animation.ValueAnimator
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import com.costafotiadis.deckard.pencil.pencil
import com.costafotiadis.deckard.pencil.rememberPencilStamp
import com.costafotiadis.deckard.slop.SlopLabel
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * Everything of a [visit] that is drawn over the screen and cannot be touched: what he writes on the post, the
 * pencil he does it with, and himself. It fills the screen, and [page] is the part of that there is to
 * draw on. [clock] says how far into the visit it is, in milliseconds, given from when on nothing moves any
 * more. That is only ever read while drawing, so that a frame costs a frame and no composition.
 */
@Composable
internal fun Stage(
    visit: Visit,
    page: Rect,
    modifier: Modifier = Modifier,
    clock: @Composable (rests: Float) -> State<Float> = { rests -> rememberVisitClock(visit, rests) },
) {
    val density = LocalDensity.current
    val judged = visit.answer as? Answer.Judged
    val word = stringResource((judged?.verdict?.label ?: SlopLabel.HUMAN).word)
    val marked = remember(visit.post, visit.isAtPost, judged, word, page, density) {
        visit.post?.let { MarkedPage(it, page, judged.takeIf { visit.isAtPost }, word, density.density) }
    }
    val rests = marked?.takeIf { visit.isAtPost }?.restsAt(visit) ?: (visit.answeredAt + SETTLES_IN)
    val now = clock(rests)

    Box(modifier.fillMaxSize()) {
        if (marked != null) {
            Spot(marked.footing.reach) { behindThePost(visit, now.value, marked.footing, marked.held(visit, now.value), rests) }
        }
        val middle = page.center.y
        Spot(edgeReach(middle, density.density)) { atTheEdge(visit, now.value, middle, rests) }
        if (marked != null) {
            Marks(visit, marked, now)
            Pencil(visit, marked, now)
        }
    }
}

@Composable
private fun Marks(visit: Visit, marked: MarkedPage, now: State<Float>) {
    Canvas(
        Modifier
            .fillMaxSize()
            .graphicsLayer {
                compositingStrategy = CompositingStrategy.Offscreen
                alpha = marked.shown(visit, now.value)
            },
    ) { marked.draw(this, visit, now.value) }
}

@Composable
private fun Pencil(visit: Visit, marked: MarkedPage, now: State<Float>) {
    val stamp = rememberPencilStamp()
    Canvas(Modifier.fillMaxSize()) {
        marked.held(visit, now.value)?.let { pencil(it, stamp) }
    }
}

/** A canvas that is only as big as [reach] and is still drawn on as if it were the whole screen. */
@Composable
private fun Spot(reach: Rect, draw: DrawScope.() -> Unit) {
    val left = reach.left.roundToInt()
    val top = reach.top.roundToInt()
    val size = with(LocalDensity.current) { Modifier.size(reach.width.toDp(), reach.height.toDp()) }
    Canvas(Modifier.absoluteOffset { IntOffset(left, top) }.then(size).graphicsLayer { clip = true }) {
        translate(-left.toFloat(), -top.toFloat()) { draw() }
    }
}

/**
 * The time of a [visit] in milliseconds, which runs for as long as there is something to see move. From [rests]
 * on that is only his eyelids now and then. On a phone that is told to do without animations it is always
 * late enough for everything that has begun to be over.
 */
@Composable
private fun rememberVisitClock(visit: Visit, rests: Float): State<Float> {
    val clock = remember(visit.startedAt) { mutableFloatStateOf(0f) }
    LaunchedEffect(visit, rests) {
        if (!ValueAnimator.areAnimatorsEnabled()) {
            clock.floatValue = LONG_AFTER
            return@LaunchedEffect
        }
        do {
            withFrameMillis { clock.floatValue = (it - visit.startedAt).toFloat() }
            val t = clock.floatValue
            if (t >= rests && t < visit.leftAt) delay(eyesOpenFor(t).toLong())
        } while (t < visit.goneAt)
    }
    return clock
}

/** How long after his answer he has stopped moving when there is nothing to write. */
private const val SETTLES_IN = 1_600f

/** Later than anything that has begun is over, earlier than anything that has not, and with his eyes open. */
private const val LONG_AFTER = 610_000f
