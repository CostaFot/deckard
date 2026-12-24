package com.costafotiadis.deckard.mascot

import androidx.compose.ui.geometry.Rect
import com.costafotiadis.deckard.accessibility.ScreenBox
import com.costafotiadis.deckard.accessibility.TextPlace
import com.costafotiadis.deckard.pencil.PostOnScreen

/**
 * What there is to write on of the text at this place, on [page], or null when none of that can be seen. [u] is how
 * many pixels a dp is.
 *
 * Of a card that is read out in one go nobody can say where in it the text is, but it has its author at the top
 * and its buttons at the bottom. When there is hardly a line of the text in sight, the rest of the entry it is
 * in will do.
 */
internal fun TextPlace.on(page: Rect, u: Float): PostOnScreen? {
    val whole = whole.toRect().intersect(page).takeIf { it.width > LEAST * u && it.height > LEAST * u } ?: return null
    val inCard = Rect(whole.left + 16f * u, whole.top + 44f * u, whole.right - 16f * u, whole.bottom - 44f * u)
    val text = if (isCard) inCard else text.toRect().intersect(page)
    return PostOnScreen(whole, text.takeIf { it.width > LEAST * u && it.height > LEAST * u } ?: whole, startsAbove, goesOnBelow)
}

internal fun ScreenBox.toRect() = Rect(left.toFloat(), top.toFloat(), right.toFloat(), bottom.toFloat())

/** Less than this in dp is nothing to write on. */
private const val LEAST = 16f
