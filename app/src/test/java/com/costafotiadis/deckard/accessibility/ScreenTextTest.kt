package com.costafotiadis.deckard.accessibility

import org.junit.Assert.assertEquals
import org.junit.Test

class ScreenTextTest {

    @Test
    fun `keeps the whole post a node describes over the short one it draws`() {
        val screen = screenText(
            listOf(node("The first few words…\u00A0more", "The first few words and all of the rest of them", 100, 200)),
            HEIGHT,
        )

        assertEquals(listOf("The first few words and all of the rest of them"), screen.items.map { it.text })
    }

    @Test
    fun `leaves out what cannot be seen, what is being typed and what says nothing`() {
        val screen = screenText(
            listOf(
                node("scrolled away above", null, -300, -10),
                node("scrolled away below", null, HEIGHT, HEIGHT + 50),
                node("hidden", null, 100, 200, readable = false),
                node("  ", "", 100, 200),
                node("no height", null, 100, 100),
                node("seen", null, 100, 200),
            ),
            HEIGHT,
        )

        assertEquals(listOf("seen"), screen.items.map { it.text })
    }

    @Test
    fun `reads top to bottom, says a thing once and clips it to the screen`() {
        val screen = screenText(
            listOf(node("second", null, 500, HEIGHT + 400), node("first", null, -50, 90), node(null, "second", 510, 600)),
            HEIGHT,
        )

        assertEquals(listOf(ScreenTextItem("first", 0, 90), ScreenTextItem("second", 500, HEIGHT)), screen.items)
    }

    private fun node(text: String?, description: String?, top: Int, bottom: Int, readable: Boolean = true) =
        NodeText(text, description, top, bottom, readable)

    private companion object {
        const val HEIGHT = 2400
    }
}
