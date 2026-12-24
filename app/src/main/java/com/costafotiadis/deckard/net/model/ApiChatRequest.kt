package com.costafotiadis.deckard.net.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/**
 * Body of `POST /chat/completions`. Only the first two are taken by everybody. A service can refuse the
 * others, and then they are left out ([com.costafotiadis.deckard.keys.Manner]). There is no limit on the
 * length of the answer, because the field for it has two names and each is refused by somebody.
 */
@Serializable
data class ApiChatRequest(
    val model: String,
    val messages: List<ApiChatTurn>,
    @SerialName("response_format") val responseFormat: ApiChatFormat? = null,
    @SerialName("reasoning_effort") val reasoningEffort: String? = null,
)

/** One turn of the conversation. */
@Serializable
data class ApiChatTurn(val role: String, val content: String)

/** The shape the answer has to have: any JSON, or JSON that fits a [jsonSchema]. */
@Serializable
data class ApiChatFormat(val type: String, @SerialName("json_schema") val jsonSchema: ApiChatSchema? = null)

/** A JSON schema the answer is held to. It has to have a name, which means nothing. */
@Serializable
data class ApiChatSchema(val name: String, val strict: Boolean, val schema: JsonObject)
