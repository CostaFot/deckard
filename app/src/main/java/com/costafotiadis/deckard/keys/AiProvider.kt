package com.costafotiadis.deckard.keys

/**
 * Whoever a key is for. Deckard has no accounts of his own: every call goes out on a key of the person
 * using him, and is billed to them.
 *
 * [id] names the file the key is kept in, so it outlives any renaming of the constant. [label] is a name
 * and the same in every language. [keysPage] is where the provider hands out its keys.
 */
enum class AiProvider(val id: String, val label: String, val keysPage: String) {
    /** Judges the text. There is no verdict without it. */
    Pangram(id = "pangram", label = "Pangram", keysPage = "https://www.pangram.com/apikey"),

    /** Finds the text among everything else on the screen. */
    Claude(id = "claude", label = "Claude", keysPage = "https://platform.claude.com/keys/api-keys"),
}
