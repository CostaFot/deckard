package com.costafotiadis.deckard.looks

/** A permission he needs, in the words of the current setup screen. */
data class Need(val title: String, val why: String)

/** One row of a choice on the settings screen. */
data class Choice(val title: String, val note: String)

/**
 * What the setup and settings screens show, the same for every look so that only the look differs. The
 * words are the ones in the app today.
 */
data class AppScreensModel(
    val canRead: Boolean = true,
    val canDraw: Boolean = true,
    val running: Boolean = false,
) {
    val reading = Need("Screen reading", "Lets him read the text of the post in the middle of your screen.")
    val drawing = Need("Drawing over apps", "Lets him answer over whatever you are reading.")

    val how = "Double tap the left-edge tab, and he judges the post in the middle of the screen."

    val finding = listOf(
        Choice("Rules only", "Nothing from Reddit, LinkedIn or Gmail is sent to Claude."),
        Choice("Rules, then Claude", "Claude tidies up what the rules found."),
    )
    val found = 1

    val limits = listOf(
        Choice("1,000 words", "At most \$0.50 a check"),
        Choice("5,000 words", "At most \$2.50 a check"),
        Choice("10,000 words", "At most \$5 a check"),
        Choice("No limit", "However long it is"),
    )
    val limit = 1
}
