package com.costafotiadis.deckard.looks.today

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.costafotiadis.deckard.looks.AppScreensModel
import com.costafotiadis.deckard.looks.LookUi
import com.costafotiadis.deckard.looks.Stage
import com.costafotiadis.deckard.mascot.DeckardMascot
import com.costafotiadis.deckard.mascot.DeckardThinkingBubble
import com.costafotiadis.deckard.mascot.SlopReportCard
import com.costafotiadis.deckard.shutter.ShutterEffect
import com.costafotiadis.deckard.shutter.ShutterSurface
import com.costafotiadis.deckard.slop.CheckLimit
import com.costafotiadis.deckard.slop.FindMode
import com.costafotiadis.deckard.ui.settings.SettingsScreen
import com.costafotiadis.deckard.ui.setup.SetupScreen

/** What ships now, drawn with its own components over the same feed, to hold the spikes against. */
object TodayLook : LookUi {

    @Composable
    override fun Tab(stage: Stage) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
            Box(
                Modifier
                    .padding(start = 2.dp)
                    .width(6.dp)
                    .height(72.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)),
            )
        }
    }

    @Composable
    override fun Overlay(stage: Stage) {
        val judged by remember { derivedStateOf { stage.sinceJudged >= 0f } }
        val captured by remember { derivedStateOf { stage.now >= CAPTURED_AT } }
        if (!captured) return
        ShutterSurface(ShutterEffect.CropMarks, running = !judged, modifier = Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().padding(start = 30.dp), contentAlignment = Alignment.CenterStart) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                DeckardMascot(onDrag = { _, _ -> }, onDismiss = {})
                if (judged) {
                    SlopReportCard(
                        verdict = stage.post.asVerdict(),
                        note = stage.post.remark,
                        onViewAnalysis = {},
                        onCopyLink = {},
                    )
                } else {
                    DeckardThinkingBubble("Squinting at the screen")
                }
            }
        }
    }

    @Composable
    override fun Setup(model: AppScreensModel) = Surface { SetupScreen(onOpenSettings = {}) }

    @Composable
    override fun Settings(model: AppScreensModel) = SettingsScreen(
        findMode = FindMode.RulesAndClaude,
        onPickFindMode = {},
        checkLimit = CheckLimit.FiveThousand,
        onPickCheckLimit = {},
        shutter = ShutterEffect.CropMarks,
        onPickShutter = {},
        onBack = {},
    )

    private const val CAPTURED_AT = 100f
}
