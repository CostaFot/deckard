package com.costafotiadis.deckard.keys

import com.costafotiadis.deckard.net.NoApiKeyException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

class OtherAiStoreTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private val folder by lazy { File(temporaryFolder.root, "keys") }
    private val secret = newSecret()

    @Test
    fun `starts out with nobody`() {
        assertNull(store().saved.value)
        assertNull(store().load())
    }

    @Test
    fun `an AI is there at once and after a restart, with all that goes with it`() {
        val store = store()
        assertTrue(store.save(AI))

        listOf(store, store()).forEach {
            assertEquals(SavedAi(AI.address, "gpt", keyEnding = "1234", AI.manner), it.saved.value)
            assertEquals(AI, it.load())
        }
    }

    @Test
    fun `one without a key has none after that either, whatever the one before had`() {
        val store = store()
        store.save(AI)
        store.save(AT_HOME)

        listOf(store, store()).forEach {
            assertNull(it.saved.value!!.keyEnding)
            assertEquals(AT_HOME, it.load())
        }
    }

    @Test
    fun `the key is nowhere on the disk as it is`() {
        store().save(AI)

        val written = folder.walk().filter { it.isFile }.associate { it.name to it.readText() }

        assertEquals(setOf("other_ai"), written.keys)
        assertFalse(written.values.any { AI.key!!.value.dropLast(4) in it })
    }

    @Test
    fun `a key that no longer unlocks is an error, and the AI is still the one that was picked`() {
        store().save(AI)
        val store = store(newSecret())

        assertThrows(NoApiKeyException::class.java) { store.load() }
        assertEquals("gpt", store.saved.value!!.model)
    }

    @Test
    fun `once removed there is nothing left of it`() {
        val store = store()
        store.save(AI)
        store.remove()

        listOf(store, store()).forEach { assertNull(it.saved.value) }
        assertEquals(emptyList<File>(), folder.walk().filter { it.isFile }.toList())
    }

    @Test
    fun `makes nothing of a file it can't read`() {
        folder.mkdirs()
        listOf("", "{}", """{"address":"http://","model":"gpt","manner":{"shape":"schema"}}""").forEach {
            File(folder, "other_ai").writeText(it)
            assertNull(it, store().saved.value)
        }
    }

    private fun store(secret: SecretKey = this.secret) = OtherAiStore(folder, KeyCipher { secret })

    private fun newSecret() = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()

    private companion object {
        val AI = OtherAi(AiAddress.from("https://example.com/v1")!!, "gpt", ApiKey.from("made-up-key-1234"), Manner(AnswerShape.Schema, "none"))
        val AT_HOME = OtherAi(AiAddress.from("192.168.1.20:11434")!!, "qwen", key = null, Manner(AnswerShape.Any))
    }
}
