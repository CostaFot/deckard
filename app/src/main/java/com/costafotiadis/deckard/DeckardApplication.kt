package com.costafotiadis.deckard

import android.app.Application
import com.costafotiadis.common.coroutine.DispatcherProvider
import com.costafotiadis.deckard.core.initialize.AppInitializer
import com.costafotiadis.logging.logDebug
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.HiltAndroidApp
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject

@HiltAndroidApp
class DeckardApplication : Application() {

    @Inject
    lateinit var appInitializer: AppInitializer

    override fun onCreate() {
        super.onCreate()
        appInitializer.startup()
        logDebug { "onCreate application" }
    }
}

@EntryPoint
@InstallIn(SingletonComponent::class)
interface ApplicationEntryPoint {
    fun appInitializer(): AppInitializer

    fun dispatcherProvider(): DispatcherProvider
}
