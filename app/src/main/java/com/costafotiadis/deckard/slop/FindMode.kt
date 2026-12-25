package com.costafotiadis.deckard.slop

import com.costafotiadis.deckard.R
import com.costafotiadis.textresource.TextResource

/**
 * How Deckard finds the text to judge in an app he has rules for
 * ([com.costafotiadis.deckard.accessibility.RulesPost]). Without rules there is only the [Finder], so any
 * other app reads the same whichever is chosen.
 *
 * [key] is what gets persisted, so it outlives any renaming of the constant. That goes for the second one, which
 * is from when Claude was the only finder.
 */
enum class FindMode(val key: String) {

    /** What the rules find is what gets judged: no wait, and nothing from those apps goes to the [Finder]. */
    Rules("rules"),

    /** The [Finder] goes over the post the rules found and takes out what they left in. */
    RulesAndFinder("rules_and_claude"),

    /** The [Finder] gets the whole screen, the way it does in an app without rules, and the time to think about it. */
    FinderOnly("finder_only"),
    ;

    /** What to call this with [finder] in force. */
    fun label(finder: Finder): TextResource = when (this) {
        Rules -> TextResource.simple(R.string.settings_find_rules)
        RulesAndFinder -> TextResource.simple(R.string.settings_find_rules_and_finder, finder.label)
        FinderOnly -> TextResource.simple(R.string.settings_find_finder, finder.label)
    }

    /** What it means. How long Claude takes is known, and how long another AI does is not. */
    fun detail(finder: Finder): TextResource = when (this) {
        Rules -> TextResource.simple(R.string.settings_find_rules_detail, finder.label)
        RulesAndFinder -> TextResource.simple(
            when (finder) {
                Finder.Claude -> R.string.settings_find_rules_and_finder_detail
                is Finder.Other -> R.string.settings_find_rules_and_finder_detail_other
            },
            finder.label,
        )
        FinderOnly -> TextResource.simple(
            when (finder) {
                Finder.Claude -> R.string.settings_find_finder_detail
                is Finder.Other -> R.string.settings_find_finder_detail_other
            },
            finder.label,
        )
    }

    companion object {
        /** What a fresh install gets. */
        val Default: FindMode = RulesAndFinder

        /** The stored [key] back into a mode, falling back to [Default] on anything unrecognised. */
        fun fromKey(key: String?): FindMode = entries.firstOrNull { it.key == key } ?: Default
    }
}
