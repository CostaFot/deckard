package com.costafotiadis.deckard.net.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Claude's answer. [content] holds blocks of several types; only the `text` ones carry [ApiClaudeBlock.text]. */
@Serializable
data class ApiClaudeMessage(
    val content: List<ApiClaudeBlock> = emptyList(),
    @SerialName("stop_reason") val stopReason: String? = null,
)

/** One block of an [ApiClaudeMessage]. */
@Serializable
data class ApiClaudeBlock(val type: String, val text: String? = null)
