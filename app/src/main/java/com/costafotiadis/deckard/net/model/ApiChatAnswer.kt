package com.costafotiadis.deckard.net.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** What comes back from `POST /chat/completions`. There is one of the [choices], since only one is asked for. */
@Serializable
data class ApiChatAnswer(val choices: List<ApiChatChoice> = emptyList())

/** One answer. */
@Serializable
data class ApiChatChoice(val message: ApiChatMessage)

/** The [content] is a text, or with some models a list of blocks, what they were thinking among them. */
@Serializable
data class ApiChatMessage(val content: JsonElement = JsonNull) {

    /** What it says, without the thinking where that is told apart. */
    val text: String
        get() = when (content) {
            is JsonPrimitive -> content.contentOrNull.orEmpty()
            is JsonArray -> content.filterIsInstance<JsonObject>().joinToString("") { (it["text"] as? JsonPrimitive)?.contentOrNull.orEmpty() }
            is JsonObject -> ""
        }
}
