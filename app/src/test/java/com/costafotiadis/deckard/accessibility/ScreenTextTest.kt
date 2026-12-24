package com.costafotiadis.deckard.accessibility

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenTextTest {

    @Test
    fun `keeps the whole post a node describes over the short one it draws`() {
        val texts = read(node("The first few words…\u00A0more", "The first few words and all of the rest of them"))

        assertEquals(listOf("The first few words and all of the rest of them"), texts)
    }

    @Test
    fun `keeps a message as it is drawn when the description only adds who sent it and when`() {
        val texts = read(
            node("I will ring you at ten past, because at four the matinee ends", "Priya said  I will ring you at ten past, because at four the matinee ends 3:35\u202FPM ."),
            node("5", "5 comments"),
        )

        assertEquals(listOf("I will ring you at ten past, because at four the matinee ends", "5 comments"), texts)
    }

    @Test
    fun `leaves out what cannot be seen, what is being typed and what says nothing`() {
        val texts = read(
            node("scrolled away above", top = -300, bottom = -10),
            node("scrolled away below", top = HEIGHT, bottom = HEIGHT + 50),
            node("off to the side", left = WIDTH, right = WIDTH + 500),
            node("hidden", readable = false),
            node("  ", ""),
            node("no height", top = 100, bottom = 100),
            node("seen"),
        )

        assertEquals(listOf("seen"), texts)
    }

    @Test
    fun `leaves out what pictures say`() {
        val texts = read(
            node(null, "A dog on a beach", type = "android.widget.ImageView"),
            node("logo", type = "android.widget.Image"),
            node("The words", type = "android.widget.Button"),
        )

        assertEquals(listOf("The words"), texts)
    }

    @Test
    fun `leaves out the title a browser gives the page itself`() {
        val texts = read(
            node("The article - The site", type = WEB_PAGE, bottom = HEIGHT),
            node("What the article says", depth = 1),
        )

        assertEquals(listOf("What the article says"), texts)
    }

    @Test
    fun `keeps the order of the app and clips a piece to the screen`() {
        val screen = screenText(screen(node("menu", top = 500, bottom = HEIGHT + 400), node("article", top = -50, bottom = 90)))

        val menu = ScreenTextItem("menu", 500, HEIGHT, nodes = listOf(0), place = TextPlace(ScreenBox(0, 500, WIDTH, HEIGHT), goesOnBelow = true))
        val article = ScreenTextItem("article", 0, 90, nodes = listOf(1), place = TextPlace(ScreenBox(0, 0, WIDTH, 90), startsAbove = true))
        assertEquals(listOf(menu, article), screen.items)
    }

    @Test
    fun `a card that reads itself out whole is dropped for the pieces in it`() {
        val texts = read(
            node(null, "Jane, 2 days ago, The post, 5 likes"),
            node("Jane", depth = 1),
            node("The post, 5 likes", depth = 1),
        )

        assertEquals(listOf("Jane", "The post, 5 likes"), texts)
    }

    @Test
    fun `a node that says a good deal more than its pieces is kept for the ones it repeats`() {
        val texts = read(
            node(null, "A long post that is only drawn as far as its first line"),
            node("A long post", depth = 1),
            node("Like", depth = 1),
        )

        assertEquals(listOf("A long post that is only drawn as far as its first line", "Like"), texts)
    }

    @Test
    fun `puts the paragraph a web page breaks at its links back together`() {
        val texts = read(
            node(null, type = WEB_PAGE),
            node("He joined ", top = 100, bottom = 200, depth = 1),
            node("the laboratory", top = 150, bottom = 200, depth = 1),
            node(", where he stayed. ", top = 150, bottom = 250, depth = 1),
            node("He left in 1948.", top = 260, bottom = 360, depth = 1),
            node("A new paragraph", top = 700, bottom = 760, depth = 1),
        )

        assertEquals(listOf("He joined the laboratory, where he stayed. He left in 1948.", "A new paragraph"), texts)
    }

    @Test
    fun `a button to see more is not the last line of the text above it`() {
        val texts = read(
            node(null, type = WEB_PAGE),
            node("All of a review\n", top = 100, bottom = 300, depth = 1),
            node("Show more", top = 300, bottom = 360, depth = 1, type = "android.widget.Button"),
        )

        assertEquals(listOf("All of a review", "Show more"), texts)
    }

    @Test
    fun `leaves links in a row and the text of other apps in pieces`() {
        assertEquals(
            listOf("Home", "About"),
            read(node(null, type = WEB_PAGE), node("Home", right = 200, depth = 1), node("About", left = 210, depth = 1)),
        )
        assertEquals(listOf("One", "Two"), read(node("One "), node("Two")))
    }

    @Test
    fun `the box around a web page that says all of it gives way to what is on the screen`() {
        val texts = read(
            node(null, type = WEB_PAGE),
            node("First comment. Second comment. Third comment. ${"And so on. ".repeat(100)}", depth = 1),
            node("Second comment.", depth = 2),
            node("Third comment.", top = 300, bottom = 400, depth = 2),
        )

        assertEquals(listOf("Second comment.", "Third comment."), texts)
    }

    @Test
    fun `the name of a link stays when what it draws says something else`() {
        assertEquals(listOf("Link to this section", "#"), read(node(null, type = WEB_PAGE), node(null, "Link to this section", depth = 1), node("#", depth = 2)))
    }

    @Test
    fun `leaves out what is past the edges of the screen`() {
        assertEquals(listOf("Here"), read(node("Further down").copy(beyond = true), node("Here")))
    }

    @Test
    fun `leaves out what a web page hides behind a button to see more, and ends the rest of that there`() {
        val screen = screenText(
            screen(
                node(null, type = WEB_PAGE, bottom = HEIGHT),
                node(null, top = 100, bottom = 400, depth = 1),
                node("The start of a review", top = 100, bottom = 1_200, depth = 2),
                node("a link in it", top = 360, bottom = 410, depth = 2),
                node("The end of it", top = 1_200, bottom = 1_300, depth = 2).copy(beyond = true),
                node("Show more", top = 350, bottom = 400, depth = 2, type = "android.widget.Button"),
                node("The next review", top = 600, bottom = 1_000, depth = 1),
            ),
        )

        assertEquals(listOf("The start of a review" to 350, "Show more" to 400, "The next review" to 1_000), screen.items.map { it.text to it.bottom })
        assertEquals(TextPlace(ScreenBox(0, 100, WIDTH, 350), goesOnBelow = true), screen.items.first().place)
    }

    @Test
    fun `knows the few words on a button of a page from a review with a button around it`() {
        fun isButton(text: String, inPage: Boolean = true) = screenText(
            screen(node(null, type = if (inPage) WEB_PAGE else null), node(null, type = "android.widget.Button", depth = 1), node(text, depth = 2)),
        ).items.single().isButton

        assertTrue(isButton("Tap to show more review"))
        assertFalse(isButton("Tap to show more review", inPage = false))
        assertFalse(isButton("The room was quiet and the bed was good, but the shower had only cold water"))
    }

    @Test
    fun `a list is in sight down to the bar that lies over the end of it`() {
        val list = node(null, top = 280, bottom = HEIGHT, scrolls = true)
        val entry = node("A comment", top = 2_200, bottom = HEIGHT, depth = 1)
        val bar = node(null, top = 2_232, bottom = HEIGHT)
        val button = node("Next comment", top = 2_100, bottom = 2_200, left = 900)

        assertEquals(2_232, screen(list, entry, button, bar).bottomInSightOf(list = 0))
        assertEquals(HEIGHT, screen(list, entry, button).bottomInSightOf(list = 0))
    }

    @Test
    fun `waits for a page only while most of the screen is one empty box`() {
        assertTrue(screen(node(null, bottom = HEIGHT), node(null, bottom = HEIGHT, depth = 1, type = WEB_PAGE)).isWaitingForPage())
        assertFalse(screen(node(null, bottom = HEIGHT, type = WEB_PAGE), node("Words", depth = 1)).isWaitingForPage())
        assertFalse(screen(node(null, bottom = 300, type = WEB_PAGE)).isWaitingForPage())
        assertFalse(screen(node(null, bottom = HEIGHT, type = "android.view.View")).isWaitingForPage())
    }

    @Test
    fun `waits for the frame Chrome puts a page in, and not for one an app left empty over its screen`() {
        fun frame(depth: Int, takesKeys: Boolean) =
            node(null, top = 63, bottom = HEIGHT, depth = depth, type = "android.widget.FrameLayout", takesKeys = takesKeys)

        assertTrue(screen(node(null, bottom = HEIGHT), frame(depth = 1, takesKeys = true), node("New tab", depth = 1)).isWaitingForPage())
        assertFalse(screen(node(null, bottom = HEIGHT), node("A review", depth = 1), frame(depth = 1, takesKeys = false)).isWaitingForPage())
    }

    @Test
    fun `finds where a sorted list starts to match`() {
        assertEquals(700, firstIndexWhere(1_000) { it >= 700 })
        assertEquals(0, firstIndexWhere(1_000) { true })
        assertEquals(1_000, firstIndexWhere(1_000) { false })
        assertEquals(0, firstIndexWhere(0) { true })
    }

    private fun read(vararg nodes: NodeText) = screenText(screen(*nodes)).items.map { it.text }
}
