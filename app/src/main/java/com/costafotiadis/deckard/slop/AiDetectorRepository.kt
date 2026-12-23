package com.costafotiadis.deckard.slop

import com.costafotiadis.common.coroutine.DispatcherProvider
import com.costafotiadis.common.result.Result
import com.costafotiadis.common.result.attempt
import com.costafotiadis.deckard.BuildConfig
import com.costafotiadis.deckard.net.PangramService
import com.costafotiadis.deckard.net.model.ApiPangramDetection
import com.costafotiadis.deckard.net.model.ApiPangramTaskRequest
import com.costafotiadis.deckard.net.model.ApiPangramWindow
import com.costafotiadis.logging.logDebug
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import retrofit2.HttpException
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Boundary for AI-content ("slop") detection: callers hand it the on-screen text and get back a
 * [DomainSlopVerdict]. Maps API → domain only (no UI knowledge); the domain → UI step lives in
 * [DetectSlopUseCase].
 *
 * Backed by Pangram ([PangramService]), whose API is asynchronous: [detect] submits the text with
 * `POST /task`, polls `GET /task/{id}` until the task reaches a terminal stage, and maps a
 * successful result via [SlopVerdictMapper]. The whole flow runs on `dispatcherProvider.io` and is
 * wrapped with `attempt {}`, so any network error, failure stage, or timeout surfaces as a
 * [Result.Error] and callers degrade gracefully — including a key that cannot run [PANGRAM_MODEL].
 *
 * A task is paid for once it is submitted, so it is not let go of lightly. [poll] rides out requests
 * that fail on the way, and a [detect] that ends without an answer, given up or cancelled, leaves its
 * task in [unanswered] for the next one with the same text to pick up.
 */
