package com.costafotiadis.deckard.slop

import com.costafotiadis.common.coroutine.DispatcherProvider
import com.costafotiadis.common.result.Result
import com.costafotiadis.common.result.attempt
import com.costafotiadis.deckard.BuildConfig
import com.costafotiadis.deckard.keys.AiProvider
import com.costafotiadis.deckard.keys.ApiKey
import com.costafotiadis.deckard.keys.ApiKeyStore
import com.costafotiadis.deckard.net.NoApiKeyException
import com.costafotiadis.deckard.net.NoModelException
import com.costafotiadis.deckard.net.PASSING_CODES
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
import kotlin.math.abs

/**
 * The detector to judge with, pinned rather than left to Pangram's default. The site pins the same one
 * (`scripts/pangram.mjs`), so a passage gets the same verdict wherever it is checked.
 */
internal const val PANGRAM_MODEL = "pangram-4"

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
 * task in [unanswered] for the next one with the same text to pick up. Only on the same key, though:
 * another one can be another account, which has no business asking after it.
 */
@Singleton
class AiDetectorRepository @Inject constructor(
    private val pangramService: PangramService,
    private val slopVerdictMapper: SlopVerdictMapper,
    private val dispatcherProvider: DispatcherProvider,
    private val apiKeyStore: ApiKeyStore,
) {
    /** The key that is known to have [PANGRAM_MODEL]. */
    @Volatile
    private var keyWithModel: ApiKey? = null
    private val modelCheck = Mutex()

    /** The last task that was submitted, for as long as Pangram may still have an answer to it. */
    @Volatile
    private var unanswered: SubmittedTask? = null

    /** Whether there can be a verdict at all, which takes a key unless this build makes its verdicts up. */
    val isReady: Boolean get() = isMocked || apiKeyStore.has(AiProvider.Pangram)

    /**
     * Gets everything that does not need the text out of the way while the text is still being found:
     * the model check, and the connection it leaves open for [detect] to use. Asks every time, because
     * an idle connection is dropped after a few minutes. It sends no text and costs nothing, and a
     * failure is left for [detect] to run into.
     */
    suspend fun prepare() {
        if (isMocked) return
        withContext(dispatcherProvider.io) { attempt { modelCheck.withLock { checkModel(key()) } } }
    }

    suspend fun detect(text: String): Result<Throwable, DomainSlopVerdict> {
        mockedDetection(text)?.let { return Result.Success(slopVerdictMapper.map(it)) }
        return withContext(dispatcherProvider.io) {
            attempt {
                val key = key()
                requireModel(key)
                val detection = answerTo(unanswered?.takeIf { it.text == text && it.key == key } ?: submit(text, key))
                when (detection.stage) {
                    STAGE_SUCCESS -> slopVerdictMapper.map(detection)
                    else -> error("Pangram detection ${detection.stage}: ${detection.headline}")
                }
            }
        }
    }

    private fun key(): ApiKey = apiKeyStore.keyFor(AiProvider.Pangram) ?: throw NoApiKeyException()

    private suspend fun submit(text: String, key: ApiKey): SubmittedTask {
        val request = ApiPangramTaskRequest(text = text, model = PANGRAM_MODEL, publicDashboardLink = true)
        return SubmittedTask(text, key, pangramService.createTask(key.value, request).taskId).also { unanswered = it }
    }

    /**
     * Waits for the answer to [task], and forgets the task once there is nothing left to wait for: it
     * was answered, or Pangram does not know it. One that Pangram only ever stalls on is given a second
     * chance and no third, or its text could never be judged again. Being offline is not held against it.
     */
    private suspend fun answerTo(task: SubmittedTask): ApiPangramDetection {
        val detection = try {
            poll(task)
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
     * any text is sent. Asked once per key: the answer only changes when the key does.
     */
    private suspend fun requireModel(key: ApiKey) {
        if (keyWithModel == key) return
        modelCheck.withLock { if (keyWithModel != key) checkModel(key) }
    }

    private suspend fun checkModel(key: ApiKey) {
        val models = pangramService.getModels(key.value).models
        if (PANGRAM_MODEL !in models) {
            throw NoModelException("Pangram key cannot run $PANGRAM_MODEL (it has: ${models.joinToString()})")
        }
        keyWithModel = key
    }

    /**
     * A canned detection, for seeing what Deckard makes of a post without spending a Pangram call. Off unless
     * the debug build was assembled with `-PmockVerdict=ai|assisted|human|mixed`; release hard-wires the
     * field to `off`, so the switch cannot survive a shipped build.
     *
     * It returns an API payload rather than a domain verdict so the real [SlopVerdictMapper] still
     * derives the label — a mock that picked its own could disagree with what the app would do. Only the mixed
     * one has parts, one of each kind ([inParts]).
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
            windows = (if (BuildConfig.MOCK_VERDICT == MOCK_MIXED) inParts(text) else listOf(mock.headline to text)).map { (label, part) ->
                ApiPangramWindow(text = part, label = label, confidence = "High", wordCount = wordCount(part))
            },
        )
    }

    /** This [text] in three parts of about the same length, each up to the end of a sentence or a line if there is one, by what they are called. */
    private fun inParts(text: String): List<Pair<String, String>> {
        val ends = Regex("[.!?](?=\\s)|\\n").findAll(text).map { it.range.last + 1 }.toList()
        val (first, second) = listOf(1, 2).map { third -> (text.length * third / 3).let { near -> ends.minByOrNull { abs(it - near) } ?: near } }
        return listOf(
            "Human Written" to text.substring(0, first),
            "AI-Generated" to text.substring(first, second),
            "Moderately AI-Assisted" to text.substring(second),
        )
    }

    /** One canned verdict. The wording is Pangram's own vocabulary, so what he says reads as it would. */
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
    private suspend fun poll(task: SubmittedTask): ApiPangramDetection? {
        var failures = 0
        repeat(MAX_POLL_ATTEMPTS) {
            try {
                val detection = pangramService.getTask(task.key.value, task.id)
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
    private class SubmittedTask(
        val text: String,
        val key: ApiKey,
        val id: String,
        @Volatile var hasStalled: Boolean = false,
    )

    companion object {
        private const val STAGE_SUCCESS = "STAGE_SUCCESS"
        private const val STAGE_FAILED = "STAGE_FAILED"

        /** With the round trip on top this stays under the five requests a second Pangram allows. */
        private const val POLL_INTERVAL_MS = 100L
        private const val MAX_POLL_ATTEMPTS = 250

        /** With the pauses in between that is at least seven and a half seconds of nothing but failures. */
        private const val MAX_FAILURES_IN_A_ROW = 5
        private const val FIRST_RETRY_DELAY_MS = 500L

        private const val MOCK_AI = "ai"
        private const val MOCK_ASSISTED = "assisted"
        private const val MOCK_HUMAN = "human"
        private const val MOCK_MIXED = "mixed"
        private val MOCKS = setOf(MOCK_AI, MOCK_ASSISTED, MOCK_HUMAN, MOCK_MIXED)

        /** Whether this build makes its verdicts up, in which case it needs no key and asks nobody. */
        val isMocked: Boolean get() = BuildConfig.MOCK_VERDICT in MOCKS
    }
}
