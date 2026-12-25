package com.costafotiadis.deckard.ui

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.datasource.CollectionPreviewParameterProvider
import com.costafotiadis.deckard.keys.AiAddress
import com.costafotiadis.deckard.keys.AiProvider
import com.costafotiadis.deckard.keys.KeyCheck
import com.costafotiadis.deckard.keys.KeyState
import com.costafotiadis.deckard.keys.Manner
import com.costafotiadis.deckard.keys.SavedAi
import com.costafotiadis.deckard.mascot.Greeting
import com.costafotiadis.deckard.slop.CheckLimit
import com.costafotiadis.deckard.slop.FindMode
import com.costafotiadis.deckard.slop.Finder
import com.costafotiadis.deckard.slop.Finders
import com.costafotiadis.deckard.ui.component.DeckardPage
import com.costafotiadis.deckard.ui.component.PageCard
import com.costafotiadis.deckard.ui.keys.KeyAttempt
import com.costafotiadis.deckard.ui.keys.KeysScreen
import com.costafotiadis.deckard.ui.keys.ModelList
import com.costafotiadis.deckard.ui.keys.OtherAiActions
import com.costafotiadis.deckard.ui.keys.OtherAiForm
import com.costafotiadis.deckard.ui.keys.OtherAiProgress
import com.costafotiadis.deckard.ui.settings.SettingsScreen
import com.costafotiadis.deckard.ui.setup.Needs
import com.costafotiadis.deckard.ui.setup.SetupPage
import com.costafotiadis.design.theme.AppTheme

private const val PHONE = "spec:width=411dp,height=914dp,dpi=420"
private const val SMALL_PHONE = "spec:width=360dp,height=640dp,dpi=320"
private const val TALL_PHONE = "spec:width=411dp,height=1300dp,dpi=420"
private const val NIGHT = Configuration.UI_MODE_NIGHT_YES

@Composable
private fun Setup(
    needs: Needs,
    isRunning: Boolean = false,
    finder: Finder = Finder.Claude,
    greeting: Greeting = Greeting.Glad,
) = AppTheme {
    SetupPage(
        needs = needs,
        finder = finder,
        isRunning = isRunning,
        greeting = greeting,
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

@Preview(device = PHONE)
@Composable
private fun SetupRunning(@PreviewParameter(Greetings::class) greeting: Greeting) =
    Setup(Needs(canRead = true, canDraw = true, canJudge = true), isRunning = true, greeting = greeting)

private class Greetings : CollectionPreviewParameterProvider<Greeting>(Greeting.entries)

@Preview(device = SMALL_PHONE)
@Composable
private fun SetupOnASmallPhone() = Setup(Needs(canRead = true, canDraw = false, canJudge = false))

@Preview(device = PHONE, fontScale = 1.5f)
@Composable
private fun SetupInLargeType() = Setup(Needs(canRead = true, canDraw = false, canJudge = false))

@Preview(device = PHONE)
@Composable
private fun SetupWithAnotherAi() = Setup(Needs(canRead = true, canDraw = true, canJudge = true), finder = OTHER)

@Composable
private fun Settings(finders: Finders = Finders(listOf(Finder.Claude), Finder.Claude)) = AppTheme {
    SettingsScreen(
        findMode = FindMode.RulesAndFinder,
        onPickFindMode = {},
        checkLimit = CheckLimit.Default,
        onPickCheckLimit = {},
        finders = finders,
        onPickFinder = {},
        onBack = {},
    )
}

@Preview(device = PHONE)
@Composable
private fun SettingsByDay() = Settings()

@Preview(device = PHONE, uiMode = NIGHT)
@Composable
private fun SettingsByNight() = Settings()

@Preview(device = PHONE)
@Composable
private fun SettingsWithAnotherAi() = Settings(Finders(listOf(Finder.Claude, OTHER), OTHER))

@Composable
private fun Keys(
    states: Map<AiProvider, KeyState>,
    attempts: Map<AiProvider, KeyAttempt> = emptyMap(),
    otherAi: SavedAi? = null,
) = AppTheme {
    KeysScreen(
        keys = states,
        attempts = attempts,
        onSave = { _, _ -> },
        onRemove = {},
        otherAi = otherAi,
        otherAiProgress = OtherAiProgress(),
        otherAiActions = NO_ACTIONS,
        onBack = {},
    )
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

@Preview(device = TALL_PHONE)
@Composable
private fun KeysWithAnotherAi() = Keys(
    states = AiProvider.entries.associateWith { KeyState.Saved("a1b2") },
    otherAi = SavedAi(AiAddress.from("api.openai.com")!!, "gpt-5-mini", "c3d4", Manner.ALL.first()),
)

@Preview(device = TALL_PHONE)
@Composable
private fun AnotherAiGoingIn() = AppTheme {
    DeckardPage {
        PageCard {
            OtherAiForm(
                saved = SavedAi(AiAddress.from("192.168.1.20:11434")!!, "qwen", null, Manner.ALL.first()),
                progress = OtherAiProgress(
                    models = ModelList.Found(AiAddress.from("192.168.1.20:11434")!!, listOf("gemma4:12b", "qwen4:8b", "qwen4:14b")),
                ),
                actions = NO_ACTIONS,
            )
        }
    }
}

private val OTHER = Finder.Other("OpenAI", "gpt-5-mini")
private val NO_ACTIONS = OtherAiActions(onFindModels = { _, _ -> }, onTry = { _, _, _ -> }, onRemove = {}, onStartOver = {})
