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
 * goes by it. They are the same process, so the flow is what keeps them in step: a change counts from the
 * next double tap, with no restart. The preferences file only carries the choice across one.
 *
 * A single enum does not earn DataStore (which the version catalog has but nothing in this repo
 * uses) and its coroutine plumbing: the value has to be readable the instant somebody needs it, which is
 * exactly what DataStore will not do.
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
