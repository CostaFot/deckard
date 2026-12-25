package com.costafotiadis.deckard.slop

import com.costafotiadis.common.result.Result
import com.costafotiadis.deckard.CoroutinesTestRule
import com.costafotiadis.deckard.di.NetworkModule
import com.costafotiadis.deckard.keys.AiAddress
import com.costafotiadis.deckard.keys.AnswerShape
import com.costafotiadis.deckard.keys.ApiKey
import com.costafotiadis.deckard.keys.Manner
import com.costafotiadis.deckard.keys.OtherAi
import com.costafotiadis.deckard.keys.OtherAiStore
import com.costafotiadis.deckard.net.ServiceFailure
import com.costafotiadis.deckard.net.UnprotectedAddressException
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.IOException

/** Has a made-up AI answer real requests, to see what each kind of them is asked and what is made of it. */
class OtherAiCheckerTest {

    @get:Rule
    val coroutinesTestRule = CoroutinesTestRule()

    private val asked = mutableListOf<JsonObject>()
    private val urls = mutableListOf<String>()
    private var answer: (JsonObject) -> Answer = { Answer(200, chat(RIGHT)) }

    private val json = NetworkModule.providesJson()
    private val client = OkHttpClient.Builder().addInterceptor(
        Interceptor { chain ->
            val sent = Buffer().also { chain.request().body?.writeTo(it) }.readUtf8()
            val question = if (sent.isEmpty()) JsonObject(emptyMap()) else json.parseToJsonElement(sent).jsonObject
            asked += question
            urls += "${chain.request().url}"
            val (code, body) = answer(question)
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(code).message("-")
                .body(body.toResponseBody("application/json".toMediaType())).build()
        },
    ).build()
    private val service = NetworkModule.providesChatService(client, json)
    private val store = mockk<OtherAiStore>()
    private val picker = OtherPostPicker(service, PostQuestions(json, coroutinesTestRule.testDispatcherProvider), store)
    private val checker = OtherAiChecker(picker, service, coroutinesTestRule.testDispatcherProvider)

    @Test
    fun `one that takes everything is asked once, for the shape and with no thinking`() = runTest {
        assertEquals(Manner(AnswerShape.Schema, "none"), (check() as OtherAiCheck.Works).ai.manner)

        val question = asked.single()
        assertEquals(setOf("model", "messages", "response_format", "reasoning_effort"), question.keys)
        assertEquals("gpt", question.text("model"))
        assertEquals("none", question.text("reasoning_effort"))
        val format = question.getValue("response_format").jsonObject
        assertEquals("json_schema", format.text("type"))
        assertEquals(setOf("name", "strict", "schema"), format.getValue("json_schema").jsonObject.keys)
        assertEquals(listOf("system", "user"), question.getValue("messages").jsonArray.map { it.jsonObject.text("role") })
        assertEquals(listOf("https://example.com/v1/chat/completions"), urls)
    }

    @Test
    fun `one that thinks is told to do as little of it as it can`() = runTest {
        answer = { if (it.text("reasoning_effort") in listOf("none", "minimal")) refused() else Answer(200, chat(RIGHT)) }

        assertEquals(Manner(AnswerShape.Schema, "low"), (check() as OtherAiCheck.Works).ai.manner)
    }

    @Test
    fun `one that knows neither the shape nor how to think is asked without`() = runTest {
        answer = { if (it.keys == setOf("model", "messages")) Answer(200, chat("Sure!\n```json\n$RIGHT\n```")) else refused() }

        assertEquals(Manner(AnswerShape.Any), (check() as OtherAiCheck.Works).ai.manner)
        assertEquals(Manner.ALL.size, asked.size)
        assertTrue("\"screen\"" in asked.last().getValue("messages").jsonArray.first().jsonObject.text("content")!!)
    }

    @Test
    fun `one that takes the shape and then ignores it is asked in another`() = runTest {
        answer = { Answer(200, chat(if (it["response_format"]?.jsonObject?.text("type") == "json_object") RIGHT else "The post is about a bakery.")) }

        assertEquals(Manner(AnswerShape.Json, "none"), (check() as OtherAiCheck.Works).ai.manner)
        assertEquals(2, asked.size)
    }

    @Test
    fun `one that finds the wrong text, or never makes sense, is not up to it`() = runTest {
        answer = { Answer(200, chat("""{"screen":"many texts","pieces":[4]}""")) }
        assertEquals(OtherAiCheck.NotUpToIt, check())
        assertEquals(1, asked.size)

        listOf("I can't help with that.", """{"screen":"bakery","pieces":[9,10]}""", """{"pieces":"9""", "").forEach { nonsense ->
            answer = { Answer(200, chat(nonsense)) }
            assertEquals(nonsense, OtherAiCheck.NotUpToIt, check())
        }
    }

