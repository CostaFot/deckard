package com.costafotiadis.deckard.slop

import com.costafotiadis.deckard.accessibility.ReadScreen
import com.costafotiadis.deckard.accessibility.ScreenPoint
import com.costafotiadis.deckard.accessibility.TextPlace
import kotlinx.coroutines.Deferred

/**
 * Reads the post currently on screen for the slop detector. What a reader goes by is its own business:
 * [PickedPostScreenTextReader], which the double tap drives, takes the app's own text and finds the post
 * in it. The Hilt qualifiers in [com.costafotiadis.deckard.di.ScreenTextModule] tell readers apart.
 */
interface ScreenTextReader {

    /**
     * Read the screen's text, invoking [onScreenCaptured] the moment the reader is done with the
     * screen itself and before the slow interpretation begins. The caller must draw nothing over the
     * screen until then: a reader that photographs it would read Deckard's own words. A reader
     * that fails before it ever reads the screen never calls it.
     *
     * As soon as it knows where the post is it says so with [onPostFound], which can be long before all of the
     * text is there. A reader that does not know, or that can be seen to scroll the post, never does.
     *
     * The post is the one in the middle of the screen, or the one at the [aim] if there is one. That can still be to come:
     * what can be done without it, like asking about the screen, is not put off until then.
     *
     * Called on the main thread: what the caller does with it puts windows on the screen.
     */
    suspend fun read(aim: Deferred<ScreenPoint>? = null, onPostFound: (TextPlace) -> Unit = {}, onScreenCaptured: (ReadScreen?) -> Unit): ScreenReadResult
}
