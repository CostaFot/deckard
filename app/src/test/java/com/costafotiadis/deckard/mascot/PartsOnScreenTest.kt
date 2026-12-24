package com.costafotiadis.deckard.mascot

import androidx.compose.ui.geometry.Rect
import com.costafotiadis.deckard.accessibility.ScreenBox
import com.costafotiadis.deckard.accessibility.TextLine
import com.costafotiadis.deckard.pencil.MarkedPart
import com.costafotiadis.deckard.slop.SlopLabel
import org.junit.Assert.assertEquals
import org.junit.Test

class PartsOnScreenTest {

    @Test
    fun `each part is on the lines that have most of their letters from it`() {
        assertEquals(
            listOf(MarkedPart(SlopLabel.HUMAN, area(0..1)), MarkedPart(SlopLabel.AI, area(2..3))),
            marked("I wrote this bit myself,", "on a Tuesday. The rest", "was written by a machine,", "all of it."),
        )
    }

    @Test
    fun `what the app writes around the text is not part of it`() {
        assertEquals(
            listOf(MarkedPart(SlopLabel.HUMAN, area(1..2)), MarkedPart(SlopLabel.AI, area(4..4))),
            marked("Jane Smith", "I wrote this bit myself,", "on a Tuesday.", "Three hours ago, by somebody else", "The rest was written by a machine"),
        )
    }

    @Test
    fun `the last line of a post that is cut short counts, with the button at the end of it`() {
        assertEquals(
            listOf(MarkedPart(SlopLabel.HUMAN, area(0..1)), MarkedPart(SlopLabel.AI, area(2..2))),
            marked("I wrote this bit myself,", "on a Tuesday.", "The rest was writ… more"),
        )
    }

    @Test
    fun `finds its way in from the middle of the text`() {
        assertEquals(
            listOf(MarkedPart(SlopLabel.HUMAN, area(0..0)), MarkedPart(SlopLabel.AI, area(1..2))),
            marked("this bit myself, on a Tuesday.", "The rest was written by", "a machine, all of it."),
        )
    }

    @Test
    fun `a part with next to nothing to see gets no mark`() {
        assertEquals(
            listOf(MarkedPart(SlopLabel.AI, area(1..2))),
            marked("I wrote this bit myself, on a Tuesday.", "The rest was written by", "a machine, all of it.", least = 150f),
        )
    }

    @Test
    fun `there are no parts to mark when the lines do not say where they are`() {
        assertEquals(emptyList<MarkedPart>(), marked())
        assertEquals(emptyList<MarkedPart>(), marked("Something that is not in there at all"))
    }

    private fun marked(vararg lines: String, least: Float = 0f): List<MarkedPart> =
        PARTS.on(lines.mapIndexed { i, line -> TextLine(line, ScreenBox(0, 100 * i, 1000, 100 * i + 100)) }, least)

    private fun area(lines: IntRange) = Rect(0f, 100f * lines.first, 1000f, 100f * lines.last + 100f)

    private companion object {
        val PARTS = listOf(
            TextPart(SlopLabel.HUMAN, "I wrote this bit myself, on a Tuesday. "),
            TextPart(SlopLabel.AI, "The rest was written by a machine, all of it."),
        )
    }
}
