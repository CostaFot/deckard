package com.costafotiadis.deckard.mascot

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.costafotiadis.deckard.R
import com.costafotiadis.deckard.pencil.Grain
import com.costafotiadis.deckard.pencil.Held
import com.costafotiadis.deckard.pencil.PencilRed
import com.costafotiadis.deckard.pencil.WRITING_DEGREES
import com.costafotiadis.deckard.pencil.pencil
import com.costafotiadis.deckard.pencil.rememberPencilStamp
import com.costafotiadis.deckard.pencil.smooth
import kotlinx.coroutines.delay

/**
 * What lies over the [page] while somebody shows him which text they mean: it is a little darker, and their finger has
 * his pencil. Without a line for a moment it says what to do. [onEnd] is called when the finger is lifted, and
 * [onGone] when nothing is left to see after it [isOver].
 */
@Composable
internal fun CirclePage(line: DrawnLine, page: Rect, barAtTop: Float, isOver: Boolean, onEnd: () -> Unit, onGone: () -> Unit) {
    val isStill = LocalInspectionMode.current
    val shown = remember { Animatable(if (isStill) 1f else 0f) }
    LaunchedEffect(isOver) {
        if (isStill) return@LaunchedEffect
        shown.animateTo(if (isOver) 0f else 1f, tween(if (isOver) GOES_IN else COMES_IN))
        if (isOver) onGone()
    }
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = shown.value }
            .background(Color.Black.copy(alpha = DARKER))
            .pointerInput(line, page) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    line.begin(page.topLeft + down.position, isFromHat = false)
                    val isDrawn = drag(down.id) { change ->
                        change.historical.forEach { line.goOnTo(page.topLeft + it.position) }
                        line.goOnTo(page.topLeft + change.position)
                        change.consume()
                    }
                    if (isDrawn) onEnd() else line.startOver()
                }
            },
    ) {
        Line(line, page)
        Hint(line, Modifier.align(Alignment.TopCenter).absolutePadding(top = with(LocalDensity.current) { barAtTop.toDp() }))
        Pencil(line, page)
    }
}

@Composable
private fun Line(line: DrawnLine, page: Rect) {
    val grain = remember { Grain() }
    Canvas(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
        onScreen(page) { drawPath(smooth(line.points.ifEmpty { return@onScreen }), PencilRed, style = Stroke(LINE.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)) }
        grain.bite(this)
    }
}

@Composable
private fun Pencil(line: DrawnLine, page: Rect) {
    val stamp = rememberPencilStamp()
    Canvas(Modifier.fillMaxSize()) {
        val tip = line.points.lastOrNull()?.takeIf { line.isHeld } ?: return@Canvas
        onScreen(page) { pencil(Held(tip, WRITING_DEGREES, lift = 0f), stamp) }
    }
}

private fun DrawScope.onScreen(page: Rect, draw: DrawScope.() -> Unit) = translate(-page.left, -page.top, draw)

/** What to do, for somebody who has not done anything for a moment. */
@Composable
private fun Hint(line: DrawnLine, modifier: Modifier) {
    val hasBegun by remember(line) { derivedStateOf { line.hasBegun } }
    var isWaiting by remember { mutableStateOf(false) }
    LaunchedEffect(hasBegun) {
        isWaiting = false
        if (!hasBegun) delay(HINT_AFTER)
        isWaiting = !hasBegun
    }
    AnimatedVisibility(isWaiting || LocalInspectionMode.current && !hasBegun, modifier, enter = fadeIn(), exit = fadeOut()) {
        Text(
            text = stringResource(R.string.circle_hint),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .padding(horizontal = 24.dp, vertical = 12.dp)
                .widthIn(max = 320.dp)
                .border(2.5.dp, Color.White, HintShape)
                .background(MaterialTheme.colorScheme.surfaceContainerLow, HintShape)
                .padding(horizontal = 18.dp, vertical = 13.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}

private val HintShape = RoundedCornerShape(22.dp)
private val LINE = 4.8.dp
private const val DARKER = 0.32f
private const val HINT_AFTER = 500L
private const val COMES_IN = 140
private const val GOES_IN = 420
