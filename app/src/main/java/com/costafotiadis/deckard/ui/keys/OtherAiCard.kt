package com.costafotiadis.deckard.ui.keys

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.costafotiadis.deckard.R
import com.costafotiadis.deckard.keys.AiAddress
import com.costafotiadis.deckard.keys.AiProvider
import com.costafotiadis.deckard.keys.KnownAi
import com.costafotiadis.deckard.keys.SavedAi
import com.costafotiadis.deckard.net.ServiceFailure
import com.costafotiadis.deckard.slop.OtherAiCheck
import com.costafotiadis.deckard.ui.component.CardTitle
import com.costafotiadis.deckard.ui.component.Detail
import com.costafotiadis.deckard.ui.component.PageButton
import com.costafotiadis.deckard.ui.component.PageCard
import com.costafotiadis.textresource.TextResource
import com.costafotiadis.textresource.asString
import kotlin.time.DurationUnit

/** What there is to do on the [OtherAiCard]. An address, a model and a key go in as they were typed. */
internal data class OtherAiActions(
    val onFindModels: (address: String, key: String) -> Unit,
    val onTry: (address: String, model: String, key: String) -> Unit,
    val onRemove: () -> Unit,
    val onStartOver: () -> Unit,
)

/**
 * Where another AI goes in, to be asked in place of Claude. Most people need none, so the card says what it is
 * for and keeps the rest to itself until somebody wants one.
 */
@Composable
internal fun OtherAiCard(
    saved: SavedAi?,
    progress: OtherAiProgress,
    hasClaude: Boolean,
    actions: OtherAiActions,
    modifier: Modifier = Modifier,
) {
    var isOpen by rememberSaveable { mutableStateOf(false) }
    val isTrying = progress.trial == Trial.Trying
    val result = progress.trial as? Trial.Done

    LaunchedEffect(result) { if (result?.isSaved == true) isOpen = false }

    PageCard(modifier) {
        CardTitle(stringResource(R.string.keys_other_title))
        Detail(stringResource(R.string.keys_other_detail))
        Detail(stringResource(R.string.keys_other_new), Modifier.padding(top = 8.dp))
        if (saved != null) {
            Text(
                text = stringResource(R.string.keys_other_saved, saved.model, saved.address.label),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(top = 10.dp),
            )
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(vertical = 6.dp)) {
            if (!isOpen) {
                PageButton(
                    text = stringResource(if (saved == null) R.string.keys_other_set_up else R.string.keys_other_change),
                    onClick = { isOpen = true },
                )
            }
            if (saved != null) RemoveButton(canRemove = !isTrying, onRemove = actions.onRemove)
        }
        if (isOpen) OtherAiForm(saved, progress, actions)
        if (result != null) Result(result.words(hasClaude))
    }
}

/** The address, the key and the model, in the order that each needs the one before. */
@Composable
internal fun OtherAiForm(saved: SavedAi?, progress: OtherAiProgress, actions: OtherAiActions) {
    val address = rememberTextFieldState(saved?.address?.toString().orEmpty())
    val model = rememberTextFieldState(saved?.model.orEmpty())
    val key = remember { TextFieldState() }
    val typing = remember { FocusRequester() }
    val given = AiAddress.from(address.text.toString())
    val isFree = progress.trial != Trial.Trying
    val canTry = isFree && given != null && model.text.isNotBlank()
    val onTry = { if (canTry) actions.onTry(address.text.toString(), model.text.toString(), key.text.toString()) }
    val hasSavedKey = saved?.keyEnding != null && given != null && saved.address.isSameServiceAs(given)

    KnownAis(enabled = isFree) { known ->
        actions.onStartOver()
        address.fillIn(known)
        model.clearText()
        key.clearText()
        if (known.host == null) typing.requestFocus()
    }
    InSight {
        PlainField(
            draft = address,
            label = stringResource(R.string.keys_other_address),
            note = given.note()?.let { stringResource(it) },
            enabled = isFree,
            keyboard = KeyboardType.Uri,
            modifier = Modifier.focusRequester(typing),
        )
    }
    InSight {
        KeyField(
            draft = key,
            label = stringResource(if (hasSavedKey) R.string.keys_other_saved_key else R.string.keys_other_key),
            enabled = isFree,
            imeAction = ImeAction.Next,
        )
        given?.keysPage?.let { GetKeyButton(it) }
    }
    InSight {
        PlainField(
            draft = model,
            label = stringResource(R.string.keys_other_model),
            enabled = isFree,
            imeAction = ImeAction.Done,
            onDone = onTry,
        )
        Models(
            models = progress.models,
            of = given,
            typed = model.text.toString(),
            enabled = isFree,
            onFind = { actions.onFindModels(address.text.toString(), key.text.toString()) },
            onPick = { model.setTextAndPlaceCursorAtEnd(it) },
        )
    }
    PageButton(
        text = stringResource(if (isFree) R.string.keys_other_try else R.string.keys_other_trying),
        onClick = onTry,
        enabled = canTry,
        modifier = Modifier.padding(top = 4.dp),
    )
}

/** A tap for every address nobody should have to look up. */
@Composable
private fun KnownAis(enabled: Boolean, onPick: (KnownAi) -> Unit) = FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    KnownAi.entries.forEach { known -> PageButton(text = known.label, onClick = { onPick(known) }, enabled = enabled, isQuiet = true) }
}

/** Puts in the address of [known], with the cursor where somebody has to go on. */
private fun TextFieldState.fillIn(known: KnownAi) = edit {
    replace(0, length, known.address)
    selection = TextRange(if (known.host == null) known.address.indexOf("://") + "://".length else length)
}

