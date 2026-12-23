package com.costafotiadis.deckard.slop

import com.costafotiadis.common.result.Result
import com.costafotiadis.deckard.CoroutinesTestRule
import com.costafotiadis.deckard.keys.AiProvider
import com.costafotiadis.deckard.keys.ApiKey
import com.costafotiadis.deckard.keys.ApiKeyStore
import com.costafotiadis.deckard.net.NoApiKeyException
import com.costafotiadis.deckard.net.PangramService
import com.costafotiadis.deckard.net.model.ApiPangramDetection
import com.costafotiadis.deckard.net.model.ApiPangramModels
import com.costafotiadis.deckard.net.model.ApiPangramTaskCreated
import com.costafotiadis.deckard.net.model.ApiPangramTaskRequest
import com.costafotiadis.deckard.net.model.ApiPangramWindow
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.confirmVerified
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException

/**
 * Covers the half of [AiDetectorRepository] that decides *which* detector judges the text. Leaving
 * `model` off the request is not an error Pangram reports — it just answers with its default, older
 * model — so nothing but a test keeps the app and the site on the same one.
 */
class AiDetectorRepositoryTest {

    @get:Rule
    val coroutinesTestRule = CoroutinesTestRule()

    private val pangramService = mockk<PangramService>()
    private var key: ApiKey? = KEY
    private val apiKeyStore = mockk<ApiKeyStore> {
        every { has(AiProvider.Pangram) } answers { key != null }
        every { keyFor(AiProvider.Pangram) } answers { key }
    }

    private val repository = AiDetectorRepository(
        pangramService,
        SlopVerdictMapper(),
        coroutinesTestRule.testDispatcherProvider,
        apiKeyStore,
    )

    @Test
    fun `asks for the pinned model rather than Pangram's default`() = runTest {
        givenKeyWith("default", "pangram-4")
        val request = slot<ApiPangramTaskRequest>()
        coEvery { pangramService.createTask(KEY.value, capture(request)) } returns ApiPangramTaskCreated(TASK_ID)
        coEvery { pangramService.getTask(any(), TASK_ID) } returns SUCCESS

        val result = repository.detect("a passage to judge")

        assertTrue(result is Result.Success)
        assertEquals("pangram-4", request.captured.model)
        assertTrue(request.captured.publicDashboardLink)
    }

    @Test
    fun `preparing sends no text and saves detect the model check`() = runTest {
        givenKeyWith("pangram-4")
        coEvery { pangramService.createTask(any(), any()) } returns ApiPangramTaskCreated(TASK_ID)
        coEvery { pangramService.getTask(any(), TASK_ID) } returns SUCCESS

        repository.prepare()
        coVerify(exactly = 0) { pangramService.createTask(any(), any()) }
        repository.detect("a passage to judge")

        coVerify(exactly = 1) { pangramService.getModels(any()) }
    }

    @Test
    fun `a failed preparation is left for detect to run into`() = runTest {
        coEvery { pangramService.getModels(any()) } throws IOException("offline")

        repository.prepare()

        assertTrue(repository.detect("a passage to judge") is Result.Error)
    }

    @Test
    fun `fails without spending a call when the key cannot run the model`() = runTest {
        givenKeyWith("default")

        val result = repository.detect("a passage to judge")

        assertTrue(result is Result.Error)
        assertTrue((result as Result.Error).value.message!!.contains("pangram-4"))
        coVerify(exactly = 0) { pangramService.createTask(any(), any()) }
    }

    @Test
    fun `asks which models the key has once, not once per verdict`() = runTest {
        givenKeyWith("default", "pangram-4")
        coEvery { pangramService.createTask(any(), any()) } returns ApiPangramTaskCreated(TASK_ID)
        coEvery { pangramService.getTask(any(), TASK_ID) } returns SUCCESS

        repository.detect("the first passage")
        repository.detect("the second passage")

        coVerify(exactly = 1) { pangramService.getModels(any()) }
        coVerify(exactly = 2) { pangramService.createTask(any(), any()) }
    }

    @Test
    fun `a request that fails on the way does not lose the check`() = runTest {
        givenCheck()
        coEvery { pangramService.getTask(any(), TASK_ID) } throws IOException("dropped") andThenThrows
            httpError(503) andThenThrows httpError(429) andThen SUCCESS

        assertTrue(repository.detect("a passage to judge") is Result.Success)

        coVerify(exactly = 1) { pangramService.createTask(any(), any()) }
    }

    @Test
    fun `only failures in a row count towards giving up`() = runTest {
        givenCheck()
        var asked = 0
        coEvery { pangramService.getTask(any(), TASK_ID) } answers {
            asked++
            if (asked > 40) {
                SUCCESS
            } else if (asked % 2 == 0) {
                RUNNING
            } else {
                throw IOException("dropped")
            }
        }

        assertTrue(repository.detect("a passage to judge") is Result.Success)
    }

    @Test
    fun `trying again after giving up picks up the check that was sent in`() = runTest {
        givenCheck()
        coEvery { pangramService.getTask(any(), TASK_ID) } throws IOException("offline")
        assertTrue(repository.detect("a passage to judge") is Result.Error)

        coEvery { pangramService.getTask(any(), TASK_ID) } returns SUCCESS
        assertTrue(repository.detect("a passage to judge") is Result.Success)

        coVerify(exactly = 1) { pangramService.createTask(any(), any()) }
    }

    @Test
    fun `trying again after a check was cancelled picks it up`() = runTest {
        givenCheck()
        coEvery { pangramService.getTask(any(), TASK_ID) } returns RUNNING
        val first = launch { repository.detect("a passage to judge") }
        runCurrent()
        first.cancelAndJoin()

        coEvery { pangramService.getTask(any(), TASK_ID) } returns SUCCESS
        assertTrue(repository.detect("a passage to judge") is Result.Success)

        coVerify(exactly = 1) { pangramService.createTask(any(), any()) }
    }

