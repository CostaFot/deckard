package com.costafotiadis.deckard.ui

import androidx.compose.runtime.Composable
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.costafotiadis.deckard.keys.AiProvider
import com.costafotiadis.deckard.keys.KeyState
import com.costafotiadis.deckard.keys.SavedAi
import com.costafotiadis.deckard.slop.CheckLimit
import com.costafotiadis.deckard.slop.FindMode
import com.costafotiadis.deckard.slop.Finder
import com.costafotiadis.deckard.slop.Finders
import com.costafotiadis.deckard.ui.keys.KeyAttempt
import com.costafotiadis.deckard.ui.keys.KeysScreen
import com.costafotiadis.deckard.ui.keys.OtherAiActions
import com.costafotiadis.deckard.ui.keys.OtherAiProgress
import com.costafotiadis.deckard.ui.settings.SettingsScreen
import com.costafotiadis.deckard.ui.setup.SetupScreen
import kotlinx.serialization.Serializable

/**
 * The screens the one Activity can show.
 *
 * They are `@Serializable` because Navigation 3 saves the back stack itself, through kotlinx
 * serialization rather than a `Parcelable` or a route string — so a destination is an object you
 * construct, and a typo in one is a compile error instead of a dead link.
 */
@Serializable
internal sealed interface Destination : NavKey {

    /** Where a fresh launch lands: what he needs, the start button, the gestures. */
    @Serializable
    data object Setup : Destination

    /** What you can change about him. */
    @Serializable
    data object Settings : Destination

    /** The keys to the accounts he works on. */
    @Serializable
    data object Keys : Destination
}

/**
 * The Activity's whole content: a back stack of [Destination]s and the display that renders the top
 * of it.
 *
 * The choices are hoisted this far up because each is owned by a process-wide store
 * ([com.costafotiadis.deckard.slop.FindModeStore], [com.costafotiadis.deckard.slop.CheckLimitStore])
 * that is read outside the Activity too — the settings screen is one of two things looking at the same
 * value, not the place it lives. So it is with the keys
 * ([com.costafotiadis.deckard.keys.ApiKeyStore]).
 */
@Composable
internal fun DeckardApp(
    canJudge: Boolean,
    keys: Map<AiProvider, KeyState>,
    keyAttempts: Map<AiProvider, KeyAttempt>,
    onSaveKey: (AiProvider, String) -> Unit,
    onRemoveKey: (AiProvider) -> Unit,
    otherAi: SavedAi?,
    otherAiProgress: OtherAiProgress,
    otherAiActions: OtherAiActions,
    onOpenKeys: () -> Unit,
    findMode: FindMode,
    onPickFindMode: (FindMode) -> Unit,
    checkLimit: CheckLimit,
    onPickCheckLimit: (CheckLimit) -> Unit,
    finders: Finders,
    onPickFinder: (Finder) -> Unit,
) {
    val backStack = rememberNavBackStack(Destination.Setup)
    NavDisplay(
        backStack = backStack,
        onBack = { backStack.removeLastOrNull() },
        entryProvider = entryProvider {
            entry<Destination.Setup> {
                SetupScreen(
                    canJudge = canJudge,
                    finder = finders.inForce,
                    onOpenKeys = {
                        onOpenKeys()
                        backStack.add(Destination.Keys)
                    },
                    onOpenSettings = { backStack.add(Destination.Settings) },
                )
            }
            entry<Destination.Settings> {
                SettingsScreen(
                    findMode = findMode,
                    onPickFindMode = onPickFindMode,
                    checkLimit = checkLimit,
                    onPickCheckLimit = onPickCheckLimit,
                    finders = finders,
                    onPickFinder = onPickFinder,
                    onBack = { backStack.removeLastOrNull() },
                )
            }
            entry<Destination.Keys> {
                KeysScreen(
                    keys = keys,
                    attempts = keyAttempts,
                    onSave = onSaveKey,
                    onRemove = onRemoveKey,
                    otherAi = otherAi,
                    otherAiProgress = otherAiProgress,
                    otherAiActions = otherAiActions,
                    onBack = { backStack.removeLastOrNull() },
                )
            }
        },
    )
}
