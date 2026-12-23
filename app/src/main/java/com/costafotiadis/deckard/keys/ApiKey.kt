package com.costafotiadis.deckard.keys

/**
 * A key as it goes into a request header: printable ASCII and nothing else. OkHttp refuses a header with
 * anything more in it, with an error that quotes the whole value, which would put the key in the log.
 */
@JvmInline
value class ApiKey private constructor(val value: String) {

    /** The last few characters, enough to tell one key from another. */
    val ending: String get() = value.takeLast(ENDING_LENGTH)

    /** Never the key, so that it cannot end up in a log by way of whatever holds it. */
    override fun toString(): String = "ApiKey(hidden)"

    companion object {
        private const val ENDING_LENGTH = 4

        /** What there is of a key in [text], without the spaces and line breaks that come along with a paste. */
        fun from(text: String): ApiKey? = text.filter { it in '!'..'~' }.ifEmpty { null }?.let(::ApiKey)
    }
}
