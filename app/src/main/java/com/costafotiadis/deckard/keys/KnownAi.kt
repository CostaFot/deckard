package com.costafotiadis.deckard.keys

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * The services and programs whose address nobody should have to look up. Any other will do as well.
 *
 * The [address] of a program on one's own computer has a gap in it where that computer goes, and it wants no
 * key, so there is no [keysPage] either. [label] is a name and the same in every language.
 */
enum class KnownAi(val label: String, val address: String, val keysPage: String? = null) {
    OpenAi("OpenAI", "https://api.openai.com/v1", "https://platform.openai.com/settings/organization/api-keys"),
    Google("Google", "https://generativelanguage.googleapis.com/v1beta/openai", "https://aistudio.google.com/apikey"),
    OpenRouter("OpenRouter", "https://openrouter.ai/api/v1", "https://openrouter.ai/keys"),
    Mistral("Mistral", "https://api.mistral.ai/v1", "https://console.mistral.ai/api-keys"),
    Groq("Groq", "https://api.groq.com/openai/v1", "https://console.groq.com/keys"),
    DeepSeek("DeepSeek", "https://api.deepseek.com/v1", "https://platform.deepseek.com/api_keys"),
    Ollama("Ollama", "http://:11434/v1"),
    LmStudio("LM Studio", "http://:1234/v1"),
    ;

    /** The name of its computer, for one that has the same address for everybody. */
    val host: String? get() = address.toHttpUrlOrNull()?.host
}
