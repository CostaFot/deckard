package com.costafotiadis.deckard.slop

import com.costafotiadis.deckard.accessibility.ScreenText
import com.costafotiadis.deckard.accessibility.ScreenTextItem
import com.costafotiadis.deckard.net.model.ApiLabelled
import com.costafotiadis.deckard.net.model.ApiScreenAnswer
import com.costafotiadis.deckard.net.model.ApiScreenKind
import com.costafotiadis.deckard.net.model.ApiScreenKind.Chat
import com.costafotiadis.deckard.net.model.ApiScreenKind.Listing
import com.costafotiadis.deckard.net.model.ApiScreenKind.ManyTexts
import com.costafotiadis.deckard.net.model.ApiScreenKind.Notice
import com.costafotiadis.deckard.net.model.ApiScreenKind.OneText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class PostPickerPromptTest {

    private val longPost = "start " + "word ".repeat(300) + "right in here " + "word ".repeat(300) + "\n\nand the ending."

    @Test
    fun `numbers each piece with how long it is, how it starts and how it ends`() {
        val lines = PostPickerPrompt.question(listOf("Jane\u00A0 Smith\n", longPost)).lines()

        val squashed = longPost.replace(Regex("\\s+"), " ")
        assertEquals(listOf("1 | 2 words | Jane Smith", "2 | 607 words | ${squashed.take(240)}… … ${squashed.takeLast(120)}"), lines)
        assertFalse(lines.any { "right in here" in it })
    }

    @Test
    fun `says which pieces are buttons`() {
        assertEquals("1 | 2 words | Good book\n2 | button | Show more", PostPickerPrompt.question(listOf("Good book", "Show more"), buttons = setOf(1)))
    }

    @Test
    fun `picks the text covering the middle, or the one whose header does`() {
        val covering = screen("Brian's post" to 1000..1140, "Antoine's post" to 1150..1300, "Eva's post" to 1450..1600)
        assertEquals("Antoine's post", pick(covering, 1, 2, 3, kind = Listing))

        val header = screen("Brian's post" to 1000..1100, "Antoine" to 1150..1200, "Antoine's post" to 1450..1500, "Eva" to 1900..1950, "Eva's post" to 2000..2100)
        assertEquals("Antoine's post", pick(header, 1, 3, 5))
    }

    @Test
    fun `picks the text somebody points at`() {
        val screen = screen("Brian's post" to 400..700, "Antoine's post" to 1000..1300, "Eva's post" to 1450..1600)

        assertEquals("Brian's post", pick(screen.copy(middle = 650), 1, 2, 3, kind = Listing))
        assertEquals("Eva's post", pick(screen.copy(middle = 1500), 1, 2, 3, kind = Listing))
    }

    @Test
    fun `picks the text above when the next one's header starts below the middle`() {
        val screen = screen("Brian's post" to 800..900, "Antoine" to 1300..1400, "Antoine's post" to 1600..1700)

        assertEquals("Brian's post", pick(screen, 1, 3))
    }

    @Test
    fun `picks the first text when they all start below the middle`() {
        assertEquals("The post", pick(screen("Search" to 100..160, "Jane" to 1700..1760, "The post" to 1900..1960), 3))
    }

    @Test
    fun `hands the text back untouched, with the pieces that follow each other joined`() {
        val screen = screen("Jane" to 100..160, longPost to 200..800, "part two" to 900..960, "Like" to 1000..1060, "Another post" to 1900..1960)

        assertEquals("$longPost\n\npart two", pick(screen, 5, 3, 2, 2))
    }

    @Test
    fun `everything belongs together on a screen with one text, and nothing does in a list`() {
        val screen = screen("The title" to 200..300, "A caption" to 310..350, "First half" to 400..1100, "second half" to 1110..1300)

        assertEquals("The title\n\nFirst half\n\nsecond half", pick(screen, 1, 3, 4, kind = OneText))
        assertEquals("second half", pick(screen, 1, 3, 4, kind = Listing))
    }

    @Test
    fun `every message in a chat stands alone, and the order they come in does not matter`() {
        val screen = screen("the last one" to 2000..2100, "the long one" to 1240..1990, "the first one" to 1130..1190)

        assertEquals("the long one", pick(screen, 1, 2, 3, kind = Chat))
        assertEquals("the first one", pick(screen("later" to 1900..2000, "the first one" to 1700..1800), 1, 2, kind = Chat))
    }

    @Test
    fun `cuts a text out of the labels around it and leaves it as it was`() {
        val card = "From travel, Lost in Rome, We landed\u00A0at  noon and\nnever went back, 12 upvotes"

        assertEquals("We landed\u00A0at  noon and\nnever went back", cut(card, "we landed at noon", "and never went back"))
        assertEquals("We landed\u00A0at  noon and\nnever went back", cut(card, "We landed at noon or so", "so I never went back"))
    }

    @Test
    fun `keeps all of a labelled text when the words it was given are not in it`() {
        val card = "From travel, We landed at noon, 12 upvotes"

        assertEquals(card, cut(card, "Somewhere else entirely", "nothing like it"))
        assertEquals(card, cut(card, "", "…"))
        assertEquals(card, cut(card, "at noon, 12 upvotes", "From travel, We"))
    }

    @Test
    fun `a labelled piece is a text of its own, whether or not it is also among the pieces`() {
        val screen = screen("by A, one, 2 likes" to 1000..1100, "by B, two, 3 likes" to 1150..1300)
        val answer = ApiScreenAnswer(ManyTexts, emptyList(), listOf(1), listOf(ApiLabelled(1, "one", "one"), ApiLabelled(2, "two", "two")))

        assertEquals("two", PostPickerPrompt.textInTheMiddle(answer, screen)?.text)
    }

    @Test
    fun `labels are for apps, and a web page has none`() {
        val screen = ScreenText(listOf(ScreenTextItem("The post", 800, 1100, inPage = true), ScreenTextItem("and more of it", 1150, 1300, inPage = true)), 2400)
        val answer = ApiScreenAnswer(OneText, emptyList(), listOf(1), listOf(ApiLabelled(2, "more of", "of it")))

        assertEquals("The post\n\nand more of it", PostPickerPrompt.textInTheMiddle(answer, screen)?.text)
    }

    @Test
    fun `a piece known to be whole is never joined with another or cut`() {
        val screen = ScreenText(
            items = listOf(
                ScreenTextItem("Thanks for coming, we hope to see you again", 600, 750),
                ScreenTextItem("Great stay. The room was quiet", 1150, 1350, isWhole = true),
                ScreenTextItem("Thank you for your review", 1500, 1600),
            ),
            height = 2400,
        )
        val label = ApiLabelled(2, "The room was", "was quiet")

        assertEquals("Great stay. The room was quiet", pick(screen, 1, 2, 3, kind = OneText))
        assertEquals("Great stay. The room was quiet", PostPickerPrompt.textInTheMiddle(ApiScreenAnswer(ManyTexts, emptyList(), emptyList(), listOf(label)), screen)?.text)
    }

    @Test
    fun `no text when the middle is a notice with the text behind it`() {
        val screen = screen("We use cookies" to 1000..1150, "Accept" to 1300..1400, "The post" to 700..1100, "more of it" to 1350..2300)

        assertNull(pick(screen, 3, 4, notice = listOf(1, 2)))
        assertEquals("The post\n\nmore of it", pick(screen, 3, 4))
    }

    @Test
    fun `what it names as part of a notice is no text`() {
        val screen = screen("Maybe later" to 100..200, "Please give" to 350..500, "The post" to 1000..1400)
        val picked = PostPickerPrompt.textInTheMiddle(ApiScreenAnswer(OneText, listOf(1, 2), listOf(2, 3), emptyList()), screen)

        assertEquals("The post", picked?.text)
        assertEquals(listOf("Maybe later", "Please give"), picked?.notice?.map { it.text })
    }

    @Test
    fun `a notice away from the middle or in between two paragraphs hides nothing`() {
        val atTheEdges = screen("Get our app" to 0..200, "The post" to 210..2300, "We use cookies" to 1900..2100, "Accept" to 2150..2300)
        assertEquals("The post", pick(atTheEdges, 2, notice = listOf(1, 3, 4)))

        val inBetween = screen("The post" to 300..1000, "Get our letters" to 1050..1150, "Subscribe" to 1200..1300, "more of it" to 1350..2300)
        assertEquals("The post\n\nmore of it", pick(inBetween, 1, 4, kind = OneText, notice = listOf(2, 3)))
    }

    @Test
    fun `no pieces when it names nothing or nothing real, unless a notice is all there is`() {
        val screen = screen("Jane" to 100..160, "Like" to 200..260)

        assertEquals("", pick(screen))
        assertEquals("", pick(screen, 0))
        assertEquals("", pick(screen, 7, -1))
        assertNull(pick(screen, kind = Notice))
    }

    @Test
    fun `a button is not a text when it is named as one, and no part of the text next to it`() {
        val review = ScreenTextItem("The review", 500, 900, inPage = true)
        val more = ScreenTextItem("Show more", 900, 960, inPage = true, isButton = true)
        val like = ScreenTextItem("Like", 1180, 1240, inPage = true, isButton = true)
        val screen = ScreenText(listOf(review, more, ScreenTextItem("5 likes", 1000, 1050, inPage = true), like), height = 2400)

        val picked = PostPickerPrompt.textInTheMiddle(ApiScreenAnswer(ManyTexts, emptyList(), listOf(1, 2, 4), emptyList()), screen)
        assertEquals(PickedText(listOf(review), isAlone = false), picked)
    }

    @Test
    fun `says which nodes the text is made of and whether it is the only one`() {
        val jane = ScreenTextItem("Jane", 1000, 1050, nodes = listOf(3), inPage = true)
        val post = ScreenTextItem("The post", 1100, 1300, nodes = listOf(5, 6), inPage = true)
        val screen = ScreenText(listOf(jane, post), height = 2400)

        assertEquals(PickedText(listOf(post), isAlone = false), PostPickerPrompt.textInTheMiddle(ApiScreenAnswer(ManyTexts, emptyList(), listOf(2), emptyList()), screen))
        assertEquals(PickedText(listOf(post), isAlone = true), PostPickerPrompt.textInTheMiddle(ApiScreenAnswer(OneText, emptyList(), listOf(2), emptyList()), screen))
    }

    private fun pick(screen: ScreenText, vararg pieces: Int, kind: ApiScreenKind = ManyTexts, notice: List<Int> = emptyList()) =
        PostPickerPrompt.textInTheMiddle(ApiScreenAnswer(kind, notice, pieces.toList(), emptyList()), screen)?.text

    private fun cut(text: String, first: String, last: String) =
        PostPickerPrompt.textInTheMiddle(ApiScreenAnswer(ManyTexts, emptyList(), listOf(1), listOf(ApiLabelled(1, first, last))), screen(text to 1000..1300))?.text

    private fun screen(vararg pieces: Pair<String, IntRange>) =
        ScreenText(pieces.map { (text, rows) -> ScreenTextItem(text, rows.first, rows.last) }, height = 2400)
}
