package com.costafotiadis.deckard.net.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

/**
 * What Claude makes of a whole screen: what kind of [screen] it is, the numbers of the pieces of a
 * [notice] on it, those of the [pieces] of text somebody wrote to be read, and which of those have
 * labels in the same piece ([labelled]).
 */
@Serializable
data class ApiClaudeScreen(
    val screen: ApiClaudeScreenKind,
    val notice: List<Int>,
    val pieces: List<Int>,
    val labelled: List<ApiClaudeLabelled>,
) {

    companion object {
        /** The schema that holds Claude to this shape. */
        val SCHEMA: JsonObject = Json.parseToJsonElement(
            """
            {
              "type": "object",
              "properties": {
                "screen": {"type": "string", "enum": ["one text", "many texts", "chat", "list", "notice", "nothing"]},
                "notice": {"type": "array", "items": {"type": "integer"}},
                "pieces": {"type": "array", "items": {"type": "integer"}},
                "labelled": {
                  "type": "array",
                  "items": {
                    "type": "object",
                    "properties": {
                      "piece": {"type": "integer"},
                      "first": {"type": "string"},
                      "last": {"type": "string"}
                    },
                    "required": ["piece", "first", "last"],
                    "additionalProperties": false
                  }
                }
              },
              "required": ["screen", "notice", "pieces", "labelled"],
              "additionalProperties": false
            }
            """,
        ).jsonObject
    }
}

/** What a screen shows, which settles whether two pieces of text on it can belong together. */
@Serializable
enum class ApiClaudeScreenKind {
    @SerialName("one text")
    OneText,

    @SerialName("many texts")
    ManyTexts,

    @SerialName("chat")
    Chat,

    @SerialName("list")
    Listing,

    @SerialName("notice")
    Notice,

    @SerialName("nothing")
    Nothing,
}

/** A [piece] with labels around the text in it, and the [first] and [last] few words of that text. */
@Serializable
data class ApiClaudeLabelled(val piece: Int, val first: String, val last: String)
