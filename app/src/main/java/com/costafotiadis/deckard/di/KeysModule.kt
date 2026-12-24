package com.costafotiadis.deckard.di

import android.content.Context
import com.costafotiadis.deckard.BuildConfig
import com.costafotiadis.deckard.keys.AiProvider
import com.costafotiadis.deckard.keys.ApiKey
import com.costafotiadis.deckard.keys.ApiKeyStore
import com.costafotiadis.deckard.keys.KeyCipher
import com.costafotiadis.deckard.keys.OtherAiStore
import com.costafotiadis.deckard.keys.keystoreSecret
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object KeysModule {

    @Provides
    @Singleton
    fun providesApiKeyStore(@ApplicationContext context: Context): ApiKeyStore = ApiKeyStore(
        folder = keysFolder(context),
        cipher = KeyCipher(::keystoreSecret),
        builtIn = buildMap {
            ApiKey.from(BuildConfig.AI_DETECTOR_API_KEY)?.let { put(AiProvider.Pangram, it) }
            ApiKey.from(BuildConfig.ANTHROPIC_API_KEY)?.let { put(AiProvider.Claude, it) }
        },
    )

    @Provides
    @Singleton
    fun providesOtherAiStore(@ApplicationContext context: Context): OtherAiStore =
        OtherAiStore(folder = keysFolder(context), cipher = KeyCipher(::keystoreSecret))

    /** In `noBackupFilesDir`, which Android never backs up and never copies to a new phone. */
    private fun keysFolder(context: Context) = File(context.noBackupFilesDir, "keys")
}