/** The names there are to pick from that go with what was [typed], and the button to go and get them. */
@Composable
private fun Models(
    models: ModelList?,
    of: AiAddress?,
    typed: String,
    enabled: Boolean,
    onFind: () -> Unit,
    onPick: (String) -> Unit,
) {
    val isLooking = models == ModelList.Looking
    PageButton(
        text = stringResource(if (isLooking) R.string.keys_other_looking else R.string.keys_other_models),
        onClick = onFind,
        enabled = enabled && !isLooking && of != null,
        isQuiet = true,
    )
    if (models is ModelList.None) Result(models.why.words(models.asked))
    if (models is ModelList.Found && models.address == of && typed !in models.names) {
        val fitting = models.names.filter { typed.trim() in it }
        fitting.take(MODELS_SHOWN).forEach { name ->
            Text(
                text = name,
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.fillMaxWidth().clickable(enabled = enabled, role = Role.Button) { onPick(name) }.padding(vertical = 9.dp),
            )
        }
        if (fitting.size > MODELS_SHOWN) Detail(stringResource(R.string.keys_other_more_models, fitting.size - MODELS_SHOWN))
        if (fitting.isEmpty()) Detail(stringResource(R.string.keys_other_no_such_models))
    }
}

/** A field for something that is no secret, and that the keyboard should leave the way it is typed. */
@Composable
private fun PlainField(
    draft: TextFieldState,
    label: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    note: String? = null,
    keyboard: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Next,
    onDone: (() -> Unit)? = null,
) = OutlinedTextField(
    state = draft,
    enabled = enabled,
    textStyle = MaterialTheme.typography.bodyLarge,
    label = { Text(text = label) },
    supportingText = note?.let { { Text(text = it) } },
    lineLimits = TextFieldLineLimits.SingleLine,
    keyboardOptions = KeyboardOptions(KeyboardCapitalization.None, autoCorrectEnabled = false, keyboard, imeAction),
    onKeyboardAction = onDone?.let { done -> { done() } },
    shape = RoundedCornerShape(14.dp),
    colors = fieldColors(),
    modifier = modifier.fillMaxWidth(),
)

/** A field and what goes with it, which stay in sight together while something is typed. */
@Composable
private fun InSight(content: @Composable () -> Unit) {
    val requester = remember { BringIntoViewRequester() }
    var isTyping by remember { mutableStateOf(false) }
    if (isTyping) KeepAboveKeyboard(requester)
    Column(
        horizontalAlignment = Alignment.Start,
        modifier = Modifier.padding(top = 6.dp).bringIntoViewRequester(requester).onFocusChanged { isTyping = it.hasFocus },
    ) { content() }
}

/** What came of something, brought into sight. */
@Composable
private fun Result(words: TextResource) {
    val requester = remember { BringIntoViewRequester() }
    LaunchedEffect(words) { requester.bringIntoView() }
    Text(
        text = words.asString(),
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier
            .padding(top = 6.dp, bottom = 10.dp)
            .bringIntoViewRequester(requester)
            .semantics { liveRegion = LiveRegionMode.Polite },
    )
}

/** What there is to know about an address before anything is sent there. */
private fun AiAddress?.note(): Int? = when {
    this == null -> R.string.keys_other_address_missing
    !isEncrypted -> R.string.keys_other_address_open
    else -> null
}

private fun Trial.Done.words(hasClaude: Boolean): TextResource = when {
    check !is OtherAiCheck.Works -> check.words(asked)
    !isSaved -> TextResource.simple(R.string.keys_not_stored)
    else -> TextResource.simple(
        if (hasClaude) R.string.keys_other_works_not_claude else R.string.keys_other_works,
        check.took.toDouble(DurationUnit.SECONDS),
    )
}

private fun OtherAiCheck.words(asked: Asked): TextResource = when (this) {
    is OtherAiCheck.Works -> TextResource.simple(R.string.keys_works)
    OtherAiCheck.NotUpToIt -> TextResource.simple(R.string.keys_other_not_up_to_it)
    OtherAiCheck.NoAiThere -> TextResource.simple(R.string.keys_other_no_ai_there)
    OtherAiCheck.Unprotected -> TextResource.simple(R.string.keys_other_unprotected)
    OtherAiCheck.KeyIsClaudes -> TextResource.simple(R.string.keys_wrong_provider, AiProvider.Claude.label)
    is OtherAiCheck.Failed -> why.words(asked)
}

private fun ServiceFailure.words(asked: Asked): TextResource = asked.address.label.let { who ->
    when (this) {
        ServiceFailure.NoKey -> TextResource.simple(R.string.keys_other_wants_key, who)
        ServiceFailure.KeyRefused -> TextResource.simple(if (asked.hasKey) R.string.keys_other_refused else R.string.keys_other_wants_key, who)
        ServiceFailure.OutOfCredit -> TextResource.simple(R.string.keys_other_out_of_credit, who)
        ServiceFailure.NoModel -> TextResource.simple(R.string.keys_other_no_model, who, asked.model.orEmpty())
        ServiceFailure.NoAnswer -> TextResource.simple(
            if (asked.address.isEncrypted) R.string.keys_other_no_answer else R.string.keys_other_no_answer_at_home,
            who,
        )

        is ServiceFailure.TurnedDown -> when (words) {
            null -> TextResource.simple(R.string.keys_other_turned_down, who)
            else -> TextResource.simple(R.string.keys_other_turned_down_with_words, who, words)
        }
    }
}

/** How many models are listed at once. Some services have hundreds. */
private const val MODELS_SHOWN = 8
