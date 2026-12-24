package com.costafotiadis.deckard.net

import com.costafotiadis.common.result.attempt
import com.costafotiadis.common.result.fold
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import retrofit2.HttpException

/**
 * Why a provider did not do what it was asked, as far as that makes a difference to whoever is waiting: most
 * of these are theirs to put right, and each in another way.
 */
sealed interface ServiceFailure {
    /** There is no key to ask with. */
    data object NoKey : ServiceFailure

    /** The provider does not accept the key. */
    data object KeyRefused : ServiceFailure

    /** The key is good, and there is nothing left on its account. */
    data object OutOfCredit : ServiceFailure

    /** The model Deckard is made for is not one the key can use, or is no longer there. */
    data object NoModel : ServiceFailure

    /** The provider wants none of it for a reason of its own, which it may have put into [words]. */
    data class TurnedDown(val words: String?) : ServiceFailure

    /** There was no answer, or none to go by: no connection, too much to do, something broken. */
    data object NoAnswer : ServiceFailure
}

/** Thrown in place of a call that there is no key for. */
class NoApiKeyException : Exception("There is no key for this")

/** Thrown when the key may not use the model Deckard is made for. */
class NoModelException(message: String) : Exception(message)

/**
 * What [this] comes down to. It goes by status and error code alone, since the wording of a message is the
 * provider's to change. Where those two do not settle it the message is passed on as it is. That is how an
 * empty Claude account may show up, for one.
 */
fun Throwable.toServiceFailure(): ServiceFailure = when (this) {
    is NoApiKeyException -> ServiceFailure.NoKey
    is NoModelException -> ServiceFailure.NoModel
    is HttpException -> refusal(code(), errorBody())
    else -> ServiceFailure.NoAnswer
}

private fun refusal(status: Int, body: JsonObject): ServiceFailure {
    val error = body["error"] as? JsonObject
    val isOverSpendLimit = (error?.get("details") as? JsonObject)?.text("error_code") in SPEND_LIMIT_CODES
    val names = setOfNotNull(error?.text("type"), error?.text("code"))
    return when {
        status == 401 -> ServiceFailure.KeyRefused
        status == 402 || names.any { it in EMPTY_ACCOUNT_CODES } -> ServiceFailure.OutOfCredit
        status == 404 && names.any { it in NO_MODEL_CODES } -> ServiceFailure.NoModel
        status in 400..499 && (status !in PASSING_CODES || isOverSpendLimit) ->
            ServiceFailure.TurnedDown(words = (error?.text("message") ?: body.text("detail"))?.shortened())

        else -> ServiceFailure.NoAnswer
    }
}

/**
 * The JSON object that came with the refusal, or an empty one. Google puts it into a list. Peeks, so that it
 * can be asked for again.
 */
private fun HttpException.errorBody(): JsonObject = attempt {
    when (val body = Json.parseToJsonElement(response()!!.errorBody()!!.source().peek().readUtf8())) {
        is JsonArray -> body.first().jsonObject
        else -> body.jsonObject
    }
}.fold(ifError = { JsonObject(emptyMap()) }, ifSuccess = { it })

private fun JsonObject.text(name: String): String? =
    (get(name) as? JsonPrimitive)?.contentOrNull?.trim()?.ifEmpty { null }

private fun String.shortened(): String = if (length <= MAX_WORDS_LENGTH) this else take(MAX_WORDS_LENGTH).trimEnd() + "…"

/** Request timeout and too many requests: the two 4xx that are about the moment. */
internal val PASSING_CODES = setOf(408, 429)

/** The two reasons for a 429 that do not pass by themselves: Claude's caps on what an account may spend. */
private val SPEND_LIMIT_CODES = setOf("enforced_spend_limit_reached", "contract_spend_limit_reached")

/** How OpenAI says that an account is empty, which it does with a 429 like any other. */
private val EMPTY_ACCOUNT_CODES = setOf("credit_balance_exhausted", "insufficient_quota")

/** How Claude and OpenAI say that there is no such model, and not that there is no such page. */
private val NO_MODEL_CODES = setOf("not_found_error", "model_not_found")

/** What fits a speech bubble without it taking over the screen. */
private const val MAX_WORDS_LENGTH = 220
