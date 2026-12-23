package com.costafotiadis.deckard.ui.keys

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentDataType
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDataType
import androidx.compose.ui.semantics.editableText
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.costafotiadis.deckard.R
import com.costafotiadis.deckard.keys.AiProvider
import com.costafotiadis.deckard.keys.KeyCheck
import com.costafotiadis.deckard.keys.KeyState
import com.costafotiadis.deckard.mascot.BodyTextStyle
import com.costafotiadis.deckard.net.ServiceFailure
import com.costafotiadis.deckard.slop.CLAUDE_MODEL
import com.costafotiadis.deckard.slop.PANGRAM_MODEL
import com.costafotiadis.deckard.ui.component.DeckardPage
import com.costafotiadis.deckard.ui.component.Detail
import com.costafotiadis.deckard.ui.component.PageButton
import com.costafotiadis.deckard.ui.component.PageHeading
import com.costafotiadis.deckard.ui.component.SectionLabel
import com.costafotiadis.textresource.TextResource
import com.costafotiadis.textresource.asString
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

/**
 * Where the keys go in: a section for each provider, with what it does for him, what there is of a key, and
 * a box to paste one into. A key is checked before it is kept, so that whatever is wrong with it comes out
 * here and not over somebody's feed.
 */
@Composable
internal fun KeysScreen(
    keys: Map<AiProvider, KeyState>,
    attempts: Map<AiProvider, KeyAttempt>,
    onSave: (AiProvider, String) -> Unit,
    onRemove: (AiProvider) -> Unit,
    onBack: () -> Unit,
) {
    Surface(modifier = Modifier.fillMaxSize()) {
        DeckardPage {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PageHeading(title = stringResource(R.string.keys_title), onBack = onBack)
                Detail(text = stringResource(R.string.keys_detail))
            }
            AiProvider.entries.forEach { provider ->
                KeySection(
                    provider = provider,
                    state = keys.getValue(provider),
                    attempt = attempts[provider],
                    onSave = { onSave(provider, it) },
                    onRemove = { onRemove(provider) },
                )
            }
        }
    }
}

@Composable
private fun KeySection(
    provider: AiProvider,
    state: KeyState,
    attempt: KeyAttempt?,
    onSave: (String) -> Unit,
    onRemove: () -> Unit,
) {
    val draft = remember { TextFieldState() }
    val entry = remember { BringIntoViewRequester() }
    var isTyping by remember { mutableStateOf(false) }
    val isChecking = attempt == KeyAttempt.Checking
    val canSave = !isChecking && draft.text.isNotBlank()
    val save = { if (canSave) onSave(draft.text.toString()) }

    LaunchedEffect(attempt) {
        if (attempt is KeyAttempt.Done) {
            if (attempt.isSaved) draft.clearText()
            entry.bringIntoView()
        }
    }
    if (isTyping) KeepAboveKeyboard(entry)

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionLabel(text = stringResource(provider.section))
        Detail(text = stringResource(provider.detail))
        StoredKey(state = state, canRemove = !isChecking, onRemove = onRemove)
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .bringIntoViewRequester(entry)
                .onFocusChanged { isTyping = it.hasFocus },
        ) {
            KeyField(
                draft = draft,
                label = stringResource(if (state == KeyState.Missing) R.string.keys_paste else R.string.keys_paste_another),
                enabled = !isChecking,
                onDone = save,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                PageButton(
                    text = stringResource(if (isChecking) R.string.keys_checking else R.string.keys_check),
                    onClick = save,
                    enabled = canSave,
                )
                GetKeyButton(provider)
            }
            if (attempt is KeyAttempt.Done) {
                Text(
                    text = attempt.words(provider).asString(),
                    style = BodyTextStyle,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        }
    }
}

/**
 * Keeps all of [entry] in sight as the keyboard comes up. Left to itself the page makes room for the line
 * with the cursor and no more, so the button that goes with it ends up behind the keyboard. The wait for the
 * next frame is for the page to have shrunk by then.
 */
@Composable
private fun KeepAboveKeyboard(entry: BringIntoViewRequester) {
    val keyboard = WindowInsets.ime
    val density = LocalDensity.current
    LaunchedEffect(entry, keyboard, density) {
        snapshotFlow { keyboard.getBottom(density) }.collectLatest {
            withFrameNanos { }
            entry.bringIntoView()
        }
    }
}

