package com.costafotiadis.deckard.mascot

import androidx.compose.ui.geometry.Rect
import com.costafotiadis.deckard.pencil.PostOnScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FootingTest {

    @Test
    fun `reads over the top edge of a post`() {
        val footing = footing(post(top = 1000f, bottom = 1600f), PAGE, U)

        assertEquals(1000f, footing.ledge, 0f)
        assertEquals(FULL, footing.unit, 0f)
        assertTrue(footing.standing > Footing.READING)
    }

    @Test
    fun `makes himself smaller under the top of the screen, and keeps his hat on it`() {
        val room = 0.8f * FULL * (HAT_TOP + Footing.READING)
        val footing = footing(post(top = PAGE.top + room, bottom = 1600f), PAGE, U)

        assertEquals(0.8f * FULL, footing.unit, 0.01f)
        assertEquals(PAGE.top, footing.ledge - (footing.standing + HAT_TOP) * footing.unit, 0.5f)
    }

    @Test
    fun `comes up from the bottom edge when there is no room above, or from that of the screen`() {
        assertEquals(1600f, footing(post(top = PAGE.top + 60f, bottom = 1600f), PAGE, U).ledge, 0f)
        assertEquals(PAGE.bottom, footing(post(top = PAGE.top, bottom = 4000f), PAGE, U).ledge, 0f)
        assertEquals(FULL, footing(post(top = PAGE.top, bottom = 4000f), PAGE, U).unit, 0f)
    }

    @Test
    fun `stays on the page wherever the post is on it`() {
        for (left in listOf(0f, 40f, 500f, 1000f)) {
            val footing = footing(post(top = 1000f, bottom = 1600f, left = left), PAGE, U)
            assertTrue("$left", footing.x - HALF_WIDTH * footing.unit >= PAGE.left && footing.x < PAGE.right)
        }
    }

    @Test
    fun `speaks beside the post while he is at it, and from the edge of the screen otherwise`() {
        val post = post(top = 1000f, bottom = 1600f)
        val visit = Visit(startedAt = 0, how = ReadMethod.Screen)
        val atPost = visit.found(post, at = 800f)

        assertEquals(edgeMouth(PAGE.center.y, U), speechPlace(visit, PAGE, U).mouth)
        assertEquals(footing(post, PAGE, U).mouth, speechPlace(atPost, PAGE, U).mouth)
        assertEquals(edgeMouth(PAGE.center.y, U), speechPlace(atPost.lost(at = 1_000f), PAGE, U).mouth)
    }

    private fun post(top: Float, bottom: Float, left: Float = 0f) = Rect(left, top, 1080f, bottom).let { PostOnScreen(whole = it, text = it) }

    private companion object {
        const val U = 3f
        const val FULL = Footing.UNIT * U
        val PAGE = Rect(0f, 100f, 1080f, 2300f)
    }
}
