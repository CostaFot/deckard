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

    /** The on-device model hasn't finished loading (or there isn't one). OCR path only. */
    data object ModelNotReady : ScreenReadFailure

    /** The screenshot itself failed. */
    data object ScreenshotFailed : ScreenReadFailure

    /** The model was handed a screenshot and produced nothing. */
    data object TranscriptionFailed : ScreenReadFailure

    /** Only Claude could have told the post from the rest of the screen, and it did not. */
    data class PickerFailed(val why: ServiceFailure) : ScreenReadFailure

    /** The read worked and there was simply no text on the screen. */
    data object NoTextFound : ScreenReadFailure

    /** There was text, and none of it was a post. */
    data object NoPostFound : ScreenReadFailure
}
