package com.costafotiadis.deckard.slop

import com.costafotiadis.common.coroutine.DispatcherProvider
import com.costafotiadis.common.result.Result
import com.costafotiadis.common.result.attempt
import com.costafotiadis.deckard.accessibility.ScreenText
import com.costafotiadis.deckard.keys.AiProvider
import com.costafotiadis.deckard.keys.ApiKeyStore
import com.costafotiadis.deckard.net.AnthropicService
import com.costafotiadis.deckard.net.NoApiKeyException
import com.costafotiadis.deckard.net.model.ApiClaudeExtras
import com.costafotiadis.deckard.net.model.ApiClaudeOutputConfig
import com.costafotiadis.deckard.net.model.ApiClaudeOutputFormat
import com.costafotiadis.deckard.net.model.ApiClaudeRequest
import com.costafotiadis.deckard.net.model.ApiClaudeScreen
import com.costafotiadis.deckard.net.model.ApiClaudeThinking
import com.costafotiadis.deckard.net.model.ApiClaudeTurn
import com.costafotiadis.logging.logDebug
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import javax.inject.Inject
import javax.inject.Singleton

internal const val CLAUDE_MODEL = "claude-haiku-5-5"

/**
 * [PostPicker] that asks Claude Haiku ([PostPickerPrompt]). It needs no knowledge of the app in front.
 * Thinking is off and the answer is a few numbers, because somebody is standing there waiting for it:
 * with thinking on it got a few more screens in a hundred right, and took over three seconds on one in
 * ten.
 */
@Singleton
class ClaudePostPicker @Inject constructor(
    private val anthropicService: AnthropicService,
    private val json: Json,
    private val dispatcherProvider: DispatcherProvider,
    private val apiKeyStore: ApiKeyStore,
) : PostPicker {

    override val isReady: Boolean get() = apiKeyStore.has(AiProvider.Claude)

    override suspend fun pick(screen: ScreenText): Result<Throwable, PickedText?> = withContext(dispatcherProvider.io) {
        attempt {
            val buttons = screen.items.indices.filter { screen.items[it].isButton }.toSet()
            val answer = ask(PostPickerPrompt.WHOLE_SCREEN, PostPickerPrompt.question(screen.items.map { it.text }, buttons), ApiClaudeScreen.SCHEMA)
            PostPickerPrompt.textInTheMiddle(json.decodeFromString<ApiClaudeScreen>(answer), screen)
        }
    }

    override suspend fun findExtras(pieces: List<String>): Result<Throwable, Set<Int>> = withContext(dispatcherProvider.io) {
        attempt {
            val answer = ask(PostPickerPrompt.ONE_POST, PostPickerPrompt.question(pieces), ApiClaudeExtras.SCHEMA)
            json.decodeFromString<ApiClaudeExtras>(answer).extras.map { it - 1 }.toSet()
        }
    }

    private suspend fun ask(system: String, question: String, schema: JsonObject): String {
        val key = apiKeyStore.keyFor(AiProvider.Claude) ?: throw NoApiKeyException()
        val message = anthropicService.createMessage(
            key.value,
            ApiClaudeRequest(
                model = CLAUDE_MODEL,
                maxTokens = MAX_TOKENS,
                system = system,
                messages = listOf(ApiClaudeTurn(role = "user", content = question)),
                thinking = ApiClaudeThinking(type = "disabled"),
                outputConfig = ApiClaudeOutputConfig(
                    effort = "low",
                    format = ApiClaudeOutputFormat(type = "json_schema", schema = schema),
                ),
            ),
        )
        check(message.stopReason == END_TURN) { "Claude stopped early: ${message.stopReason}" }
        return message.content.filter { it.type == "text" }.joinToString("") { it.text.orEmpty() }.also { logDebug { "Claude says $it" } }
    }

    private companion object {
        const val MAX_TOKENS = 600
        const val END_TURN = "end_turn"
    }
}
