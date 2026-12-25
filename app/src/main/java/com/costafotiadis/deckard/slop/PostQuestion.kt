package com.costafotiadis.deckard.slop

import com.costafotiadis.common.coroutine.DispatcherProvider
import com.costafotiadis.common.result.Result
import com.costafotiadis.common.result.attempt
import com.costafotiadis.deckard.accessibility.ScreenText
import com.costafotiadis.deckard.net.model.ApiExtrasAnswer
import com.costafotiadis.deckard.net.model.ApiScreenAnswer
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import javax.inject.Inject

/**
 * One question to a model: the [task], the [pieces] it is about, and the JSON [shape] its answer has to have. It is to
 * think about one that [isHard], and to answer any other right away.
 */
class PostQuestion(val task: String, val pieces: String, val shape: JsonObject, val isHard: Boolean = false)

/**
 * Both questions there are ([PostPickerPrompt]) and what becomes of the answers, which is the same whoever is
 * asked. How to ask is up to each [PostPicker], and what it hands back is the JSON the model said.
 */
class PostQuestions @Inject constructor(
    private val json: Json,
    private val dispatcherProvider: DispatcherProvider,
) {

    /** What [PostPicker.pick] is to return. */
    suspend fun pick(screen: ScreenText, isHard: Boolean = false, ask: suspend (PostQuestion) -> String): Result<Throwable, PickedText?> =
        withContext(dispatcherProvider.io) {
            attempt {
                val buttons = screen.items.indices.filter { screen.items[it].isButton }.toSet()
                val pieces = PostPickerPrompt.question(screen.items.map { it.text }, buttons)
                val answer = ask(PostQuestion(PostPickerPrompt.WHOLE_SCREEN, pieces, ApiScreenAnswer.SCHEMA, isHard))
                PostPickerPrompt.textInTheMiddle(json.decodeFromString<ApiScreenAnswer>(answer), screen.aimed?.read() ?: screen)
            }
        }

    /** What [PostPicker.findExtras] is to return. */
    suspend fun findExtras(pieces: List<String>, ask: suspend (PostQuestion) -> String): Result<Throwable, Set<Int>> =
        withContext(dispatcherProvider.io) {
            attempt {
                val answer = ask(PostQuestion(PostPickerPrompt.ONE_POST, PostPickerPrompt.question(pieces), ApiExtrasAnswer.SCHEMA))
                json.decodeFromString<ApiExtrasAnswer>(answer).extras.map { it - 1 }.toSet()
            }
        }
}
