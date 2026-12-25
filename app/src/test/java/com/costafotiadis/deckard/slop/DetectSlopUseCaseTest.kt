package com.costafotiadis.deckard.slop

import com.costafotiadis.common.result.Result
import com.costafotiadis.deckard.CoroutinesTestRule
import com.costafotiadis.deckard.mascot.TextPart
import com.costafotiadis.deckard.net.NoApiKeyException
import com.costafotiadis.deckard.net.ServiceFailure
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class DetectSlopUseCaseTest {

    @get:Rule
    val coroutinesTestRule = CoroutinesTestRule()

    private val aiDetectorRepository = mockk<AiDetectorRepository>()

    private val limit = MutableStateFlow(CheckLimit.OneThousand)
    private val checkLimitStore = mockk<CheckLimitStore> { every { selected } returns limit }

    private val useCase =
        DetectSlopUseCase(aiDetectorRepository, checkLimitStore, coroutinesTestRule.testDispatcherProvider)

    @Test
    fun `judges text at or above the word threshold`() = runTest {
        coEvery { aiDetectorRepository.detect(any()) } returns Result.Success(aiVerdict)

        val result = useCase(text(words = MIN_WORDS_TO_DETECT))

        assertTrue(result is SlopCheck.Judged)
        assertEquals(SlopLabel.AI, (result as SlopCheck.Judged).verdict.label)
    }

    @Test
    fun `surfaces a detection failure, with what was wrong`() = runTest {
        coEvery { aiDetectorRepository.detect(any()) } returns Result.Error(RuntimeException("boom"))
        assertEquals(SlopCheck.Failed(ServiceFailure.NoAnswer), useCase(text(words = MIN_WORDS_TO_DETECT)))

        coEvery { aiDetectorRepository.detect(any()) } returns Result.Error(NoApiKeyException())
        assertEquals(SlopCheck.Failed(ServiceFailure.NoKey), useCase(text(words = MIN_WORDS_TO_DETECT)))
    }

    @Test
    fun `skips detection for text below the word threshold`() = runTest {
        val result = useCase(text(words = MIN_WORDS_TO_DETECT - 1))

        assertEquals(SlopCheck.NotEnoughText, result)
        coVerify(exactly = 0) { aiDetectorRepository.detect(any()) }
    }

    @Test
    fun `sends all of a text that is right at the limit`() = runTest {
        coEvery { aiDetectorRepository.detect(any()) } returns Result.Success(aiVerdict)

        val result = useCase(text(words = 1_000))

        coVerify { aiDetectorRepository.detect(text(words = 1_000)) }
        assertNull((result as SlopCheck.Judged).verdict.cutFrom)
    }

    @Test
    fun `sends only the start of a text over the limit, and says how long the whole was`() = runTest {
        coEvery { aiDetectorRepository.detect(any()) } returns Result.Success(aiVerdict)

        val result = useCase(text(words = 1_001))

        coVerify(exactly = 1) { aiDetectorRepository.detect(any()) }
        coVerify { aiDetectorRepository.detect(text(words = 1_000)) }
        assertEquals(1_001, (result as SlopCheck.Judged).verdict.cutFrom)
    }

    @Test
    fun `says so when the text was only part of a post`() = runTest {
        coEvery { aiDetectorRepository.detect(any()) } returns Result.Success(aiVerdict)

        assertTrue((useCase(text(words = 60), isPart = true) as SlopCheck.Judged).verdict.isPart)
        assertFalse((useCase(text(words = 60)) as SlopCheck.Judged).verdict.isPart)
    }

    @Test
    fun `goes by the limit picked last, and sends everything when there is none`() = runTest {
        coEvery { aiDetectorRepository.detect(any()) } returns Result.Success(aiVerdict)

        limit.value = CheckLimit.Unlimited
        val result = useCase(text(words = 20_000))

        coVerify { aiDetectorRepository.detect(text(words = 20_000)) }
        assertNull((result as SlopCheck.Judged).verdict.cutFrom)
    }

    @Test
    fun `hands on which part of the text was written how`() = runTest {
        val windows = listOf(window("I wrote this. ", SlopLabel.HUMAN), window("A machine wrote that.", SlopLabel.AI))
        coEvery { aiDetectorRepository.detect(any()) } returns Result.Success(aiVerdict.copy(windows = windows))

        val result = useCase(text(words = MIN_WORDS_TO_DETECT))

        assertEquals(
            listOf(TextPart(SlopLabel.HUMAN, "I wrote this. "), TextPart(SlopLabel.AI, "A machine wrote that.")),
            (result as SlopCheck.Judged).verdict.parts,
        )
    }

    private fun window(text: String, label: SlopLabel) = DomainSlopWindow(
        text = text,
        label = label,
        aiAssistanceScore = 0.0,
        confidence = "High",
        startIndex = 0,
        endIndex = 0,
        wordCount = 4,
        tokenLength = 4,
    )

    private fun text(words: Int): String = (1..words).joinToString(" ") { "word" }

    private companion object {
        val aiVerdict = DomainSlopVerdict(
            label = SlopLabel.AI,
            summary = "AI Detected",
            predictionShort = "AI",
            headline = "AI Detected",
            prediction = "likely AI",
            fractionAi = 0.917,
            fractionAiAssisted = 0.0,
            fractionHuman = 0.083,
            numAiSegments = 1,
            numAiAssistedSegments = 0,
            numHumanSegments = 0,
            dashboardLink = null,
            windows = emptyList(),
            version = "3.3.2",
            wordCount = 60,
            analyzedText = "word word word",
            confidence = "High",
        )
    }
}
