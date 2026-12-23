package com.costafotiadis.deckard.slop

import android.content.Context
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Which [FindMode] is in force, shared between the settings screen that picks it and the reader that
 * goes by it. It is kept the way [com.costafotiadis.deckard.shutter.ShutterEffectStore] is, for the
 * same reasons: a change counts from the next double tap, with no restart.
 */
@Singleton
class FindModeStore @Inject constructor(
    @param:ApplicationContext context: Context,
) {
    private val preferences = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    private val current = MutableStateFlow(FindMode.fromKey(preferences.getString(KEY, null)))

    val selected: StateFlow<FindMode> = current.asStateFlow()

    fun select(mode: FindMode) {
        current.value = mode
        preferences.edit { putString(KEY, mode.key) }
    }

    private companion object {
        const val FILE = "deckard_finding"
        const val KEY = "mode"
    }
}
