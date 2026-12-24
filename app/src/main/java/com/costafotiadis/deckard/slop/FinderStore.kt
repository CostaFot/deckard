package com.costafotiadis.deckard.slop

import android.content.Context
import androidx.core.content.edit
import com.costafotiadis.deckard.keys.AiProvider
import com.costafotiadis.deckard.keys.ApiKeyStore
import com.costafotiadis.deckard.keys.KeyState
import com.costafotiadis.deckard.keys.OtherAiStore
import com.costafotiadis.deckard.keys.SavedAi
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Who finds the post: Claude, unless somebody set up another AI and wants that one. It follows from what
 * there is to ask and from what was picked, so it is worked out anew whenever it is wanted, and only the pick
 * is kept, the way [FindModeStore] does.
 */
@Singleton
class FinderStore @Inject constructor(
    @param:ApplicationContext context: Context,
    private val apiKeyStore: ApiKeyStore,
    private val otherAiStore: OtherAiStore,
) {
    private val preferences = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    private val wantsOther = MutableStateFlow(preferences.getBoolean(KEY, false))

    val now: Finders get() = findersFrom(apiKeyStore.states.value, otherAiStore.saved.value, wantsOther.value)

    val changes: Flow<Finders> = combine(apiKeyStore.states, otherAiStore.saved, wantsOther, ::findersFrom)

    fun select(finder: Finder) = selectOther(finder is Finder.Other)

    /** Has the other AI asked from now on, or Claude. */
    fun selectOther(isWanted: Boolean) {
        wantsOther.value = isWanted
        preferences.edit { putBoolean(KEY, isWanted) }
    }

    private companion object {
        const val FILE = "deckard_finder"
        const val KEY = "wants_other"
    }
}

/**
 * The finders there are with these [keys] and this [other] AI. With one of the two there is nothing to pick, and
 * with neither it is Claude who is missing.
 */
internal fun findersFrom(keys: Map<AiProvider, KeyState>, other: SavedAi?, wantsOther: Boolean): Finders {
    val claude = Finder.Claude.takeIf { keys[AiProvider.Claude] != KeyState.Missing }
    val another = other?.let { Finder.Other(it.address.label, it.model) }
    return Finders(
        all = listOfNotNull(claude, another),
        inForce = (if (wantsOther) another ?: claude else claude ?: another) ?: Finder.Claude,
    )
}
