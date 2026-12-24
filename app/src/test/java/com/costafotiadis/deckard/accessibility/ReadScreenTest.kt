package com.costafotiadis.deckard.accessibility

import org.junit.Assert.assertEquals
import org.junit.Test

class ReadScreenTest {

    @Test
    fun `letters that are side by side make a line`() {
        val lines = linesOf("Hello there", boxesOf("Hello", top = 100) + null + boxesOf("there", top = 140))

        assertEquals(listOf(TextLine("Hello", ScreenBox(0, 100, 50, 130)), TextLine("there", ScreenBox(0, 140, 50, 170))), lines)
    }

    @Test
    fun `a letter with no size to it is not on the screen`() {
        val lines = linesOf("Hello", boxesOf("Hel", top = 100) + List(2) { ScreenBox(0, 0, 0, 0) })

        assertEquals(listOf(TextLine("Hel", ScreenBox(0, 100, 30, 130))), lines)
        assertEquals(emptyList<TextLine>(), linesOf("Hello", List(5) { null }))
    }

    @Test
    fun `a paragraph that says each of its letters is all over it is filled with lines`() {
        val text = "a".repeat(75)
        val paragraph = ScreenBox(40, 100, 1040, 250)
        val expected = listOf(
            TextLine("a".repeat(30), paragraph.copy(top = 100, bottom = 160)),
            TextLine("a".repeat(30), paragraph.copy(top = 160, bottom = 220)),
            TextLine("a".repeat(15), paragraph.copy(top = 220, bottom = 250)),
        )

        assertEquals(expected, linesOf(text, List(75) { paragraph }))
        assertEquals(expected, linesOf(text, List(75) { i -> paragraph.takeIf { i != 10 } }))
    }

    @Test
    fun `a few letters in one box are one line`() {
        val button = ScreenBox(40, 100, 240, 150)

        assertEquals(listOf(TextLine("See more", button)), linesOf("See more", List(8) { button }))
    }

    private fun boxesOf(text: String, top: Int): List<ScreenBox?> = text.indices.map { ScreenBox(10 * it, top, 10 * it + 10, top + 30) }
}
