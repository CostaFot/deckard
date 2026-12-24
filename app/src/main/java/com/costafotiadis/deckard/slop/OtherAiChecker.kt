package com.costafotiadis.deckard.slop

import com.costafotiadis.common.coroutine.DispatcherProvider
import com.costafotiadis.common.result.Result
import com.costafotiadis.common.result.attempt
import com.costafotiadis.common.result.fold
import com.costafotiadis.common.result.map
import com.costafotiadis.deckard.keys.AiAddress
import com.costafotiadis.deckard.keys.ApiKey
import com.costafotiadis.deckard.keys.Manner
import com.costafotiadis.deckard.keys.OtherAi
import com.costafotiadis.deckard.net.ChatService
import com.costafotiadis.deckard.net.NoChatException
import com.costafotiadis.deckard.net.ServiceFailure
import com.costafotiadis.deckard.net.UnprotectedAddressException
import com.costafotiadis.deckard.net.asBearer
import com.costafotiadis.deckard.net.toServiceFailure
import com.costafotiadis.logging.logDebug
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import retrofit2.HttpException
import javax.inject.Inject
import kotlin.time.measureTimedValue

/**
 * Finds out whether an AI can find a post before it is let loose on anybody's screen, by having it find the one
 * on the [SampleScreen].
 *
 * That also settles in which [Manner] it has to be asked. A service that refuses a part of a question says so in
 * words of its own, so it is not asked which part it was: the next manner does without one.
 */
class OtherAiChecker @Inject constructor(
    private val picker: OtherPostPicker,
    private val chatService: ChatService,
    private val dispatcherProvider: DispatcherProvider,
) {
    suspend fun check(address: AiAddress, model: String, key: ApiKey?): OtherAiCheck {
        if (key.isForClaudeAlone(address)) return OtherAiCheck.KeyIsClaudes
        return check(Manner.ALL) { OtherAi(address, model, key, manner = it) }
    }

    /** The names of the models at this address, or why there are none to be had. */
    suspend fun modelsAt(address: AiAddress, key: ApiKey?): Result<OtherAiCheck, List<String>> {
        if (key.isForClaudeAlone(address)) return Result.Error(OtherAiCheck.KeyIsClaudes)
        return withContext(dispatcherProvider.io) {
            attempt(::toCheck) { chatService.getModels(address.page("models"), key?.asBearer()) }
                .map { models -> models.data.map { it.id.removePrefix(GOOGLES_PREFIX) }.sorted() }
        }
    }

    private suspend fun check(manners: List<Manner>, aiIn: (Manner) -> OtherAi): OtherAiCheck {
        val ai = aiIn(manners.first())
        val (picked, took) = measureTimedValue { picker.pick(SampleScreen.screen, ai) }
        return picked.fold(
            ifError = { error ->
                logDebug { "${ai.model} did not do as it was asked in ${ai.manner}: $error" }
                val next = manners.drop(1).dropWhile { !error.isGoneIn(it, ai.manner) }
                if (next.isEmpty()) toCheck(error) else check(next, aiIn)
            },
            ifSuccess = {
                logDebug { "${ai.model} took $took in ${ai.manner}" }
                if (it?.text == SampleScreen.POST) OtherAiCheck.Works(ai, took) else OtherAiCheck.NotUpToIt
            },
        )
    }

    /**
     * Whether there is any use in asking in the [next] manner after this went wrong in the [last]. A refusal can
     * be about any part of the question. An answer that makes no sense is about its shape.
     */
    private fun Throwable.isGoneIn(next: Manner, last: Manner): Boolean = when (this) {
        is HttpException -> code() in REFUSALS
        is SerializationException -> next.shape != last.shape
        else -> false
    }

    private fun toCheck(error: Throwable): OtherAiCheck = when (error) {
        is SerializationException -> OtherAiCheck.NotUpToIt
        is NoChatException -> OtherAiCheck.NoAiThere
        is UnprotectedAddressException -> OtherAiCheck.Unprotected
        else -> {
            val why = error.toServiceFailure()
            val isElsewhere = error is HttpException && (error.code() in NOT_HERE || error.code() in MOVED)
            if (isElsewhere && (why == ServiceFailure.TurnedDown(null) || why == ServiceFailure.NoAnswer)) OtherAiCheck.NoAiThere else OtherAiCheck.Failed(why)
        }
    }

    private fun ApiKey?.isForClaudeAlone(address: AiAddress) = this != null && isClaudes && !address.isClaude

    private companion object {
        /** Bad request, one that makes no sense, and what a program on somebody's computer says when it trips over it. */
        val REFUSALS = setOf(400, 422, 500, 501)

        /** No such page, or one that takes no questions. */
        val NOT_HERE = setOf(404, 405, 501)
        val MOVED = 300..399

        /** Google's list has this in front of every name, and it is asked for without. */
        const val GOOGLES_PREFIX = "models/"
    }
}
