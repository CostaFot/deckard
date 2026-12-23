package com.costafotiadis.deckard.slop

import com.costafotiadis.common.coroutine.DispatcherProvider
import com.costafotiadis.common.result.Result
import com.costafotiadis.common.result.attempt
import com.costafotiadis.deckard.BuildConfig
import com.costafotiadis.deckard.accessibility.ScreenText
import com.costafotiadis.deckard.net.AnthropicService
import com.costafotiadis.deckard.net.model.ApiClaudeOutputConfig
import com.costafotiadis.deckard.net.model.ApiClaudeOutputFormat
import com.costafotiadis.deckard.net.model.ApiClaudePieces
import com.costafotiadis.deckard.net.model.ApiClaudeRequest
import com.costafotiadis.deckard.net.model.ApiClaudeThinking
import com.costafotiadis.deckard.net.model.ApiClaudeTurn
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

/**
 * [PostPicker] that asks Claude Haiku which text on the screen is a post ([PostPickerPrompt]). The
 * model needs no knowledge of the app in front, which is what the hand-written rules this replaces
 * could not do without. Thinking is off and the answer is a few numbers, because somebody is
 * standing there waiting for it.
 */
@Singleton
class ClaudePostPicker @Inject constructor(
    private val anthropicService: AnthropicService,
    private val json: Json,
    private val dispatcherProvider: DispatcherProvider,
) : PostPicker {

    override val isReady: Boolean get() = BuildConfig.ANTHROPIC_API_KEY.isNotBlank()

    override suspend fun pick(screen: ScreenText): Result<Throwable, String?> = withContext(dispatcherProvider.io) {
        attempt {
            val message = anthropicService.createMessage(
                ApiClaudeRequest(
                    model = MODEL,
                    maxTokens = MAX_TOKENS,
                    system = PostPickerPrompt.SYSTEM,
                    messages = listOf(ApiClaudeTurn(role = "user", content = PostPickerPrompt.question(screen))),
                    thinking = ApiClaudeThinking(type = "disabled"),
                    outputConfig = ApiClaudeOutputConfig(
                        effort = "low",
                        format = ApiClaudeOutputFormat(type = "json_schema", schema = ApiClaudePieces.SCHEMA),
                    ),
                ),
            )
            check(message.stopReason == END_TURN) { "Claude stopped early: ${message.stopReason}" }
            val answer = message.content.filter { it.type == "text" }.joinToString("") { it.text.orEmpty() }
            PostPickerPrompt.post(json.decodeFromString<ApiClaudePieces>(answer).pieces, screen)
        }
    }

    private companion object {
        const val MODEL = "claude-haiku-5-5"
        const val MAX_TOKENS = 200
        const val END_TURN = "end_turn"
    }
}
