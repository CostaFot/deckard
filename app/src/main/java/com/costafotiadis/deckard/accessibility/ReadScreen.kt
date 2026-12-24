package com.costafotiadis.deckard.accessibility

/** A line of text as it is drawn on the screen, and where that is. A line with a link in it can come in a few of these. */
data class TextLine(val text: String, val box: ScreenBox)

/** A screen that was read, to ask more about for as long as it is still there. */
interface ReadScreen {

    /** The lines of text that are drawn in this [area] now, as far as the app says which letter is where. */
    suspend fun linesIn(area: ScreenBox): List<TextLine>

    /**
     * Waits until something on the screen is no longer where it was when that was read, or lies behind something
     * else. What counts is the text in the [area], or in the middle of the screen while nobody can name one.
     */
    suspend fun awaitMoved(area: () -> ScreenBox?)
}

/**
 * This [text] in lines, by the box each of its letters is in, which is null for one that cannot be seen.
 *
 * Chrome only looks up its letters for a screen reader, and tells anybody else that each of them is in the box of
 * the whole paragraph. A paragraph fills its box evenly, so there a line is where it would be then.
 */
internal fun linesOf(text: String, letters: List<ScreenBox?>): List<TextLine> {
    val seen = letters.map { box -> box?.takeIf { it.width > 0 && it.height > 0 } }
    val boxes = seen.filterNotNull()
    if (boxes.size > SHORT_LINE && boxes.all { it == boxes.first() }) return linesFilling(boxes.first(), text)

    val lines = mutableListOf<TextLine>()
    var start = 0
    for ((i, box) in seen.withIndex()) {
        if (box == null) continue
        val line = lines.lastOrNull()?.takeIf { (box.top + box.bottom) / 2 in it.box.top..it.box.bottom }
        if (line == null) start = i else lines.removeAt(lines.lastIndex)
        lines += TextLine(text.substring(start, i + 1), line?.box?.and(box) ?: box)
    }
    return lines
}

private fun linesFilling(box: ScreenBox, text: String): List<TextLine> {
    val lines = text.chunked(SHORT_LINE)
    fun top(of: Int) = box.top + box.height * (of * SHORT_LINE).coerceAtMost(text.length) / text.length
    return lines.mapIndexed { i, line -> TextLine(line, box.copy(top = top(of = i), bottom = top(of = i + 1))) }
}

/** A line on a phone has more letters than this. */
private const val SHORT_LINE = 30
