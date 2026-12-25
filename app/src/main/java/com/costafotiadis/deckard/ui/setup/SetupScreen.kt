package com.costafotiadis.deckard.ui.setup

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.costafotiadis.deckard.R
import com.costafotiadis.deckard.accessibility.DeckardAccessibilityService
import com.costafotiadis.deckard.mascot.DeckardOverlayService
import com.costafotiadis.deckard.mascot.DeckardVoice
import com.costafotiadis.deckard.mascot.Greeting
import com.costafotiadis.deckard.mascot.HatColor
import com.costafotiadis.deckard.mascot.Mood
import com.costafotiadis.deckard.mascot.SpeechBubble
import com.costafotiadis.deckard.mascot.Still
import com.costafotiadis.deckard.mascot.rememberGreeting
import com.costafotiadis.deckard.slop.Finder
import com.costafotiadis.deckard.slop.SlopLabel
import com.costafotiadis.deckard.ui.component.DeckardPage
import com.costafotiadis.deckard.ui.component.Detail
import com.costafotiadis.deckard.ui.component.DoneTick
import com.costafotiadis.deckard.ui.component.PageButton
import com.costafotiadis.deckard.ui.component.PageCard
import com.costafotiadis.deckard.ui.component.RowLine
import com.costafotiadis.deckard.ui.component.filledColors
import com.costafotiadis.deckard.ui.component.withHimBehind
import com.costafotiadis.textresource.asString

/**
 * Hand Deckard the two permissions he can't grant himself and a key to have things judged with, start
 * him, and learn how to call him. Everything after this happens in the overlay.
 *
 * It is a checklist, which is why the preferences are not on it: you work down this screen once and
 * never come back, where [com.costafotiadis.deckard.ui.settings.SettingsScreen] is the one you
 * return to.
 */
@Composable
internal fun SetupScreen(
    canJudge: Boolean,
    finder: Finder,
    onOpenKeys: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val context = LocalContext.current

    var isAccessibilityEnabled by remember { mutableStateOf(false) }
    var canDrawOverlays by remember { mutableStateOf(false) }
    val isDeckardRunning by DeckardOverlayService.isRunning.collectAsStateWithLifecycle()

    // Re-read status every time the Activity resumes, so returning from system
    // settings refreshes the indicators.
    LifecycleResumeEffect(Unit) {
        isAccessibilityEnabled = isAccessibilityServiceEnabled(context)
        canDrawOverlays = Settings.canDrawOverlays(context)
        onPauseOrDispose {}
    }

    SetupPage(
        needs = Needs(isAccessibilityEnabled, canDrawOverlays, canJudge),
        finder = finder,
        isRunning = isDeckardRunning,
        greeting = rememberGreeting(),
        onAllowReading = { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
        onAllowDrawing = {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.fromParts("package", context.packageName, null)),
            )
        },
        onOpenKeys = onOpenKeys,
        onOpenSettings = onOpenSettings,
        onStartOrStop = {
            if (isDeckardRunning) DeckardOverlayService.stop(context) else DeckardOverlayService.start(context)
        },
    )
}

/** What he can't do without, and whether he has it. */
internal data class Needs(val canRead: Boolean, val canDraw: Boolean, val canJudge: Boolean) {
    val missing: Int get() = listOf(canRead, canDraw, canJudge).count { !it }
}

