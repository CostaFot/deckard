package com.costafotiadis.deckard.keys

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

private const val KEYSTORE = "AndroidKeyStore"
private const val ALIAS = "deckard_api_keys"
private const val SECRET_BITS = 256

/**
 * The secret Deckard's keys are locked with, made the first time it is asked for. It lives in the Android
 * Keystore, where the app can use it and never see it, so a copy of the app's files is worth nothing on
 * another device.
 */
internal fun keystoreSecret(): SecretKey {
    val keystore = KeyStore.getInstance(KEYSTORE).apply { load(null) }
    return keystore.getKey(ALIAS, null) as SecretKey? ?: newSecret()
}

private fun newSecret(): SecretKey = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
    .apply {
        init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(SECRET_BITS)
                .build(),
        )
    }
    .generateKey()
