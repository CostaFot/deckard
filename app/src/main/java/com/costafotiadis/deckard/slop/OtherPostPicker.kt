package com.costafotiadis.deckard.slop

import com.costafotiadis.common.result.Result
import com.costafotiadis.common.result.attempt
import com.costafotiadis.common.result.fold
import com.costafotiadis.deckard.accessibility.ScreenText
import com.costafotiadis.deckard.keys.AnswerShape
import com.costafotiadis.deckard.keys.OtherAi
import com.costafotiadis.deckard.keys.OtherAiStore
import com.costafotiadis.deckard.net.ChatService
import com.costafotiadis.deckard.net.NoApiKeyException
import com.costafotiadis.deckard.net.NoChatException
import com.costafotiadis.deckard.net.asBearer
import com.costafotiadis.deckard.net.model.ApiChatFormat
import com.costafotiadis.deckard.net.model.ApiChatRequest
import com.costafotiadis.deckard.net.model.ApiChatSchema
import com.costafotiadis.deckard.net.model.ApiChatTurn
import com.costafotiadis.logging.logDebug
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import javax.inject.Inject
import javax.inject.Singleton

/**
 * [PostPicker] that asks whichever AI somebody set up ([OtherAi]). It is asked the same as Claude is, and told
 * the shape of the answer in words as well, because some take the field for that and do nothing with it. With a
 * hard question nothing is said about thinking, since that is always allowed and most models think then.
 */
@Singleton
class OtherPostPicker @Inject constructor(
    private val chatService: ChatService,
    private val questions: PostQuestions,
    private val otherAiStore: OtherAiStore,
) : PostPicker {

    override val finder: Finder
        get() = otherAiStore.saved.value.let { Finder.Other(label = it?.address?.label.orEmpty(), model = it?.model.orEmpty()) }

    override val isReady: Boolean get() = otherAiStore.saved.value != null

    override suspend fun pick(screen: ScreenText, isHard: Boolean): Result<Throwable, PickedText?> =
        questions.pick(screen, isHard) { ask(theOneInUse(), it) }

    override suspend fun findExtras(pieces: List<String>): Result<Throwable, Set<Int>> =
        questions.findExtras(pieces) { ask(theOneInUse(), it) }

    /** The same as the other [pick] with an [ai] that is not in use, to find out how good it is. */
    suspend fun pick(screen: ScreenText, ai: OtherAi): Result<Throwable, PickedText?> = questions.pick(screen) { ask(ai, it) }

    private fun theOneInUse(): OtherAi = otherAiStore.load() ?: throw NoApiKeyException()

    private suspend fun ask(ai: OtherAi, question: PostQuestion): String {
        val request = ApiChatRequest(
            model = ai.model,
            messages = listOf(
                ApiChatTurn(role = "system", content = "${question.task}\n\n$JSON_ONLY\n${question.shape}"),
                ApiChatTurn(role = "user", content = question.pieces),
            ),
            responseFormat = when (ai.manner.shape) {
                AnswerShape.Schema -> ApiChatFormat("json_schema", ApiChatSchema(name = "answer", strict = true, question.shape))
                AnswerShape.Json -> ApiChatFormat("json_object")
                AnswerShape.Any -> null
            },
            reasoningEffort = ai.manner.effort.takeUnless { question.isHard },
        )
        val answer = attempt { chatService.complete(ai.address.page("chat/completions"), ai.key?.asBearer(), request) }
            .fold(ifError = { throw if (it is SerializationException) NoChatException(it) else it }, ifSuccess = { it })
        val said = answer.choices.firstOrNull()?.message?.text ?: throw NoChatException()
        logDebug { "${ai.model} says $said" }
        return jsonIn(said, question.shape).toString()
    }

    private companion object {
        const val JSON_ONLY = "Answer with one JSON object that fits this JSON schema, and with nothing before or after it:"
    }
}

/**
 * The JSON object in what a model [said]. One that is not held to it can put its thoughts, a few words or a code
 * fence around that, and leave out a list that would have been empty. Throws a [SerializationException] when
 * there is none.
 */
internal fun jsonIn(said: String, shape: JsonObject): JsonObject {
    val answer = said.substringAfterLast(END_OF_THOUGHT)
    val start = answer.indexOf('{')
    val end = answer.lastIndexOf('}')
    if (start < 0 || end < start) throw SerializationException("There is no JSON in the answer")
    val given = Json.parseToJsonElement(answer.substring(start, end + 1)).jsonObject.filterValues { it != JsonNull }
    val lists = shape.getValue("properties").jsonObject.filterValues { it.jsonObject["type"] == JsonPrimitive("array") }.keys
    return JsonObject(lists.associateWith { JsonArray(emptyList()) } + given)
}

/** What the models that think out loud put after it, unless the program they run in keeps that apart. */
private const val END_OF_THOUGHT = "</think>"
