package com.costafotiadis.deckard.net

import com.costafotiadis.deckard.net.model.ApiClaudeMessage
import com.costafotiadis.deckard.net.model.ApiClaudePing
import com.costafotiadis.deckard.net.model.ApiClaudeRequest
import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.Headers
import retrofit2.http.POST

private const val VERSION = "anthropic-version: 2026-10-21"

/**
 * Claude's Messages API, the one endpoint of it Deckard uses. Written on Retrofit rather than on
 * Anthropic's Java SDK, whose core jar alone is 56 MB. Every call names the key it goes out on, the way
 * [PangramService] does.
 */
interface AnthropicService {

    @Headers(VERSION)
    @POST("v1/messages")
    suspend fun createMessage(
        @Header(API_KEY_HEADER) key: String,
        @Body request: ApiClaudeRequest,
    ): ApiClaudeMessage

    /** Asks next to nothing, to find out whether [key] works. */
    @Headers(VERSION)
    @POST("v1/messages")
    suspend fun ping(
        @Header(API_KEY_HEADER) key: String,
        @Body request: ApiClaudePing,
    ): ApiClaudeMessage
}
