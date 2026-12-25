package com.costafotiadis.deckard.slop

import com.costafotiadis.common.result.Result
import com.costafotiadis.deckard.CoroutinesTestRule
import com.costafotiadis.deckard.accessibility.ScreenText
import com.costafotiadis.deckard.accessibility.ScreenTextItem
import com.costafotiadis.deckard.keys.AiProvider
import com.costafotiadis.deckard.keys.ApiKey
import com.costafotiadis.deckard.keys.ApiKeyStore
import com.costafotiadis.deckard.net.AnthropicService
import com.costafotiadis.deckard.net.NoApiKeyException
import com.costafotiadis.deckard.net.model.ApiClaudeBlock
import com.costafotiadis.deckard.net.model.ApiClaudeMessage
import com.costafotiadis.deckard.net.model.ApiClaudeRequest
import io.mockk.coEvery
import io.mockk.confirmVerified
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.IOException

class ClaudePostPickerTest {

    @get:Rule
    val coroutinesTestRule = CoroutinesTestRule()

    private val service = mockk<AnthropicService>()
    private var key = ApiKey.from("made-up-key")
    private val keys = mockk<ApiKeyStore> {
        every { has(AiProvider.Claude) } answers { key != null }
        every { keyFor(AiProvider.Claude) } answers { key }
    }
    private val picker = ClaudePostPicker(service, PostQuestions(Json, coroutinesTestRule.testDispatcherProvider), keys)
    private val screen = ScreenText(listOf(ScreenTextItem("Like", 0, 10), ScreenTextItem("The post", 10, 90)), height = 100)

    @Test
    fun `asks the fast model for a short answer with thinking off`() = runTest {
        val request = slot<ApiClaudeRequest>()
        coEvery { service.createMessage("made-up-key", capture(request)) } returns answer(ONE_POST)

        picker.findExtras(listOf("Jane", "The post"))

        assertEquals(PostPickerPrompt.ONE_POST, request.captured.system)
        assertEquals(
            """{"model":"claude-haiku-5-5","max_tokens":600,"system":"S",""" +
                """"messages":[{"role":"user","content":"1 | 1 words | Jane\n2 | 2 words | The post"}],""" +
                """"thinking":{"type":"disabled"},"output_config":{"effort":"low","format":{"type":"json_schema","schema":{"type":"object",""" +
                """"properties":{"extras":{"type":"array","items":{"type":"integer"}}},"required":["extras"],""" +
                """"additionalProperties":false}}}}""",
            Json.encodeToString(ApiClaudeRequest.serializer(), request.captured.copy(system = "S")),
        )
    }

    @Test
    fun `asks what kind of screen it is only when it is given a whole one`() = runTest {
        val request = slot<ApiClaudeRequest>()
        coEvery { service.createMessage("made-up-key", capture(request)) } returns answer(WHOLE_SCREEN)

        picker.pick(screen)

        assertEquals(PostPickerPrompt.WHOLE_SCREEN, request.captured.system)
        assertEquals("""["screen","notice","pieces","labelled"]""", request.captured.outputConfig.format.schema["required"].toString())
    }

    @Test
    fun `lets it think about a hard one, with room for that`() = runTest {
        val request = slot<ApiClaudeRequest>()
        coEvery { service.createMessage("made-up-key", capture(request)) } returns answer(WHOLE_SCREEN)

        assertEquals("The post", picker.pick(screen, isHard = true).value()?.text)

        assertEquals("adaptive", request.captured.thinking.type)
        assertEquals("low", request.captured.outputConfig.effort)
        assertEquals(4_000, request.captured.maxTokens)
    }

    @Test
    fun `returns the text of the piece it names, whatever else the answer carries`() = runTest {
        coEvery { service.createMessage(any(), any()) } returns
            ApiClaudeMessage(listOf(ApiClaudeBlock("thinking"), ApiClaudeBlock("text", WHOLE_SCREEN)), "end_turn")

        assertEquals("The post", picker.pick(screen).value()?.text)
    }

    @Test
    fun `asks before somebody has pointed at a text, and goes by what they pointed at after that`() = runTest {
        val order = mutableListOf<String>()
        coEvery { service.createMessage(any(), any()) } answers {
            order += "asked"
            answer("""{"screen":"list","notice":[],"pieces":[1,2],"labelled":[]}""")
        }
        val pointed = screen.copy(middle = 5)

        val picked = picker.pick(screen.copy(aimed = { pointed.also { order += "pointed" } })).value()

        assertEquals("Like", picked?.text)
        assertEquals(listOf("asked", "pointed"), order)
    }

    @Test
    fun `says which pieces of a post are not its text, counting from zero`() = runTest {
        coEvery { service.createMessage(any(), any()) } returns answer("""{"extras":[3,1,1]}""")

        assertEquals(setOf(0, 2), picker.findExtras(listOf("Jane", "The post", "Edited", "and the rest")).value())
    }

    @Test
    fun `an answer that stopped early is an error, not a post`() = runTest {
        coEvery { service.createMessage(any(), any()) } returns answer(WHOLE_SCREEN).copy(stopReason = "refusal")

        assertTrue(picker.pick(screen) is Result.Error)
        assertTrue(picker.findExtras(listOf("The post")) is Result.Error)
    }

    @Test
    fun `no pieces is a screen with no post, not an error`() = runTest {
        coEvery { service.createMessage(any(), any()) } returns answer("""{"screen":"nothing","notice":[],"pieces":[],"labelled":[]}""")
        assertEquals(PickedText(emptyList(), isAlone = false), picker.pick(screen).value())
    }

    @Test
    fun `a network failure is an error`() = runTest {
        coEvery { service.createMessage(any(), any()) } throws IOException("offline")

        assertTrue(picker.pick(screen) is Result.Error)
    }

    @Test
    fun `asks nobody without a key`() = runTest {
        assertTrue(picker.isReady)
        key = null

        assertFalse(picker.isReady)
        assertTrue((picker.pick(screen) as Result.Error).value is NoApiKeyException)
        confirmVerified(service)
    }

    private fun answer(text: String) = ApiClaudeMessage(listOf(ApiClaudeBlock("text", text)), "end_turn")

    private fun <T> Result<Throwable, T>.value() = (this as Result.Success).value

    private companion object {
        const val WHOLE_SCREEN = """{"screen":"many texts","notice":[],"pieces":[2],"labelled":[]}"""
        const val ONE_POST = """{"extras":[1]}"""
    }
}
