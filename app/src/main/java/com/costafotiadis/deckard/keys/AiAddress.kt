package com.costafotiadis.deckard.keys

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Where an AI takes its questions ([com.costafotiadis.deckard.net.ChatService]), as far as it is the same for
 * all of them: `https://api.openai.com/v1`.
 */
@JvmInline
value class AiAddress private constructor(private val url: HttpUrl) {

    /** Without it, whoever is on the same network can read along. */
    val isEncrypted: Boolean get() = url.isHttps

    /** What to call whoever is there: the name of a service, or else that of the computer. */
    val label: String get() = KnownAi.entries.firstOrNull { it.host == url.host }?.label ?: url.host

    /** The page to get a key on, if it is known. */
    val keysPage: String? get() = KnownAi.entries.firstOrNull { it.host == url.host }?.keysPage

    /** Whether this is where Claude is, which takes this format as well. */
    val isClaude: Boolean get() = url.host == CLAUDE_HOST

    /** The address of one of its pages, such as `models`. */
    fun page(name: String): String = "$this/$name"

    /** Whether a key for [other] is one for this as well. It is when both lead to the same program on the same computer. */
    fun isSameServiceAs(other: AiAddress): Boolean =
        url.scheme == other.url.scheme && url.host == other.url.host && url.port == other.url.port

    override fun toString(): String = url.toString().trimEnd('/')

    companion object {
        private const val CLAUDE_HOST = "api.anthropic.com"

        /** What nearly all of them have after the name. */
        private const val USUAL_PATH = "/v1"

        /** What an address ends in that was copied together with one of its pages. */
        private val PAGES = listOf("/chat/completions", "/models")

        /** The endings of names that are only known at home. */
        private val HOME_ENDINGS = listOf(".local", ".lan", ".home", ".internal", ".home.arpa")

        /**
         * The address in [text], or null when there is none. It makes up for what is easily left out or copied
         * along: the `https://`, or `http://` for a computer at home, the `/v1`, and the page at the end.
         */
        fun from(text: String): AiAddress? {
            val typed = text.filterNot { it.isWhitespace() }
            val url = (if ("://" in typed) typed else "${usualScheme(typed)}://$typed").toHttpUrlOrNull() ?: return null
            val path = PAGES.fold(url.encodedPath.trimEnd('/')) { path, page -> path.removeSuffix(page) }.trimEnd('/')
            return AiAddress(
                HttpUrl.Builder().scheme(url.scheme).host(url.host).port(url.port).encodedPath(path.ifEmpty { USUAL_PATH }).build(),
            )
        }

        private fun usualScheme(typed: String): String {
            val host = typed.substringBefore('/').substringBefore(':')
            val isHome = typed.startsWith('[') || '.' !in host || host.all { it.isDigit() || it == '.' } || HOME_ENDINGS.any(host::endsWith)
            return if (isHome) "http" else "https"
        }
    }
}
