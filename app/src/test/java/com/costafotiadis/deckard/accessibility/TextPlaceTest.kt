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
}
