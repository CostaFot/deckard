package com.costafotiadis.deckard.slop

import com.costafotiadis.deckard.keys.AiProvider

/** Whoever finds the post on a screen where the rules can't. The [label] is what to call them. */
sealed interface Finder {
    val label: String

    data object Claude : Finder {
        override val label = AiProvider.Claude.label
    }

    /** The one somebody set up instead ([com.costafotiadis.deckard.keys.OtherAi]), and the [model] that is asked there. */
    data class Other(override val label: String, val model: String) : Finder
}

/** [all] the finders there are to pick from, and the one that is [inForce]. */
data class Finders(val all: List<Finder>, val inForce: Finder)
