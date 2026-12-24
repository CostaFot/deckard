package com.costafotiadis.deckard.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.costafotiadis.deckard.R
import com.costafotiadis.deckard.mascot.Mood
import com.costafotiadis.deckard.slop.CheckLimit
import com.costafotiadis.deckard.slop.FindMode
import com.costafotiadis.deckard.slop.Finder
import com.costafotiadis.deckard.slop.Finders
import com.costafotiadis.deckard.ui.component.CardTitle
import com.costafotiadis.deckard.ui.component.Choice
import com.costafotiadis.deckard.ui.component.DeckardPage
import com.costafotiadis.deckard.ui.component.Detail
import com.costafotiadis.deckard.ui.component.PageCard
import com.costafotiadis.deckard.ui.component.PageHeading
import com.costafotiadis.deckard.ui.component.withHimBehind
import com.costafotiadis.textresource.asString

/**
 * The things about Deckard you get to decide, a card each: how he finds the text to judge, who he asks when he
 * can't, if there is more than one to ask, and how much of a long one he checks.
 *
 * It is its own destination rather than the foot of the setup screen because the two are different
 * kinds of screen: setup is a checklist you finish once, this is a preference you come back to.
 */
@Composable
internal fun SettingsScreen(
    findMode: FindMode,
    onPickFindMode: (FindMode) -> Unit,
    checkLimit: CheckLimit,
    onPickCheckLimit: (CheckLimit) -> Unit,
    finders: Finders,
    onPickFinder: (Finder) -> Unit,
    onBack: () -> Unit,
) = DeckardPage { gaze ->
    PageHeading(title = stringResource(R.string.settings_title), onBack = onBack)
    PageCard(Modifier.withHimBehind(Mood.Reading.copy(look = Offset(-0.6f, 0.9f)), gaze, isOnTheRight = true)) {
        CardTitle(stringResource(R.string.settings_find_title))
        Detail(stringResource(R.string.settings_find_detail, finders.inForce.label), Modifier.padding(bottom = 6.dp))
        Column(Modifier.selectableGroup()) {
            FindMode.entries.forEach { mode ->
                Choice(
                    label = mode.label(finders.inForce).asString(),
                    detail = mode.detail(finders.inForce).asString(),
                    isChosen = mode == findMode,
                    onClick = { onPickFindMode(mode) },
                )
            }
        }
    }
    if (finders.all.size > 1) {
        PageCard(Modifier.padding(top = 14.dp)) {
            CardTitle(stringResource(R.string.settings_finder_title))
            Detail(stringResource(R.string.settings_finder_detail), Modifier.padding(bottom = 6.dp))
            Column(Modifier.selectableGroup()) {
                finders.all.forEach { finder ->
                    Choice(finder.label, finder.detail(), isChosen = finder == finders.inForce, onClick = { onPickFinder(finder) })
                }
            }
        }
    }
    PageCard(Modifier.padding(top = 14.dp, bottom = 24.dp)) {
        CardTitle(stringResource(R.string.settings_limit_title))
        Detail(stringResource(R.string.settings_limit_detail), Modifier.padding(bottom = 6.dp))
        Column(Modifier.selectableGroup()) {
            CheckLimit.entries.forEach { limit ->
                Choice(limit.label.asString(), limit.detail.asString(), isChosen = limit == checkLimit, onClick = { onPickCheckLimit(limit) })
            }
        }
    }
}

@Composable
private fun Finder.detail(): String = when (this) {
    Finder.Claude -> stringResource(R.string.settings_finder_claude_detail)
    is Finder.Other -> model
}
