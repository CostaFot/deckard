package com.costafotiadis.deckard.slop

/** Outcome of reading the on-screen text: the captured text, or why it couldn't be read. */
sealed interface ScreenReadResult {
    /** The text of the post, or of what is said in a video, and what it is [only a part of][partOf] if there is more. */
    data class Text(val value: String, val partOf: PartOf? = null) : ScreenReadResult
    data class Unavailable(val reason: ScreenReadFailure) : ScreenReadResult
}
