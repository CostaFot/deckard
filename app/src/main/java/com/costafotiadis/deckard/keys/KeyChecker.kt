package com.costafotiadis.deckard.keys

import com.costafotiadis.common.coroutine.DispatcherProvider
import com.costafotiadis.common.result.attempt
import com.costafotiadis.common.result.fold
import com.costafotiadis.deckard.net.AnthropicService
import com.costafotiadis.deckard.net.NoModelException
import com.costafotiadis.deckard.net.PangramService
import com.costafotiadis.deckard.net.ServiceFailure
import com.costafotiadis.deckard.net.model.ApiClaudePing
import com.costafotiadis.deckard.net.model.ApiClaudeThinking
import com.costafotiadis.deckard.net.model.ApiClaudeTurn
import com.costafotiadis.deckard.net.toServiceFailure
import com.costafotiadis.deckard.slop.CLAUDE_MODEL
import com.costafotiadis.deckard.slop.PANGRAM_MODEL
import com.costafotiadis.logging.logDebug
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * Finds out whether a key is any good before it is kept, by asking its provider for the very model Deckard
 * works with.
 *
 * With Pangram that is free. With Claude it takes a message of one token, which costs next to nothing:
 * the calls that are free have nothing to say about an account that is empty.
 */
class KeyChecker @Inject constructor(
    private val pangramService: PangramService,
    private val anthropicService: AnthropicService,
    private val dispatcherProvider: DispatcherProvider,
) {
    suspend fun check(provider: AiProvider, key: ApiKey): KeyCheck {
        if (provider != AiProvider.Claude && key.value.startsWith(CLAUDE_KEY_START)) {
            return KeyCheck.WrongProvider(AiProvider.Claude)
        }
        return withContext(dispatcherProvider.io) {
            attempt {
                when (provider) {
                    AiProvider.Pangram -> checkPangram(key)
                    AiProvider.Claude -> checkClaude(key)
                }
            }.fold(
                ifError = {
                    logDebug { "the key for $provider failed its check: $it" }
                    KeyCheck.Failed(it.toServiceFailure())
                },
                ifSuccess = { it },
            )
        }
    }

    /** What the account has left is good to know and no more than that: without an answer the key still works. */
    private suspend fun checkPangram(key: ApiKey): KeyCheck {
        if (PANGRAM_MODEL !in pangramService.getModels(key.value).models) {
            throw NoModelException("The key does not come with $PANGRAM_MODEL")
        }
        val dollarsLeft = attempt { pangramService.getBalance(key.value).available.toDoubleOrNull() }
            .fold(ifError = { null }, ifSuccess = { it })
        return if (dollarsLeft != null && dollarsLeft <= 0) {
            KeyCheck.Failed(ServiceFailure.OutOfCredit)
        } else {
            KeyCheck.Works(dollarsLeft)
        }
    }

    private suspend fun checkClaude(key: ApiKey): KeyCheck {
        anthropicService.ping(
            key.value,
            ApiClaudePing(
                model = CLAUDE_MODEL,
                maxTokens = 1,
                messages = listOf(ApiClaudeTurn(role = "user", content = "Hi")),
                thinking = ApiClaudeThinking(type = "disabled"),
            ),
        )
        return KeyCheck.Works()
    }

    private companion object {
        /** How every key of Claude's starts. */
        const val CLAUDE_KEY_START = "sk-ant-"
    }
}
