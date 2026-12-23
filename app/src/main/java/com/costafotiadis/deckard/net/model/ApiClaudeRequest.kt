package com.costafotiadis.deckard.net.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/** Body of Claude's `POST /v1/messages`: one question, answered in a few tokens. */
@Serializable
data class ApiClaudeRequest(
    val model: String,
    @SerialName("max_tokens") val maxTokens: Int,
    val system: String,
    val messages: List<ApiClaudeTurn>,
    val thinking: ApiClaudeThinking,
    @SerialName("output_config") val outputConfig: ApiClaudeOutputConfig,
)

/** One turn of the conversation. */
@Serializable
data class ApiClaudeTurn(val role: String, val content: String)

/** Whether the model reasons before it answers. */
@Serializable
data class ApiClaudeThinking(val type: String)

/** How much work the model puts in, and the shape its answer has to have. */
@Serializable
data class ApiClaudeOutputConfig(val effort: String, val format: ApiClaudeOutputFormat)

/** A JSON schema the answer is held to. */
@Serializable
data class ApiClaudeOutputFormat(val type: String, val schema: JsonObject)
