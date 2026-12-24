package com.costafotiadis.deckard.accessibility

import android.graphics.Rect
import android.os.Bundle
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WindowReaderTest {

    @Test
    fun `a heading is one in both browsers`() {
        assertEquals("heading", roleOf(named = "heading", readOut = "heading", isHeading = true))
        assertEquals("heading", roleOf(named = "", readOut = "heading level 2", isHeading = false))
        assertEquals("heading", roleOf(named = "", readOut = "επικεφαλίδα επιπέδου 2", isHeading = false))
        assertEquals("heading", roleOf(named = null, readOut = null, isHeading = true))
    }

    @Test
    fun `goes by the name a browser has for a node, and does without one`() {
        assertEquals("paragraph", roleOf(named = "paragraph", readOut = "1 of 6", isHeading = false))
        assertNull(roleOf(named = "", readOut = "navigation", isHeading = false))
        assertNull(roleOf(named = null, readOut = null, isHeading = false))
    }

    @Test
    fun `what is only read later is not on the screen, also when the browser says that it can be seen`() {
        val hidden = node(-900, 700, text = "The hidden end of it")
        val above = (1..4).fold(hidden) { inside, _ -> node(-900, -500, isSeen = false, children = arrayOf(inside, node(-500, -500, isSeen = false))) }
        val page = node(0, 1000, type = WEB_PAGE, children = arrayOf(above, node(400, 600, text = "In the middle")))
        val window = WindowReader(node(0, 1000, children = arrayOf(page)), width = 500, height = 1000)
        fun onScreen() = window.nodes.nodes.filterNot { it.beyond }.map { it.text }
        val atFirst = onScreen()

        mockkStatic(SystemClock::class) {
            every { SystemClock.elapsedRealtime() } returns 0
            window.readOn { false }
        }

        assertEquals(listOf(null, null, "In the middle"), atFirst)
        assertEquals(atFirst, onScreen())
        assertEquals(listOf("The hidden end of it", "In the middle"), window.nodes.nodes.mapNotNull { it.text })
    }

    @Test
    fun `what Chrome hides in a box that is too small is out of sight, and so is what it only calls visible`() {
        val review = node(100, 300, children = arrayOf(node(100, 900, text = "Read as far as here"), node(900, 950, text = "And no further", isHidden = true)))
        val page = node(0, 1000, type = WEB_PAGE, children = arrayOf(review, node(400, 600, text = "The next review")))
        val window = WindowReader(node(0, 1000, children = arrayOf(page)), width = 500, height = 1000)

        assertEquals(listOf("And no further"), window.nodes.nodes.filter { it.beyond }.map { it.text })
        assertEquals(listOf("Read as far as here", "The next review"), window.texts.map { it.text })
    }

    private fun node(
        top: Int,
        bottom: Int,
        type: String = "android.view.View",
        text: String? = null,
        isSeen: Boolean = true,
        isHidden: Boolean = false,
        children: Array<out AccessibilityNodeInfo> = emptyArray(),
    ): AccessibilityNodeInfo = mockk(relaxed = true) {
        every { packageName } returns "com.android.chrome"
        every { className } returns type
        every { this@mockk.text } returns text
        every { contentDescription } returns null
        every { viewIdResourceName } returns null
        every { isVisibleToUser } returns isSeen
        every { childCount } returns children.size
        every { getChild(any()) } answers { children.getOrNull(firstArg()) }
        every { getBoundsInScreen(any<Rect>()) } answers {
            firstArg<Rect>().let {
                it.top = top
                it.bottom = bottom
                it.right = 500
            }
        }
        every { extras } returns mockk<Bundle> {
            every { getInt(any(), any()) } answers { secondArg() }
            every { getBoolean("AccessibilityNodeInfo.offscreen") } returns isHidden
            every { getCharSequence(any()) } returns null
        }
    }
}
