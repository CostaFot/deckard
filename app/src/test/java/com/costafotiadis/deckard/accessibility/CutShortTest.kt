package com.costafotiadis.deckard.accessibility

import org.junit.Assert.assertEquals
import org.junit.Test

class CutShortTest {

    @Test
    fun `a text ends with its box when something else in there is hidden`() {
        val seen = seen(
            box(100, 300, text("A long review", 100, 900), text("The end of it", 900, 950, isHidden = true)),
            text("The next review", 1400, 1500),
        )

        assertEquals(mapOf("A long review" to 100..300, "The next review" to 1400..1500), seen)
    }

    @Test
    fun `a text ends with its box when the next thing on the page is where it would go on`() {
        val seen = seen(box(100, 300, text("A long review", 100, 900)), text("Read more", 310, 360), text("The next review", 500, 600))

        assertEquals(mapOf("A long review" to 100..300, "Read more" to 310..360, "The next review" to 500..600), seen)
    }

    @Test
    fun `a text that has no room in its box is all there when nothing says otherwise`() {
        val besideIt = seen(box(100, 300, text("A long review", 100, 900)), text("In the margin", 310, 360, left = 800), right = 700)
        val belowIt = seen(box(100, 300, text("A long review", 100, 900)), text("The next review", 900, 1000))
        val inTheBox = seen(box(100, 300, text("A long review", 100, 500), text("The rest of it", 500, 900)), text("The next review", 450, 600))

        assertEquals(100..900, besideIt["A long review"])
        assertEquals(100..900, belowIt["A long review"])
        assertEquals(100..500, inTheBox["A long review"])
    }

    @Test
    fun `it takes the box closest to a hidden text for the one that hides it`() {
        val seen = seen(
            box(100, 300, text("A caption that is a bit long", 200, 400), box(100, 250, text("Hidden in a box in there", 500, 900, isHidden = true))),
            text("The next one", 420, 600),
        )

        assertEquals(200..400, seen["A caption that is a bit long"])
    }

    @Test
    fun `a text ends where the button to see more of it lies over it`() {
        val seen = seen(
            box(
                100,
                500,
                text("The first paragraph", 100, 200),
                text("The second paragraph", 220, 700),
                text("The third paragraph", 700, 900, isHidden = true),
                text("Show more", 440, 500),
            ),
            text("The next review", 1400, 1500),
        )

        assertEquals(mapOf("The first paragraph" to 100..200, "The second paragraph" to 220..440, "Show more" to 440..500, "The next review" to 1400..1500), seen)
    }

    @Test
    fun `the button is enough to tell that a text is cut short when all the rest is past the end of the screen`() {
        val seen = seen(box(2_000, 2_450, box(2_000, 2_450, text("A long review", 2_000, 3_200)), box(2_250, 2_450, text("Show more", 2_330, 2_450))))

        assertEquals(2_000..2_330, seen["A long review"])
    }

    @Test
    fun `the button can lie over a text that has all the room it needs`() {
        val seen = seen(box(100, 500, text("All of a review in the box that cuts it short", 100, 500), box(380, 500, text("Show more", 400, 500))), text("Likes", 560, 600))

        assertEquals(100..400, seen["All of a review in the box that cuts it short"])
    }

    @Test
    fun `a link on the last line of a text is not over it, and neither is something that is not next to it`() {
        val seen = seen(
            box(100, 500, text("The first words ", 100, 500), text("a link", 440, 500, left = 300)),
            box(100, 900, text("In a box somewhere else", 440, 500)),
        )

        assertEquals(100..500, seen["The first words "])
    }

    @Test
    fun `there is nothing to see of a text that starts behind the button`() {
        val seen = seen(
            box(100, 500, text("The first words, ", 100, 480), text("a link", 460, 500), text(" and the rest", 460, 900), text("Show more", 440, 500)),
            text("Likes", 520, 560),
        )

        assertEquals(100..440, seen["The first words, "])
        assertEquals(460..460, seen["a link"])
        assertEquals(460..460, seen[" and the rest"])
    }

    @Test
    fun `a box that scrolls cuts a text off on both sides`() {
        val seen = seen(box(400, 900, text("Terms and conditions", 100, 1500), scrolls = true), text("Agree", 950, 1000))

        assertEquals(mapOf("Terms and conditions" to 400..900, "Agree" to 950..1000), seen)
    }

    @Test
    fun `there is nothing to see of a text in a box that is past the edge of the screen itself`() {
        val seen = seen(box(-900, -300, text("A long review", -600, 1400), scrolls = true, isHidden = true), text("Sign in to see more", 300, 400))

        assertEquals(mapOf("A long review" to 0..0, "Sign in to see more" to 300..400), seen)
    }

    @Test
    fun `less than half a line too much is not cut short`() {
        val seen = seen(box(100, 300, text("A long review", 90, 320), scrolls = true), text("Read more", 300, 350))

        assertEquals(90..320, seen["A long review"])
    }

    @Test
    fun `a box in a box is cut off by both of them`() {
        val seen = seen(box(100, 300, box(150, 600, text("A long review", 100, 900), scrolls = true), scrolls = true))

        assertEquals(150..300, seen["A long review"])
    }

    @Test
    fun `says nothing about an app that is not a browser, or of where all of a text would be`() {
        val nodes = page(box(100, 300, text("A long review", 100, 900), scrolls = true))
        val inApp = nodes.copy(nodes = nodes.nodes.map { it.copy(type = "android.view.View") })

        assertEquals(inApp, inApp.cutShort())
        assertEquals(100 to 900, nodes.cutShort().nodes.last().let { it.pageTop to it.pageBottom })
    }

    /** Where each of the texts is that can be seen on a page with these on it. */
    private fun seen(vararg inside: PageNode, right: Int = WIDTH): Map<String?, IntRange> =
        page(*inside, right = right).cutShort().nodes.filter { it.text != null && !it.beyond }.associate { it.text to it.top..it.bottom }

    private fun page(vararg inside: PageNode, right: Int = WIDTH): ScreenNodes {
        val nodes = mutableListOf(node(null, type = WEB_PAGE, top = 0, bottom = HEIGHT))
        fun add(node: PageNode, depth: Int) {
            nodes += node(node.text, top = node.top, bottom = node.bottom, left = node.left, right = if (node.left == 0) right else WIDTH, depth = depth, scrolls = node.scrolls)
                .copy(top = node.top.coerceIn(0, HEIGHT), bottom = node.bottom.coerceIn(0, HEIGHT), pageTop = node.top, pageBottom = node.bottom, beyond = node.isHidden)
            node.inside.forEach { add(it, depth + 1) }
        }
        inside.forEach { add(it, depth = 1) }
        return screen(*nodes.toTypedArray(), app = "com.android.chrome")
    }

    private fun text(text: String, top: Int, bottom: Int, left: Int = 0, isHidden: Boolean = false) = PageNode(top, bottom, text, left, isHidden = isHidden)

    private fun box(top: Int, bottom: Int, vararg inside: PageNode, scrolls: Boolean = false, isHidden: Boolean = false) =
        PageNode(top, bottom, scrolls = scrolls, isHidden = isHidden, inside = inside.toList())

    private class PageNode(
        val top: Int,
        val bottom: Int,
        val text: String? = null,
        val left: Int = 0,
        val scrolls: Boolean = false,
        val isHidden: Boolean = false,
        val inside: List<PageNode> = emptyList(),
    )
}
