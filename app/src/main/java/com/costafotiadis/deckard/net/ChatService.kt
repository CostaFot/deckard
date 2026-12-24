package com.costafotiadis.deckard.net

import com.costafotiadis.deckard.keys.ApiKey
import com.costafotiadis.deckard.net.model.ApiChatAnswer
import com.costafotiadis.deckard.net.model.ApiChatModels
import com.costafotiadis.deckard.net.model.ApiChatRequest
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Url

/**
 * The format OpenAI came up with, which nearly every AI service takes by now, and so do the programs that
 * run a model on one's own computer. Whose it is comes with each call: the whole address, and the key it goes
 * out on ([asBearer]). One that wants no key gets none.
 */
interface ChatService {

    @POST
    suspend fun complete(
        @Url url: String,
        @Header(BEARER_HEADER) bearer: String?,
        @Body request: ApiChatRequest,
    ): ApiChatAnswer

    /** The models there are to ask. */
    @GET
    suspend fun getModels(@Url url: String, @Header(BEARER_HEADER) bearer: String?): ApiChatModels
}

/** This key the way a [ChatService] takes it. */
internal fun ApiKey.asBearer(): String = "Bearer $value"

/** Thrown when something answers that is no AI, or none that takes this format. */
class NoChatException(cause: Throwable? = null) : Exception("What answered is not an AI", cause)
