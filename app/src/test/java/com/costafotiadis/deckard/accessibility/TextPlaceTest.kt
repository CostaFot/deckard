package com.costafotiadis.deckard.accessibility

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TextPlaceTest {

    @Test
    fun `boxes that only touch have nothing in common`() {
        val box = ScreenBox(0, 100, 500, 200)

        assertTrue(box.meets(ScreenBox(499, 199, 600, 300)))
        assertFalse(box.meets(ScreenBox(0, 200, 500, 300)))
        assertFalse(box.meets(ScreenBox(500, 100, 600, 200)))
    }

    @Test
    fun `texts taken together start where the first one does and go on where the last one does`() {
        val first = TextPlace(ScreenBox(40, 100, 500, 200), whole = ScreenBox(0, 80, 1080, 900), startsAbove = true, goesOnBelow = true)
        val last = TextPlace(ScreenBox(20, 220, 800, 400), whole = ScreenBox(0, 80, 1080, 900))

        assertEquals(
            TextPlace(ScreenBox(20, 100, 800, 400), whole = ScreenBox(0, 80, 1080, 900), startsAbove = true),
            listOf(first, null, last).together(),
        )
        assertNull(listOf<TextPlace?>(null, null).together())
    }

    @Test
    fun `one text that is not read out with its card is enough to know where they are`() {
        val card = TextPlace(ScreenBox(0, 100, 1080, 900), isCard = true)
        val text = TextPlace(ScreenBox(40, 920, 1040, 1100))

        assertEquals(true, listOf(card, card).together()?.isCard)
        assertEquals(false, listOf(card, text).together()?.isCard)
    }

    @Test
    fun `a text ends where a cookie notice lies over the end of it, or starts below one at the top`() {
        val text = TextPlace(ScreenBox(40, 300, 1040, 2300), whole = ScreenBox(0, 200, 1080, 2400))
        val atTheEnd = text.notBehind(ScreenBox(0, 1700, 1080, 2400))
        val atTheTop = text.notBehind(ScreenBox(0, 0, 1080, 500))
        val justOffTheEnd = text.notBehind(ScreenBox(40, 1700, 1040, 2250))

        assertEquals(TextPlace(ScreenBox(40, 300, 1040, 1700), whole = ScreenBox(0, 200, 1080, 1700), goesOnBelow = true), atTheEnd)
        assertEquals(TextPlace(ScreenBox(40, 500, 1040, 2300), whole = ScreenBox(0, 500, 1080, 2400), startsAbove = true), atTheTop)
        assertEquals(atTheEnd, justOffTheEnd)
    }

    @Test
    fun `a notice in the middle of a text, or next to it, leaves it as it is`() {
        val text = TextPlace(ScreenBox(40, 300, 1040, 2300))

        assertEquals(text, text.notBehind(ScreenBox(0, 1000, 1080, 1500)))
        assertEquals(text, text.notBehind(ScreenBox(0, 2300, 1080, 2400)))
    }

    @Test
    fun `there is no place for a text that is behind a notice as good as altogether`() {
        val text = TextPlace(ScreenBox(40, 300, 1040, 2300))

        assertNull(text.notBehind(ScreenBox(0, 0, 1080, 2400)))
        assertNull(text.notBehind(ScreenBox(0, 350, 1080, 2400)))
    }
}