/**
 * What there is of a key already, and the way to be rid of it. That takes a second tap, because Claude shows
 * a key once and never again, so one that is gone here is gone for good.
 */
@Composable
private fun StoredKey(state: KeyState, canRemove: Boolean, onRemove: () -> Unit) {
    var isAsking by remember(state) { mutableStateOf(false) }
    LaunchedEffect(isAsking) {
        if (isAsking) {
            delay(SECOND_TAP_MILLIS)
            isAsking = false
        }
    }
    when (state) {
        KeyState.Missing -> Unit
        KeyState.BuiltIn -> Text(text = stringResource(R.string.keys_built_in), style = BodyTextStyle)
        is KeyState.Saved -> FlowRow(
            horizontalArrangement = Arrangement.SpaceBetween,
            itemVerticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(text = stringResource(R.string.keys_saved, state.ending), style = BodyTextStyle)
            PageButton(
                text = stringResource(if (isAsking) R.string.keys_remove_sure else R.string.keys_remove),
                onClick = { if (isAsking) onRemove() else isAsking = true },
                enabled = canRemove,
            )
        }
    }
}

/**
 * A key is as good as a password, so it is never shown, and the other accessibility services on the phone
 * get to see only how long it is: Compose hides what is in such a field on the screen and not from them. It
 * is not a password, though, so the phone should not offer to remember it as one.
 */
@Composable
private fun KeyField(
    draft: TextFieldState,
    label: String,
    enabled: Boolean,
    onDone: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    OutlinedSecureTextField(
        state = draft,
        enabled = enabled,
        textStyle = BodyTextStyle,
        label = { Text(text = label, style = BodyTextStyle) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
        onKeyboardAction = { onDone() },
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = colors.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .semantics {
                editableText = AnnotatedString("•".repeat(draft.text.length))
                contentDataType = ContentDataType.None
            },
    )
}

/** Off to the provider's own site. There is nothing to be done here about a phone without a browser. */
@Composable
private fun GetKeyButton(provider: AiProvider) {
    val uriHandler = LocalUriHandler.current
    PageButton(
        text = stringResource(R.string.keys_get) + " ↗",
        onClick = { runCatching { uriHandler.openUri(provider.keysPage) } },
    )
}

@get:StringRes
private val AiProvider.section: Int
    get() = when (this) {
        AiProvider.Pangram -> R.string.keys_pangram_section
        AiProvider.Claude -> R.string.keys_claude_section
    }

@get:StringRes
private val AiProvider.detail: Int
    get() = when (this) {
        AiProvider.Pangram -> R.string.keys_pangram_detail
        AiProvider.Claude -> R.string.keys_claude_detail
    }

private fun KeyAttempt.Done.words(provider: AiProvider): TextResource = when {
    check.isWorthKeeping && !isSaved -> TextResource.simple(R.string.keys_not_stored)
    else -> when (check) {
        is KeyCheck.Works -> when (check.dollarsLeft) {
            null -> TextResource.simple(R.string.keys_works)
            else -> TextResource.simple(R.string.keys_works_dollars_left, check.dollarsLeft)
        }

        is KeyCheck.WrongProvider -> TextResource.simple(R.string.keys_wrong_provider, check.owner.label)
        is KeyCheck.Failed -> check.why.words(provider)
    }
}

private fun ServiceFailure.words(provider: AiProvider): TextResource = when (this) {
    ServiceFailure.KeyRefused -> TextResource.simple(R.string.keys_refused, provider.label)
    ServiceFailure.OutOfCredit -> TextResource.simple(R.string.keys_out_of_credit)
    ServiceFailure.NoModel -> TextResource.simple(
        R.string.keys_no_model,
        when (provider) {
            AiProvider.Pangram -> PANGRAM_MODEL
            AiProvider.Claude -> CLAUDE_MODEL
        },
    )

    is ServiceFailure.TurnedDown -> when (words) {
        null -> TextResource.simple(R.string.keys_turned_down, provider.label)
        else -> TextResource.simple(R.string.keys_turned_down_with_words, provider.label, words)
    }

    ServiceFailure.NoKey, ServiceFailure.NoAnswer -> TextResource.simple(R.string.keys_no_answer, provider.label)
}

/** How long the button waits for the second tap before it is back to asking for the first. */
private const val SECOND_TAP_MILLIS = 4_000L
