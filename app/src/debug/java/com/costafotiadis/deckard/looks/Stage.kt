package com.costafotiadis.deckard.looks

import android.graphics.BlurMaskFilter
import android.graphics.Paint
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

/** The size of the window the edge tab lives in, which is also its whole tap target. */
val TAB_WIDTH = 40.dp

/** See [TAB_WIDTH]. */
val TAB_HEIGHT = 148.dp

/**
 * How long finding the post takes on Costa's phone: the text of the screen, then Claude (COS-451).
 */
const val FOUND_AT = 1_400f

/** When the verdict is there on the same phone, for a post of about 160 words. */
const val JUDGED_AT = 3_800f

/**
 * Where a post sits on the screen, in pixels: the whole of it, its author's name, its text, and each of
 * its [FakePost.passages]. The app knows the first three today; the passages need the position of every
 * character, which Android gives for most text but not for text that comes from a description.
 */
data class PostBounds(val whole: Rect, val name: Rect, val text: Rect, val passages: List<Rect> = emptyList()) {
    companion object {
        val None = PostBounds(Rect.Zero, Rect.Zero, Rect.Zero)
    }
}

/** A rectangle of the overlay that takes taps; everything around it belongs to the app beneath. */
data class Hit(val rect: Rect, val onTap: () -> Unit)

/**
 * One run of Deckard, from the double tap to the verdict, as a clock and the moments things happen on
 * it. Looks draw themselves from the times since each moment, so the real app could drive them with
 * real events and a recording can drive them a frame at a time.
 */
@Stable
class Stage {
    var look by mutableStateOf(Look.entries.first())
    var post by mutableStateOf(FakePosts.machine)
    var bounds by mutableStateOf(PostBounds.None)

    /** Whether the app in front is dark, which is not the same question as whether the phone is. */
    var appDark by mutableStateOf(false)

    var running by mutableStateOf(false)

    /** Milliseconds since the double tap. */
    var now by mutableFloatStateOf(0f)

    /** When the details were asked for, or never. */
    var openedAt by mutableFloatStateOf(NEVER)

    /** When he was sent away, or never. */
    var closedAt by mutableFloatStateOf(NEVER)

    val sinceFound: Float get() = now - FOUND_AT
    val sinceJudged: Float get() = now - JUDGED_AT
    val sinceOpened: Float get() = now - openedAt
    val sinceClosed: Float get() = now - closedAt

    val hits = mutableStateMapOf<String, Hit>()

    /** Open the details, or close them again. */
    fun toggleDetails() {
        openedAt = if (openedAt == NEVER) now else NEVER
    }

    /** Send him away. */
    fun close() {
        if (closedAt == NEVER) closedAt = now
    }

    companion object {
        const val NEVER = Float.MAX_VALUE

        /** The one run there is. The feed and the overlay live in the same process, so both see it. */
        val current = Stage()
    }
}

/** Marks this element as something to tap while the rest of the overlay lets touches through. */
@Composable
fun Modifier.hit(stage: Stage, key: String, onTap: () -> Unit): Modifier {
    DisposableEffect(key) { onDispose { stage.hits.remove(key) } }
    return onGloballyPositioned { stage.hits[key] = Hit(it.boundsInRoot(), onTap) }
}

/** How far through a move that starts at [from] and lasts [length] the time [t] is, from 0 to 1. */
fun ramp(t: Float, from: Float, length: Float, easing: Easing = FastOutSlowInEasing): Float =
    easing.transform(((t - from) / length).coerceIn(0f, 1f))

/** A spring let go at [from]: 0 before it, past 1 at the overshoot, 1 once it has settled. */
fun springy(t: Float, from: Float, stiffness: Float = 18f, damping: Float = 7f): Float {
    val s = (t - from) / 1_000f
    if (s <= 0f) return 0f
    return 1f - exp(-damping * s) * (cos(stiffness * s) + damping / stiffness * sin(stiffness * s))
}

/** The straight line between [a] and [b]. */
fun mix(a: Float, b: Float, f: Float): Float = a + (b - a) * f

/** A soft shadow under [shape], which a window of its own size would cut off. [blur] and [down] are dp. */
fun DrawScope.shade(shape: Path, blur: Float, down: Float, alpha: Int, side: Float = 0f) = drawIntoCanvas { canvas ->
    canvas.nativeCanvas.save()
    canvas.nativeCanvas.translate(side * density, down * density)
    canvas.nativeCanvas.drawPath(
        shape.asAndroidPath(),
        Paint().apply {
            isAntiAlias = true
            color = android.graphics.Color.argb(alpha, 0, 0, 0)
            maskFilter = BlurMaskFilter(blur * density, BlurMaskFilter.Blur.NORMAL)
        },
    )
    canvas.nativeCanvas.restore()
}
