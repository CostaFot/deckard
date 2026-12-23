package com.costafotiadis.deckard.slop

import com.costafotiadis.common.result.Result
import com.costafotiadis.deckard.accessibility.RulesPost
import com.costafotiadis.deckard.accessibility.ScreenText
import com.costafotiadis.deckard.accessibility.ScreenTextCapturer
import com.costafotiadis.deckard.accessibility.ScreenTextItem
import com.costafotiadis.deckard.net.ServiceFailure
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.IOException

class PickedPostScreenTextReaderTest {

    private val capturer = ScreenTextCapturer()
    private val picker = FakePicker()
    private val mode = MutableStateFlow(FindMode.RulesAndClaude)
    private val reader = PickedPostScreenTextReader(capturer, picker, mockk<FindModeStore> { every { selected } returns mode })
    private val order = mutableListOf<String>()

    @Test
    fun `hands back the picked post, with the screen released before Claude is asked`() = runTest {
        givenScreen(ANY_APP)

        val result = reader.read { order += "released" }

        assertEquals(ScreenReadResult.Text("Picked"), result)
        assertEquals(listOf("captured", "released", "asked about the screen"), order)
    }

    @Test
    fun `has Claude clean up a post the rules found`() = runTest {
        givenScreen(KNOWN_APP)

        assertText("Cleaned up")
        assertEquals(listOf("captured", "asked about [Jane, The post]"), order)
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

        mode.value = FindMode.RulesAndClaude
        assertText("Picked")
    }

    @Test
    fun `what the rules found stands when Claude has no key, no answer or nothing left`() = runTest {
        givenScreen(KNOWN_APP)

        picker.answer = Result.Success(null)
        assertText("The post")

        picker.answer = Result.Error(IOException("offline"))
        assertText("The post")

        picker.isReady = false
        order.clear()
        assertText("The post")
        assertEquals(listOf("captured"), order)
    }

    @Test
    fun `what the rules found stands when Claude drops a piece they are certain of`() = runTest {
        val post = RulesPost(listOf("A topic", "The post", "Its end"), "The post\n\nIts end", certain = listOf("The post", "Its end"))
        givenScreen(ANY_APP.copy(hasRules = true, post = post))

        picker.answer = Result.Success("The post")
        assertText("The post\n\nIts end")

        picker.answer = Result.Success("A topic\n\nThe post\n\nIts end")
        assertText("A topic\n\nThe post\n\nIts end")
    }

    @Test
    fun `does not ask Claude about a post the rules are certain of`() = runTest {
        givenScreen(ANY_APP.copy(hasRules = true, post = RulesPost(listOf("The post"), "The post", certain = listOf("The post"))))

        assertText("The post")
        assertEquals(listOf("captured"), order)
    }

    @Test
    fun `names the accessibility service when it is off`() = runTest {
        assertUnavailable(ScreenReadFailure.NoAccessibilityService)
    }

    @Test
    fun `names the missing key when only Claude could read the screen`() = runTest {
        givenScreen(ANY_APP)
        picker.isReady = false

        assertUnavailable(ScreenReadFailure.PickerFailed(ServiceFailure.NoKey))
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

        picker.answer = Result.Success(null)
        assertUnavailable(ScreenReadFailure.NoPostFound)

        picker.answer = Result.Error(IOException("offline"))
        assertUnavailable(ScreenReadFailure.PickerFailed(ServiceFailure.NoAnswer))
    }

    private fun givenScreen(screen: ScreenText?) = capturer.setHandler {
        order += "captured"
        screen
    }

    private suspend fun assertText(text: String) = assertEquals(ScreenReadResult.Text(text), reader.read {})

    private suspend fun assertUnavailable(reason: ScreenReadFailure) =
        assertEquals(ScreenReadResult.Unavailable(reason), reader.read {})

    private inner class FakePicker : PostPicker {
        override var isReady = true
        var answer: Result<Throwable, String?>? = null

        override suspend fun pick(screen: ScreenText): Result<Throwable, String?> {
            order += "asked about the screen"
            return answer ?: Result.Success("Picked")
        }

        override suspend fun cleanUp(pieces: List<String>): Result<Throwable, String?> {
            order += "asked about $pieces"
            return answer ?: Result.Success("Cleaned up")
        }
    }

    private companion object {
        val ANY_APP = ScreenText(listOf(ScreenTextItem("Jane", 0, 10), ScreenTextItem("The post", 10, 90)), height = 100)
        val KNOWN_APP = ANY_APP.copy(hasRules = true, post = RulesPost(pieces = listOf("Jane", "The post"), text = "The post"))
    }
}
