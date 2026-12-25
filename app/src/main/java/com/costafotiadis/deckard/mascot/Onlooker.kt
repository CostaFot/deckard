package com.costafotiadis.deckard.mascot

import android.animation.ValueAnimator
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalInspectionMode
import com.costafotiadis.deckard.pencil.mix
import com.costafotiadis.deckard.pencil.ramp
import kotlinx.coroutines.delay

/** What has caught his eye on a page: wherever it was last touched, for as long as he [isWatching]. */
@Stable
internal class Gaze {
    internal var touchedAt by mutableStateOf(Offset.Zero)
    internal var isWatching by mutableStateOf(false)
}

/** Lets him see where this page is touched, without taking any touch away from what is on it. */
internal fun Modifier.watchedBy(gaze: Gaze): Modifier = pointerInput(gaze) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            gaze.touchedAt = event.changes.first().position
            gaze.isWatching = true
        }
    }
}

/**
 * Has him look over the top edge of whatever this is on, with the middle of his face [across] of its width from
 * the left and his eyes [shown] of his units above the edge. One of those is [unit] pixels. He holds on to the
 * edge with both hands, does his [act] there and slips from one into the next. What is touched on the page he
 * follows with his eyes, whatever he is doing.
 */
@Composable
internal fun Modifier.lookedOver(act: Act, gaze: Gaze, across: Float, shown: Float, unit: Float): Modifier {
    var eyes by remember { mutableStateOf(Offset.Zero) }
    val pose by rememberPose(act)
    val lids by rememberBlinks()
    val touched by animateOffsetAsState(towards(gaze.touchedAt, eyes, far = 210f * unit), tween(200), label = "touched")
    val watching by animateFloatAsState(if (gaze.isWatching) 1f else 0f, tween(200), label = "watching")
    LaunchedEffect(gaze.touchedAt, gaze.isWatching) {
        if (!gaze.isWatching) return@LaunchedEffect
        delay(LOOKS_AWAY_AFTER_MILLIS)
        gaze.isWatching = false
    }
    return this
        .onGloballyPositioned { eyes = it.positionInRoot() + Offset(it.size.width * across, -shown * unit) }
        .drawWithContent {
            drawContent()
            wizard(
                at = Offset(size.width * across, -(shown + pose.rise) * unit),
                unit = unit,
                mood = pose.mood.copy(look = mix(pose.mood.look, touched, watching)).blinking(lids),
                turn = pose.turn,
                ledge = 0f,
                grip = pose.grip,
            )
        }
}

/**
 * Where he is in his [act], which he starts on from whatever he was doing before. Once it is over there are no more
 * frames for it. In a preview, and on a phone that is told to do without animations, it always is.
 */
@Composable
private fun rememberPose(act: Act): State<Pose> {
    val isOver = LocalInspectionMode.current || !ValueAnimator.areAnimatorsEnabled()
    val pose = remember { mutableStateOf(act.at(if (isOver) act.lasts else 0f)) }
    LaunchedEffect(act, isOver) {
        if (isOver) {
            pose.value = act.at(act.lasts)
            return@LaunchedEffect
        }
        val before = pose.value
        val start = withFrameMillis { it }
        do {
            val t = withFrameMillis { it - start }.toFloat()
            pose.value = before.towards(act.at(t), ramp(t, 0f, GETS_INTO_IT_IN))
        } while (t < maxOf(act.lasts, GETS_INTO_IT_IN))
    }
    return pose
}

/** How far his eyes are shut: he blinks now and then, and in between nothing is drawn for it. */
@Composable
private fun rememberBlinks(): State<Float> {
    val lids = remember { mutableFloatStateOf(0f) }
    val isPreview = LocalInspectionMode.current
    LaunchedEffect(Unit) {
        if (isPreview || !ValueAnimator.areAnimatorsEnabled()) return@LaunchedEffect
        val start = withFrameMillis { it }
        while (true) {
            val t = withFrameMillis { it - start }.toFloat()
            lids.floatValue = blink(t)
            delay(eyesOpenFor(t).toLong())
        }
    }
    return lids
}

private const val LOOKS_AWAY_AFTER_MILLIS = 1_600L
private const val GETS_INTO_IT_IN = 260f
