package com.costafotiadis.deckard.ui.keys

import com.costafotiadis.common.result.Result
import com.costafotiadis.deckard.CoroutinesTestRule
import com.costafotiadis.deckard.keys.AiAddress
import com.costafotiadis.deckard.keys.ApiKey
import com.costafotiadis.deckard.keys.Manner
import com.costafotiadis.deckard.keys.OtherAi
import com.costafotiadis.deckard.keys.OtherAiStore
import com.costafotiadis.deckard.net.NoApiKeyException
import com.costafotiadis.deckard.slop.FinderStore
import com.costafotiadis.deckard.slop.OtherAiCheck
import com.costafotiadis.deckard.slop.OtherAiChecker
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import kotlin.time.Duration.Companion.seconds

class OtherAiViewModelTest {

    @get:Rule
    val coroutinesTestRule = CoroutinesTestRule()

    private val store = mockk<OtherAiStore> {
        every { saved } returns MutableStateFlow(null)
        every { load() } returns null
        every { save(any()) } returns true
        every { remove() } returns Unit
    }
    private val checker = mockk<OtherAiChecker>()
    private val finders = mockk<FinderStore>(relaxed = true)
    private val viewModel by lazy { OtherAiViewModel(store, checker, finders, coroutinesTestRule.testDispatcherProvider) }

    @Test
    fun `one that works is kept and asked from then on`() {
        val works = OtherAiCheck.Works(AI, 1.seconds)
        coEvery { checker.check(ADDRESS, "gpt", KEY) } returns works

        viewModel.tryOut(" https://example.com ", " gpt\n", "made-up-key")

        assertEquals(Trial.Done(Asked(ADDRESS, "gpt", hasKey = true), works, isSaved = true), viewModel.progress.value.trial)
        verify { store.save(AI) }
        verify { finders.selectOther(true) }
    }

    @Test
    fun `one that is not up to it, or that the phone would not store, changes nothing`() {
        coEvery { checker.check(any(), any(), any()) } returns OtherAiCheck.NotUpToIt
        viewModel.tryOut("https://example.com", "gpt", "")
        assertEquals(Trial.Done(Asked(ADDRESS, "gpt", hasKey = false), OtherAiCheck.NotUpToIt, isSaved = false), viewModel.progress.value.trial)
        verify(exactly = 0) { store.save(any()) }

        coEvery { checker.check(any(), any(), any()) } returns OtherAiCheck.Works(AI, 1.seconds)
        every { store.save(any()) } returns false
        viewModel.tryOut("https://example.com", "gpt", "")

        assertEquals(false, (viewModel.progress.value.trial as Trial.Done).isSaved)
        verify(exactly = 0) { finders.selectOther(any()) }
    }

    @Test
    fun `the saved key goes to the service it is for, and to no other`() {
        every { store.load() } returns AI
        coEvery { checker.modelsAt(any(), any()) } returns Result.Success(emptyList())

        viewModel.findModels("https://example.com/v2", "")
        viewModel.findModels("https://example.org/v1", "")
        viewModel.findModels("http://example.com/v1", "")

        coVerify { checker.modelsAt(AiAddress.from("https://example.com/v2")!!, KEY) }
        coVerify { checker.modelsAt(AiAddress.from("https://example.org/v1")!!, null) }
        coVerify { checker.modelsAt(AiAddress.from("http://example.com/v1")!!, null) }
    }

    @Test
    fun `makes do without the saved key when it can't be read`() {
        every { store.load() } throws NoApiKeyException()
        coEvery { checker.modelsAt(any(), any()) } returns Result.Success(listOf("gpt"))

        viewModel.findModels("https://example.com", "")

        assertEquals(ModelList.Found(ADDRESS, listOf("gpt")), viewModel.progress.value.models)
        coVerify { checker.modelsAt(ADDRESS, null) }
    }

    @Test
    fun `tries one at a time, and none without an address and a model`() {
        val answer = CompletableDeferred<OtherAiCheck>()
        coEvery { checker.check(any(), any(), any()) } coAnswers { answer.await() }

        viewModel.tryOut("", "gpt", "")
        viewModel.tryOut("https://example.com", " ", "")
        assertEquals(null, viewModel.progress.value.trial)

        viewModel.tryOut("https://example.com", "gpt", "")
        viewModel.tryOut("https://example.com", "gpt", "")
        viewModel.forgetProgress()
        assertEquals(Trial.Trying, viewModel.progress.value.trial)
        coVerify(exactly = 1) { checker.check(any(), any(), any()) }

        answer.complete(OtherAiCheck.NoAiThere)
        viewModel.forgetProgress()
        assertEquals(OtherAiProgress(), viewModel.progress.value)
    }

    private companion object {
        val ADDRESS = AiAddress.from("https://example.com/v1")!!
        val KEY = ApiKey.from("made-up-key")!!
        val AI = OtherAi(ADDRESS, "gpt", KEY, Manner.ALL.first())
    }
}
