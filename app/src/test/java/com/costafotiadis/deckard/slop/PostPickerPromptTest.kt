package com.costafotiadis.deckard.slop

import com.costafotiadis.deckard.accessibility.ScreenText
import com.costafotiadis.deckard.accessibility.ScreenTextItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class PostPickerPromptTest {

    private val longPost = "word ".repeat(300).trim() + "\n\nand the ending."

    @Test
    fun `numbers each piece with how long it is and only how it starts`() {
        val lines = PostPickerPrompt.question(screen("Jane Smith" to 240, longPost to 1200)).lines()

        assertEquals(listOf("1 | 2 words | Jane Smith", "2 | 303 words | ${longPost.take(160)}…"), lines)
        assertFalse(lines.any { "the ending" in it })
    }

    @Test
    fun `picks the post covering the middle even when another one's text is nearer to it`() {
        val screen = screen("Brian's post" to 1000, "Antoine" to 1150, "Antoine's post" to 1450, "Eva" to 1900, "Eva's post" to 2000)

        assertEquals("Antoine's post", PostPickerPrompt.post(listOf(1, 3, 5), screen))
    }

    @Test
    fun `picks the post above when the next one's header starts below the middle`() {
        val screen = screen("Brian's post" to 800, "Antoine" to 1300, "Antoine's post" to 1600)

        assertEquals("Brian's post", PostPickerPrompt.post(listOf(1, 3), screen))
    }

    @Test
    fun `picks the first post when they all start below the middle`() {
        assertEquals("The post", PostPickerPrompt.post(listOf(3), screen("Search" to 100, "Jane" to 1700, "The post" to 1900)))
    }

    @Test
    fun `hands back the text untouched and joins pieces that follow each other`() {
        val screen = screen("Jane" to 100, longPost to 200, "part two" to 900, "Like" to 1000, "Another post" to 1900)

        assertEquals("$longPost\n\npart two", PostPickerPrompt.post(listOf(5, 3, 2, 2), screen))
    }

    @Test
    fun `no post when it names nothing or nothing real`() {
        listOf(emptyList(), listOf(0), listOf(7, -1)).forEach {
            assertNull(PostPickerPrompt.post(it, screen("Jane" to 100, "Like" to 200)))
        }
    }

    private fun screen(vararg pieces: Pair<String, Int>) =
        ScreenText(pieces.map { (text, top) -> ScreenTextItem(text, top, top + 60) }, height = 2400)
}
