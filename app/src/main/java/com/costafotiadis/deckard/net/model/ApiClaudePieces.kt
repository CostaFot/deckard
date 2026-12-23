package com.costafotiadis.deckard.net.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

/** What Claude is asked for: the numbers of the pieces of text that belong to a post. */
@Serializable
data class ApiClaudePieces(val pieces: List<Int>) {

    companion object {
        /** The schema that holds Claude to this shape, without which it sometimes thinks out loud. */
        val SCHEMA: JsonObject = Json.parseToJsonElement(
            """
            {
              "type": "object",
              "properties": {"pieces": {"type": "array", "items": {"type": "integer"}}},
              "required": ["pieces"],
              "additionalProperties": false
            }
            """,
        ).jsonObject
    }
}
