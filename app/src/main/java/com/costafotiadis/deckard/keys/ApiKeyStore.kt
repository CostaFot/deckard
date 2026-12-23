package com.costafotiadis.deckard.keys

import com.costafotiadis.common.result.attempt
import com.costafotiadis.common.result.fold
import com.costafotiadis.logging.logDebug
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Base64

/**
 * The keys Deckard works with, shared between the screen they are pasted into and whatever calls a
 * provider: a change counts from the next call, with no restart.
 *
 * Each key is a file of its own in [folder], locked by [cipher]. Next to it in the clear is how it ends,
 * so that [states] can be told without unlocking anything, which takes too long for the main thread. In
 * the app the folder is one Android leaves out of backups, and out of what it copies to a new phone.
 *
 * [builtIn] are the keys a debug build brings along. One that was pasted in goes before those.
 */
class ApiKeyStore(
    private val folder: File,
    private val cipher: KeyCipher,
    private val builtIn: Map<AiProvider, ApiKey>,
) {
    private val unlocked = mutableMapOf<AiProvider, ApiKey>()

    private val current = MutableStateFlow(AiProvider.entries.associateWith { saved(it) ?: unsaved(it) })

    val states: StateFlow<Map<AiProvider, KeyState>> = current.asStateFlow()

    fun has(provider: AiProvider): Boolean = current.value.getValue(provider) != KeyState.Missing

    /**
     * The key to call [provider] with, or null when there is none. The first time it has to be read and
     * unlocked, so this is not for the main thread. One that cannot be unlocked counts as missing until it
     * is pasted in again or the app starts anew, and its file stays, in case it was only the moment.
     */
    @Synchronized
    fun keyFor(provider: AiProvider): ApiKey? = when (current.value.getValue(provider)) {
        KeyState.Missing -> null
        KeyState.BuiltIn -> builtIn[provider]
        is KeyState.Saved -> unlocked[provider] ?: unlock(provider)
    }

    /** Keeps [key] for [provider] in place of whatever was there, and returns whether the phone would. */
    @Synchronized
    fun save(provider: AiProvider, key: ApiKey): Boolean = attempt { write(provider, key) }.fold(
        ifError = {
            logDebug { "the key for $provider could not be saved: $it" }
            false
        },
        ifSuccess = {
            unlocked[provider] = key
            tell(provider, KeyState.Saved(key.ending))
            true
        },
    )

    @Synchronized
    fun remove(provider: AiProvider) {
        fileOf(provider).delete()
        unlocked -= provider
        tell(provider, unsaved(provider))
    }

    private fun unlock(provider: AiProvider): ApiKey? =
        attempt { cipher.unlock(Base64.getDecoder().decode(fileOf(provider).readLines()[1])) }.fold(
            ifError = {
                logDebug { "the key for $provider could not be unlocked: $it" }
                tell(provider, unsaved(provider))
                builtIn[provider]
            },
            ifSuccess = { key -> key.also { unlocked[provider] = it } },
        )

    private fun write(provider: AiProvider, key: ApiKey) {
        val locked = Base64.getEncoder().encodeToString(cipher.lock(key))
        folder.mkdirs()
        val draft = File(folder, "${provider.id}.new").apply { writeText("${key.ending}\n$locked") }
        Files.move(draft.toPath(), fileOf(provider).toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    }

    private fun saved(provider: AiProvider): KeyState? = attempt { fileOf(provider).readLines() }.fold(
        ifError = { null },
        ifSuccess = { lines -> if (lines.size == 2) KeyState.Saved(ending = lines[0]) else null },
    )

    private fun unsaved(provider: AiProvider): KeyState = if (provider in builtIn) KeyState.BuiltIn else KeyState.Missing

    private fun tell(provider: AiProvider, state: KeyState) = current.update { it + (provider to state) }

    private fun fileOf(provider: AiProvider) = File(folder, provider.id)
}
