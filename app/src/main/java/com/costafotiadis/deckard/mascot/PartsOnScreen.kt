package com.costafotiadis.deckard.mascot

import com.costafotiadis.deckard.accessibility.TextLine
import com.costafotiadis.deckard.pencil.MarkedPart
import com.costafotiadis.deckard.pencil.joined
import com.costafotiadis.deckard.slop.SlopLabel

/** A stretch of a judged text that was written one way. */
data class TextPart(val label: SlopLabel, val text: String)

/**
 * Where these parts of a judged text are, going by the [lines] on the screen where that text is. Only letters and
 * digits count when a line is looked up, since the text was put together from what the app says and not from
 * what it draws. How a line begins is enough to know it by, because the last one of a post that is cut short ends in
 * a button. One that is not in there is a name or a button itself, and is left out, and so is a part that has less
 * than [least] pixels to see. When the lines do not say, there is nothing here.
 */
internal fun List<TextPart>.on(lines: List<TextLine>, least: Float): List<MarkedPart> {
    val said = map { it.text.lettersOnly() }
    val whole = said.joinToString("")
    val ends = said.runningFold(0) { end, part -> end + part.length }.drop(1)
    var from = 0
    val marked = lines.mapNotNull { line ->
        val letters = line.text.lettersOnly()
        val beginning = letters.take(TELLING)
        val at = if (whole.startsWith(beginning, from)) from else whole.indexOf(beginning, from).takeIf { letters.length >= TELLING } ?: -1
        if (letters.isEmpty() || at < 0) return@mapNotNull null
        val length = letters.indices.firstOrNull { whole.getOrNull(at + it) != letters[it] } ?: letters.length
        from = at + length
        MarkedPart(this[ends.indexOfFirst { at + length / 2 < it }].label, line.box.toRect())
    }
    return marked.joined(least)
}

private fun String.lettersOnly(): String = filter(Char::isLetterOrDigit).lowercase()

/** So many letters in a row are not in a text twice, or hardly ever. */
private const val TELLING = 12
