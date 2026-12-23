package com.costafotiadis.deckard.slop

import com.costafotiadis.deckard.R
import com.costafotiadis.textresource.TextResource

/**
 * How Deckard finds the text to judge in an app he has rules for
 * ([com.costafotiadis.deckard.accessibility.RulesPost]). Without rules there is only Claude, so any
 * other app reads the same whichever is chosen.
 *
 * [key] is what gets persisted and what `scripts/deckard mode` takes, so it outlives any renaming of
 * the constant.
 */
enum class FindMode(val key: String, val label: TextResource, val detail: TextResource) {

    /** What the rules find is what gets judged: no wait, and nothing from those apps goes to Claude. */
    Rules(
        "rules",
        TextResource.simple(R.string.settings_find_rules),
        TextResource.simple(R.string.settings_find_rules_detail),
    ),

    /** Claude goes over the post the rules found and takes out what they left in. */
    RulesAndClaude(
        "rules_and_claude",
        TextResource.simple(R.string.settings_find_rules_and_claude),
        TextResource.simple(R.string.settings_find_rules_and_claude_detail),
    ),
    ;

    companion object {
        /** What a fresh install gets. */
        val Default: FindMode = RulesAndClaude

        /** The stored [key] back into a mode, falling back to [Default] on anything unrecognised. */
        fun fromKey(key: String?): FindMode = entries.firstOrNull { it.key == key } ?: Default
    }
}
