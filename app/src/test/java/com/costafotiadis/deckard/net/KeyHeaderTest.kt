package com.costafotiadis.deckard.net

import com.costafotiadis.common.FlagProvider
import com.costafotiadis.deckard.di.NetworkModule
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
import org.junit.Assert.assertTrue
import org.junit.Test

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
    fun `the log has the requests, but not the keys`() = runTest {
        NetworkModule.providesPangramService(client, json).getModels("secret-key")
        NetworkModule.providesAnthropicService(client, json).ping("secret-key", ping())

        assertTrue("$logged", "claude-haiku" in logged && "x-api-key" in logged)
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