    @Test
    fun `passes on why it was turned down, and does not ask again when that has nothing to do with the question`() = runTest {
        answer = { Answer(401, "{}") }
        assertEquals(OtherAiCheck.Failed(ServiceFailure.KeyRefused), check())
        answer = { Answer(404, """{"error":{"message":"No","type":"invalid_request_error","code":"model_not_found"}}""") }
        assertEquals(OtherAiCheck.Failed(ServiceFailure.NoModel), check())
        answer = { throw IOException("offline") }
        assertEquals(OtherAiCheck.Failed(ServiceFailure.NoAnswer), check())
        answer = { throw UnprotectedAddressException() }
        assertEquals(OtherAiCheck.Unprotected, check())
        assertEquals(4, asked.size)

        answer = { Answer(400, """[{"error":{"code":400,"message":"Please pass a valid API key"}}]""") }
        assertEquals(OtherAiCheck.Failed(ServiceFailure.TurnedDown("Please pass a valid API key")), check())
    }

    @Test
    fun `tells an address with no AI at it from an AI that is no help`() = runTest {
        listOf(Answer(200, "<html>Welcome</html>"), Answer(200, "{}"), Answer(404, "404 page not found"), Answer(405, ""), Answer(501, "<html>"), Answer(301, "")).forEach { page ->
            answer = { page }
            assertEquals("$page", OtherAiCheck.NoAiThere, check())
        }
    }

    @Test
    fun `a key of Claude's goes to Claude and to nobody else`() = runTest {
        val key = ApiKey.from("sk-ant-made-up")

        assertEquals(OtherAiCheck.KeyIsClaudes, checker.check(ADDRESS, "gpt", key))
        assertEquals(OtherAiCheck.KeyIsClaudes, (checker.modelsAt(ADDRESS, key) as Result.Error).value)
        assertEquals(0, asked.size)

        assertTrue(checker.check(AiAddress.from("api.anthropic.com")!!, "claude", key) is OtherAiCheck.Works)
    }

    @Test
    fun `lists the models in order, by the name they are asked for by`() = runTest {
        answer = { Answer(200, """{"object":"list","data":[{"id":"models/gemini-b","object":"model"},{"id":"gemini-a"}]}""") }

        assertEquals(listOf("gemini-a", "gemini-b"), (checker.modelsAt(ADDRESS, key = null) as Result.Success).value)
        assertEquals(listOf("https://example.com/v1/models"), urls)

        answer = { Answer(404, "not found") }
        assertEquals(OtherAiCheck.NoAiThere, (checker.modelsAt(ADDRESS, key = null) as Result.Error).value)
    }

    @Test
    fun `the one in use is asked in its own manner and answers both questions`() = runTest {
        every { store.load() } returns OtherAi(ADDRESS, "gpt", key = null, Manner(AnswerShape.Json))

        answer = { Answer(200, chat(RIGHT)) }
        assertEquals(SampleScreen.POST, (picker.pick(SampleScreen.screen) as Result.Success).value?.text)
        answer = { Answer(200, chat("""{"extras":[1]}""")) }
        assertEquals(setOf(0), (picker.findExtras(listOf("Jane", "The post")) as Result.Success).value)

        assertEquals(setOf("model", "messages", "response_format"), asked.flatMap { it.keys }.toSet())
    }

    @Test
    fun `one that is told not to think is left alone about that when the question is hard`() = runTest {
        every { store.load() } returns OtherAi(ADDRESS, "gpt", key = null, Manner(AnswerShape.Schema, "none"))

        picker.pick(SampleScreen.screen)
        assertEquals("none", asked.last().text("reasoning_effort"))
        picker.pick(SampleScreen.screen, isHard = true)
        assertEquals(setOf("model", "messages", "response_format"), asked.last().keys)
    }

    @Test
    fun `finds the answer among whatever comes with it`() {
        val shape = json.parseToJsonElement("""{"properties":{"screen":{"type":"string"},"pieces":{"type":"array"}}}""").jsonObject

        assertEquals("""{"pieces":[1]}""", jsonIn("<think>{maybe 2?}</think>\nHere: {\"pieces\":[1]}.", shape).toString())
        assertEquals("""{"pieces":[],"screen":"list"}""", jsonIn("""{"screen":"list","pieces":null}""", shape).toString())
    }

    @Test
    fun `reads an answer in one piece and one in blocks`() = runTest {
        val blocks = """{"choices":[{"message":{"content":[{"type":"thinking","thinking":[{"type":"text","text":"Hm"}]},{"type":"text","text":${JsonPrimitive(RIGHT)}}]}}]}"""
        answer = { Answer(200, blocks) }

        assertTrue(check() is OtherAiCheck.Works)
    }

    private suspend fun check(): OtherAiCheck = checker.check(ADDRESS, "gpt", ApiKey.from("made-up-key"))

    private fun refused() = Answer(400, """{"error":{"message":"Unsupported parameter","type":"invalid_request_error"}}""")

    private fun chat(says: String): String = buildJsonObject {
        putJsonArray("choices") { addJsonObject { putJsonObject("message") { put("content", says) } } }
    }.toString()

    private fun JsonObject.text(name: String): String? = get(name)?.jsonPrimitive?.content

    private data class Answer(val code: Int, val body: String)

    private companion object {
        val ADDRESS = AiAddress.from("https://example.com/v1")!!
        const val RIGHT = """{"screen":"many texts","notice":[],"pieces":[4,9,10,15],"labelled":[]}"""
    }
}
