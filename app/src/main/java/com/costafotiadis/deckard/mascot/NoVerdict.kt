package com.costafotiadis.deckard.mascot

import com.costafotiadis.deckard.net.ServiceFailure
import com.costafotiadis.deckard.slop.ScreenReadFailure

/**
 * Why Deckard has no verdict to give: he couldn't read the screen, there wasn't enough on it to be
 * worth judging, or the detector was no help.
 *
 * A fact, not a sentence — what he says about each of these is [DeckardVoice]'s business.
 */
sealed interface NoVerdict {
    data class CouldNotRead(val failure: ScreenReadFailure) : NoVerdict
    data object NotEnoughText : NoVerdict
    data class DetectorFailed(val why: ServiceFailure) : NoVerdict
}

/**
 * How the text in front of Deckard got to him: he read it off the screen, or somebody handed it to
 * him. Shared text involves no screen read at all, so he doesn't announce them the same way.
 */
enum class ReadMethod {
    Screen,
    SharedText,
}