/** The setup screen as it looks with these [needs] met. The [greeting] is for when he is on duty. */
@Composable
internal fun SetupPage(
    needs: Needs,
    finder: Finder,
    isRunning: Boolean,
    greeting: Greeting,
    onAllowReading: () -> Unit,
    onAllowDrawing: () -> Unit,
    onOpenKeys: () -> Unit,
    onOpenSettings: () -> Unit,
    onStartOrStop: () -> Unit,
) = DeckardPage { gaze ->
    Column(Modifier.padding(start = 10.dp, top = 26.dp)) {
        Text(
            text = stringResource(R.string.setup_wordmark),
            style = MaterialTheme.typography.displayLarge,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = stringResource(R.string.setup_tagline),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    Box(Modifier.fillMaxWidth().heightIn(min = 196.dp).padding(start = 142.dp, bottom = 12.dp), Alignment.BottomStart) {
        SpeechBubble {
            Text(
                text = (if (isRunning) DeckardVoice.greeting(greeting) else DeckardVoice.beforeWork(needs.missing)).asString(),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp),
            )
        }
    }
    PageCard(Modifier.withHimBehind(if (isRunning) greeting else Still(moodBeforeWork(needs)), gaze, isOnTheRight = false)) {
        Step(
            title = stringResource(R.string.setup_step_screen_reading_title),
            detail = stringResource(R.string.setup_step_screen_reading_detail, finder.label),
        ) { DoneOrButton(needs.canRead, stringResource(R.string.setup_allow), onAllowReading) }
        RowLine()
        Step(
            title = stringResource(R.string.setup_step_overlay_title),
            detail = stringResource(R.string.setup_step_overlay_detail),
        ) { DoneOrButton(needs.canDraw, stringResource(R.string.setup_allow), onAllowDrawing) }
        RowLine()
        Step(
            title = stringResource(R.string.setup_keys_title),
            detail = stringResource(
                when (finder) {
                    Finder.Claude -> R.string.setup_keys_detail
                    is Finder.Other -> R.string.setup_keys_detail_other
                },
                finder.label,
            ),
            modifier = Modifier.clickable(onClick = onOpenKeys),
        ) {
            DoneOrButton(needs.canJudge, stringResource(R.string.setup_add_key), onOpenKeys)
            if (needs.canJudge) Chevron()
        }
        RowLine()
        Step(
            title = stringResource(R.string.setup_settings_title),
            modifier = Modifier.clickable(onClick = onOpenSettings),
        ) { Chevron() }
    }
    Spacer(Modifier.weight(1f))
    Text(
        text = stringResource(R.string.setup_hint),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 14.dp),
    )
    StartButton(isRunning, enabled = isRunning || needs.missing == 0, onStartOrStop)
}

/** Glad when there is nothing left to do, and until then he has an eye on the list. */
private fun moodBeforeWork(needs: Needs): Mood =
    if (needs.missing == 0) Mood.of(SlopLabel.HUMAN).copy(hat = HatColor.Blue) else Mood.Looking.copy(look = Offset(0.7f, 0.8f))

/** One row of the card: something he needs, or a way through to another screen. */
@Composable
private fun Step(title: String, modifier: Modifier = Modifier, detail: String? = null, end: @Composable RowScope.() -> Unit) {
    Row(
        modifier = modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = 13.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            if (detail != null) Detail(detail)
        }
        end()
    }
}

@Composable
private fun DoneOrButton(isDone: Boolean, action: String, onClick: () -> Unit) {
    if (isDone) DoneTick(stringResource(R.string.setup_done)) else PageButton(text = action, onClick = onClick)
}

@Composable
private fun Chevron() = Icon(
    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
    contentDescription = null,
    tint = MaterialTheme.colorScheme.onSurfaceVariant,
)

@Composable
private fun StartButton(isRunning: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        colors = if (isRunning) ButtonDefaults.buttonColors(containerColor = colors.surface, contentColor = colors.onSurface) else filledColors(),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp).padding(bottom = 20.dp).heightIn(min = 60.dp),
    ) {
        Text(
            text = stringResource(if (isRunning) R.string.setup_stop_deckard else R.string.setup_start_deckard),
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

private fun isAccessibilityServiceEnabled(context: Context): Boolean {
    val expected = ComponentName(context, DeckardAccessibilityService::class.java)
    val enabled = Settings.Secure.getString(
        context.contentResolver,
        Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
    ) ?: return false
    return enabled.split(':').any { ComponentName.unflattenFromString(it) == expected }
}
