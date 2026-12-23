package com.costafotiadis.deckard.keys

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test
import java.security.GeneralSecurityException
import javax.crypto.KeyGenerator
import kotlin.experimental.xor

class KeyCipherTest {

    private val secret = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
    private val cipher = KeyCipher { secret }
    private val key = ApiKey.from("made-up-key-1234")!!

    @Test
    fun `unlocks what it has locked`() {
        assertEquals(key, cipher.unlock(cipher.lock(key)))
    }

    @Test
    fun `never locks the same key the same way twice`() {
        assertFalse(cipher.lock(key).contentEquals(cipher.lock(key)))
    }

    @Test
    fun `takes nothing that was tampered with`() {
        val locked = cipher.lock(key)

        locked.indices.forEach { i ->
            val changed = locked.copyOf().also { it[i] = it[i] xor 1 }
            assertThrows(GeneralSecurityException::class.java) { cipher.unlock(changed) }
        }
    }
}
