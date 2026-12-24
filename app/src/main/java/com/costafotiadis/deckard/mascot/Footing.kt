package com.costafotiadis.deckard.mascot

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.costafotiadis.deckard.pencil.PostOnScreen

/**
 * Where he is while he reads a post: behind the edge [ledge] pixels down the screen, with the middle of his
 * face at [x]. One unit of his drawing is [unit] pixels. His eyes are [READING] units above the edge while he
 * reads and [standing] of them once he has something to say.
 */
@Immutable
internal data class Footing(val x: Float, val ledge: Float, val unit: Float, val standing: Float) {

    /** Everything he can cover from here. */
    val reach: Rect
        get() = Rect(
            left = x - (HALF_WIDTH + 26f) * unit,
            top = ledge - (standing + HAT_TOP + 24f) * unit,
            right = x + (HALF_WIDTH + 26f) * unit,
            bottom = ledge + 30f * unit,
        )

    /** Where he can be tapped. */
    val body: Rect
        get() = Rect(x - HALF_WIDTH * unit, ledge - (standing + HAT_TOP * 0.8f) * unit, x + HALF_WIDTH * unit, ledge)

    /** Where the pencil comes out from under his hand. */
    val hand: Offset get() = Offset(x + 35f * unit, ledge)

    /** Where the tail of what he says points. */
    val mouth: Offset get() = Offset(x + (HALF_WIDTH + 14f) * unit, ledge - 32f * unit)

    companion object {
        /** How far his eyes come over the edge while he reads. */
        const val READING = 21f

        /** One unit of his drawing, in dp. */
        const val UNIT = 0.68f
    }
}

/**
 * Where to stand for [post] on [page], which is as much of the screen as there is to draw on. [u] is how many
 * pixels a dp is.
 *
 * He reads over the top edge of the post, so that the post stays readable, and makes himself a bit smaller
 * when that is near the top of the screen. When there is no room at all up there, which is what a long text
 * looks like when it is scrolled, he comes up from its bottom edge instead, or from that of the screen. He keeps
 * to the left of the post, because what he says needs the room on his other side.
 */
internal fun footing(post: PostOnScreen, page: Rect, u: Float): Footing {
    val full = Footing.UNIT * u
    val x = minOf(maxOf(post.whole.left + 54f * u, page.left + 78f * u), maxOf(page.right - 60f * u, page.left + 60f * u))
    val room = post.whole.top - page.top
    val unit = (room / (HAT_TOP + Footing.READING)).coerceAtMost(full)
    return if (unit >= full * SMALLEST) {
        Footing(x, post.whole.top, unit, standing = (room / unit - HAT_TOP).coerceIn(Footing.READING, STANDING))
    } else {
        Footing(x, minOf(post.whole.bottom, page.bottom), full, STANDING)
    }
}

/** Where what he says goes: the tail of the bubble is at [mouth], and its own edges are at [left] and [bottom]. */
@Immutable
internal data class SpeechPlace(val mouth: Offset, val left: Float, val bottom: Float)

/**
 * Where he says something on [page] at this point of the [visit]: beside him, with the room that the bubble's
 * shadow takes counted in. [u] is how many pixels a dp is.
 */
internal fun speechPlace(visit: Visit, page: Rect, u: Float): SpeechPlace {
    val footing = visit.post?.takeIf { visit.isAtPost }?.let { footing(it, page, u) }
    val mouth = footing?.mouth ?: edgeMouth(page.center.y, u)
    val bottom = if (footing == null) mouth.y + 34f * u else footing.ledge - 14f * u
    return SpeechPlace(mouth, left = mouth.x - SHADOW_ROOM.value * u, bottom = bottom + SHADOW_ROOM.value * u)
}

/** How far his eyes come over the edge when he stands up. */
private const val STANDING = 66f

/** He is not drawn smaller than this share of his usual size. */
private const val SMALLEST = 0.7f