@Singleton
class AiDetectorRepository @Inject constructor(
    private val pangramService: PangramService,
    private val slopVerdictMapper: SlopVerdictMapper,
    private val dispatcherProvider: DispatcherProvider,
) {
    @Volatile
    private var modelAvailable = false
    private val modelCheck = Mutex()

    /** The last task that was submitted, for as long as Pangram may still have an answer to it. */
    @Volatile
    private var unanswered: SubmittedTask? = null

    /**
     * Gets everything that does not need the text out of the way while the text is still being found:
     * the model check, and the connection it leaves open for [detect] to use. Asks every time, because
     * an idle connection is dropped after a few minutes. It sends no text and costs nothing, and a
     * failure is left for [detect] to run into.
     */
    suspend fun prepare() {
        if (BuildConfig.MOCK_VERDICT in MOCKS) return
        withContext(dispatcherProvider.io) { attempt { modelCheck.withLock { checkModel() } } }
    }

    suspend fun detect(text: String): Result<Throwable, DomainSlopVerdict> {
        mockedDetection(text)?.let { return Result.Success(slopVerdictMapper.map(it)) }
        return withContext(dispatcherProvider.io) {
            attempt {
                requireModel()
                val detection = answerTo(unanswered?.takeIf { it.text == text } ?: submit(text))
                when (detection.stage) {
                    STAGE_SUCCESS -> slopVerdictMapper.map(detection)
                    else -> error("Pangram detection ${detection.stage}: ${detection.headline}")
                }
            }
        }
    }

    private suspend fun submit(text: String): SubmittedTask {
        val request = ApiPangramTaskRequest(text = text, model = PANGRAM_MODEL, publicDashboardLink = true)
        return SubmittedTask(text, pangramService.createTask(request).taskId).also { unanswered = it }
    }

    /**
     * Waits for the answer to [task], and forgets the task once there is nothing left to wait for: it
     * was answered, or Pangram does not know it. One that Pangram only ever stalls on is given a second
     * chance and no third, or its text could never be judged again. Being offline is not held against it.
     */
    private suspend fun answerTo(task: SubmittedTask): ApiPangramDetection {
        val detection = try {
            poll(task.id)
        } catch (failure: HttpException) {
            if (failure.isPassing) stalled(task) else forget(task)
            throw failure
        }
        if (detection == null) stalled(task) else forget(task)
        return detection ?: error("Pangram detection timed out after $MAX_POLL_ATTEMPTS polls")
    }

    private fun stalled(task: SubmittedTask) {
        if (task.hasStalled) forget(task)
        task.hasStalled = true
    }

    private fun forget(task: SubmittedTask) {
        if (unanswered === task) unanswered = null
    }

    /**
     * Fails unless the key may actually run [PANGRAM_MODEL], the way the site's `scripts/pangram.mjs`
     * does. `POST /task` rejects a model the key cannot have, so this changes an opaque mid-detection
     * HTTP error into one that names the model and lists what the key does have — and it fails before
     * any text is sent. Asked once per process: the answer only changes when the key does.
     */
    private suspend fun requireModel() {
        if (modelAvailable) return
        modelCheck.withLock { if (!modelAvailable) checkModel() }
    }

    private suspend fun checkModel() {
        val models = pangramService.getModels().models
        check(PANGRAM_MODEL in models) {
            "Pangram key cannot run $PANGRAM_MODEL (it has: ${models.joinToString()})"
        }
        modelAvailable = true
    }

    /**
     * A canned detection, for seeing the report card without spending a Pangram call. Off unless the
     * debug build was assembled with `-PmockVerdict=ai|assisted|human|mixed`; release hard-wires the
     * field to `off`, so the switch cannot survive a shipped build.
     *
     * It returns an API payload rather than a domain verdict so the real [SlopVerdictMapper] still
     * derives the label — a mock that picked its own could disagree with what the app would do.
     */
    private fun mockedDetection(text: String): ApiPangramDetection? {
        val mock = when (BuildConfig.MOCK_VERDICT) {
            MOCK_AI -> Mock("AI", "Fully AI-Generated", ai = 1.0, assisted = 0.0, human = 0.0)
            MOCK_ASSISTED -> Mock("Mixed", "Lightly AI-Assisted", ai = 0.12, assisted = 0.63, human = 0.25)
            MOCK_HUMAN -> Mock("Human", "Mostly Human Written", ai = 0.0, assisted = 0.06, human = 0.94)
            MOCK_MIXED -> Mock("Mixed", "Mixed", ai = 0.48, assisted = 0.31, human = 0.21)
            else -> return null
        }
        return ApiPangramDetection(
            stage = STAGE_SUCCESS,
            text = text,
            version = "mock",
            headline = mock.headline,
            prediction = "A canned verdict. No detector was consulted.",
            predictionShort = mock.predictionShort,
            fractionAi = mock.ai,
            fractionAiAssisted = mock.assisted,
            fractionHuman = mock.human,
            numAiSegments = 1,
            numAiAssistedSegments = 1,
            numHumanSegments = 1,
            dashboardLink = "https://www.pangram.com/",
            windows = listOf(
                ApiPangramWindow(
                    text = text,
                    label = mock.headline,
                    confidence = "High",
                    wordCount = wordCount(text),
                ),
            ),
        )
    }

    /** One canned verdict. The wording is Pangram's own vocabulary, so the card reads as it would. */
    private data class Mock(
        val predictionShort: String,
        val headline: String,
        val ai: Double,
        val assisted: Double,
        val human: Double,
    )

    /**
     * Asks for the task until it has reached a terminal stage, or returns null when it takes too long.
     * A request that fails in a way that may pass is asked again after a pause that doubles each time,
     * and only [MAX_FAILURES_IN_A_ROW] of them end the wait.
     */
    private suspend fun poll(taskId: String): ApiPangramDetection? {
        var failures = 0
        repeat(MAX_POLL_ATTEMPTS) {
            try {
                val detection = pangramService.getTask(taskId)
                if (detection.stage == STAGE_SUCCESS || detection.stage == STAGE_FAILED) return detection
                failures = 0
                delay(POLL_INTERVAL_MS)
            } catch (failure: Exception) {
                if (!failure.isPassing || ++failures == MAX_FAILURES_IN_A_ROW) throw failure
                logDebug { "asking for the verdict failed $failures times in a row: $failure" }
                delay(FIRST_RETRY_DELAY_MS shl (failures - 1))
            }
        }
        return null
    }

    /** Whether the same request may well work a moment later. */
    private val Exception.isPassing: Boolean
        get() = this is IOException || (this is HttpException && (code() in PASSING_CODES || code() >= 500))

    /** [hasStalled] is whether a wait for it has already ended without Pangram saying how it went. */
    private class SubmittedTask(val text: String, val id: String, @Volatile var hasStalled: Boolean = false)

    private companion object {
        /**
         * The detector to judge with, pinned rather than left to Pangram's default. The site pins
         * the same one (`scripts/pangram.mjs`), so a passage gets the same verdict wherever it is
         * checked.
         */
        const val PANGRAM_MODEL = "pangram-4"
        const val STAGE_SUCCESS = "STAGE_SUCCESS"
        const val STAGE_FAILED = "STAGE_FAILED"

        /** With the round trip on top this stays under the five requests a second Pangram allows. */
        const val POLL_INTERVAL_MS = 100L
        const val MAX_POLL_ATTEMPTS = 250

        /** With the pauses in between that is at least seven and a half seconds of nothing but failures. */
        const val MAX_FAILURES_IN_A_ROW = 5
        const val FIRST_RETRY_DELAY_MS = 500L

        /** Request timeout and too many requests: the two 4xx that are about the moment. */
        val PASSING_CODES = setOf(408, 429)
        const val MOCK_AI = "ai"
        const val MOCK_ASSISTED = "assisted"
        const val MOCK_HUMAN = "human"
        const val MOCK_MIXED = "mixed"
        val MOCKS = setOf(MOCK_AI, MOCK_ASSISTED, MOCK_HUMAN, MOCK_MIXED)
    }
}
