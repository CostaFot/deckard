package com.costafotiadis.deckard.slop

/** Domain form of one analysed segment ("window") of the judged text. They follow each other and make up all of it. */
data class DomainSlopWindow(
    val text: String,
    val label: SlopLabel,
    val aiAssistanceScore: Double,
    val confidence: String,
    val startIndex: Int,
    val endIndex: Int,
    val wordCount: Int,
    val tokenLength: Int,
)
