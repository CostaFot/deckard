package com.costafotiadis.deckard.mascot

import com.costafotiadis.deckard.R
import com.costafotiadis.deckard.keys.AiProvider
import com.costafotiadis.deckard.net.ServiceFailure
import com.costafotiadis.deckard.slop.MIN_WORDS_TO_DETECT
import com.costafotiadis.deckard.slop.ScreenReadFailure
import com.costafotiadis.deckard.slop.SlopLabel
import com.costafotiadis.textresource.TextResource

/**
 * Every word Deckard says, in one place.
 *
 * He is a weary scholar and he is tired of reading machine-written prose. Deadpan, short, never
 * pleased with itself; he reports what he found and leaves you to feel about it. The states he can
 * be in carry facts ([Visit], [NoVerdict], [ReadMethod]) and this is the only file that
 * decides which English any of them gets — the register is one thing you can read top to bottom, so
 * it can't drift a line at a time inside a data class.
 *
 * The words themselves live in `res/values/strings.xml` under `voice_*`, and this file names them.
 * He hands back a [TextResource] rather than a `String` because most of what he says is decided
 * away from the UI — by the overlay `Service`, by the share target — and those have no business
 * resolving copy. Whoever draws it resolves it: `asString()` in a composable, `asString(context)`
 * anywhere else.
 *
 * The `when`s are exhaustive over sealed types, so an unwritten line is a compile error rather than
 * a blank bubble.
 *
 * Not the name's reference. "Deckard" points at the replicant hunter, which is the joke in the post
 * and on the repo; the man himself is the wise elder. Don't cross the streams — and no Horadrim.
 */
object DeckardVoice {

    /** His one line, on the verdict that earns it. */
    val CATCHPHRASE: TextResource = TextResource.simple(R.string.voice_catchphrase)

    /** What he says while he reads. */
    fun thinking(how: ReadMethod): TextResource = when (how) {
        ReadMethod.Screen -> TextResource.simple(R.string.voice_thinking_screen)
        ReadMethod.SharedText -> TextResource.simple(R.string.voice_thinking_shared_text)
    }

    /** What he says when there is no verdict to give. */
    fun setback(reason: NoVerdict): TextResource = when (reason) {
        is NoVerdict.CouldNotRead -> couldNotRead(reason.failure)
        NoVerdict.NotEnoughText -> TextResource.simple(R.string.voice_too_thin, MIN_WORDS_TO_DETECT)
        is NoVerdict.DetectorFailed -> letDown(by = AiProvider.Pangram, reason.why)
    }

    /**
     * What he makes of a text. It never quotes a figure: the human share stands right under it, and a
     * number said twice is a number you start doubting.
     */
    fun remark(verdict: UiSlopVerdict): TextResource = when (verdict.label) {
        SlopLabel.AI -> CATCHPHRASE
        SlopLabel.ASSISTED -> TextResource.simple(R.string.voice_remark_assisted)
        SlopLabel.HUMAN -> TextResource.simple(R.string.voice_remark_human)
    }

    /** What he says over the setup screen, with this many things [missing] that he can't start without. */
    fun beforeWork(missing: Int, isRunning: Boolean): TextResource = TextResource.simple(
        when {
            isRunning -> R.string.voice_running
            missing == 0 -> R.string.voice_ready
            missing == 1 -> R.string.voice_one_thing_missing
            missing == 2 -> R.string.voice_two_things_missing
            else -> R.string.voice_three_things_missing
        },
    )

    /** Shown by the share target, before there is an overlay to say anything in. */
    val NOTHING_SHARED: TextResource = TextResource.simple(R.string.voice_nothing_shared)
    val NEEDS_OVERLAY_PERMISSION: TextResource =
        TextResource.simple(R.string.voice_needs_overlay_permission)

    private fun couldNotRead(failure: ScreenReadFailure): TextResource = when (failure) {
        ScreenReadFailure.NoAccessibilityService ->
            TextResource.simple(R.string.voice_no_accessibility_service)

        is ScreenReadFailure.PickerFailed -> letDown(by = AiProvider.Claude, failure.why)
        ScreenReadFailure.NoTextFound -> TextResource.simple(R.string.voice_no_text_found)
        ScreenReadFailure.NoPostFound -> TextResource.simple(R.string.voice_no_post_found)
    }

    /**
     * What he says when one of the two he relies on is no help. Without a key, or without an answer, it is
     * about what he needed them for. The rest is between them and whoever pays for the account, so he names
     * them and passes on what they said.
     */
    private fun letDown(by: AiProvider, why: ServiceFailure): TextResource = when (why) {
        ServiceFailure.NoKey -> TextResource.simple(
            when (by) {
                AiProvider.Pangram -> R.string.voice_no_pangram_key
                AiProvider.Claude -> R.string.voice_no_claude_key
            },
        )

        ServiceFailure.NoAnswer -> TextResource.simple(
            when (by) {
                AiProvider.Pangram -> R.string.voice_detector_unreachable
                AiProvider.Claude -> R.string.voice_picker_unreachable
            },
        )

        ServiceFailure.KeyRefused -> TextResource.simple(R.string.voice_key_refused, by.label)
        ServiceFailure.OutOfCredit -> TextResource.simple(R.string.voice_out_of_credit, by.label)
        ServiceFailure.NoModel -> TextResource.simple(R.string.voice_no_model, by.label)
        is ServiceFailure.TurnedDown -> when (why.words) {
            null -> TextResource.simple(R.string.voice_turned_down, by.label)
            else -> TextResource.simple(R.string.voice_turned_down_with_words, by.label, why.words)
        }
    }
}
