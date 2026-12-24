package com.costafotiadis.deckard.accessibility

import kotlinx.serialization.Serializable

/** A point on the screen, in pixels. */
@Serializable
data class ScreenPoint(val x: Int, val y: Int)

/** A box on the screen, in pixels. */
data class ScreenBox(val left: Int, val top: Int, val right: Int, val bottom: Int) {

    val width: Int get() = right - left
    val height: Int get() = bottom - top

    /** The smallest box with both of these in it. */
    fun and(other: ScreenBox): ScreenBox =
        ScreenBox(minOf(left, other.left), minOf(top, other.top), maxOf(right, other.right), maxOf(bottom, other.bottom))

    /** Whether these two have anything in common. */
    fun meets(other: ScreenBox): Boolean = left < other.right && other.left < right && top < other.bottom && other.top < bottom

    /**
     * Without what is behind [cover], when that lies over one end of this or leaves next to nothing of it there, or null
     * when there is nothing left of it.
     */
    fun notBehind(cover: ScreenBox): ScreenBox? {
        val isOverTop = cover.top <= top + height / 10
        val isOverBottom = cover.bottom >= bottom - height / 10
        return when {
            !meets(cover) -> this
            isOverTop && isOverBottom -> null
            isOverBottom -> copy(bottom = cover.top)
            isOverTop -> copy(top = cover.bottom)
            else -> this
        }
    }

    /** Whether the middle of [other] is in here. */
    fun hasMiddleOf(other: ScreenBox): Boolean = (other.left + other.right) / 2 in left..right && (other.top + other.bottom) / 2 in top..bottom
}

/**
 * Where on the screen a text is, as much of it as can be seen. [text] is the box it is in itself, and [whole] that
 * of the list entry it is part of, with its author and its buttons, or the same box when it is not in a list. The
 * rest of the text can be out of sight: then it [startsAbove] or [goesOnBelow]. An entry that [isCard] is read
 * out in one go, and then nobody knows where in it the text is.
 */
data class TextPlace(
    val text: ScreenBox,
    val whole: ScreenBox = text,
    val startsAbove: Boolean = false,
    val goesOnBelow: Boolean = false,
    val isCard: Boolean = false,
) {
    /** Where this text and the one that comes [next] are, taken as one. */
    fun and(next: TextPlace): TextPlace =
        TextPlace(text.and(next.text), whole.and(next.whole), startsAbove, next.goesOnBelow, isCard && next.isCard)

    /** What is left to see of it with this [cover] over one end of it, or null when that is nothing. */
    fun notBehind(cover: ScreenBox): TextPlace? = text.notBehind(cover)?.let { left ->
        copy(text = left, whole = whole.notBehind(cover) ?: left, startsAbove = startsAbove || left.top > text.top, goesOnBelow = goesOnBelow || left.bottom < text.bottom)
    }
}

/** Where all of these texts are, which come in the order they are read in, or null when nobody knows of any of them. */
internal fun List<TextPlace?>.together(): TextPlace? = filterNotNull().reduceOrNull(TextPlace::and)
