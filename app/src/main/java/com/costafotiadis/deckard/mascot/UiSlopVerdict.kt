package com.costafotiadis.deckard.mascot

import com.costafotiadis.deckard.slop.PartOf
import com.costafotiadis.deckard.slop.SlopLabel

/**
 * UI-layer representation of a slop verdict, which Deckard marks up a post with and talks about.
 *
 * [cutFrom] is how many words the whole text had, when it was over the limit and only its start was
 * judged ([com.costafotiadis.deckard.slop.CheckLimit]). [partOf] when there was
 * more to begin with, and only a part of it was read. The [parts] make up all of what was judged.
 */
data class UiSlopVerdict(
    val label: SlopLabel,
    val summary: String,
    val predictionShort: String,
    val headline: String,
    val prediction: String,
    val fractionAi: Double,
    val fractionAiAssisted: Double,
    val fractionHuman: Double,
    val numAiSegments: Int,
    val numAiAssistedSegments: Int,
    val numHumanSegments: Int,
    val dashboardLink: String?,
    val version: String,
    val wordCount: Int,
    val cutFrom: Int?,
    val analyzedText: String,
    val confidence: String,
    val parts: List<TextPart> = emptyList(),
    val partOf: PartOf? = null,
)

/** A stretch of a judged text that was written one way. */
data class TextPart(val label: SlopLabel, val text: String)
