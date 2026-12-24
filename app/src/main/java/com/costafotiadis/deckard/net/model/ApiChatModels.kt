package com.costafotiadis.deckard.net.model

import kotlinx.serialization.Serializable

/** The models a service has to offer (`GET /models`). */
@Serializable
data class ApiChatModels(val data: List<ApiChatModel> = emptyList())

/** One of them. The [id] is what it is asked for by. */
@Serializable
data class ApiChatModel(val id: String)
