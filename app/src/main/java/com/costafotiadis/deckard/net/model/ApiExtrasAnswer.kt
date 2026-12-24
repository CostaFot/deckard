package com.costafotiadis.deckard.net.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

/** What a model makes of a single post: the numbers of the pieces that are not its text, the [extras]. */
@Serializable
data class ApiExtrasAnswer(val extras: List<Int>) {

    companion object {
        /** The schema that holds a model to this shape, without which it sometimes thinks out loud. */
        val SCHEMA: JsonObject = Json.parseToJsonElement(
            """
            {
              "type": "object",
              "properties": {"extras": {"type": "array", "items": {"type": "integer"}}},
              "required": ["extras"],
              "additionalProperties": false
            }
            """,
        ).jsonObject
    }
}
