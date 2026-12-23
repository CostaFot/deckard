package com.costafotiadis.deckard.keys

import com.costafotiadis.deckard.net.ServiceFailure

/** What came of trying a key. */
sealed interface KeyCheck {

    /** Whether to hold on to the key. */
    val isWorthKeeping: Boolean

    /** It is good. [dollarsLeft] is what its account has left to spend, if the provider says. */
    data class Works(val dollarsLeft: Double? = null) : KeyCheck {
        override val isWorthKeeping = true
    }

    /** It is a key for [owner], so nobody was asked: that would have handed it to the other provider. */
    data class WrongProvider(val owner: AiProvider) : KeyCheck {
        override val isWorthKeeping = false
    }

    /**
     * It is no good, or not yet. A key whose account is empty, or that was turned down over something else
     * about the account, will work once that is put right, and Claude shows a key only once.
     */
    data class Failed(val why: ServiceFailure) : KeyCheck {
        override val isWorthKeeping = why is ServiceFailure.OutOfCredit || why is ServiceFailure.TurnedDown
    }
}
