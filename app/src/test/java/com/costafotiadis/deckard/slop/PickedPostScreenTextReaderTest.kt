package com.costafotiadis.deckard.slop

import com.costafotiadis.common.result.Result
import com.costafotiadis.deckard.accessibility.ScreenText
import com.costafotiadis.deckard.accessibility.ScreenTextCapturer
import com.costafotiadis.deckard.accessibility.ScreenTextItem
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.IOException

class PickedPostScreenTextReaderTest {

    private val capturer = ScreenTextCapturer()
    private val picker = FakePicker()
    private val reader = PickedPostScreenTextReader(capturer, picker)
    private val order = mutableListOf<String>()

    @Test
    fun `hands back the picked post, with the screen released before Claude is asked`() = runTest {
        givenScreen(SCREEN)

        val result = reader.read { order += "released" }

        assertEquals(ScreenReadResult.Text("The post"), result)
        assertEquals(listOf("captured", "released", "asked"), order)
    }

    @Test
    fun `names the accessibility service when it is off`() = runTest {
        assertUnavailable(ScreenReadFailure.NoAccessibilityService)
    }

    @Test
    fun `names the missing key without reading the screen`() = runTest {
        givenScreen(SCREEN)
        picker.isReady = false

        assertUnavailable(ScreenReadFailure.NoClaudeKey)
        assertEquals(emptyList<String>(), order)
    }

    @Test
    fun `does not ask about a screen with no text`() = runTest {
        givenScreen(null)
        assertUnavailable(ScreenReadFailure.NoTextFound)

        givenScreen(ScreenText(emptyList(), 100))
        assertUnavailable(ScreenReadFailure.NoTextFound)
        assertEquals(false, "asked" in order)
    }

    @Test
    fun `tells a screen with no post from a picker that never answered`() = runTest {
        givenScreen(SCREEN)

        picker.answer = Result.Success(null)
        assertUnavailable(ScreenReadFailure.NoPostFound)

        picker.answer = Result.Error(IOException("offline"))
        assertUnavailable(ScreenReadFailure.PickerUnreachable)
    }

    private fun givenScreen(screen: ScreenText?) = capturer.setHandler {
        order += "captured"
        screen
    }

    private suspend fun assertUnavailable(reason: ScreenReadFailure) =
        assertEquals(ScreenReadResult.Unavailable(reason), reader.read {})

    private inner class FakePicker : PostPicker {
        override var isReady = true
        var answer: Result<Throwable, String?> = Result.Success("The post")

        override suspend fun pick(screen: ScreenText): Result<Throwable, String?> {
            order += "asked"
            return answer
        }
    }

    private companion object {
        val SCREEN = ScreenText(listOf(ScreenTextItem("The post", 0, 90)), height = 100)
    }
}
