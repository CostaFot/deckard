package com.costafotiadis.deckard.slop

import com.costafotiadis.common.coroutine.DispatcherProvider
import com.costafotiadis.common.result.fold
import com.costafotiadis.deckard.mascot.TextPart
import com.costafotiadis.deckard.mascot.UiSlopVerdict
import com.costafotiadis.deckard.net.toServiceFailure
import com.costafotiadis.logging.logDebug
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * Judges whether the given text is AI "slop" and maps the domain verdict to its UI representation
 * ([UiSlopVerdict]) — the domain → UI seam the overlay calls (it never touches the repository
 * directly). Screen reading stays with the caller; this use case takes the already-read text.
 *
 * Gates on [MIN_WORDS_TO_DETECT]: text below the threshold returns [SlopCheck.NotEnoughText] without
 * hitting the detector (short snippets can't be judged reliably and waste the call). Of a text over
 * the [CheckLimit] in force only the start is sent, and the verdict says how long the whole of it was.
 *
 * Main-safe: all work runs on `dispatcherProvider.io`, so callers may invoke it from any thread.
 */
class DetectSlopUseCase @Inject constructor(
    private val aiDetectorRepository: AiDetectorRepository,
    private val checkLimitStore: CheckLimitStore,
    private val dispatcherProvider: DispatcherProvider,
) {
    /** Whether there is any point in reading a text at all. There is none without a key to have it judged. */
    val isReady: Boolean get() = aiDetectorRepository.isReady

    /** Call it while the text is still being read, so [invoke] has less left to wait for. */
    suspend fun prepare() = aiDetectorRepository.prepare()

    suspend operator fun invoke(text: String): SlopCheck =
        withContext(dispatcherProvider.io) {
            logDebug { text }
            val words = wordCount(text)
            if (words < MIN_WORDS_TO_DETECT) {
                return@withContext SlopCheck.NotEnoughText
            }
            val limit = checkLimitStore.selected.value.words ?: Int.MAX_VALUE
            aiDetectorRepository.detect(firstWords(text, limit)).fold(
                ifError = {
                    logDebug { "no verdict: $it" }
                    SlopCheck.Failed(it.toServiceFailure())
                },
                ifSuccess = { SlopCheck.Judged(it.toUi(cutFrom = words.takeIf { words > limit })) },
            )
        }
}

private fun DomainSlopVerdict.toUi(cutFrom: Int?): UiSlopVerdict = UiSlopVerdict(
    label = label,
    summary = summary,
    predictionShort = predictionShort,
    headline = headline,
    prediction = prediction,
    fractionAi = fractionAi,
    fractionAiAssisted = fractionAiAssisted,
    fractionHuman = fractionHuman,
    numAiSegments = numAiSegments,
    numAiAssistedSegments = numAiAssistedSegments,
    numHumanSegments = numHumanSegments,
    dashboardLink = dashboardLink,
    version = version,
    wordCount = wordCount,
    cutFrom = cutFrom,
    analyzedText = analyzedText,
    confidence = confidence,
    parts = windows.map { TextPart(it.label, it.text) },
)
