package com.costafotiadis.deckard.accessibility

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WebPageTest {

    @Test
    fun `takes all of an article when one paragraph of it is on the screen`() {
        val page = browser(
            box("navigation", link("Home", "$SITE/"), link("About", "$SITE/about")),
            box(
                "article",
                heading("The title"),
                prose("First"),
                prose("Second"),
                heading("A heading"),
                prose("Third"),
                box("figure", text("staticText", "A dog on a beach at noon")),
                prose("Fourth"),
            ),
            box("genericContainer", text("staticText", "Read next"), heading("Another article", "$SITE/another"), prose("What that one is about")),
            box("contentInfo", prose("All rights reserved")),
            scrolledTo = "Second",
        )

        assertEquals(listOf("First", "Second", "A heading", "Third", "Fourth"), page.whole("Second", isAlone = true))
    }

    @Test
    fun `goes on past an advert when every part of an article is in a box of its own`() {
        val page = browser(
            box("genericContainer", prose("First"), prose("Second")),
            box("genericContainer", text("staticText", "Advertisement")),
            box("genericContainer", prose("Third"), prose("Fourth")),
            scrolledTo = "First",
        )

        assertEquals(listOf("First", "Second", "Third", "Fourth"), page.whole("First", isAlone = true))
    }

    @Test
    fun `finds the article when there is only its title on the screen`() {
        val page = browser(
            box("genericContainer", heading("The title"), box("genericContainer", text("time", "23 December 2026"))),
            box("genericContainer", box("image", prose("What the picture shows"))),
            box("genericContainer", prose("First"), prose("Second")),
            scrolledTo = "The title",
        )

        assertEquals(listOf("The title", "First", "Second"), page.whole("The title", isAlone = true))
    }

    @Test
    fun `ends a comment where the next one says who it is from`() {
        val page = browser(comment("jane", "First", "Second"), comment("john", "Third", "Fourth"), comment("mary", "Fifth"), scrolledTo = "Third")

        assertEquals(listOf("Third", "Fourth"), page.whole("Third", isAlone = false))
        assertEquals(listOf("Third", "Fourth"), page.whole("Third", isAlone = true))
    }

    @Test
    fun `ends a comment where another entry of the list starts`() {
        val page = browser(
            box(
                "list",
                box("listItem", text("staticText", "Jane"), prose("First"), prose("Second")),
                box("listItem", text("staticText", "John"), prose("Third"), prose("Fourth")),
            ),
            scrolledTo = "First",
        )

        assertEquals(listOf("Third", "Fourth"), page.whole("Third", isAlone = false))
    }

    @Test
    fun `ends a post on a front page at the title of the next one`() {
        val page = browser(
            box(
                "main",
                heading("One", "$SITE/one"),
                prose("First"),
                prose("Second"),
                heading("Two", "$SITE/two"),
                prose("Third"),
                prose("Fourth"),
                heading("Three", "$SITE/three"),
                prose("Fifth"),
            ),
            scrolledTo = "Third",
        )

        assertEquals(listOf("Third", "Fourth"), page.whole("Third", isAlone = true))
    }

    @Test
    fun `keeps to the text in the middle when the pieces turn out to be of two`() {
        val page = browser(comment("jane", "First", words = 20), comment("john", "Second", words = 200), scrolledTo = "First")
        val onScreen = page.items.filter { it.text.startsWith("First") || it.text.startsWith("Second") }

        assertEquals(listOf("Second"), WebPage(page.nodes).wholeText(onScreen, isAlone = false).starts())
    }

    @Test
    fun `puts a paragraph back together that is cut up at its links`() {
        val page = browser(
            box("article", box("paragraph", text("staticText", "It says "), link("on this page", "$SITE/page"), text("staticText", " that it rained for most of the day")), prose("Second")),
            scrolledTo = "Second",
        )

        val text = WebPage(page.nodes).wholeText(page.items.filter { it.text.startsWith("Second") }, isAlone = true)

        assertTrue(text, text.orEmpty().startsWith("It says on this page that it rained for most of the day\n\n"))
    }

    @Test
    fun `words on two lines or in two links do not run into each other`() {
        val page = browser(
            box(
                "paragraph",
                text("staticText", "July 2013"),
                text("lineBreak", "\n"),
                text("staticText", "It was made for"),
                text("staticText", " "),
                link("Android", "$SITE/android"),
                text("staticText", " "),
                link("phones", "$SITE/phones"),
                text("staticText", ", of which there were many" + FILLING.repeat(PARAGRAPH_WORDS)),
            ),
            scrolledTo = "July",
        )

        val text = WebPage(page.nodes).wholeText(page.items.take(1), isAlone = true)

        assertTrue(text, text.orEmpty().startsWith("July 2013 It was made for Android phones, of which there were many"))
    }

    @Test
    fun `finds the article when the page itself is said to be off the screen`() {
        val page = browser(box("article", prose("First"), prose("Second")), scrolledTo = "First").nodes
        val gone = page.copy(nodes = listOf(page.nodes.first().copy(top = -900, bottom = -100, readable = false)) + page.nodes.drop(1))
        val picked = screenText(gone).items.filter { it.text.startsWith("First") }

        assertEquals(listOf("First", "Second"), WebPage(gone).wholeText(picked, isAlone = true).starts())
    }

    @Test
    fun `finds the article around a table in the middle of the screen, but no text among short ones`() {
        val rows = (1..20).map { box("row", box("cell", text("staticText", "Row $it"))) }
        val article = browser(box("article", prose("First", words = 150), box("table", *rows.toTypedArray()), prose("Second", words = 150)), scrolledTo = "Row 1")
        val headlines = browser(*(1..30).map { heading("Headline $it", "$SITE/$it") }.toTypedArray(), scrolledTo = "Headline 1")

        assertEquals(listOf("First", "Second"), WebPage(article.nodes).textAround().starts())
        assertNull(WebPage(headlines.nodes).textAround())
    }

    @Test
    fun `an email is everything in its box, however it is built, and not the next one`() {
        val page = screen(
            "com.google.android.gm",
            "android.webkit.WebView",
            box("genericContainer", prose("Earlier"), id = "m#msg-f:1-content"),
            box(
                "genericContainer",
                box("layoutTable", box("layoutTableCell", prose("First"))),
                box("layoutTable", box("layoutTableCell", text("staticText", "Read online"))),
                box("layoutTable", box("layoutTableCell", prose("Second"))),
                id = "m#msg-f:2-content",
            ),
            scrolledTo = "First",
        )

        val email = WebPage(page.nodes).wholePost(RulesPost(listOf("First"), "First", nodes = page.items.first { it.text.startsWith("First") }.nodes))

        assertEquals(listOf("First", "Read online", "Second"), email?.pieces.orEmpty().starts())
        assertEquals(listOf("First", "Second"), email?.text.starts())
        assertEquals(emptyList<String>(), email?.certain)
    }

    @Test
    fun `an article in an app ends where its comments start, and is certain`() {
        val page = screen(
            "com.linkedin.android",
            "android.widget.ScrollView",
            box("LinearLayout", prose("First"), prose("Second"), prose("Third"), text("TextView", "Comments"), box("RelativeLayout", prose("A comment"))),
            scrolledTo = "First",
        )

        val article = WebPage(page.nodes).wholePost(RulesPost(listOf("First"), "First", nodes = page.items.first { it.text.startsWith("First") }.nodes))

        assertEquals(listOf("First", "Second", "Third"), article?.text.starts())
        assertEquals(article?.pieces, article?.certain)
    }

    @Test
    fun `there is nothing to go on with when the text is not on the page`() {
        val page = browser(prose("First"), scrolledTo = "First")

        assertNull(WebPage(page.nodes).wholeText(listOf(ScreenTextItem("Elsewhere", 0, 100, nodes = listOf(900))), isAlone = true))
        assertNull(WebPage(page.nodes).wholePost(RulesPost(listOf("Elsewhere"), "Elsewhere", nodes = listOf(900))))
        assertNull(WebPage(screen(node("No page here"))).wholeText(page.items, isAlone = true))
    }

    /** How each piece of the text starts that the one starting with [picked] is part of. */
    private fun SavedPage.whole(picked: String, isAlone: Boolean): List<String> =
        WebPage(nodes).wholeText(items.filter { it.text.startsWith(picked) }, isAlone).starts()

    private fun String?.starts(): List<String> = orEmpty().split("\n\n").starts()

    private fun List<String>.starts(): List<String> = map { it.substringBefore(FILLING) }

    private fun comment(author: String, vararg paragraphs: String, words: Int = PARAGRAPH_WORDS) = box(
        "genericContainer",
        box("genericContainer", link(author, "$SITE/user/$author"), link("2 December 2026 at 10:04", "$SITE/comment/$author")),
        *paragraphs.map { prose(it, words) }.toTypedArray(),
    )

    private fun prose(start: String, words: Int = PARAGRAPH_WORDS) = text("paragraph", start + FILLING.repeat(words))

    private fun heading(text: String, address: String? = null) =
        if (address == null) text("heading", text) else box("heading", link(text, address))

    private fun link(text: String, address: String) = PageNode("link", link = address, inside = listOf(text("staticText", text)))

    private fun text(role: String, text: String) = PageNode(role, text)

    private fun box(role: String, vararg inside: PageNode, id: String? = null) = PageNode(role, id = id, inside = inside.toList())

    private fun browser(vararg inside: PageNode, scrolledTo: String) =
        screen("com.android.chrome", "android.webkit.WebView", *inside, scrolledTo = scrolledTo)

    /** What an app with this on a page would hand over, scrolled down to the text that starts with [scrolledTo]. */
    private fun screen(app: String, type: String, vararg inside: PageNode, scrolledTo: String): SavedPage {
        val nodes = mutableListOf<NodeText>()
        fun add(node: PageNode, top: Int, depth: Int): Int {
            val index = nodes.size
            nodes += node(node.text, top = top, depth = depth)
            val ownHeight = if (node.text == null) 0 else LINE + node.text.split(' ').size / WORDS_ON_A_LINE * LINE
            val bottom = node.inside.fold(top + ownHeight) { y, child -> add(child, y, depth + 1) }
            nodes[index] = nodes[index].copy(type = "android.view.View", role = node.role, id = node.id, link = node.link, bottom = bottom)
            return bottom
        }
        nodes += node(null, type = type, top = 0, bottom = HEIGHT)
        inside.fold(0) { y, node -> add(node, y, depth = 1) }

        val start = nodes.first { it.text?.startsWith(scrolledTo) == true }.top
        val scrolled = nodes.mapIndexed { i, node ->
            val top = node.top - start
            val bottom = node.bottom - start
            if (i == 0) node else node.copy(top = top, bottom = bottom, pageTop = top, pageBottom = bottom, beyond = bottom <= 0 || top >= HEIGHT)
        }
        return SavedPage(ScreenNodes(app, WIDTH, HEIGHT, scrolled))
    }

    private class PageNode(val role: String, val text: String? = null, val link: String? = null, val id: String? = null, val inside: List<PageNode> = emptyList())

    private class SavedPage(val nodes: ScreenNodes) {
        val items = screenText(nodes).items
    }

    private companion object {
        const val SITE = "https://example.com"
        const val FILLING = " word"
        const val PARAGRAPH_WORDS = 90
        const val WORDS_ON_A_LINE = 8
        const val LINE = 60
    }
}
