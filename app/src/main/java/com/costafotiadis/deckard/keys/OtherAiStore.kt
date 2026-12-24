package com.costafotiadis.deckard.keys

import com.costafotiadis.common.result.attempt
import com.costafotiadis.common.result.fold
import com.costafotiadis.deckard.net.NoApiKeyException
import com.costafotiadis.logging.logDebug
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Base64

/**
 * The [OtherAi] somebody set up, if there is one, kept the way [ApiKeyStore] keeps the other keys: in a file in
 * [folder], with the key locked by [cipher] and the rest in the clear.
 *
 * It is one file for all of it because the key belongs to the address. With two of them, one could be written
 * and the other not, and the key would go out to somebody it is not for.
 */
class OtherAiStore(private val folder: File, private val cipher: KeyCipher) {

    private var unlocked: ApiKey? = null

    private val current = MutableStateFlow(read()?.known())

    val saved: StateFlow<SavedAi?> = current.asStateFlow()

    /**
     * The AI to ask, or null when none was set up. Its key may have to be read and unlocked, so this is not
     * for the main thread. One that cannot be unlocked is an error and not a reason to ask somebody else: whoever
     * picked this one may have done so to keep what is on their screen from the others.
     */
    @Synchronized
    fun load(): OtherAi? {
        val saved = current.value ?: return null
        val key = if (saved.keyEnding == null) null else unlocked ?: unlock().also { unlocked = it }
        return OtherAi(saved.address, saved.model, key, saved.manner)
    }

    /** Keeps [ai] in place of the one before, key and all, and returns whether the phone would. */
    @Synchronized
    fun save(ai: OtherAi): Boolean = attempt { write(ai) }.fold(
        ifError = {
            logDebug { "the AI at ${ai.address} could not be saved: $it" }
            false
        },
        ifSuccess = {
            unlocked = ai.key
            current.value = SavedAi(ai.address, ai.model, ai.key?.ending, ai.manner)
            true
        },
    )

    @Synchronized
    fun remove() {
        file.delete()
        unlocked = null
        current.value = null
    }

    private fun unlock(): ApiKey = attempt { cipher.unlock(Base64.getDecoder().decode(checkNotNull(read()?.lockedKey))) }.fold(
        ifError = {
            logDebug { "the key for the other AI could not be unlocked: $it" }
            throw NoApiKeyException()
        },
        ifSuccess = { it },
    )

    private fun write(ai: OtherAi) {
        val locked = ai.key?.let { Base64.getEncoder().encodeToString(cipher.lock(it)) }
        folder.mkdirs()
        val draft = File(folder, "${file.name}.new")
        draft.writeText(Json.encodeToString(Stored(ai.address.toString(), ai.model, ai.manner, ai.key?.ending, locked)))
        Files.move(draft.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    }

    private fun read(): Stored? = attempt { Json.decodeFromString<Stored>(file.readText()) }.fold(ifError = { null }, ifSuccess = { it })

    private val file: File get() = File(folder, "other_ai")

    /** What is in the file. */
    @Serializable
    private data class Stored(
        val address: String,
        val model: String,
        val manner: Manner,
        val keyEnding: String? = null,
        val lockedKey: String? = null,
    ) {
        fun known(): SavedAi? = AiAddress.from(address)?.let { SavedAi(it, model, keyEnding, manner) }
    }
}
