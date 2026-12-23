package com.costafotiadis.deckard.net.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Response to Pangram's `GET /balance`. [available] is what the key's account has left in dollars, spelled
 * out as a decimal, and it can be less than nothing.
 */
@Serializable
data class ApiPangramBalance(@SerialName("available_balance_usd") val available: String)
