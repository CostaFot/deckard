package com.costafotiadis.deckard.mascot

import com.costafotiadis.deckard.R
import com.costafotiadis.deckard.keys.AiProvider
import com.costafotiadis.deckard.net.ServiceFailure
import com.costafotiadis.deckard.slop.Finder
import com.costafotiadis.deckard.slop.MIN_WORDS_TO_DETECT
import com.costafotiadis.deckard.slop.ScreenReadFailure
import com.costafotiadis.deckard.slop.SlopLabel
import com.costafotiadis.textresource.TextResource
import kotlin.random.Random

/**
 * Every word Deckard says, in one place.
 *
 * He is an old wizard and a bit of a fool, and he is tired of reading machine-written prose. He says
 * plainly what happened and what to do about it, with a word or two in it that only he would use. The states he can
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

    private val WHILE_READING = listOf(
        R.string.voice_thinking_screen_squinting,
        R.string.voice_thinking_screen_slopcheck,
        R.string.voice_thinking_screen_about,
    )

    private val MIXED_REMARKS = listOf(
        R.string.voice_remark_assisted_part,
        R.string.voice_remark_assisted_sniff,
        R.string.voice_remark_assisted_all_the_way,
    )

    private val HUMAN_REMARKS = listOf(
        R.string.voice_remark_human_holy,
        R.string.voice_remark_human_rare,
        R.string.voice_remark_human_still,
    )

    private val OUT_OF_CREDIT = listOf(
        R.string.voice_out_of_credit_all_been_there,
        R.string.voice_out_of_credit_poor_sod,
        R.string.voice_out_of_credit_hah,
    )

    /** What he says while he reads. For a screen he has a few lines, as he has for a [remark]. */
    internal fun thinking(visit: Visit): TextResource = when (visit.how) {
        ReadMethod.Screen -> oneOf(WHILE_READING, visit)
        ReadMethod.SharedText -> TextResource.simple(R.string.voice_thinking_shared_text)
    }

    /** What he says when there is no verdict to give. */
    internal fun setback(reason: NoVerdict, visit: Visit): TextResource = when (reason) {
        is NoVerdict.CouldNotRead -> couldNotRead(reason.failure, visit)
        NoVerdict.NotEnoughText -> TextResource.simple(R.string.voice_too_thin, MIN_WORDS_TO_DETECT)
        is NoVerdict.DetectorFailed -> letDownByDetector(reason.why, visit)
    }

    /**
     * What he makes of a text. It never quotes a figure: the human share stands right under it, and a
     * number said twice is a number you start doubting.
     *
     * For anything but slop he has a few lines and says any one of them. It goes by the [visit], so that he
     * does not change his mind in the middle of one.
     */
    internal fun remark(label: SlopLabel, visit: Visit): TextResource = when (label) {
        SlopLabel.AI -> CATCHPHRASE
        SlopLabel.ASSISTED -> oneOf(MIXED_REMARKS, visit)
        SlopLabel.HUMAN -> oneOf(HUMAN_REMARKS, visit)
    }

    private fun oneOf(lines: List<Int>, visit: Visit, vararg args: Any): TextResource =
        TextResource.simple(lines.random(Random(visit.startedAt)), *args)

    /** What he says over the setup screen, with this many things [missing] that he can't start without. */
    fun beforeWork(missing: Int): TextResource = TextResource.simple(
        when (missing) {
            0 -> R.string.voice_ready
            1 -> R.string.voice_one_thing_missing
            2 -> R.string.voice_two_things_missing
            else -> R.string.voice_three_things_missing
        },
    )

    /** What he says there once he is on duty, which goes with what he is doing. */
    internal fun greeting(greeting: Greeting): TextResource = TextResource.simple(
        when (greeting) {
            Greeting.Glad -> R.string.voice_greeting_glad
            Greeting.Reading -> R.string.voice_greeting_reading
            Greeting.Suspicious -> R.string.voice_greeting_suspicious
            Greeting.Weary -> R.string.voice_greeting_weary
            Greeting.Dozing -> R.string.voice_greeting_dozing
            Greeting.Grumpy -> R.string.voice_greeting_grumpy
            Greeting.Winking -> R.string.voice_greeting_winking
        },
    )

    /** Shown by the share target, before there is an overlay to say anything in. */
    val NOTHING_SHARED: TextResource = TextResource.simple(R.string.voice_nothing_shared)
    val NEEDS_OVERLAY_PERMISSION: TextResource =
        TextResource.simple(R.string.voice_needs_overlay_permission)

    private fun couldNotRead(failure: ScreenReadFailure, visit: Visit): TextResource = when (failure) {
        ScreenReadFailure.NoAccessibilityService ->
            TextResource.simple(R.string.voice_no_accessibility_service)

        is ScreenReadFailure.PickerFailed -> letDownBy(failure.finder, failure.why, visit)
        ScreenReadFailure.NoTextFound -> TextResource.simple(R.string.voice_no_text_found)
        ScreenReadFailure.NoPostFound -> TextResource.simple(R.string.voice_no_post_found)
        ScreenReadFailure.PostHidden -> TextResource.simple(R.string.voice_post_hidden)
        ScreenReadFailure.NoVideoFound -> TextResource.simple(R.string.voice_no_video_found)
        ScreenReadFailure.NoTranscript -> TextResource.simple(R.string.voice_no_transcript)
        ScreenReadFailure.TranscriptOutOfReach -> TextResource.simple(R.string.voice_transcript_out_of_reach)
    }

    private fun letDownByDetector(why: ServiceFailure, visit: Visit): TextResource = letDown(
        by = AiProvider.Pangram.label,
        why = why,
        visit = visit,
        noKey = TextResource.simple(R.string.voice_no_pangram_key),
        noAnswer = TextResource.simple(R.string.voice_detector_unreachable),
        noModel = TextResource.simple(R.string.voice_no_model, AiProvider.Pangram.label),
    )

    private fun letDownBy(finder: Finder, why: ServiceFailure, visit: Visit): TextResource = letDown(
        by = finder.label,
        why = why,
        visit = visit,
        noKey = when (finder) {
            Finder.Claude -> TextResource.simple(R.string.voice_no_finder)
            is Finder.Other -> TextResource.simple(R.string.voice_finder_key_lost, finder.label)
        },
        noAnswer = TextResource.simple(R.string.voice_picker_unreachable, finder.label),
        noModel = when (finder) {
            Finder.Claude -> TextResource.simple(R.string.voice_no_model, finder.label)
            is Finder.Other -> TextResource.simple(R.string.voice_no_such_model, finder.label, finder.model)
        },
    )

    /**
     * What he says when one of the two he relies on is no help. Without a key, a model or an answer, it is
     * about what he needed them for. The rest is between them and whoever pays for the account, so he names
     * them and passes on what they said.
     */
    private fun letDown(
        by: String,
        why: ServiceFailure,
        visit: Visit,
        noKey: TextResource,
        noAnswer: TextResource,
        noModel: TextResource,
    ): TextResource = when (why) {
        ServiceFailure.NoKey -> noKey
        ServiceFailure.NoAnswer -> noAnswer
        ServiceFailure.NoModel -> noModel
        ServiceFailure.KeyRefused -> TextResource.simple(R.string.voice_key_refused, by)
        ServiceFailure.OutOfCredit -> oneOf(OUT_OF_CREDIT, visit, by)
        is ServiceFailure.TurnedDown -> when (why.words) {
            null -> TextResource.simple(R.string.voice_turned_down, by)
            else -> TextResource.simple(R.string.voice_turned_down_with_words, by, why.words)
        }
    }
}
