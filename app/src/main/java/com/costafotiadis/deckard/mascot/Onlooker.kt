package com.costafotiadis.deckard.mascot

import android.animation.ValueAnimator
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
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
import kotlinx.coroutines.delay

/** What has caught his eye on a page: wherever it was last touched, for a moment. */
@Stable
internal class Gaze {
    internal var touchedAt by mutableStateOf<Offset?>(null)
}

/** Lets him see where this page is touched, without taking any touch away from what is on it. */
internal fun Modifier.watchedBy(gaze: Gaze): Modifier = pointerInput(gaze) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            gaze.touchedAt = event.changes.first().position
        }
    }
}

/**
 * Has him look over the top edge of whatever this is on, with the middle of his face [across] of its width from
 * the left and his eyes [shown] of his units above the edge. One of those is [unit] pixels. He holds on to the
 * edge with both hands, follows with his eyes what is touched on the page and slips from one [mood] into the
 * next.
 */
@Composable
internal fun Modifier.lookedOver(mood: Mood, gaze: Gaze, across: Float, shown: Float, unit: Float): Modifier {
    var eyes by remember { mutableStateOf(Offset.Zero) }
    val current by rememberMood(mood)
    val lids by rememberBlinks()
    val look by animateOffsetAsState(gaze.touchedAt?.let { towards(it, eyes, far = 210f * unit) } ?: mood.look, tween(200), label = "look")
    LaunchedEffect(gaze.touchedAt) {
        if (gaze.touchedAt == null) return@LaunchedEffect
        delay(LOOKS_AWAY_AFTER_MILLIS)
        gaze.touchedAt = null
    }
    return this
        .onGloballyPositioned { eyes = it.positionInRoot() + Offset(it.size.width * across, -shown * unit) }
        .drawWithContent {
            drawContent()
            wizard(
                at = Offset(size.width * across, -shown * unit),
                unit = unit,
                mood = current.copy(look = look).blinking(lids),
                turn = -2f,
                ledge = 0f,
            )
        }
}

/** [target] as a mood that gets there gradually from the one before it. */
@Composable
private fun rememberMood(target: Mood): State<Mood> {
    var before by remember { mutableStateOf(target) }
    var after by remember { mutableStateOf(target) }
    val f = remember { Animatable(1f) }
    LaunchedEffect(target) {
        if (target == after) return@LaunchedEffect
        before = before.towards(after, f.value)
        after = target
        f.snapTo(0f)
        f.animateTo(1f, tween(260))
    }
    return remember { derivedStateOf { before.towards(after, f.value) } }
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
