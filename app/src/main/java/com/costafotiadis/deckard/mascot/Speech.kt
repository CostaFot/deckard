package com.costafotiadis.deckard.mascot

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * What he says, in a bubble that pops up out of his mouth at [mouth] and goes on pointing at it wherever on the
 * [page] the bubble had to go to fit. When it is no longer [isOpen] it closes, and [onClosed] is called.
 */
@Composable
internal fun Speech(
    visit: Visit,
    isOpen: Boolean,
    mouth: Offset,
    page: Rect,
    actions: SpeechActions,
    onClosed: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    var top by remember { mutableFloatStateOf(0f) }
    val grown = remember { Animatable(0.4f) }
    val widest = with(density) {
        ((page.right - mouth.x).toDp() - TAIL - FROM_THE_EDGE).coerceAtMost(WIDEST * fontScale.coerceIn(1f, 1.3f)).coerceAtLeast(NARROWEST)
    }
    LaunchedEffect(isOpen) {
        if (isOpen) {
            grown.animateTo(1f, spring(dampingRatio = 0.68f, stiffness = 420f))
        } else {
            grown.animateTo(0f, tween(durationMillis = 110))
            onClosed()
        }
    }
    val size = if (LocalInspectionMode.current) 1f else null
    SpeechBubble(
        tail = { mouth.y - top },
        modifier = modifier
            .upToTheEdge(page.right - mouth.x)
            .onGloballyPositioned { top = it.positionOnScreen().y }
            .graphicsLayer {
                val f = size ?: grown.value
                scaleX = 0.6f + 0.4f * f
                scaleY = scaleX
                alpha = (f * 2.5f - 0.2f).coerceIn(0f, 1f)
                transformOrigin = TransformOrigin(0f, ((mouth.y - top) / this.size.height).coerceIn(0f, 1f))
            },
    ) {
        WhatHeSays(visit, actions, Modifier.widthIn(max = widest))
    }
}

/** Leaves out what of the shadow would lie past the edge of the page, which is this far [fromTheMouth]. */
private fun Modifier.upToTheEdge(fromTheMouth: Float): Modifier = layout { measurable, constraints ->
    val bubble = measurable.measure(constraints)
    val width = minOf(bubble.width, (fromTheMouth + SHADOW_ROOM.toPx()).roundToInt().coerceAtLeast(0))
    layout(width, bubble.height) { bubble.place(0, 0) }
}

private val WIDEST = 246.dp
private val NARROWEST = 160.dp

/** How near the bubble comes to the edge of the page. */
private val FROM_THE_EDGE = 8.dp
