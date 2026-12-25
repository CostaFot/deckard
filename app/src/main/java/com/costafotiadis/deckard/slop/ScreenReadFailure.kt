package com.costafotiadis.deckard.slop

import com.costafotiadis.deckard.net.ServiceFailure

/**
 * Why a [ScreenTextReader] came back with nothing. The reader names the condition; it does not word
 * it — Deckard's phrasing for each of these lives in `mascot/DeckardVoice`, so the register sits in
 * one file instead of drifting across the data layer.
 */
sealed interface ScreenReadFailure {
    /** The accessibility service isn't running, so nothing can read the screen at all. */
    data object NoAccessibilityService : ScreenReadFailure

    /** Only the [finder] could have told the post from the rest of the screen, and it did not. */
    data class PickerFailed(val finder: Finder, val why: ServiceFailure) : ScreenReadFailure

    /** The read worked and there was simply no text on the screen. */
    data object NoTextFound : ScreenReadFailure

    /** There was text, and none of it was a post. */
    data object NoPostFound : ScreenReadFailure

    /** The post that is meant is there to be seen, and the app won't say what is in it. */
    data object PostHidden : ScreenReadFailure

    /** Nothing to judge in an app that is there for videos, with no video in front that could be read. */
    data object NoVideoFound : ScreenReadFailure

    /** There is a video, and it comes without a transcript. */
    data object NoTranscript : ScreenReadFailure

    /** There is a video, and its transcript did not come up. */
    data object TranscriptOutOfReach : ScreenReadFailure
}
