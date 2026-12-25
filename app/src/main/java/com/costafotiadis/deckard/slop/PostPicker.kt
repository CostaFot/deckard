package com.costafotiadis.deckard.slop

import com.costafotiadis.common.result.Result
import com.costafotiadis.deckard.accessibility.ScreenText
import com.costafotiadis.deckard.accessibility.ScreenTextItem
import com.costafotiadis.deckard.accessibility.TextPlace
import com.costafotiadis.deckard.accessibility.together

/**
 * What a [PostPicker] makes of a screen: the [pieces] of the text in the middle, and whether that is the
 * only text there ([isAlone]). No pieces means that it could not name any, which happens with a long
 * article as well, when there is a table, some code or a run of links in the middle. [notice] is what the
 * screen says about cookies, a subscription or a donation, which is never part of the text.
 */
data class PickedText(val pieces: List<ScreenTextItem>, val isAlone: Boolean, val notice: List<ScreenTextItem> = emptyList()) {

    /** What there is of it on the screen. */
    val text: String get() = pieces.joinToString("\n\n") { it.text }

    /** Where that is, if there are any pieces. */
    val place: TextPlace? get() = pieces.map { it.place }.together()
}

/** Tells the text someone is looking at from everything else on their screen. */
interface PostPicker {

    /** Who it asks. */
    val finder: Finder

    /** Whether it can be asked at all, which mostly takes a key. */
    val isReady: Boolean

    /**
     * The text in the middle of [screen], untouched, or null when there is a notice in front of it. On one that
     * [isHard] to make out it is worth the wait to have whoever is asked think about it first.
     */
    suspend fun pick(screen: ScreenText, isHard: Boolean = false): Result<Throwable, PickedText?>

    /** Which of the [pieces] of a post are not its text, by index: a name, a button, how to unsubscribe from an email. */
    suspend fun findExtras(pieces: List<String>): Result<Throwable, Set<Int>>
}
