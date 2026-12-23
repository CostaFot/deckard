package com.costafotiadis.deckard.slop

/**
 * Reads the post currently on screen for the slop detector. What a reader goes by is its own business:
 * [PickedPostScreenTextReader], which the double tap drives, takes the app's own text and finds the post
 * in it. The Hilt qualifiers in [com.costafotiadis.deckard.di.ScreenTextModule] tell readers apart.
 */
interface ScreenTextReader {

    /**
     * Read the screen's text, invoking [onScreenCaptured] the moment the reader is done with the
     * screen itself and before the slow interpretation begins. The caller must draw nothing over the
     * screen until then: a reader that photographs it would read Deckard's own speech bubble. A reader
     * that fails before it ever reads the screen never calls it.
     *
     * Called on the main thread: what the caller does with it puts windows on the screen.
     */
    suspend fun read(onScreenCaptured: () -> Unit): ScreenReadResult
}
