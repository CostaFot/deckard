package com.costafotiadis.deckard.ui

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.costafotiadis.deckard.keys.AiProvider
import com.costafotiadis.deckard.keys.KeyCheck
import com.costafotiadis.deckard.keys.KeyState
import com.costafotiadis.deckard.slop.CheckLimit
import com.costafotiadis.deckard.slop.FindMode
import com.costafotiadis.deckard.ui.keys.KeyAttempt
import com.costafotiadis.deckard.ui.keys.KeysScreen
import com.costafotiadis.deckard.ui.settings.SettingsScreen
import com.costafotiadis.deckard.ui.setup.Needs
import com.costafotiadis.deckard.ui.setup.SetupPage
import com.costafotiadis.design.theme.AppTheme

private const val PHONE = "spec:width=411dp,height=914dp,dpi=420"
private const val SMALL_PHONE = "spec:width=360dp,height=640dp,dpi=320"
private const val NIGHT = Configuration.UI_MODE_NIGHT_YES

@Composable
private fun Setup(needs: Needs, isRunning: Boolean = false) = AppTheme {
    SetupPage(
        needs = needs,
        isRunning = isRunning,
        onAllowReading = {},
        onAllowDrawing = {},
        onOpenKeys = {},
        onOpenSettings = {},
        onStartOrStop = {},
    )
}

@Preview(device = PHONE)
@Composable
private fun SetupFresh() = Setup(Needs(canRead = false, canDraw = false, canJudge = false))

@Preview(device = PHONE)
@Composable
private fun SetupOneToGo() = Setup(Needs(canRead = true, canDraw = true, canJudge = false))

@Preview(device = PHONE)
@Composable
private fun SetupReady() = Setup(Needs(canRead = true, canDraw = true, canJudge = true))

@Preview(device = PHONE, uiMode = NIGHT)
@Composable
private fun SetupRunningAtNight() = Setup(Needs(canRead = true, canDraw = true, canJudge = true), isRunning = true)

@Preview(device = SMALL_PHONE)
@Composable
private fun SetupOnASmallPhone() = Setup(Needs(canRead = true, canDraw = false, canJudge = false))

@Preview(device = PHONE, fontScale = 1.5f)
@Composable
private fun SetupInLargeType() = Setup(Needs(canRead = true, canDraw = false, canJudge = false))

@Composable
private fun Settings() = AppTheme {
    SettingsScreen(
        findMode = FindMode.RulesAndClaude,
        onPickFindMode = {},
        checkLimit = CheckLimit.Default,
        onPickCheckLimit = {},
        onBack = {},
    )
}

@Preview(device = PHONE)
@Composable
private fun SettingsByDay() = Settings()

@Preview(device = PHONE, uiMode = NIGHT)
@Composable
private fun SettingsByNight() = Settings()

@Composable
private fun Keys(states: Map<AiProvider, KeyState>, attempts: Map<AiProvider, KeyAttempt> = emptyMap()) = AppTheme {
    KeysScreen(keys = states, attempts = attempts, onSave = { _, _ -> }, onRemove = {}, onBack = {})
}

@Preview(device = PHONE)
@Composable
private fun KeysMissing() = Keys(AiProvider.entries.associateWith { KeyState.Missing })

@Preview(device = PHONE, uiMode = NIGHT)
@Composable
private fun KeysSaved() = Keys(
    states = mapOf(AiProvider.Pangram to KeyState.Saved("a1b2"), AiProvider.Claude to KeyState.Missing),
    attempts = mapOf(AiProvider.Pangram to KeyAttempt.Done(KeyCheck.Works(dollarsLeft = 12.5), isSaved = true)),
)
