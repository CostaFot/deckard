package com.costafotiadis.deckard.slop

import com.costafotiadis.deckard.R
import com.costafotiadis.textresource.TextResource

/**
 * The most of one text that is sent to the detector, which charges by the word. Of a longer one only
 * the start is judged, and the report card says so.
 *
 * It is there for the really big texts and not to save on the everyday ones, so [Default] sits well
 * above a long blog post.
 *
 * [words] is null when there is no limit. [key] is what gets persisted and what `scripts/deckard limit`
 * takes, so it outlives any renaming of the constant.
 */
enum class CheckLimit(val key: String, val words: Int?) {
    OneThousand("1000", 1_000),
    FiveThousand("5000", 5_000),
    TenThousand("10000", 10_000),
    Unlimited("none", null),
    ;

    val label: TextResource
        get() = when (words) {
            null -> TextResource.simple(R.string.settings_limit_none)
            else -> TextResource.simple(R.string.settings_limit_words, words)
        }

    /** What one check can cost at most. */
    val detail: TextResource
        get() = when (words) {
            null -> TextResource.simple(R.string.settings_limit_none_detail)
            else -> TextResource.simple(R.string.settings_limit_words_detail, words * DOLLARS_PER_WORD)
        }

    companion object {
        /** What a fresh install gets. */
        val Default: CheckLimit = FiveThousand

        /** Pangram's price: 5 cents for every 100 words. */
        private const val DOLLARS_PER_WORD = 0.0005

        /** The stored [key] back into a limit, falling back to [Default] on anything unrecognised. */
        fun fromKey(key: String?): CheckLimit = entries.firstOrNull { it.key == key } ?: Default
    }
}
