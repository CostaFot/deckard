package com.costafotiadis.deckard.slop

import com.costafotiadis.common.result.Result
import com.costafotiadis.deckard.accessibility.NodeText
import com.costafotiadis.deckard.accessibility.PageReader
import com.costafotiadis.deckard.accessibility.PostReader
import com.costafotiadis.deckard.accessibility.RulesPost
import com.costafotiadis.deckard.accessibility.ScreenBox
import com.costafotiadis.deckard.accessibility.ScreenNodes
import com.costafotiadis.deckard.accessibility.ScreenText
import com.costafotiadis.deckard.accessibility.ScreenTextCapturer
import com.costafotiadis.deckard.accessibility.ScreenTextItem
import com.costafotiadis.deckard.accessibility.TextPlace
import com.costafotiadis.deckard.accessibility.VideoInFront
import com.costafotiadis.deckard.accessibility.VideoScript
import com.costafotiadis.deckard.accessibility.WebPage
import com.costafotiadis.deckard.net.ServiceFailure
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class PickedPostScreenTextReaderTest {

    private val capturer = ScreenTextCapturer()
    private val picker = FakePicker()
    private val mode = MutableStateFlow(FindMode.RulesAndFinder)
    private val limit = MutableStateFlow(CheckLimit.FiveThousand)
    private val reader = PickedPostScreenTextReader(
        capturer,
        picker,
        mockk<FindModeStore> { every { selected } returns mode },
        mockk<CheckLimitStore> { every { selected } returns limit },
    )
    private val order = mutableListOf<String>()

    @Test
    fun `hands back the picked post, with the screen released before Claude is asked`() = runTest {
        givenScreen(ANY_APP)

        val result = reader.read { order += "released" }

        assertEquals(ScreenReadResult.Text("Picked"), result)
        assertEquals(listOf("captured", "released", "asked about the screen"), order)
    }

    @Test
    fun `says where the post is before Claude is asked when the rules know`() = runTest {
        val post = RulesPost(listOf("Jane", "The post"), "The post", place = PLACE)
        givenScreen(ANY_APP.copy(hasRules = true, post = post))

        assertEquals(listOf("captured", "released", "found at 10", "asked about [Jane, The post]"), orderOfReading())
    }

    @Test
    fun `says where the post is once Claude has picked it`() = runTest {
        givenScreen(ANY_APP)
        picker.picked = Result.Success(PickedText(listOf(ScreenTextItem("Picked", 10, 90, place = PLACE)), isAlone = false))

        assertEquals(listOf("captured", "released", "asked about the screen", "found at 10"), orderOfReading())
    }

    @Test
    fun `says where the text of a page is that gets judged, and not where all is that Claude picked`() = runTest {
        givenScreen(ANY_APP.copy(rest = PageReader { PAGE.also { order += "read on" } }))
        val (notice, text) = PARAGRAPHS.take(2).mapIndexed { i, paragraph -> ScreenTextItem(paragraph, 0, 90, nodes = listOf(i + 1), place = PLACE) }

        picker.picked = Result.Success(PickedText(listOf(text), isAlone = true, listOf(notice)))
        assertEquals("found at 30", orderOfReading().last())

        picker.picked = Result.Success(PickedText(emptyList(), isAlone = false, listOf(notice)))
        assertEquals("found at 30", orderOfReading().last())

        picker.picked = Result.Success(PickedText(listOf(ScreenTextItem("On no page", 0, 90, nodes = listOf(9), place = PLACE)), isAlone = true))
        assertEquals("found at 10", orderOfReading().last())
    }

    @Test
    fun `says nothing about where a text is that is behind a notice`() = runTest {
        val (text, notice) = PARAGRAPHS.take(2).mapIndexed { i, paragraph -> ScreenTextItem(paragraph, 0, 90, nodes = listOf(i + 1), place = PLACE) }
        val page = WebPage(ScreenNodes("com.android.chrome", 100, 100, listOf(page(), paragraph(0, text.text), paragraph(0, notice.text))))
        givenScreen(ANY_APP.copy(rest = PageReader { page }))
        picker.picked = Result.Success(PickedText(listOf(text), isAlone = true, listOf(notice)))

        assertEquals(listOf("captured", "released", "asked about the screen"), orderOfReading())
    }

    @Test
    fun `says nothing about where a post is that goes past under him`() = runTest {
        val post = RulesPost(listOf("The post"), "The post", certain = listOf("The post"), place = PLACE)
        val long = ANY_APP.copy(hasRules = true, post = post, long = PostReader { post })

        givenScreen(long.copy(isLongInSight = true))
        assertEquals(listOf("captured", "released"), orderOfReading())

        givenScreen(long)
        assertEquals(listOf("captured", "released", "found at 10"), orderOfReading())
    }

    @Test
    fun `leaves out what Claude says is not part of a post the rules found`() = runTest {
        givenScreen(ANY_APP.copy(hasRules = true, post = RulesPost(listOf("Jane", "A title", "The post"), "The post")))

        assertText("A title\n\nThe post")
        assertEquals(listOf("captured", "asked about [Jane, A title, The post]"), order)
    }

    @Test
    fun `keeps to the rules when that is the choice, but only where there are any`() = runTest {
        mode.value = FindMode.Rules

        givenScreen(KNOWN_APP)
        assertText("The post")
        assertEquals(listOf("captured"), order)

        givenScreen(ANY_APP)
        assertText("Picked")
    }

    @Test
    fun `never shows Claude an app with rules when the choice is to keep to them`() = runTest {
        givenScreen(ANY_APP.copy(hasRules = true))

        mode.value = FindMode.Rules
        assertUnavailable(ScreenReadFailure.NoPostFound)
        assertEquals(listOf("captured"), order)

        mode.value = FindMode.RulesAndFinder
        assertText("Picked")
        assertEquals("asked about the screen", order.last())
    }

    @Test
    fun `leaves the rules out of it when Claude is to take the wheel`() = runTest {
        mode.value = FindMode.FinderOnly
        givenScreen(KNOWN_APP.copy(post = KNOWN_APP.post?.copy(place = PLACE)))

        assertText("Picked")
        assertEquals(listOf("captured", "released", "asked to think about the screen"), orderOfReading())

        givenScreen(ANY_APP)
        assertEquals(listOf("captured", "released", "asked about the screen"), orderOfReading())

        picker.isReady = false
        assertUnavailable(ScreenReadFailure.PickerFailed(Finder.Claude, ServiceFailure.NoKey))
    }

    @Test
    fun `without the rules a long post is not scrolled, and he says that there is more of it`() = runTest {
        mode.value = FindMode.FinderOnly
        val long = KNOWN_APP.copy(long = PostReader { error("scrolled") })

        givenScreen(long)
        assertEquals(ScreenReadResult.Text("Picked", partOf = PartOf.Post), reader.read {})

        givenScreen(KNOWN_APP.copy(aimed = { long }))
        assertEquals(ScreenReadResult.Text("Picked", partOf = PartOf.Post), reader.read {})
    }

    @Test
    fun `a video is judged by its transcript even when Claude is to take the wheel`() = runTest {
        mode.value = FindMode.FinderOnly
        givenVideo(VideoScript.Found("All that is said", isWhole = true))

        assertText("All that is said")
        assertEquals(listOf("captured", "read up to 5000 words"), order)
    }

    @Test
    fun `what the rules found stands when Claude has no key, no answer or nothing left`() = runTest {
        givenScreen(KNOWN_APP)

        picker.extras = Result.Success(setOf(0, 1))
        assertText("The post")

        picker.extras = Result.Error(IOException("offline"))
        assertText("The post")

        picker.isReady = false
        order.clear()
        assertText("The post")
        assertEquals(listOf("captured"), order)
    }

    @Test
    fun `Claude never gets to take out a piece the rules are certain of`() = runTest {
        val post = RulesPost(listOf("A topic", "The post", "Its end"), "The post\n\nIts end", certain = listOf("The post", "Its end"))
        givenScreen(ANY_APP.copy(hasRules = true, post = post))

        picker.extras = Result.Success(setOf(0, 2))
        assertText("The post\n\nIts end")

        picker.extras = Result.Success(setOf(2))
        assertText("A topic\n\nThe post\n\nIts end")
    }

    @Test
    fun `does not ask Claude about a post the rules are certain of`() = runTest {
        givenScreen(ANY_APP.copy(hasRules = true, post = RulesPost(listOf("The post"), "The post", certain = listOf("The post"))))

        assertText("The post")
        assertEquals(listOf("captured"), order)
    }

    @Test
    fun `an email keeps the long pieces that stand between two others that are its text`() = runTest {
        val (first, second, third, print) = List(4) { "Paragraph $it" + " and on".repeat(20) }
        givenScreen(ANY_APP.copy(hasRules = true, post = RulesPost(listOf("Read online", first, second, third, print), first)))
        picker.extras = Result.Success(setOf(0, 2, 4))

        assertText("$first\n\n$second\n\n$third")
    }

    @Test
    fun `goes on into the rest of the page when the picked text is part of it`() = runTest {
        givenScreen(ANY_APP.copy(rest = PageReader { PAGE }))

        picker.picked = Result.Success(PickedText(listOf(ScreenTextItem(PARAGRAPHS[1], 0, 90, nodes = listOf(1))), isAlone = true))
        assertText(PARAGRAPHS.joinToString("\n\n"))

        picker.picked = Result.Success(PickedText(listOf(ScreenTextItem("On no page", 0, 90, nodes = listOf(9))), isAlone = true))
        assertText("On no page")
    }

    @Test
    fun `leaves out of the rest of the page what Claude says is a notice`() = runTest {
        givenScreen(ANY_APP.copy(rest = PageReader { PAGE }))
        val (notice, text) = PARAGRAPHS.take(2).mapIndexed { i, paragraph -> listOf(ScreenTextItem(paragraph, 0, 90, nodes = listOf(i + 1))) }

        picker.picked = Result.Success(PickedText(text, isAlone = true, notice))
        assertText(PARAGRAPHS.drop(1).joinToString("\n\n"))

        picker.picked = Result.Success(PickedText(emptyList(), isAlone = true, notice))
        assertText(PARAGRAPHS.drop(1).joinToString("\n\n"))
    }

    @Test
    fun `finds the text of a page when Claude could not name any of it`() = runTest {
        givenScreen(ANY_APP.copy(rest = PageReader { PAGE }))
        picker.picked = Result.Success(PickedText(emptyList(), isAlone = false))

        assertText(PARAGRAPHS.joinToString("\n\n"))
    }

    @Test
    fun `stops reading a page once the text has been picked out of several`() = runTest {
        var isStopped = false
        givenScreen(ANY_APP.copy(rest = PageReader { isEnough -> PAGE.also { while (!isEnough()) delay(10) }.also { isStopped = true } }))

        assertText("Picked")
        assertEquals(true, isStopped)
    }

    @Test
    fun `scrolls through a long post and leaves out what Claude finds before its first paragraph`() = runTest {
        val whole = RulesPost(listOf("A topic", "The post", "Read more", "Its end"), "The post\n\nIts end", certain = listOf("The post", "Its end"))
        val post = RulesPost(listOf("A topic", "The post"), "The post", certain = listOf("The post"))
        givenScreen(ANY_APP.copy(hasRules = true, post = post, long = PostReader { whole }))

        picker.extras = Result.Success(setOf(0, 1))
        assertText("The post\n\nIts end")

        picker.extras = Result.Success(emptySet())
        assertText("A topic\n\nThe post\n\nIts end")

        mode.value = FindMode.Rules
        assertText("The post\n\nIts end")
    }

    @Test
    fun `Claude has no say in the end of a long post`() = runTest {
        val whole = RulesPost(listOf("A topic", "The post", "The last line of it", "First Next"), "The post\n\nThe last line of it", certain = listOf("The post"))
        val post = RulesPost(whole.pieces.drop(1), whole.text, whole.certain)
        givenScreen(ANY_APP.copy(hasRules = true, post = post, long = PostReader { whole }))

        picker.extras = Result.Success(setOf(1))
        assertText("The post\n\nThe last line of it")

        picker.extras = Result.Success(emptySet())
        assertText("The post\n\nThe last line of it")
    }

    @Test
    fun `says so when the rules found no more than a part of a post`() = runTest {
        givenScreen(KNOWN_APP.copy(post = KNOWN_APP.post?.copy(isPart = true)))

        assertEquals(ScreenReadResult.Text("The post", partOf = PartOf.Post), reader.read {})
    }

    @Test
    fun `says that an app hides the post, whoever would have looked for it`() = runTest {
        val hidden = KNOWN_APP.copy(post = RulesPost(emptyList(), "", hidden = 1), isHidden = true, hasOpened = true)

        for (choice in FindMode.entries) {
            mode.value = choice
            order.clear()
            givenScreen(hidden)
            assertUnavailable(ScreenReadFailure.PostHidden)
            assertEquals(listOf("captured"), order)

            givenScreen(hidden.copy(aimed = { KNOWN_APP }))
            assertText(if (choice == FindMode.FinderOnly) "Picked" else "The post")

            givenScreen(KNOWN_APP.copy(hasOpened = true, aimed = { hidden }))
            assertUnavailable(ScreenReadFailure.PostHidden)
        }
    }

    @Test
    fun `whoever is asked about a page with an opened post on it is asked once that was pointed at`() = runTest {
        mode.value = FindMode.FinderOnly
        givenScreen(KNOWN_APP.copy(hasOpened = true, aimed = { KNOWN_APP.copy(hasOpened = true).also { order += "pointed at" } }))

        assertText("Picked")
        assertEquals(listOf("captured", "pointed at", "asked to think about the screen"), order)
    }

    @Test
    fun `keeps to the screen when some of a long post could be missing, and says so`() = runTest {
        givenScreen(KNOWN_APP.copy(long = PostReader { null }))

        assertEquals(ScreenReadResult.Text("The post", partOf = PartOf.Post), reader.read {})
    }

    @Test
    fun `what the rules find is the post that somebody points at`() = runTest {
        val pointed = KNOWN_APP.copy(post = RulesPost(listOf("The other post"), "The other post", certain = listOf("The other post"), place = PLACE))
        givenScreen(KNOWN_APP.copy(aimed = { pointed.also { order += "pointed" } }))

        assertText("The other post")
        assertEquals(listOf("captured", "released", "pointed", "found at 10"), orderOfReading())
    }

    @Test
    fun `asks about the screen and only then waits for somebody to point at a text, to read on from there`() = runTest {
        val pointing = CompletableDeferred<ScreenText>()
        givenScreen(ANY_APP.copy(rest = PageReader { error("read from the middle") }, aimed = pointing::await))
        picker.picked = Result.Success(PickedText(listOf(ScreenTextItem(PARAGRAPHS[1], 0, 90, nodes = listOf(1))), isAlone = true))

        val reading = async { reader.read { order += "released" } }
        runCurrent()
        assertEquals(listOf("captured", "released", "asked about the screen"), order)
        assertFalse(reading.isCompleted)

        pointing.complete(ANY_APP.copy(rest = PageReader { PAGE }))
        assertEquals(ScreenReadResult.Text(PARAGRAPHS.joinToString("\n\n")), reading.await())
    }

    @Test
    fun `nobody has to go on pointing at a text when it turns out that nobody can find it`() = runTest {
        givenScreen(ANY_APP.copy(aimed = { awaitCancellation() }))

        picker.picked = Result.Error(IOException("offline"))
        assertUnavailable(ScreenReadFailure.PickerFailed(Finder.Claude, ServiceFailure.NoAnswer))

        picker.isReady = false
        assertUnavailable(ScreenReadFailure.PickerFailed(Finder.Claude, ServiceFailure.NoKey))
    }

    @Test
    fun `judges what is said in a video, and asks nobody about the rest of the screen`() = runTest {
        givenVideo(VideoScript.Found("All that is said", isWhole = true))

        assertText("All that is said")
        assertEquals(listOf("captured", "released", "found at 10", "read up to 5000 words"), orderOfReading())
    }

    @Test
    fun `reads as much of a video as will be judged, and says so when that is not all`() = runTest {
        givenVideo(VideoScript.Found("The start of it", isWhole = false))
        limit.value = CheckLimit.Unlimited

        assertEquals(ScreenReadResult.Text("The start of it", partOf = PartOf.Video), reader.read {})
        assertEquals("read up to ${Int.MAX_VALUE} words", order.last())
    }

    @Test
    fun `tells a video without a transcript from one that did not give it away`() = runTest {
        givenVideo(VideoScript.Missing)
        assertUnavailable(ScreenReadFailure.NoTranscript)

        givenVideo(VideoScript.OutOfReach)
        assertUnavailable(ScreenReadFailure.TranscriptOutOfReach)
    }

    @Test
    fun `says nothing about where a video is while it can be seen going through the transcript`() = runTest {
        givenVideo(VideoScript.Missing, isInSight = true)

        assertEquals(listOf("captured", "released", "read up to 5000 words"), orderOfReading())
    }

    @Test
    fun `says what it needs in an app for videos when there is none and nothing else to judge`() = runTest {
        givenScreen(ANY_APP.copy(isForVideos = true))
        assertUnavailable(ScreenReadFailure.NoVideoFound)

        picker.picked = Result.Success(PickedText(emptyList(), isAlone = false))
        assertUnavailable(ScreenReadFailure.NoVideoFound)

        picker.picked = Result.Success(PickedText(listOf(ScreenTextItem(PARAGRAPHS.joinToString(" "), 10, 90)), isAlone = false))
        assertText(PARAGRAPHS.joinToString(" "))

        picker.isReady = false
        assertUnavailable(ScreenReadFailure.PickerFailed(Finder.Claude, ServiceFailure.NoKey))
    }

    @Test
    fun `names the accessibility service when it is off`() = runTest {
        assertUnavailable(ScreenReadFailure.NoAccessibilityService)
    }

    @Test
    fun `names the missing key when only Claude could read the screen`() = runTest {
        givenScreen(ANY_APP)
        picker.isReady = false

        assertUnavailable(ScreenReadFailure.PickerFailed(Finder.Claude, ServiceFailure.NoKey))
    }

    @Test
    fun `does not ask about a screen with no text`() = runTest {
        givenScreen(null)
        assertUnavailable(ScreenReadFailure.NoTextFound)

        givenScreen(ScreenText(emptyList(), 100))
        assertUnavailable(ScreenReadFailure.NoTextFound)
        assertEquals(listOf("captured", "captured"), order)
    }

    @Test
    fun `tells a screen with no post from a picker that never answered`() = runTest {
        givenScreen(ANY_APP)

        picker.picked = Result.Success(PickedText(emptyList(), isAlone = false))
        assertUnavailable(ScreenReadFailure.NoPostFound)

        picker.picked = Result.Success(null)
        assertUnavailable(ScreenReadFailure.NoPostFound)

        picker.picked = Result.Error(IOException("offline"))
        assertUnavailable(ScreenReadFailure.PickerFailed(Finder.Claude, ServiceFailure.NoAnswer))
    }

    private fun givenVideo(script: VideoScript, isInSight: Boolean = false) = givenScreen(
        ANY_APP.copy(isForVideos = true, video = VideoInFront(PLACE, isInSight) { enough -> script.also { order += "read up to $enough words" } }),
    )

    private fun givenScreen(screen: ScreenText?) = capturer.setHandler {
        order += "captured"
        screen
    }

    private suspend fun orderOfReading(): List<String> {
        order.clear()
        reader.read(onPostFound = { order += "found at ${it.text.top}" }, onScreenCaptured = { order += "released" })
        return order.toList()
    }

    private suspend fun assertText(text: String) = assertEquals(ScreenReadResult.Text(text), reader.read {})

    private suspend fun assertUnavailable(reason: ScreenReadFailure) =
        assertEquals(ScreenReadResult.Unavailable(reason), reader.read {})

    private inner class FakePicker : PostPicker {
        override val finder = Finder.Claude
        override var isReady = true
        var extras: Result<Throwable, Set<Int>> = Result.Success(setOf(0))
        var picked: Result<Throwable, PickedText?> = Result.Success(PickedText(listOf(ScreenTextItem("Picked", 10, 90)), isAlone = false))

        override suspend fun pick(screen: ScreenText, isHard: Boolean): Result<Throwable, PickedText?> {
            order += if (isHard) "asked to think about the screen" else "asked about the screen"
            return picked
        }

        override suspend fun findExtras(pieces: List<String>): Result<Throwable, Set<Int>> {
            order += "asked about $pieces"
            return extras
        }
    }

    private companion object {
        val ANY_APP = ScreenText(listOf(ScreenTextItem("Jane", 0, 10), ScreenTextItem("The post", 10, 90)), height = 100)
        val KNOWN_APP = ANY_APP.copy(hasRules = true, post = RulesPost(pieces = listOf("Jane", "The post"), text = "The post"))

        val PLACE = TextPlace(ScreenBox(0, 10, 100, 90))

        val PARAGRAPHS = List(3) { "Paragraph $it" + " and on".repeat(100) }
        val PAGE = WebPage(ScreenNodes("com.android.chrome", 100, 100, listOf(page()) + PARAGRAPHS.mapIndexed(::paragraph)))

        fun page() = NodeText("android.webkit.WebView", null, null, 0, 0, 100, 100, depth = 0, readable = true)

        fun paragraph(i: Int, text: String) =
            NodeText("android.view.View", text, null, 0, 30 * i, 100, 30 * i + 30, depth = 1, readable = true, role = "paragraph")
    }
}
