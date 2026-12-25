package com.costafotiadis.deckard.accessibility

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
    fun `tells a question, an answer and a comment apart by the name and the date that each of them has`() {
        val question = box("section", prose("Question"), prose("More of it"), *signed("jane"), box("list", remark("Remark one", "mary"), remark("Remark two", "anna")))
        val answer = box("section", prose("Answer"), prose("Rest of it"), *signed("john"), box("list", remark("Reply one", "jane"), remark("Reply two", "john")))
        val answers = box("section", heading("2 Answers"), answer, box("section", prose("Last answer"), *signed("anna")))
        fun wholeOf(start: String, isAlone: Boolean) = browser(box("landmark", question, answers), scrolledTo = start, at = MIDDLE).whole(start, isAlone)

        for (isAlone in listOf(true, false)) {
            assertEquals(listOf("Question", "More of it"), wholeOf("Question", isAlone))
            assertEquals(listOf("Answer", "Rest of it"), wholeOf("Rest of it", isAlone))
            assertEquals(listOf("Reply one"), wholeOf("Reply one", isAlone))
            assertEquals(listOf("Last answer"), wholeOf("Last answer", isAlone))
        }
    }

    @Test
    fun `takes the only comment on an answer for a post of its own`() {
        val answer = { start: String, author: String, reply: String -> box("section", prose(start), *signed(author), box("list", remark(reply, "mary"))) }
        val answers = box("section", answer("Answer", "john", "Reply one"), answer("Last answer", "anna", "Reply two"))
        fun wholeOf(start: String) = browser(box("landmark", answers), scrolledTo = start).whole(start, isAlone = true)

        assertEquals(listOf("Answer"), wholeOf("Answer"))
        assertEquals(listOf("Reply one"), wholeOf("Reply one"))
    }

    @Test
    fun `a label around a part of the page does not stand for everything in it`() {
        val page = browser(
            PageNode("landmark", "questions and answers", inside = listOf(comment("jane", "First"), comment("john", "Second", words = 200))),
            scrolledTo = "questions",
        )
        val picked = page.items.filter { it.text.startsWith("questions") || it.text.startsWith("First") }

        assertEquals(2, picked.size)
        assertEquals(listOf("First"), WebPage(page.nodes).wholeText(picked, isAlone = true).starts())
    }

    @Test
    fun `takes the post in the middle when more than one was picked`() {
        val page = browser(
            box("section", box("section", prose("First"), *signed("jane")), box("section", prose("Second", words = 200), *signed("john"))),
            scrolledTo = "First",
        )
        val both = page.items.filter { it.text.startsWith("First") || it.text.startsWith("Second") }

        assertEquals(listOf("Second"), WebPage(page.nodes).wholeText(both, isAlone = true).starts())
    }

    @Test
    fun `says where the text is on the screen, without the others that were picked`() {
        val page = browser(
            box("section", box("section", prose("First"), *signed("jane")), box("section", prose("Second", words = 200), prose("Third", words = 200), *signed("john"))),
            scrolledTo = "First",
        )
        val both = page.items.filter { it.text.startsWith("First") || it.text.startsWith("Second") }
        val (first, second) = both

        val judged = WebPage(page.nodes).wholeText(both, isAlone = true)?.place
        assertEquals(TextPlace(ScreenBox(0, second.top, WIDTH, HEIGHT), goesOnBelow = true), judged)
        assertEquals(TextPlace(ScreenBox(0, first.top, WIDTH, first.bottom)), WebPage(page.nodes).wholeText(listOf(first), isAlone = true)?.place)
    }

    @Test
    fun `judges all of a review that is cut short, and says where the part of it is that can be seen`() {
        val page = browser(
            box("section", box("section", box("section", prose("First"), prose("Second"), prose("Third")), *signed("jane")), box("section", prose("Another"), *signed("john"))),
            scrolledTo = "First",
            at = MIDDLE,
        )
        val (first, second, third) = listOf("First", "Second", "Third").map { start -> page.nodes.nodes.indexOfFirst { it.text?.startsWith(start) == true } }
        val nodes = page.nodes.nodes
        val moved = nodes[third].bottom - nodes[second].top - LINE
        val cut = page.nodes.copy(
            nodes = nodes.mapIndexed { i, node ->
                when {
                    i == first - 1 -> node.copy(bottom = nodes[second].top + LINE, pageBottom = nodes[second].top + LINE)
                    i == third -> node.copy(beyond = true)
                    i > third -> node.copy(top = node.top - moved, bottom = node.bottom - moved, pageTop = node.pageTop - moved, pageBottom = node.pageBottom - moved, beyond = node.top - moved >= HEIGHT)
                    else -> node
                }
            },
        )
        val picked = screenText(cut).items.filter { it.text.startsWith("First") || it.text.startsWith("Second") }

        val review = WebPage(cut).wholeText(picked, isAlone = false)
        assertEquals(listOf("First", "Second", "Third"), review.starts())
        assertEquals(TextPlace(ScreenBox(0, MIDDLE, WIDTH, nodes[second].top + LINE), goesOnBelow = true), review?.place)
    }

    @Test
    fun `takes every line of a review that its author broke into lines`() {
        val review = typed(line("First"), line("Small Gods", words = 0), line("Second"), link("the one before it", "$SITE/book/1"), line("Do not go gentle into that good night", words = 0), line("Third"))
        val page = browser(
            box("section", box("section", review, *signed("jane")), box("section", typed(line("Another"), line("Last")), *signed("john"))),
            scrolledTo = "First",
        )

        for (start in listOf("First", "Second", "Third")) {
            assertEquals(
                listOf("First", "Small Gods", "Second", "Do not go gentle into that good night", "Third"),
                page.whole(start, isAlone = false),
            )
        }
    }

    @Test
    fun `what the site asks below the lines of a review is not part of it`() {
        val question = text("paragraph", "What did you think of this review?")
        val page = browser(
            box("section", box("section", typed(line("First"), line("Second"), question), *signed("jane")), box("section", typed(line("Another")), *signed("john"))),
            scrolledTo = "First",
        )

        assertEquals(listOf("First", "Second"), page.whole("First", isAlone = false))
    }

    @Test
    fun `takes the review that the middle of the screen is in when only the next one was picked`() {
        val tags = (1..20).map { link("Tag $it", "$SITE/tag/$it") }.toTypedArray()
        val page = browser(
            box("section", box("section", prose("First"), *tags, *signed("jane")), box("section", prose("Second", words = 200), *signed("john"))),
            scrolledTo = "First",
        )

        assertEquals(listOf("First"), page.whole("Second", isAlone = false))
    }

    @Test
    fun `takes the text of a review that shows only a picture of it`() {
        val picture = box("section", *(1..40).map { box("image") }.toTypedArray(), text("image", "A cat" + FILLING.repeat(300)))
        val page = browser(
            box("section", box("section", prose("First"), *signed("jane")), box("section", picture, prose("Second"), prose("Third"), *signed("john"))),
            scrolledTo = "First",
        )

        assertEquals(listOf("Second", "Third"), page.whole("First", isAlone = false))
    }

    @Test
    fun `says that a text ends where a notice lies over it`() {
        val page = browser(box("main", prose("First", words = 400)), cookies(), scrolledTo = "First").withDialogFrom(1700)
        val (text, notice) = listOf(page.startingWith("First"), page.startingWith("Cookies", "Accept"))

        assertEquals(HEIGHT, WebPage(page.nodes).wholeText(text, isAlone = true)?.place?.text?.bottom)
        assertEquals(1700, WebPage(page.nodes).wholeText(text, isAlone = true, notice)?.place?.text?.bottom)
        assertEquals(1700, WebPage(page.nodes).textAround(notice)?.place?.text?.bottom)
    }

    @Test
    fun `a notice lies over a text that says something about cookies itself`() {
        val video = box("section", text("staticText", "By clicking to watch this video, you agree to our privacy policy"))
        val page = browser(box("main", prose("First"), video, prose("Second", words = 400)), cookies(), scrolledTo = "First").withDialogFrom(1700)
        val (text, notice) = listOf(page.startingWith("First", "Second"), page.startingWith("By clicking", "Cookies", "Accept"))

        assertEquals(1700, WebPage(page.nodes).wholeText(text, isAlone = true, notice)?.place?.text?.bottom)
    }

    @Test
    fun `the first few lines of a text can be all that a notice leaves of it`() {
        val page = browser(box("main", prose("First", words = 20), prose("Second", words = 400)), cookies(), scrolledTo = "First").withDialogFrom(200)
        val (text, notice) = listOf(page.startingWith("First", "Second"), page.startingWith("Cookies", "Accept"))

        assertEquals(TextPlace(ScreenBox(0, 0, WIDTH, 3 * LINE), goesOnBelow = true), WebPage(page.nodes).wholeText(text, isAlone = true, notice)?.place)
    }

    @Test
    fun `when a notice hides all of a text, its place is that of what goes with it`() {
        val page = browser(box("main", box("figure", text("staticText", "A dog on a beach at noon")), prose("First", words = 400)), cookies(), scrolledTo = "A dog")
            .withDialogFrom(LINE)
        val (caption, text, notice) = listOf(page.startingWith("A dog"), page.startingWith("First"), page.startingWith("Cookies", "Accept"))
        val whole = WebPage(page.nodes).wholeText(caption + text, isAlone = true, notice)

        assertEquals(listOf("First"), whole.starts())
        assertEquals(caption.single().place?.copy(goesOnBelow = true), whole?.place)
        assertNull(WebPage(page.nodes).wholeText(text, isAlone = true, notice)?.place)
    }

    @Test
    fun `knows that a text starts above the screen and goes on below it, also when no paragraph of it is cut off`() {
        val article = box("article", prose("First"), prose("Second"), *Array(5) { prose("Part $it") })
        val top = browser(article, scrolledTo = "First")
        val middle = browser(article, scrolledTo = "Second")
        fun placeOf(page: SavedPage, start: String) = WebPage(page.nodes).wholeText(page.items.filter { it.text.startsWith(start) }, isAlone = true)?.place

        assertEquals(listOf(false, true), placeOf(top, "First").let { listOf(it?.startsAbove, it?.goesOnBelow) })
        assertEquals(listOf(true, true), placeOf(middle, "Second").let { listOf(it?.startsAbove, it?.goesOnBelow) })
    }

    @Test
    fun `does not take the two halves of an article for posts when there is a card with a date in each`() {
        val card = { title: String -> box("genericContainer", link(title, "$SITE/card"), text("staticText", "2 December 2026")) }
        val page = browser(
            box("article", box("section", prose("First"), card("One card")), box("section", prose("Second"), card("Another card"))),
            scrolledTo = "First",
        )

        assertEquals(listOf("First", "Second"), page.whole("First", isAlone = true))
    }

    @Test
    fun `takes articles side by side for posts, also when one of them is a line and no more`() {
        val page = browser(
            box("main", box("article", text("paragraph", "How do I do this")), box("article", prose("First")), box("article", prose("Second"))),
            scrolledTo = "How",
        )
        val both = page.items.filter { it.text.startsWith("How") || it.text.startsWith("First") }

        assertEquals(listOf("First"), WebPage(page.nodes).wholeText(both, isAlone = true).starts())
        assertEquals(listOf("How do I do this"), page.whole("How", isAlone = true))
    }

    @Test
    fun `takes a button with all of a review in it for a post`() {
        val review = { text: String -> box("button", text("staticText", "Posted: 11 June, 2017"), prose(text), text("staticText", "17 people found this funny")) }
        val page = browser(box("main", review("First"), review("Second")), scrolledTo = "First", at = MIDDLE)
        val picked = page.items.filterNot { it.text.startsWith("Second") }

        assertEquals(listOf("First"), WebPage(page.nodes).wholeText(picked, isAlone = false).starts())
    }

    @Test
    fun `starts a post at the date above it when that was picked along with it`() {
        val date = { time: String -> box("section", link("23 December 2026 at $time", "$SITE/$time")) }
        val page = browser(box("main", prose("First"), date("11:47"), prose("Second"), date("09:12"), prose("Third")), scrolledTo = "23 December 2026 at 11:47")
        val picked = page.items.filter { it.text.endsWith("11:47") || it.text.startsWith("Second") }

        assertEquals(2, picked.size)
        assertEquals(listOf("Second"), WebPage(page.nodes).wholeText(picked, isAlone = true).starts())
    }

    @Test
    fun `nothing of a notice is in the text, not even what is off the screen`() {
        val notice = box("section", prose("Please"), prose("Give"), box("section", text("staticText", "Maybe later")))
        val page = browser(box("main", notice, box("section", prose("First", words = 20))), scrolledTo = "Maybe later")
        val (button, text) = listOf("Maybe later", "First").map { start -> page.items.filter { it.text.startsWith(start) } }

        assertEquals(listOf("Please", "Give", "Maybe later", "First"), WebPage(page.nodes).wholeText(text, isAlone = true).starts())
        assertEquals(listOf("First"), WebPage(page.nodes).wholeText(text, isAlone = true, notice = button).starts())
    }

    @Test
    fun `a notice takes no more than itself out of a box with the rest of the article in it`() {
        val signUp = box("section", prose("Subscribe", words = 20))
        val page = browser(
            box("article", box("section", prose("First")), box("section", signUp, prose("Second", words = 250), prose("Third", words = 250))),
            scrolledTo = "First",
        )
        val (text, notice) = listOf("First", "Subscribe").map { start -> page.items.filter { it.text.startsWith(start) } }

        assertEquals(listOf("First", "Second", "Third"), WebPage(page.nodes).wholeText(text, isAlone = true, notice).starts())
    }

    @Test
    fun `the title of a notice is not the text when it was taken for it`() {
        val notice = box("section", text("staticText", "The internet is changing."), prose("Please"), box("button", text("staticText", "Donate")))
        val page = browser(box("main", notice, box("section", prose("First", words = 20))), scrolledTo = "The internet")
        val title = page.items.filter { it.text.startsWith("The internet") }
        val lines = page.items.filter { it.text.startsWith("Please") || it.text == "Donate" }

        assertEquals(listOf("Please", "First"), WebPage(page.nodes).wholeText(title, isAlone = true).starts())
        assertNull(WebPage(page.nodes).wholeText(title, isAlone = true, notice = lines))
    }

    @Test
    fun `a notice is not the text around the middle of the screen either`() {
        val page = browser(box("main", box("section", prose("Please", words = 150), prose("Give", words = 150))), scrolledTo = "Please")

        assertEquals(listOf("Please", "Give"), WebPage(page.nodes).textAround().starts())
        assertNull(WebPage(page.nodes).textAround(notice = page.items))
    }

    @Test
    fun `goes on past a paragraph that is a few links and nothing else`() {
        val links = box("paragraph", link("One talk about something or other", "$OTHER_SITE/one"), text("staticText", " | "), link("Another talk", "$OTHER_SITE/two"))
        val page = browser(box("article", prose("First"), links, prose("Second")), scrolledTo = "First")

        assertEquals(listOf("First", "Second"), page.whole("First", isAlone = false))
    }

    @Test
    fun `takes all of a round-up, where every heading leads to a story on the same site`() {
        val part = { title: String, text: String -> box("genericContainer", heading(title, "$SITE/$title"), prose(text)) }
        val page = browser(
            box("main", heading("The year"), text("staticText", "17 December 2026"), part("one", "First"), part("two", "Second"), part("three", "Third")),
            scrolledTo = "Second",
        )

        assertEquals(listOf("First", "Second", "Third"), page.whole("Second", isAlone = true).filterNot { it in listOf("one", "two", "three") })
    }

    @Test
    fun `ends a post at the title of the next one when each is in a box with a date`() {
        val post = { title: String, text: String -> box("genericContainer", heading(title, "$SITE/$title"), text("staticText", "17 December 2026"), prose(text)) }
        val page = browser(box("main", post("one", "First"), post("two", "Second"), post("three", "Third")), scrolledTo = "Second")

        assertEquals(listOf("Second"), page.whole("Second", isAlone = true))
    }

    @Test
    fun `keeps the entries of a list of links apart, wherever they lead`() {
        val entry = { title: String, text: String -> arrayOf(box("term", link(title, "$OTHER_SITE/$title")), box("definition", prose(text, words = 200))) }
        val page = browser(box("definitionList", *entry("one", "First"), *entry("two", "Second")), scrolledTo = "First")
        val both = page.items.filter { it.text.startsWith("First") || it.text.startsWith("Second") }

        assertEquals(listOf("First"), WebPage(page.nodes).wholeText(both, isAlone = true).starts())
    }

    @Test
    fun `keeps to the text in the middle when the pieces turn out to be of two`() {
        val page = browser(comment("jane", "First", words = 20), comment("john", "Second", words = 200), scrolledTo = "First")
        val onScreen = page.items.filter { it.text.startsWith("First") || it.text.startsWith("Second") }

        assertEquals(listOf("Second"), WebPage(page.nodes).wholeText(onScreen, isAlone = false).starts())
    }

    @Test
    fun `the button to see more is no part of the text it lies over`() {
        val review = box("section", text("genericContainer", "It rained for most of the day we were there. ".repeat(8)), box("button", text("staticText", "Show more")))
        val page = browser(box("main", review), scrolledTo = "It rained")
        val picked = page.items.filter { it.text.startsWith("It rained") }

        assertEquals(1, picked.size)
        assertFalse(picked.single().text.endsWith("Show more"))
        assertFalse(WebPage(page.nodes).wholeText(picked, isAlone = false)?.text.orEmpty().endsWith("Show more"))
    }

    @Test
    fun `puts a paragraph back together that is cut up at its links`() {
        val page = browser(
            box("article", box("paragraph", text("staticText", "It says "), link("on this page", "$SITE/page"), text("staticText", " that it rained for most of the day")), prose("Second")),
            scrolledTo = "Second",
        )

        val text = WebPage(page.nodes).wholeText(page.items.filter { it.text.startsWith("Second") }, isAlone = true)?.text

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

        val text = WebPage(page.nodes).wholeText(page.items.take(1), isAlone = true)?.text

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
    fun `keeps to the text somebody points at when the pieces turn out to be of two`() {
        val page = browser(comment("jane", "First", words = 20), comment("john", "Second", words = 200), scrolledTo = "First")
        val onScreen = page.startingWith("First", "Second")
        val pointed = page.nodes.copy(pointedAt = ScreenPoint(WIDTH / 2, onScreen.first().top + 10))

        assertEquals(listOf("First"), WebPage(pointed).wholeText(onScreen, isAlone = false).starts())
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

    private fun SavedPage.startingWith(vararg starts: String): List<ScreenTextItem> = items.filter { item -> starts.any(item.text::startsWith) }

    /** This page with the dialog at the end of it over the screen instead, from [top] down. */
    private fun SavedPage.withDialogFrom(top: Int): SavedPage {
        val dialog = nodes.nodes.indexOfFirst { it.role == "dialog" }
        val up = nodes.nodes[dialog].bottom - HEIGHT
        return SavedPage(
            nodes.copy(
                nodes = nodes.nodes.mapIndexed { i, node ->
                    when {
                        i < dialog -> node
                        i == dialog -> node.copy(top = top, bottom = HEIGHT, pageTop = top, pageBottom = HEIGHT, beyond = false)
                        else -> node.copy(top = node.top - up, bottom = node.bottom - up, pageTop = node.pageTop - up, pageBottom = node.pageBottom - up, beyond = false)
                    }
                },
            ),
        )
    }

    private fun PageText?.starts(): List<String> = this?.text.starts()

    private fun String?.starts(): List<String> = orEmpty().split("\n\n").starts()

    private fun List<String>.starts(): List<String> = map { it.substringBefore(FILLING) }

    private fun comment(author: String, vararg paragraphs: String, words: Int = PARAGRAPH_WORDS) = box(
        "genericContainer",
        box("genericContainer", link(author, "$SITE/user/$author"), link("2 December 2026 at 10:04", "$SITE/comment/$author")),
        *paragraphs.map { prose(it, words) }.toTypedArray(),
    )

    /** What Stack Overflow has below a post. */
    private fun signed(author: String) = arrayOf(
        box("button", text("staticText", "Share")),
        box("section", text("staticText", "answered 2 December 2026 at 10:04"), link(author, "$SITE/user/$author")),
    )

    private fun cookies() = box("dialog", prose("Cookies", words = 20), box("button", text("staticText", "Accept")))

    private fun remark(start: String, author: String) = box("listitem", prose(start), box("section", link(author, "$SITE/user/$author"), text("staticText", "2 December 2026 at 10:04")))

    private fun prose(start: String, words: Int = PARAGRAPH_WORDS) = text("paragraph", start + FILLING.repeat(words))

    /** What somebody typed into a box, as a site shows it: line after line with breaks between them, and no paragraphs. */
    private fun typed(vararg lines: PageNode) =
        box("genericContainer", *lines.flatMap { listOf(it, text("lineBreak", "\n"), text("lineBreak", "\n")) }.toTypedArray())

    private fun line(start: String, words: Int = PARAGRAPH_WORDS) = text("staticText", start + FILLING.repeat(words))

    private fun heading(text: String, address: String? = null) =
        if (address == null) text("heading", text) else box("heading", link(text, address))

    private fun link(text: String, address: String) = PageNode("link", link = address, inside = listOf(text("staticText", text)))

    private fun text(role: String, text: String) = PageNode(role, text)

    private fun box(role: String, vararg inside: PageNode, id: String? = null) = PageNode(role, id = id, inside = inside.toList())

    private fun browser(vararg inside: PageNode, scrolledTo: String, at: Int = 0) =
        screen("com.android.chrome", "android.webkit.WebView", *inside, scrolledTo = scrolledTo, at = at)

    /** What an app with this on a page would hand over, scrolled until the text that starts with [scrolledTo] is [at] this height. */
    private fun screen(app: String, type: String, vararg inside: PageNode, scrolledTo: String, at: Int = 0): SavedPage {
        val nodes = mutableListOf<NodeText>()
        fun add(node: PageNode, top: Int, depth: Int): Int {
            val index = nodes.size
            nodes += node(node.text, top = top, depth = depth)
            val ownHeight = if (node.text == null) 0 else LINE + node.text.split(' ').size / WORDS_ON_A_LINE * LINE
            val bottom = node.inside.fold(top + ownHeight) { y, child -> add(child, y, depth + 1) }
            val type = if (node.role == "button") "android.widget.Button" else "android.view.View"
            nodes[index] = nodes[index].copy(type = type, role = node.role, id = node.id, link = node.link, bottom = bottom)
            return bottom
        }
        nodes += node(null, type = type, top = 0, bottom = HEIGHT)
        inside.fold(0) { y, node -> add(node, y, depth = 1) }

        val start = nodes.first { it.text?.startsWith(scrolledTo) == true }.top - at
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
        const val OTHER_SITE = "https://example.org"
        const val FILLING = " word"
        const val PARAGRAPH_WORDS = 90
        const val WORDS_ON_A_LINE = 8
        const val LINE = 60

        /** Where a text starts that the middle of the screen is in. */
        const val MIDDLE = 1100
    }
}
