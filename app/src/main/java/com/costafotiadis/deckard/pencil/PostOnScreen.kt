package com.costafotiadis.deckard.pencil

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Rect
import com.costafotiadis.deckard.slop.SlopLabel

/**
 * As much of a post as can be seen, in pixels on the screen: the [whole] of it, with its author and its
 * buttons, and the [text] that was read in it. The text may be longer than what the screen shows of it: then
 * it [startsAbove] or [goesOnBelow].
 */
@Immutable
internal data class PostOnScreen(
    val whole: Rect,
    val text: Rect,
    val startsAbove: Boolean = false,
    val goesOnBelow: Boolean = false,
)

/** A stretch of the text that was written one way, and the [area] of the screen it is on. */
@Immutable
internal data class MarkedPart(val label: SlopLabel, val area: Rect)

/**
 * These parts, in the order they are read, with neighbours of one kind made into one, so that a mark is only
 * begun where something changes, and without those there is less than [least] pixels of to see.
 */
internal fun List<MarkedPart>.joined(least: Float): List<MarkedPart> = fold(emptyList<MarkedPart>()) { parts, part ->
    val last = parts.lastOrNull()
    if (last?.label == part.label) parts.dropLast(1) + last.copy(area = last.area.and(part.area)) else parts + part
}.filter { it.area.height >= least }

/** The smallest area with both of these in it. */
internal fun Rect.and(other: Rect): Rect =
    Rect(minOf(left, other.left), minOf(top, other.top), maxOf(right, other.right), maxOf(bottom, other.bottom))
