package com.costafotiadis.deckard.slop

import com.costafotiadis.common.result.Result
import com.costafotiadis.deckard.CoroutinesTestRule
import com.costafotiadis.deckard.accessibility.ScreenText
import com.costafotiadis.deckard.accessibility.ScreenTextItem
import com.costafotiadis.deckard.net.AnthropicService
import com.costafotiadis.deckard.net.model.ApiClaudeBlock
import com.costafotiadis.deckard.net.model.ApiClaudeMessage
import com.costafotiadis.deckard.net.model.ApiClaudeRequest
import io.mockk.coEvery
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.IOException

class ClaudePostPickerTest {

    @get:Rule
    val coroutinesTestRule = CoroutinesTestRule()

    private val service = mockk<AnthropicService>()
    private val picker = ClaudePostPicker(service, Json, coroutinesTestRule.testDispatcherProvider)
    private val screen = ScreenText(listOf(ScreenTextItem("Like", 0, 10), ScreenTextItem("The post", 10, 90)), height = 100)

    @Test
    fun `asks the fast model for a short answer with thinking off`() = runTest {
        val request = slot<ApiClaudeRequest>()
        coEvery { service.createMessage(capture(request)) } returns answer(PIECES)

        picker.pick(screen)

        assertEquals(
            """{"model":"claude-haiku-5-5","max_tokens":200,"system":"S","messages":[{"role":"user","content":"Q"}],""" +
                """"thinking":{"type":"disabled"},"output_config":{"effort":"low","format":{"type":"json_schema","schema":{"type":"object",""" +
                """"properties":{"pieces":{"type":"array","items":{"type":"integer"}}},"required":["pieces"],""" +
                """"additionalProperties":false}}}}""",
            Json.encodeToString(
                ApiClaudeRequest.serializer(),
                request.captured.copy(
                    system = "S",
                    messages = request.captured.messages.map { it.copy(content = "Q") },
                ),
            ),
        )
    }

    @Test
    fun `returns the text of the piece it names, whatever else the answer carries`() = runTest {
        coEvery { service.createMessage(any()) } returns
            ApiClaudeMessage(listOf(ApiClaudeBlock("thinking"), ApiClaudeBlock("text", PIECES)), "end_turn")

        assertEquals("The post", (picker.pick(screen) as Result.Success).value)
    }

    @Test
    fun `an answer that stopped early is an error, not a post`() = runTest {
        coEvery { service.createMessage(any()) } returns answer(PIECES).copy(stopReason = "refusal")

        assertTrue(picker.pick(screen) is Result.Error)
    }

    @Test
    fun `no pieces is a screen with no post, not an error`() = runTest {
        coEvery { service.createMessage(any()) } returns answer("""{"pieces":[]}""")

        assertNull((picker.pick(screen) as Result.Success).value)
    }

    @Test
    fun `a network failure is an error`() = runTest {
        coEvery { service.createMessage(any()) } throws IOException("offline")

        assertTrue(picker.pick(screen) is Result.Error)
    }

    private fun answer(text: String) = ApiClaudeMessage(listOf(ApiClaudeBlock("text", text)), "end_turn")

    private companion object {
        const val PIECES = """{"pieces":[2]}"""
    }
}
