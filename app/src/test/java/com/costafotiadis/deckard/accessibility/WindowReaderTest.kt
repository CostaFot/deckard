package com.costafotiadis.deckard.accessibility

import android.graphics.Rect
import android.os.Bundle
import android.os.SystemClock
import android.text.Spanned
import android.text.style.ClickableSpan
import android.view.accessibility.AccessibilityNodeInfo
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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
    fun `a link to the rest of a text is one at the end of it, with a space in front that no line breaks at`() {
        assertEquals(13, spanned("Not all of it\u00A0Show more", linkFrom = 13).linkToRest()?.first)
        assertNull(spanned("Written with @jane", linkFrom = 13).linkToRest())
        assertNull(spanned("One\u00A0link and on", linkFrom = 3, linkTo = 8).linkToRest())
        assertNull("Not all of it\u00A0Show more".linkToRest())
    }

    private fun spanned(text: String, linkFrom: Int, linkTo: Int = text.length): Spanned {
        val link = mockk<ClickableSpan>()
        return mockk {
            every { length } returns text.length
            every { this@mockk[any()] } answers { text[firstArg()] }
            every { getSpans(0, text.length, ClickableSpan::class.java) } returns arrayOf(link)
            every { getSpanStart(link) } returns linkFrom
            every { getSpanEnd(link) } returns linkTo
        }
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

    @Test
    fun `reads on from the text somebody points at, and not from the middle of the screen`() {
        val asked = mutableListOf<String>()
        fun late(name: String) =
            node(1200, 1300, isSeen = false, children = arrayOf(node(1200, 1300, isSeen = false).also { every { it.text } answers { name.also(asked::add) } }))
        val first = node(0, 300, children = arrayOf(node(0, 300, text = "The first text"), late("The end of the first")))
        val second = node(300, 1000, children = arrayOf(node(300, 1000, text = "The one in the middle"), late("The end of the second")))
        val page = node(0, 1000, type = WEB_PAGE, children = arrayOf(first, second))
        val window = WindowReader(node(0, 1000, children = arrayOf(page)), width = 500, height = 1000)

        window.pointedAt = ScreenPoint(250, 100)
        mockkStatic(SystemClock::class) {
            every { SystemClock.elapsedRealtime() } returns 0
            window.readOn { asked.isNotEmpty() }
        }

        assertEquals(listOf("The end of the first"), asked.distinct())
        assertEquals(ScreenPoint(250, 100), window.nodes.middle)
        assertTrue(100 in window.aroundMiddle.top..window.aroundMiddle.bottom)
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
