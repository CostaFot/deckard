package com.costafotiadis.deckard.di

import com.costafotiadis.common.FlagProvider
import com.costafotiadis.deckard.net.API_KEY_HEADER
import com.costafotiadis.deckard.net.AnthropicService
import com.costafotiadis.deckard.net.BEARER_HEADER
import com.costafotiadis.deckard.net.ChatService
import com.costafotiadis.deckard.net.HomeOnlyInTheClear
import com.costafotiadis.deckard.net.PangramService
import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.ConnectionSpec
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    @Provides
    @Singleton
    fun providesHttpLoggingInterceptor(
        flagProvider: FlagProvider,
    ): HttpLoggingInterceptor {
        return HttpLoggingInterceptor().apply {
            redactHeader(API_KEY_HEADER)
            redactHeader(BEARER_HEADER)
            level = when {
                flagProvider.isDebugEnabled -> HttpLoggingInterceptor.Level.BODY
                else -> HttpLoggingInterceptor.Level.NONE
            }
        }
    }

    /**
     * One client for every provider: it knows of no keys, since each call names its own. It keeps no
     * cache on disk, which would hold on to the texts that were judged, and could vouch for a key on the
     * word of an answer another one got. It never talks to anybody without encryption.
     */
    @Provides
    @Singleton
    fun providesOkHttpClient(
        httpLoggingInterceptor: HttpLoggingInterceptor,
    ): OkHttpClient = OkHttpClient.Builder()
        .connectionSpecs(listOf(ConnectionSpec.MODERN_TLS))
        .addInterceptor(httpLoggingInterceptor)
        .build()

    @Provides
    @Singleton
    fun providesJson(): Json = Json {
        ignoreUnknownKeys = true
    }

    @Provides
    @Singleton
    fun providesPangramService(okHttpClient: OkHttpClient, json: Json): PangramService =
        retrofit("https://text.external-api.pangram.com/", okHttpClient, json).create(PangramService::class.java)

    /** Nothing comes from Claude until it has thought about a question, which can take most of the ten seconds the others get. */
    @Provides
    @Singleton
    fun providesAnthropicService(okHttpClient: OkHttpClient, json: Json): AnthropicService {
        val client = okHttpClient.newBuilder().readTimeout(CLAUDE_SECONDS, TimeUnit.SECONDS).build()
        return retrofit("https://api.anthropic.com/", client, json).create(AnthropicService::class.java)
    }

    /**
     * Has no address of its own, as every call brings one. What is sent goes to that address and is not sent on
     * from there, whatever answers. A model on somebody's own computer may have to be loaded first, so it gets
     * longer than the others do.
     */
    @Provides
    @Singleton
    fun providesChatService(okHttpClient: OkHttpClient, json: Json): ChatService {
        val client = okHttpClient.newBuilder()
            .connectionSpecs(listOf(ConnectionSpec.MODERN_TLS, ConnectionSpec.CLEARTEXT))
            .addNetworkInterceptor(HomeOnlyInTheClear)
            .followRedirects(false)
            .readTimeout(CHAT_SECONDS, TimeUnit.SECONDS)
            .callTimeout(CHAT_SECONDS, TimeUnit.SECONDS)
            .build()
        return retrofit("https://localhost/", client, json).create(ChatService::class.java)
    }

    private fun retrofit(baseUrl: String, okHttpClient: OkHttpClient, json: Json): Retrofit = Retrofit.Builder()
        .baseUrl(baseUrl)
        .client(okHttpClient)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()

    private const val CLAUDE_SECONDS = 20L
    private const val CHAT_SECONDS = 40L
}
