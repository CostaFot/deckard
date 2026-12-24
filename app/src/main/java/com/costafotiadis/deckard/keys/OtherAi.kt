package com.costafotiadis.deckard.keys

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * An AI somebody picked to find the post in place of Claude: where it is, which [model] to ask there and in
 * what [manner]. There is no [key] for one that wants none.
 */
data class OtherAi(val address: AiAddress, val model: String, val key: ApiKey?, val manner: Manner)

/** What there is of an [OtherAi], without its key. [keyEnding] is how that ends, to tell it from another. */
data class SavedAi(val address: AiAddress, val model: String, val keyEnding: String?, val manner: Manner)

/**
 * How to put a question so that a model takes it. They all go by one format and each refuses another part of
 * it, so which one it has to be is found out by trying ([com.costafotiadis.deckard.slop.OtherAiChecker]).
 *
 * [shape] is what the answer is held to. [effort] is how much to think before answering, as little as it can
 * be told to, because somebody is standing there waiting for it. Without one it does as it likes.
 */
@Serializable
data class Manner(val shape: AnswerShape, val effort: String? = null) {

    companion object {
        /** From the one that gets the best answer the soonest to the one that everybody takes. */
        val ALL: List<Manner> = listOf(
            Manner(AnswerShape.Schema, "none"),
            Manner(AnswerShape.Schema, "minimal"),
            Manner(AnswerShape.Schema, "low"),
            Manner(AnswerShape.Schema),
            Manner(AnswerShape.Json, "none"),
            Manner(AnswerShape.Json, "low"),
            Manner(AnswerShape.Json),
            Manner(AnswerShape.Any),
        )
    }
}

/** How firmly a model can be held to the shape of its answer. */
@Serializable
enum class AnswerShape {
    /** To the very fields. */
    @SerialName("schema")
    Schema,

    /** To JSON, and to the fields only by asking for them. */
    @SerialName("json")
    Json,

    /** By asking, and no more. */
    @SerialName("any")
    Any,
}
