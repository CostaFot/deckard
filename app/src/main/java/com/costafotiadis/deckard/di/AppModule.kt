package com.costafotiadis.deckard.di

import android.content.Context
import android.content.res.Resources
import com.costafotiadis.common.di.DebugFlag
import com.costafotiadis.deckard.BuildConfig
import com.costafotiadis.deckard.mascot.DutyStore
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun providesApplicationResources(@ApplicationContext context: Context): Resources {
        return context.resources
    }

    @Singleton
    @Provides
    @DebugFlag
    fun providesDebugFlag(): Boolean = BuildConfig.DEBUG

    /** In `noBackupFilesDir`, which Android never backs up and never copies to a new phone. */
    @Singleton
    @Provides
    fun providesDutyStore(@ApplicationContext context: Context): DutyStore = DutyStore(context.noBackupFilesDir)
}
