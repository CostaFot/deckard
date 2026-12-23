package com.costafotiadis.deckard.ui.keys

import com.costafotiadis.deckard.CoroutinesTestRule
import com.costafotiadis.deckard.keys.AiProvider
import com.costafotiadis.deckard.keys.ApiKey
import com.costafotiadis.deckard.keys.ApiKeyStore
import com.costafotiadis.deckard.keys.KeyCheck
import com.costafotiadis.deckard.keys.KeyChecker
import com.costafotiadis.deckard.net.ServiceFailure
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

class KeysViewModelTest {

    @get:Rule
    val coroutinesTestRule = CoroutinesTestRule()

    private val store = mockk<ApiKeyStore> {
        every { states } returns MutableStateFlow(emptyMap())
        every { save(any(), any()) } returns true
        every { remove(any()) } returns Unit
    }
    private val checker = mockk<KeyChecker>()
    private val viewModel by lazy { KeysViewModel(store, checker, coroutinesTestRule.testDispatcherProvider) }

    @Test
    fun `a key that works is kept`() {
        givenCheck(KeyCheck.Works(dollarsLeft = 3.0))

        viewModel.save(AiProvider.Pangram, " made-up-key\n")

        assertEquals(KeyAttempt.Done(KeyCheck.Works(dollarsLeft = 3.0), isSaved = true), attempt())
        verify { store.save(AiProvider.Pangram, KEY) }
    }

    @Test
    fun `a key that is refused leaves the one in use alone`() {
        val refused = KeyCheck.Failed(ServiceFailure.KeyRefused)
        givenCheck(refused)

        viewModel.save(AiProvider.Pangram, "made-up-key")

        assertEquals(KeyAttempt.Done(refused, isSaved = false), attempt())
        verify(exactly = 0) { store.save(any(), any()) }
    }

    @Test
    fun `says so when the phone would not store it`() {
        givenCheck(KeyCheck.Works())
        every { store.save(any(), any()) } returns false

        viewModel.save(AiProvider.Pangram, "made-up-key")

        assertEquals(KeyAttempt.Done(KeyCheck.Works(), isSaved = false), attempt())
    }

    @Test
    fun `checks one key at a time, and none at all when there is none`() {
        val answer = CompletableDeferred<KeyCheck>()
        coEvery { checker.check(any(), any()) } coAnswers { answer.await() }

        viewModel.save(AiProvider.Pangram, " \n")
        assertEquals(null, attempt())

        viewModel.save(AiProvider.Pangram, "made-up-key")
        viewModel.save(AiProvider.Pangram, "made-up-key")
        assertEquals(KeyAttempt.Checking, attempt())
        coVerify(exactly = 1) { checker.check(any(), any()) }

        answer.complete(KeyCheck.Works())
        assertEquals(KeyAttempt.Done(KeyCheck.Works(), isSaved = true), attempt())
    }

    @Test
    fun `opening the screen again forgets what was said, but not what is still going on`() {
        val answer = CompletableDeferred<KeyCheck>()
        coEvery { checker.check(AiProvider.Claude, any()) } coAnswers { answer.await() }
        givenCheck(KeyCheck.Works())
        viewModel.save(AiProvider.Pangram, "made-up-key")
        viewModel.save(AiProvider.Claude, "made-up-key")

        viewModel.forgetAttempts()

        assertEquals(mapOf(AiProvider.Claude to KeyAttempt.Checking), viewModel.attempts.value)
    }

    @Test
    fun `removing a key takes back what was said about it`() {
        givenCheck(KeyCheck.Works())
        viewModel.save(AiProvider.Pangram, "made-up-key")

        viewModel.remove(AiProvider.Pangram)

        assertEquals(null, attempt())
        verify { store.remove(AiProvider.Pangram) }
    }

    private fun givenCheck(check: KeyCheck) = coEvery { checker.check(AiProvider.Pangram, any()) } returns check

    private fun attempt() = viewModel.attempts.value[AiProvider.Pangram]

    private companion object {
        val KEY = ApiKey.from("made-up-key")!!
    }
}
