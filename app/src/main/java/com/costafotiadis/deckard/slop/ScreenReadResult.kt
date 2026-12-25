package com.costafotiadis.deckard.slop

/** Outcome of reading the on-screen text: the captured text, or why it couldn't be read. */
sealed interface ScreenReadResult {
    /** The text of the post. [isPart] when that goes on past the screen and nobody could get at the rest of it. */
    data class Text(val value: String, val isPart: Boolean = false) : ScreenReadResult
    data class Unavailable(val reason: ScreenReadFailure) : ScreenReadResult
}
