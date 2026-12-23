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
import com.costafotiadis.deckard.shutter.ShutterEffectStore
import com.costafotiadis.deckard.slop.AiDetectorRepository
import com.costafotiadis.deckard.slop.CheckLimitStore
import com.costafotiadis.deckard.slop.FindModeStore
import com.costafotiadis.deckard.ui.DeckardApp
import com.costafotiadis.deckard.ui.keys.KeysViewModel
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
    lateinit var shutterEffects: ShutterEffectStore

    private val keysViewModel: KeysViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        setContent {
            val findMode by findModes.selected.collectAsStateWithLifecycle()
            val checkLimit by checkLimits.selected.collectAsStateWithLifecycle()
            val shutter by shutterEffects.selected.collectAsStateWithLifecycle()
            val keys by keysViewModel.keys.collectAsStateWithLifecycle()
            val keyAttempts by keysViewModel.attempts.collectAsStateWithLifecycle()
            AppTheme {
                DeckardApp(
                    canJudge = AiDetectorRepository.isMocked || keys[AiProvider.Pangram] != KeyState.Missing,
                    keys = keys,
                    keyAttempts = keyAttempts,
                    onSaveKey = keysViewModel::save,
                    onRemoveKey = keysViewModel::remove,
                    onOpenKeys = keysViewModel::forgetAttempts,
                    findMode = findMode,
                    onPickFindMode = findModes::select,
                    checkLimit = checkLimit,
                    onPickCheckLimit = checkLimits::select,
                    shutter = shutter,
                    onPickShutter = shutterEffects::select,
                )
            }
        }
    }

    override fun onDestroy() {
        logDebug { "onDestroy" }
        super.onDestroy()
    }
}
