package com.costafotiadis.deckard.net.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Body of the shortest message there is, sent only to see whether a key is good for one. */
@Serializable
data class ApiClaudePing(
    val model: String,
    @SerialName("max_tokens") val maxTokens: Int,
    val messages: List<ApiClaudeTurn>,
    val thinking: ApiClaudeThinking,
)
