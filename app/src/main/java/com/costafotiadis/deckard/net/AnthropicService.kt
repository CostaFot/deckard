package com.costafotiadis.deckard.net

import com.costafotiadis.deckard.net.model.ApiClaudeMessage
import com.costafotiadis.deckard.net.model.ApiClaudeRequest
import retrofit2.http.Body
import retrofit2.http.POST

/**
 * Claude's Messages API, the one call of it Deckard makes. Written on Retrofit rather than on
 * Anthropic's Java SDK, whose core jar alone is 56 MB. The key and version headers are added in
 * [com.costafotiadis.deckard.di.NetworkModule], on a client of its own: Pangram's key travels in a
 * header of the same name.
 */
interface AnthropicService {

    @POST("v1/messages")
    suspend fun createMessage(@Body request: ApiClaudeRequest): ApiClaudeMessage
}