    @Test
    fun `another text, a finished check and a failed one are all sent in afresh`() = runTest {
        givenCheck()
        coEvery { pangramService.getTask(any(), TASK_ID) } throws IOException("offline")
        repository.detect("a passage to judge")

        coEvery { pangramService.getTask(any(), TASK_ID) } returns SUCCESS
        repository.detect("another passage")
        repository.detect("another passage")
        coVerify(exactly = 3) { pangramService.createTask(any(), any()) }

        coEvery { pangramService.getTask(any(), TASK_ID) } returns SUCCESS.copy(stage = "STAGE_FAILED")
        assertTrue(repository.detect("a third passage") is Result.Error)
        assertTrue(repository.detect("a third passage") is Result.Error)
        coVerify(exactly = 5) { pangramService.createTask(any(), any()) }
    }

    @Test
    fun `a check Pangram no longer knows is given up at once and sent in afresh`() = runTest {
        givenCheck()
        coEvery { pangramService.getTask(any(), TASK_ID) } throws httpError(404)
        assertTrue(repository.detect("a passage to judge") is Result.Error)
        coVerify(exactly = 1) { pangramService.getTask(any(), TASK_ID) }

        coEvery { pangramService.getTask(any(), TASK_ID) } returns SUCCESS
        assertTrue(repository.detect("a passage to judge") is Result.Success)

        coVerify(exactly = 2) { pangramService.createTask(any(), any()) }
    }

    @Test
    fun `a check Pangram only stalls on is picked up once and then sent in afresh`() = runTest {
        givenCheck()
        val stalls = listOf<() -> ApiPangramDetection>({ RUNNING }, { throw httpError(500) })
        stalls.forEachIndexed { i, stall ->
            coEvery { pangramService.getTask(any(), TASK_ID) } answers { stall() }

            repeat(2) { assertTrue(repository.detect("passage $i") is Result.Error) }
            coVerify(exactly = 2 * i + 1) { pangramService.createTask(any(), any()) }

            repository.detect("passage $i")
            coVerify(exactly = 2 * i + 2) { pangramService.createTask(any(), any()) }
        }
    }

    @Test
    fun `being offline never costs a check its place`() = runTest {
        givenCheck()
        coEvery { pangramService.getTask(any(), TASK_ID) } throws IOException("offline")

        repeat(4) { assertTrue(repository.detect("a passage to judge") is Result.Error) }

        coVerify(exactly = 1) { pangramService.createTask(any(), any()) }
    }

    @Test
    fun `without a key nobody is asked anything`() = runTest {
        key = null

        assertFalse(repository.isReady)
        repository.prepare()
        val result = repository.detect("a passage to judge")

        assertTrue((result as Result.Error).value is NoApiKeyException)
        confirmVerified(pangramService)
    }

    @Test
    fun `another key is asked about its models, and used from then on`() = runTest {
        givenCheck()
        coEvery { pangramService.getTask(any(), TASK_ID) } returns SUCCESS
        repository.detect("a passage to judge")

        key = OTHER_KEY
        assertTrue(repository.detect("another passage") is Result.Success)

        coVerify(exactly = 1) { pangramService.getModels(OTHER_KEY.value) }
        coVerify(exactly = 1) { pangramService.createTask(OTHER_KEY.value, any()) }
        coVerify(exactly = 1) { pangramService.getTask(OTHER_KEY.value, TASK_ID) }
    }

    @Test
    fun `a check that is waiting for an answer is no use to another key`() = runTest {
        givenCheck()
        coEvery { pangramService.getTask(any(), TASK_ID) } throws IOException("offline")
        repository.detect("a passage to judge")

        key = OTHER_KEY
        coEvery { pangramService.getTask(any(), TASK_ID) } returns SUCCESS
        assertTrue(repository.detect("a passage to judge") is Result.Success)

        coVerify(exactly = 1) { pangramService.createTask(KEY.value, any()) }
        coVerify(exactly = 1) { pangramService.createTask(OTHER_KEY.value, any()) }
    }

    @Test
    fun `a check that is under way finishes on the key it was sent in with`() = runTest {
        givenCheck()
        coEvery { pangramService.getTask(any(), TASK_ID) } answers {
            key = null
            RUNNING
        } andThen SUCCESS

        assertTrue(repository.detect("a passage to judge") is Result.Success)

        coVerify(exactly = 2) { pangramService.getTask(KEY.value, TASK_ID) }
    }

    private fun givenCheck() {
        givenKeyWith("pangram-4")
        coEvery { pangramService.createTask(any(), any()) } returns ApiPangramTaskCreated(TASK_ID)
    }

    private fun httpError(code: Int) = HttpException(Response.error<Unit>(code, "".toResponseBody()))

    private fun givenKeyWith(vararg models: String) {
        coEvery { pangramService.getModels(any()) } returns ApiPangramModels(models.toList())
    }

    private companion object {
        val KEY = ApiKey.from("made-up-key")!!
        val OTHER_KEY = ApiKey.from("another-made-up-key")!!
        const val TASK_ID = "task-1"

        val SUCCESS = ApiPangramDetection(
            stage = "STAGE_SUCCESS",
            text = "a passage to judge",
            version = "4.0",
            headline = "Human Written",
            predictionShort = "Human",
            fractionAi = 0.0,
            fractionAiAssisted = 0.0,
            fractionHuman = 1.0,
            windows = listOf(
                ApiPangramWindow(label = "Human Written", confidence = "High", wordCount = 4),
            ),
        )

        val RUNNING = SUCCESS.copy(stage = "STAGE_RUNNING")
    }
}
