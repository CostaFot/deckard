package com.costafotiadis.deckard.keys

import com.costafotiadis.deckard.CoroutinesTestRule
import com.costafotiadis.deckard.net.AnthropicService
import com.costafotiadis.deckard.net.PangramService
import com.costafotiadis.deckard.net.ServiceFailure
import com.costafotiadis.deckard.net.model.ApiClaudeMessage
import com.costafotiadis.deckard.net.model.ApiClaudePing
import com.costafotiadis.deckard.net.model.ApiPangramBalance
import com.costafotiadis.deckard.net.model.ApiPangramModels
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.confirmVerified
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException

class KeyCheckerTest {

    @get:Rule
    val coroutinesTestRule = CoroutinesTestRule()

    private val pangram = mockk<PangramService>()
    private val claude = mockk<AnthropicService>()
    private val checker = KeyChecker(pangram, claude, coroutinesTestRule.testDispatcherProvider)

    @Test
    fun `a good Pangram key comes with what is left on the account, and costs nothing`() = runTest {
        givenPangram(balance = "12.50000")

        assertEquals(KeyCheck.Works(dollarsLeft = 12.5), checker.check(AiProvider.Pangram, PANGRAM_KEY))

        coVerify { pangram.getModels(PANGRAM_KEY.value) }
        coVerify { pangram.getBalance(PANGRAM_KEY.value) }
        confirmVerified(pangram, claude)
    }

    @Test
    fun `a Pangram account with nothing left is worth keeping the key for`() = runTest {
        listOf("0.00000", "-1.25000").forEach { balance ->
            givenPangram(balance)

            val check = checker.check(AiProvider.Pangram, PANGRAM_KEY)

            assertEquals(KeyCheck.Failed(ServiceFailure.OutOfCredit), check)
            assertTrue(check.isWorthKeeping)
        }
    }

    @Test
    fun `not knowing what is left does not make a key a bad one`() = runTest {
        givenPangram(balance = "plenty")
        assertEquals(KeyCheck.Works(), checker.check(AiProvider.Pangram, PANGRAM_KEY))

        coEvery { pangram.getBalance(any()) } throws httpError(429)
        assertEquals(KeyCheck.Works(), checker.check(AiProvider.Pangram, PANGRAM_KEY))
    }

    @Test
    fun `a Pangram key without the detector he works with is no use`() = runTest {
        coEvery { pangram.getModels(any()) } returns ApiPangramModels(listOf("default"))

        val check = checker.check(AiProvider.Pangram, PANGRAM_KEY)

        assertEquals(KeyCheck.Failed(ServiceFailure.NoModel), check)
        assertFalse(check.isWorthKeeping)
    }

    @Test
    fun `a Claude key is tried on the model he works with, for a single token`() = runTest {
        val request = slot<ApiClaudePing>()
        coEvery { claude.ping(CLAUDE_KEY.value, capture(request)) } returns ApiClaudeMessage()

        assertEquals(KeyCheck.Works(), checker.check(AiProvider.Claude, CLAUDE_KEY))

        assertEquals(
            """{"model":"claude-haiku-5-5","max_tokens":1,"messages":[{"role":"user","content":"Hi"}],"thinking":{"type":"disabled"}}""",
            Json.encodeToString(ApiClaudePing.serializer(), request.captured),
        )
    }

    @Test
    fun `a key that is refused, or could not be tried, is not kept`() = runTest {
        coEvery { claude.ping(any(), any()) } throws httpError(401)
        val refused = checker.check(AiProvider.Claude, CLAUDE_KEY)
        assertEquals(KeyCheck.Failed(ServiceFailure.KeyRefused), refused)
        assertFalse(refused.isWorthKeeping)

        coEvery { claude.ping(any(), any()) } throws IOException("offline")
        val untried = checker.check(AiProvider.Claude, CLAUDE_KEY)
        assertEquals(KeyCheck.Failed(ServiceFailure.NoAnswer), untried)
        assertFalse(untried.isWorthKeeping)
    }

    @Test
    fun `a key that is turned down over its account is kept`() = runTest {
        coEvery { claude.ping(any(), any()) } throws httpError(400, """{"error":{"message":"Your credit balance is too low"}}""")

        val check = checker.check(AiProvider.Claude, CLAUDE_KEY)

        assertEquals(KeyCheck.Failed(ServiceFailure.TurnedDown("Your credit balance is too low")), check)
        assertTrue(check.isWorthKeeping)
    }

    @Test
    fun `a Claude key is never shown to Pangram`() = runTest {
        val check = checker.check(AiProvider.Pangram, CLAUDE_KEY)

        assertEquals(KeyCheck.WrongProvider(AiProvider.Claude), check)
        assertFalse(check.isWorthKeeping)
        confirmVerified(pangram, claude)
    }

    private fun givenPangram(balance: String) {
        coEvery { pangram.getModels(any()) } returns ApiPangramModels(listOf("default", "pangram-4"))
        coEvery { pangram.getBalance(any()) } returns ApiPangramBalance(balance)
    }

    private fun httpError(code: Int, body: String = "") = HttpException(Response.error<Unit>(code, body.toResponseBody()))

    private companion object {
        val PANGRAM_KEY = ApiKey.from("made-up-pangram-key")!!
        val CLAUDE_KEY = ApiKey.from("sk-ant-made-up")!!
    }
}
