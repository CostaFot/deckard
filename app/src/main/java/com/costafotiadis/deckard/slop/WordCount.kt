package com.costafotiadis.deckard.slop

/**
 * Fewest words worth sending to the detector. Short snippets (UI labels, nav chrome, a one-line
 * caption) can't be judged reliably and waste a Pangram round-trip, so the overlay skips detection
 * below this.
 */
const val MIN_WORDS_TO_DETECT = 50

private val WORD = Regex("\\S+")

/** Counts whitespace-separated words in [text] (0 for blank). */
fun wordCount(text: String): Int = WORD.findAll(text).count()

/** [text] up to the end of word number [count], or all of it when it is shorter than that. */
fun firstWords(text: String, count: Int): String {
    val last = WORD.findAll(text).elementAtOrNull(count - 1) ?: return text
    return text.substring(0, last.range.last + 1)
}
