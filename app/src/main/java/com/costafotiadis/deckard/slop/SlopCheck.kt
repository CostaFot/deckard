package com.costafotiadis.deckard.slop

import com.costafotiadis.deckard.mascot.UiSlopVerdict
import com.costafotiadis.deckard.net.ServiceFailure

/**
 * Outcome of [DetectSlopUseCase]: a delivered [Judged] verdict, [NotEnoughText] when the on-screen
 * text is too short to be worth sending to the detector, or [Failed] when detection errored, with
 * what was wrong.
 */
sealed interface SlopCheck {
    data class Judged(val verdict: UiSlopVerdict) : SlopCheck
    data object NotEnoughText : SlopCheck
    data class Failed(val why: ServiceFailure) : SlopCheck
}
