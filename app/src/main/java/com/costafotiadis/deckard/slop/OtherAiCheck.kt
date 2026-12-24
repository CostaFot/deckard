package com.costafotiadis.deckard.slop

import com.costafotiadis.deckard.keys.OtherAi
import com.costafotiadis.deckard.net.ServiceFailure
import kotlin.time.Duration

/** What came of trying another AI. */
sealed interface OtherAiCheck {

    /** It found the post on the [SampleScreen], and [took] that long. Only then is it worth keeping. */
    data class Works(val ai: OtherAi, val took: Duration) : OtherAiCheck

    /** It answered, but not with the post, or with nothing that can be made sense of. */
    data object NotUpToIt : OtherAiCheck

    /** Something is at that address, and it is no AI. */
    data object NoAiThere : OtherAiCheck

    /** What is on the screen would have gone out for anybody to read. */
    data object Unprotected : OtherAiCheck

    /** The key is one of Claude's, so nobody was asked: that would have handed it to somebody else. */
    data object KeyIsClaudes : OtherAiCheck

    /** Whoever is there was no help. */
    data class Failed(val why: ServiceFailure) : OtherAiCheck
}
