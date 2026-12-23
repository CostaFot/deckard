package com.costafotiadis.deckard.slop

import com.costafotiadis.common.result.Result
import com.costafotiadis.deckard.accessibility.ScreenText

/** Tells the text someone is looking at from everything else on their screen. */
interface PostPicker {

    /** Whether it can be asked at all, which takes a key. */
    val isReady: Boolean

    /** The text in the middle of [screen], untouched, or null when there is nothing to read on it. */
    suspend fun pick(screen: ScreenText): Result<Throwable, String?>

    /** What is left of a post once everything but its text is gone from its [pieces], or null when nothing is. */
    suspend fun cleanUp(pieces: List<String>): Result<Throwable, String?>
}
