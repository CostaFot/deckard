package com.costafotiadis.deckard.ui.activity

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.costafotiadis.deckard.keys.AiProvider
import com.costafotiadis.deckard.keys.KeyState
import com.costafotiadis.deckard.slop.AiDetectorRepository
import com.costafotiadis.deckard.slop.CheckLimitStore
import com.costafotiadis.deckard.slop.FindModeStore
import com.costafotiadis.deckard.slop.FinderStore
import com.costafotiadis.deckard.ui.DeckardApp
import com.costafotiadis.deckard.ui.keys.KeysViewModel
import com.costafotiadis.deckard.ui.keys.OtherAiActions
import com.costafotiadis.deckard.ui.keys.OtherAiViewModel
import com.costafotiadis.design.theme.AppTheme
import com.costafotiadis.logging.logDebug
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * The only Activity in the app, and it does one thing: host the screens that set Deckard up and
 * configure him. Everything after that happens in the overlay, which has no Activity at all.
 */
@AndroidEntryPoint
class MainActivity : AppCompatActivity() {

    @Inject
    lateinit var findModes: FindModeStore

    @Inject
    lateinit var checkLimits: CheckLimitStore

    @Inject
    lateinit var finderStore: FinderStore

    private val keysViewModel: KeysViewModel by viewModels()

    private val otherAiViewModel: OtherAiViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        val otherAiActions = OtherAiActions(
            onFindModels = otherAiViewModel::findModels,
            onTry = otherAiViewModel::tryOut,
            onRemove = otherAiViewModel::remove,
            onStartOver = otherAiViewModel::forgetProgress,
        )
        setContent {
            val findMode by findModes.selected.collectAsStateWithLifecycle()
            val checkLimit by checkLimits.selected.collectAsStateWithLifecycle()
            val keys by keysViewModel.keys.collectAsStateWithLifecycle()
            val keyAttempts by keysViewModel.attempts.collectAsStateWithLifecycle()
            val otherAi by otherAiViewModel.saved.collectAsStateWithLifecycle()
            val otherAiProgress by otherAiViewModel.progress.collectAsStateWithLifecycle()
            val finders by finderStore.changes.collectAsStateWithLifecycle(initialValue = finderStore.now)
            AppTheme {
                DeckardApp(
                    canJudge = AiDetectorRepository.isMocked || keys[AiProvider.Pangram] != KeyState.Missing,
                    keys = keys,
                    keyAttempts = keyAttempts,
                    onSaveKey = keysViewModel::save,
                    onRemoveKey = keysViewModel::remove,
                    otherAi = otherAi,
                    otherAiProgress = otherAiProgress,
                    otherAiActions = otherAiActions,
                    onOpenKeys = {
                        keysViewModel.forgetAttempts()
                        otherAiViewModel.forgetProgress()
                    },
                    findMode = findMode,
                    onPickFindMode = findModes::select,
                    checkLimit = checkLimit,
                    onPickCheckLimit = checkLimits::select,
                    finders = finders,
                    onPickFinder = finderStore::select,
                )
            }
        }
    }

    override fun onDestroy() {
        logDebug { "onDestroy" }
        super.onDestroy()
    }
}
