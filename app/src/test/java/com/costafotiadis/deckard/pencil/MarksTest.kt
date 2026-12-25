package com.costafotiadis.deckard.pencil

import androidx.compose.ui.geometry.Rect
import com.costafotiadis.deckard.slop.SlopLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class MarksTest {

    @Test
    fun `he can write every word he has for a verdict`() {
        assertEquals("there is one for each verdict", SlopLabel.entries.size, WORDS.size)
        WORDS.forEach { assertTrue(it, canWrite(it)) }
    }

    @Test
    fun `the word is on the page wherever the text is`() {
        val texts = listOf(
            Rect(40f, 600f, 1040f, 1400f),
            Rect(40f, 100f, 1040f, 2300f),
            Rect(0f, 2200f, 1080f, 2300f),
            Rect(0f, 100f, 90f, 160f),
            Rect(900f, 100f, 1080f, 180f),
        )
        for (page in listOf(Rect(0f, 100f, 1080f, 2300f), Rect(0f, 100f, 420f, 900f))) {
            for (text in texts) {
                for (word in WORDS) {
                    val area = wordArea(word, PostOnScreen(text, text), page, U)
                    assertTrue("$word at $text on $page is at $area", page.contains(area.topLeft) && page.contains(area.bottomRight))
                }
            }
        }
    }

    @Test
    fun `the word goes across the bottom right corner of the text`() {
        val text = Rect(40f, 600f, 1000f, 1400f)

        WORDS.forEach { assertTrue(it, wordArea(it, PostOnScreen(text, text), Rect(0f, 100f, 1080f, 2300f), U).contains(text.bottomRight)) }
    }

    @Test
    fun `the word stays clear of a text too low to write on, such as a title`() {
        val title = Rect(36f, 771f, 1080f, 901f)

        for (word in WORDS) {
            val area = wordArea(word, PostOnScreen(title, title), Rect(0f, 100f, 1080f, 2300f), U)
            assertTrue("$word is at $area", area.top > title.center.y && area.top < title.bottom)
        }
    }

    @Test
    fun `parts of one kind that follow each other are one part`() {
        val parts = listOf(
            MarkedPart(SlopLabel.AI, Rect(40f, 100f, 900f, 150f)),
            MarkedPart(SlopLabel.AI, Rect(40f, 150f, 1000f, 200f)),
            MarkedPart(SlopLabel.HUMAN, Rect(40f, 200f, 1000f, 220f)),
            MarkedPart(SlopLabel.AI, Rect(40f, 220f, 1000f, 300f)),
        )

        assertEquals(listOf(MarkedPart(SlopLabel.AI, Rect(40f, 100f, 1000f, 200f)), parts[2], parts[3]), parts.joined(least = 0f))
        assertEquals(listOf(MarkedPart(SlopLabel.AI, Rect(40f, 100f, 1000f, 200f)), parts[3]), parts.joined(least = 50f))
    }

    private companion object {
        const val U = 3f

        val WORDS = Regex("<string name=\"mark_\\w+\">([^<]+)</string>")
            .findAll(File("src/main/res/values/strings.xml").readText())
            .map { it.groupValues[1] }
            .toList()
    }
}
