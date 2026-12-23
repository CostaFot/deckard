package com.costafotiadis.deckard.ui.keys

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.costafotiadis.common.coroutine.DispatcherProvider
import com.costafotiadis.deckard.keys.AiProvider
import com.costafotiadis.deckard.keys.ApiKey
import com.costafotiadis.deckard.keys.ApiKeyStore
import com.costafotiadis.deckard.keys.KeyCheck
import com.costafotiadis.deckard.keys.KeyChecker
import com.costafotiadis.deckard.keys.KeyState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** How it goes with a key somebody has just pasted in. */
sealed interface KeyAttempt {
    data object Checking : KeyAttempt

    /** [isSaved] goes by [check], unless the phone would not store the key. */
    data class Done(val check: KeyCheck, val isSaved: Boolean) : KeyAttempt
}

/**
 * Checks the keys that are pasted in and has the good ones kept. It is here and not in the screen because a
 * check takes a moment, and turning the phone or going back in the meantime should not call it off.
 */
@HiltViewModel
class KeysViewModel @Inject constructor(
    private val apiKeyStore: ApiKeyStore,
    private val keyChecker: KeyChecker,
    private val dispatcherProvider: DispatcherProvider,
) : ViewModel() {

    private val current = MutableStateFlow(emptyMap<AiProvider, KeyAttempt>())

    val keys: StateFlow<Map<AiProvider, KeyState>> = apiKeyStore.states

    /** The last thing that was tried for each provider, until [forgetAttempts]. */
    val attempts: StateFlow<Map<AiProvider, KeyAttempt>> = current.asStateFlow()

    fun save(provider: AiProvider, pasted: String) {
        val key = ApiKey.from(pasted) ?: return
        if (current.value[provider] == KeyAttempt.Checking) return
        current.update { it + (provider to KeyAttempt.Checking) }
        viewModelScope.launch {
            val check = keyChecker.check(provider, key)
            val isSaved = check.isWorthKeeping &&
                withContext(dispatcherProvider.io) { apiKeyStore.save(provider, key) }
            current.update { it + (provider to KeyAttempt.Done(check, isSaved)) }
        }
    }

    fun remove(provider: AiProvider) {
        current.update { it - provider }
        viewModelScope.launch { withContext(dispatcherProvider.io) { apiKeyStore.remove(provider) } }
    }

    /** Lets go of everything that is done, so that the screen has nothing old to say when it is opened. */
    fun forgetAttempts() = current.update { attempts -> attempts.filterValues { it == KeyAttempt.Checking } }
}
