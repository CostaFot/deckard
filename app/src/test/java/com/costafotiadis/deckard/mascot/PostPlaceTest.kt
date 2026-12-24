package com.costafotiadis.deckard.mascot

import androidx.compose.ui.geometry.Rect
import com.costafotiadis.deckard.accessibility.ScreenBox
import com.costafotiadis.deckard.accessibility.TextPlace
import com.costafotiadis.deckard.pencil.PostOnScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PostPlaceTest {

    @Test
    fun `as much of a post is written on as there is on the page`() {
        val place = TextPlace(ScreenBox(40, 50, 1040, 2600), whole = ScreenBox(0, 0, 1080, 2700), startsAbove = true, goesOnBelow = true)

        assertEquals(
            PostOnScreen(whole = Rect(0f, 100f, 1080f, 2300f), text = Rect(40f, 100f, 1040f, 2300f), startsAbove = true, goesOnBelow = true),
            place.on(PAGE, U),
        )
    }

    @Test
    fun `there is nothing to write on when next to nothing of the post can be seen`() {
        assertNull(TextPlace(ScreenBox(0, 2270, 1080, 2900)).on(PAGE, U))
        assertNull(TextPlace(ScreenBox(0, 2400, 1080, 2900)).on(PAGE, U))
    }

    @Test
    fun `the rest of the entry will do when hardly a line of the text is in sight`() {
        val place = TextPlace(ScreenBox(40, 2280, 1040, 2900), whole = ScreenBox(0, 1200, 1080, 3000))

        assertEquals(Rect(0f, 1200f, 1080f, 2300f), place.on(PAGE, U)?.text)
    }

    @Test
    fun `the text of a card is between its author and its buttons`() {
        val place = TextPlace(ScreenBox(0, 300, 1080, 1500), isCard = true)

        assertEquals(Rect(48f, 432f, 1032f, 1368f), place.on(PAGE, U)?.text)
    }

    private companion object {
        const val U = 3f
        val PAGE = Rect(0f, 100f, 1080f, 2300f)
    }
}
