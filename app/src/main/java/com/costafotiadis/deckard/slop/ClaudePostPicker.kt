package com.costafotiadis.deckard.slop

import com.costafotiadis.common.result.Result
import com.costafotiadis.deckard.accessibility.ScreenText
import com.costafotiadis.deckard.keys.AiProvider
import com.costafotiadis.deckard.keys.ApiKeyStore
import com.costafotiadis.deckard.net.AnthropicService
import com.costafotiadis.deckard.net.NoApiKeyException
import com.costafotiadis.deckard.net.model.ApiClaudeOutputConfig
import com.costafotiadis.deckard.net.model.ApiClaudeOutputFormat
import com.costafotiadis.deckard.net.model.ApiClaudeRequest
import com.costafotiadis.deckard.net.model.ApiClaudeThinking
import com.costafotiadis.deckard.net.model.ApiClaudeTurn
import com.costafotiadis.logging.logDebug
import javax.inject.Inject
import javax.inject.Singleton

internal const val CLAUDE_MODEL = "claude-haiku-5-5"

/**
 * [PostPicker] that asks Claude Haiku ([PostPickerPrompt]). It needs no knowledge of the app in front.
 * Thinking is off and the answer is a few numbers, because somebody is standing there waiting for it:
 * with thinking on it got a few more screens in a hundred right, and took over three seconds on one in
 * ten. A hard question is worth that wait. More effort than a low one was not: that took longer still and got
 * next to nothing more right.
 */
@Singleton
class ClaudePostPicker @Inject constructor(
    private val anthropicService: AnthropicService,
    private val questions: PostQuestions,
    private val apiKeyStore: ApiKeyStore,
) : PostPicker {

    override val finder: Finder = Finder.Claude

    override val isReady: Boolean get() = apiKeyStore.has(AiProvider.Claude)

    override suspend fun pick(screen: ScreenText, isHard: Boolean): Result<Throwable, PickedText?> = questions.pick(screen, isHard, ::ask)

    override suspend fun findExtras(pieces: List<String>): Result<Throwable, Set<Int>> = questions.findExtras(pieces, ::ask)

    private suspend fun ask(question: PostQuestion): String {
        val key = apiKeyStore.keyFor(AiProvider.Claude) ?: throw NoApiKeyException()
        val message = anthropicService.createMessage(
            key.value,
            ApiClaudeRequest(
                model = CLAUDE_MODEL,
                maxTokens = if (question.isHard) MAX_TOKENS_WITH_THOUGHTS else MAX_TOKENS,
                system = question.task,
                messages = listOf(ApiClaudeTurn(role = "user", content = question.pieces)),
                thinking = ApiClaudeThinking(type = if (question.isHard) "adaptive" else "disabled"),
                outputConfig = ApiClaudeOutputConfig(
                    effort = "low",
                    format = ApiClaudeOutputFormat(type = "json_schema", schema = question.shape),
                ),
            ),
        )
        check(message.stopReason == END_TURN) { "Claude stopped early: ${message.stopReason}" }
        return message.content.filter { it.type == "text" }.joinToString("") { it.text.orEmpty() }.also { logDebug { "Claude says $it" } }
    }

    private companion object {
        const val MAX_TOKENS = 600
        const val MAX_TOKENS_WITH_THOUGHTS = 4_000
        const val END_TURN = "end_turn"
    }
}
