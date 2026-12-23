package com.costafotiadis.deckard.mascot

import android.graphics.BlurMaskFilter
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp

/**
 * What he says goes in here: a bubble with a white edge like the one he was cut out with, and a tail on its
 * left that points at him. [tail] is how far down the tail comes out, in pixels from the top; left out, it is
 * near the bottom. There is room around the bubble for its shadow, which the edge of a window would cut off.
 */
@Composable
internal fun SpeechBubble(modifier: Modifier = Modifier, tail: () -> Float = { Float.MAX_VALUE }, content: @Composable BoxScope.() -> Unit) {
    val paper = MaterialTheme.colorScheme.surfaceContainerLow
    Box(
        modifier = modifier
            .padding(SHADOW_ROOM)
            .drawBehind { bubble(paper, tail() - SHADOW_ROOM.toPx()) }
            .absolutePadding(left = TAIL),
        content = content,
    )
}

private fun DrawScope.bubble(paper: Color, tail: Float) {
    val u = density
    val left = TAIL.toPx()
    val round = (22f * u).coerceAtMost(size.height / 2f)
    val box = Path().apply { addRoundRect(RoundRect(Rect(left, 0f, size.width, size.height), CornerRadius(round))) }
    val highest = (round * 0.6f + 13f * u).coerceAtMost(size.height / 2f)
    val foot = tail.coerceIn(highest, (size.height - round * 0.6f - 8f * u).coerceAtLeast(highest))
    val pointer = Path().apply {
        moveTo(left + 2f * u, foot - 13f * u)
        quadraticTo(left - 2f * u, foot - 2f * u, 0.8f * u, foot + 6f * u)
        quadraticTo(left * 0.6f, foot + 9f * u, left + 6f * u, foot + 7f * u)
        close()
    }
    val whole = Path().apply { op(box, pointer, PathOperation.Union) }
    drawIntoCanvas { canvas ->
        canvas.nativeCanvas.save()
        canvas.nativeCanvas.translate(0f, 4f * u)
        canvas.nativeCanvas.drawPath(
            whole.asAndroidPath(),
            android.graphics.Paint().apply {
                isAntiAlias = true
                color = android.graphics.Color.argb(70, 0, 0, 0)
                maskFilter = BlurMaskFilter(11f * u, BlurMaskFilter.Blur.NORMAL)
            },
        )
        canvas.nativeCanvas.restore()
    }
    drawPath(whole, Color.White, style = Stroke(5f * u, join = StrokeJoin.Round))
    drawPath(whole, paper)
}

/** The room around the bubble, which is also how far its edges are from those of its window. */
internal val SHADOW_ROOM = 18.dp

/** How far the tail sticks out. */
internal val TAIL = 13.dp
