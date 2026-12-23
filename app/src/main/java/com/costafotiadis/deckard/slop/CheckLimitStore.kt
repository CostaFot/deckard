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
 * Which [CheckLimit] is in force, shared between the settings screen that picks it and
 * [DetectSlopUseCase], which goes by it. It is kept the way [FindModeStore] is, for the same reasons:
 * a change counts from the next check, with no restart.
 */
@Singleton
class CheckLimitStore @Inject constructor(
    @param:ApplicationContext context: Context,
) {
    private val preferences = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    private val current = MutableStateFlow(CheckLimit.fromKey(preferences.getString(KEY, null)))

    val selected: StateFlow<CheckLimit> = current.asStateFlow()

    fun select(limit: CheckLimit) {
        current.value = limit
        preferences.edit { putString(KEY, limit.key) }
    }

    private companion object {
        const val FILE = "deckard_checking"
        const val KEY = "limit"
    }
}
