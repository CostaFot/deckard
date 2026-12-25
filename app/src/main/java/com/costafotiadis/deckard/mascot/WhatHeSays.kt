package com.costafotiadis.deckard.mascot

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.costafotiadis.deckard.R
import com.costafotiadis.deckard.slop.PartOf
import com.costafotiadis.deckard.slop.SlopLabel
import com.costafotiadis.textresource.asString
import kotlin.math.roundToInt
import kotlin.math.sin

/** What can be done from what he says. */
internal interface SpeechActions {
    /** Opens Pangram's own page about the text, which is at [link]. */
    fun openAnalysis(link: String)

    /** Puts [link] on the clipboard. */
    fun copyLink(link: String)

    /** Sends him away. */
    fun sendAway()
}

/** What he has to say so far into a [visit]. */
@Composable
internal fun WhatHeSays(visit: Visit, actions: SpeechActions, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 12.dp, top = 13.dp, bottom = if (visit.answer is Answer.Setback) 13.dp else 8.dp),
    ) {
        when (val answer = visit.answer) {
            null -> Waiting(DeckardVoice.thinking(visit).asString(), actions)
            is Answer.Setback -> Line(DeckardVoice.setback(answer.reason, visit).asString())
            is Answer.Judged -> Remark(answer.verdict, DeckardVoice.remark(answer.verdict.label, visit).asString(), actions)
        }
    }
}

@Composable
private fun Line(text: String, modifier: Modifier = Modifier) = Text(
    text = text,
    style = MaterialTheme.typography.headlineSmall,
    color = MaterialTheme.colorScheme.onSurface,
    modifier = modifier,
)

@Composable
private fun Waiting(line: String, actions: SpeechActions) {
    Line(line)
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Dots(Modifier.padding(start = 2.dp))
        Word(stringResource(R.string.said_off_you_go), onClick = actions::sendAway)
    }
}

/** Three dots, one after the other, for as long as he is at it. */
@Composable
private fun Dots(modifier: Modifier = Modifier) {
    val ink = MaterialTheme.colorScheme.onSurfaceVariant
    val time = remember { mutableFloatStateOf(0f) }
    val isPreview = LocalInspectionMode.current
    LaunchedEffect(Unit) {
        if (isPreview) return@LaunchedEffect
        val start = withFrameMillis { it }
        while (true) withFrameMillis { time.floatValue = (it - start).toFloat() }
    }
    Canvas(modifier.size(width = 34.dp, height = 12.dp)) {
        repeat(3) { i ->
            val beat = 0.5f + 0.5f * sin(time.floatValue / 150f - i * 0.9f)
            val at = Offset(size.width * (0.12f + 0.38f * i), size.height / 2f - (beat - 0.5f) * 4f * density)
            drawCircle(ink.copy(alpha = 0.4f + 0.6f * beat), 3.4f * density, at)
        }
    }
}

/** His line about a text, and what the detector had to say about it. */
@Composable
private fun Remark(verdict: UiSlopVerdict, remark: String, actions: SpeechActions) {
    Line(remark)
    FlowRow(
        modifier = Modifier.padding(top = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Chip(verdict.label)
        Text(
            text = stringResource(R.string.said_human_share, (verdict.fractionHuman * 100).roundToInt()),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    Shares(verdict, Modifier.padding(top = 13.dp))
    Text(
        text = reading(verdict),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 9.dp),
    )
    FlowRow(modifier = Modifier.padding(top = 7.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        verdict.dashboardLink?.let { link ->
            Word(stringResource(R.string.said_full_analysis), onClick = { actions.openAnalysis(link) })
            Word(stringResource(R.string.said_copy_link), onClick = { actions.copyLink(link) })
        }
        Word(stringResource(R.string.said_off_you_go), onClick = actions::sendAway)
    }
}

/** The verdict in a word, on the colour his hat has with it. */
@Composable
private fun Chip(label: SlopLabel) {
    val hat = Mood.of(label).hat
    Box(Modifier.clip(CircleShape).background(hat.cloth).padding(horizontal = 11.dp, vertical = 3.dp)) {
        Text(text = stringResource(label.word), style = MaterialTheme.typography.labelSmall, color = hat.lettering)
    }
}

/** How much of the text was written which way, as a bar. */
@Composable
private fun Shares(verdict: UiSlopVerdict, modifier: Modifier = Modifier) {
    val shares = listOf(
        SlopLabel.HUMAN to verdict.fractionHuman,
        SlopLabel.ASSISTED to verdict.fractionAiAssisted,
        SlopLabel.AI to verdict.fractionAi,
    ).filter { (_, share) -> share >= 0.005 }
    if (shares.isEmpty()) return
    Row(modifier.fillMaxWidth().height(12.dp).clip(CircleShape), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        shares.forEach { (label, share) ->
            Box(Modifier.weight(share.toFloat()).fillMaxHeight().background(Mood.of(label).hat.cloth))
        }
    }
}

/** Who read how much of it, and how sure they are. The version and the confidence are the detector's words. */
@Composable
private fun reading(verdict: UiSlopVerdict): String {
    val read = when {
        verdict.partOf == PartOf.Post -> stringResource(R.string.said_read_part, verdict.version, verdict.wordCount)
        verdict.partOf == PartOf.Video -> stringResource(R.string.said_read_part_of_video, verdict.version, verdict.wordCount)
        verdict.cutFrom != null -> stringResource(R.string.said_read_start, verdict.version, verdict.wordCount, verdict.cutFrom)
        else -> stringResource(R.string.said_read, verdict.version, verdict.wordCount)
    }
    return if (verdict.confidence.isBlank()) read else read + " " + stringResource(R.string.said_confidence, verdict.confidence)
}

/** Something to say back to him. It looks a bit smaller than what there is of it to hit. */
@Composable
private fun Word(text: String, onClick: () -> Unit) = CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 42.dp) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
        )
    }
}
