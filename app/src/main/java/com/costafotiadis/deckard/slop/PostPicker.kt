package com.costafotiadis.deckard.slop

import com.costafotiadis.common.result.Result
import com.costafotiadis.deckard.accessibility.ScreenText

/** Finds the post someone is looking at among everything else on their screen. */
interface PostPicker {

    /** Whether it can be asked at all, which takes a key. */
    val isReady: Boolean

    /** The post's own text, untouched, or null when nothing on [screen] is a post. */
    suspend fun pick(screen: ScreenText): Result<Throwable, String?>
}
