package com.costafotiadis.deckard.keys

import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Locks an [ApiKey] so that it can be written to a file, and unlocks it again. It does so with
 * [secretKey], which in the app is one the phone keeps to itself ([keystoreSecret]).
 */
class KeyCipher(private val secretKey: () -> SecretKey) {

    fun lock(key: ApiKey): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, secretKey()) }
        return cipher.iv + cipher.doFinal(key.value.encodeToByteArray())
    }

    /** Throws when [locked] was locked with another secret, or is not what [lock] made of the key. */
    fun unlock(locked: ByteArray): ApiKey {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(TAG_BITS, locked, 0, IV_BYTES))
        return checkNotNull(ApiKey.from(cipher.doFinal(locked, IV_BYTES, locked.size - IV_BYTES).decodeToString()))
    }

    private companion object {
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_BYTES = 12
        const val TAG_BITS = 128
    }
}
