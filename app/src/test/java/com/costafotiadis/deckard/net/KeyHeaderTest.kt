package com.costafotiadis.deckard.net

import com.costafotiadis.common.FlagProvider
import com.costafotiadis.deckard.di.NetworkModule
import com.costafotiadis.deckard.keys.ApiKey
import com.costafotiadis.deckard.net.model.ApiClaudePing
import com.costafotiadis.deckard.net.model.ApiClaudeThinking
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okhttp3.logging.HttpLoggingInterceptor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.UnknownServiceException

/** Sends real requests as far as the network, to see what leaves the app and what gets into the log. */
class KeyHeaderTest {

    private val sent = mutableListOf<Request>()
    private val logged = StringBuilder()
    private val json = NetworkModule.providesJson()

    private val client = NetworkModule.providesOkHttpClient(loggingAsInDebug()).newBuilder()
        .addInterceptor(
            Interceptor { chain ->
                sent += chain.request()
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body("{}".toResponseBody("application/json".toMediaType()))
                    .build()
            },
        )
        .build()

    @Test
    fun `each call goes out on the key it names, and on no other`() = runTest {
        NetworkModule.providesPangramService(client, json).getModels("first-key")
        NetworkModule.providesPangramService(client, json).getModels("second-key")
        NetworkModule.providesAnthropicService(client, json).ping("claude-key", ping())

        assertEquals(listOf("first-key"), sent[0].headers("x-api-key"))
        assertEquals(listOf("second-key"), sent[1].headers("x-api-key"))
        assertEquals(listOf("claude-key"), sent[2].headers("x-api-key"))
        assertEquals("2026-10-21", sent[2].header("anthropic-version"))
        assertEquals(listOf("text.external-api.pangram.com", "api.anthropic.com"), sent.map { it.url.host }.distinct())
    }

    @Test
    fun `another AI gets its key the way it wants it, or none at all`() = runTest {
        val chat = NetworkModule.providesChatService(client, json)
        chat.getModels("https://api.example.com/v1/models", ApiKey.from("other-key")!!.asBearer())
        chat.getModels("http://192.168.1.20:11434/v1/models", bearer = null)

        assertEquals("Bearer other-key", sent[0].header("Authorization"))
        assertEquals("https://api.example.com/v1/models", "${sent[0].url}")
        assertNull(sent[1].header("Authorization"))
        assertEquals("http://192.168.1.20:11434/v1/models", "${sent[1].url}")
    }

    @Test
    fun `Pangram and Claude are never spoken to without encryption`() {
        val plain = NetworkModule.providesOkHttpClient(HttpLoggingInterceptor())

        assertThrows(UnknownServiceException::class.java) { plain.newCall(Request.Builder().url("http://localhost:1/").build()).execute() }
    }

    @Test
    fun `the log has the requests, but not the keys`() = runTest {
        NetworkModule.providesPangramService(client, json).getModels("secret-key")
        NetworkModule.providesAnthropicService(client, json).ping("secret-key", ping())
        NetworkModule.providesChatService(client, json).getModels("https://api.example.com/v1/models", ApiKey.from("secret-key")!!.asBearer())

        assertTrue("$logged", "claude-haiku" in logged && "x-api-key" in logged && "Authorization" in logged)
        assertFalse("secret-key" in logged)
    }

    /** What the app logs in a debug build, written down here and not to logcat. */
    private fun loggingAsInDebug(): HttpLoggingInterceptor {
        val asInDebug = NetworkModule.providesHttpLoggingInterceptor(mockk<FlagProvider> { every { isDebugEnabled } returns true })
        val logger = HttpLoggingInterceptor::class.java.declaredFields.single { it.type == HttpLoggingInterceptor.Logger::class.java }
        logger.isAccessible = true
        logger.set(asInDebug, HttpLoggingInterceptor.Logger { logged.appendLine(it) })
        return asInDebug
    }

    private fun ping() = ApiClaudePing("claude-haiku-5-5", 1, emptyList(), ApiClaudeThinking("disabled"))
}
