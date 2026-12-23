package com.costafotiadis.deckard.net

/**
 * The header a key travels in, which Pangram and Claude happen to spell the same way. Shared so that the
 * logging interceptor hides the very header the calls send: separate literals would drift, and the keys
 * would be in logcat.
 */
internal const val API_KEY_HEADER = "x-api-key"
