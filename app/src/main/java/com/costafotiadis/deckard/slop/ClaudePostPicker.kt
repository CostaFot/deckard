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
import com.costafotiadis.deckard.net.model.ApiClaudeScreen
import com.costafotiadis.deckard.net.model.ApiClaudeThinking
import com.costafotiadis.deckard.net.model.ApiClaudeTurn
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import javax.inject.Inject
import javax.inject.Singleton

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
) : PostPicker {

    override val isReady: Boolean get() = BuildConfig.ANTHROPIC_API_KEY.isNotBlank()

    override suspend fun pick(screen: ScreenText): Result<Throwable, String?> = withContext(dispatcherProvider.io) {
        attempt {
            val answer = ask(PostPickerPrompt.WHOLE_SCREEN, screen.items.map { it.text }, ApiClaudeScreen.SCHEMA)
            PostPickerPrompt.textInTheMiddle(json.decodeFromString<ApiClaudeScreen>(answer), screen)
        }
    }

    override suspend fun cleanUp(pieces: List<String>): Result<Throwable, String?> = withContext(dispatcherProvider.io) {
        attempt {
            val answer = ask(PostPickerPrompt.ONE_POST, pieces, ApiClaudePieces.SCHEMA)
            val kept = json.decodeFromString<ApiClaudePieces>(answer).pieces.distinct().sorted().mapNotNull { pieces.getOrNull(it - 1) }
            kept.joinToString("\n\n").ifEmpty { null }
        }
    }

    private suspend fun ask(system: String, pieces: List<String>, schema: JsonObject): String {
        val message = anthropicService.createMessage(
            ApiClaudeRequest(
                model = MODEL,
                maxTokens = MAX_TOKENS,
                system = system,
                messages = listOf(ApiClaudeTurn(role = "user", content = PostPickerPrompt.question(pieces))),
                thinking = ApiClaudeThinking(type = "disabled"),
                outputConfig = ApiClaudeOutputConfig(
                    effort = "low",
                    format = ApiClaudeOutputFormat(type = "json_schema", schema = schema),
                ),
            ),
        )
        check(message.stopReason == END_TURN) { "Claude stopped early: ${message.stopReason}" }
        return message.content.filter { it.type == "text" }.joinToString("") { it.text.orEmpty() }
    }

    private companion object {
        const val MODEL = "claude-haiku-5-5"
        const val MAX_TOKENS = 600
        const val END_TURN = "end_turn"
    }
}
