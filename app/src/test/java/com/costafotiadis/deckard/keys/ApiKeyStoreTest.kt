package com.costafotiadis.deckard.keys

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

class ApiKeyStoreTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private val folder by lazy { File(temporaryFolder.root, "keys") }
    private val secret = newSecret()

    @Test
    fun `starts out with nothing`() {
        val store = store()

        assertFalse(store.has(AiProvider.Pangram))
        assertNull(store.keyFor(AiProvider.Pangram))
        assertEquals(KeyState.Missing, store.states.value[AiProvider.Claude])
    }

    @Test
    fun `a saved key is there at once and after a restart, for its own provider only`() {
        val store = store()
        assertTrue(store.save(AiProvider.Pangram, KEY))

        listOf(store, store()).forEach {
            assertTrue(it.has(AiProvider.Pangram))
            assertEquals(KEY, it.keyFor(AiProvider.Pangram))
            assertEquals(KeyState.Saved(ending = "1234"), it.states.value[AiProvider.Pangram])
            assertFalse(it.has(AiProvider.Claude))
        }
    }

    @Test
    fun `the key is nowhere on the disk as it is`() {
        store().save(AiProvider.Pangram, KEY)

        val written = folder.walk().filter { it.isFile }.associate { it.name to it.readText() }

        assertEquals(setOf("pangram"), written.keys)
        assertFalse(written.values.any { KEY.value.dropLast(4) in it })
    }

    @Test
    fun `the last key saved is the one in use`() {
        val store = store()
        store.save(AiProvider.Pangram, KEY)
        store.save(AiProvider.Pangram, OTHER_KEY)

        assertEquals(OTHER_KEY, store.keyFor(AiProvider.Pangram))
        assertEquals(OTHER_KEY, store().keyFor(AiProvider.Pangram))
        assertEquals(KeyState.Saved(ending = "5678"), store.states.value[AiProvider.Pangram])
    }

    @Test
    fun `a removed key is gone for good`() {
        val store = store()
        store.save(AiProvider.Pangram, KEY)
        store.remove(AiProvider.Pangram)

        listOf(store, store()).forEach {
            assertFalse(it.has(AiProvider.Pangram))
            assertNull(it.keyFor(AiProvider.Pangram))
        }
        assertEquals(emptyList<String>(), folder.list().orEmpty().toList())
    }

    @Test
    fun `a pasted key goes before the one that came with the build, until it is removed`() {
        val store = store(builtIn = mapOf(AiProvider.Claude to KEY))
        assertEquals(KeyState.BuiltIn, store.states.value[AiProvider.Claude])
        assertEquals(KEY, store.keyFor(AiProvider.Claude))

        store.save(AiProvider.Claude, OTHER_KEY)
        assertEquals(OTHER_KEY, store.keyFor(AiProvider.Claude))

        store.remove(AiProvider.Claude)
        assertEquals(KeyState.BuiltIn, store.states.value[AiProvider.Claude])
        assertEquals(KEY, store.keyFor(AiProvider.Claude))
    }

    @Test
    fun `a key that cannot be unlocked counts as missing, and can be pasted in again`() {
        store().save(AiProvider.Pangram, KEY)
        val store = store(secret = { newSecret() })

        assertNull(store.keyFor(AiProvider.Pangram))
        assertFalse(store.has(AiProvider.Pangram))
        assertEquals("it was only the moment", KEY, store().keyFor(AiProvider.Pangram))
    }

    @Test
    fun `a file that is cut short or full of something else is no key`() {
        folder.mkdirs()
        listOf("", "1234", "1234\n", "1234\n!!", "1234\nAAAA", "1\n2\n3").forEach { content ->
            File(folder, "pangram").writeText(content)

            assertNull(content, store().keyFor(AiProvider.Pangram))
        }
    }

    @Test
    fun `says so when the phone will not store a key`() {
        val withoutKeystore = store(secret = { error("no keystore") })
        assertFalse(withoutKeystore.save(AiProvider.Pangram, KEY))
        assertFalse(withoutKeystore.has(AiProvider.Pangram))

        folder.parentFile!!.resolve("keys").writeText("not a folder")
        assertFalse(store().save(AiProvider.Pangram, KEY))
    }

    private fun store(
        builtIn: Map<AiProvider, ApiKey> = emptyMap(),
        secret: () -> SecretKey = { this.secret },
    ) = ApiKeyStore(folder, KeyCipher(secret), builtIn)

    private fun newSecret(): SecretKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()

    private companion object {
        val KEY = ApiKey.from("made-up-key-1234")!!
        val OTHER_KEY = ApiKey.from("another-made-up-key-5678")!!
    }
}
