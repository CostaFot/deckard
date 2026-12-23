package com.costafotiadis.deckard.slop

/**
 * Reads the post currently on screen for the slop detector. Three strategies sit behind this seam,
 * selected via Hilt qualifiers in [com.costafotiadis.deckard.di.ScreenTextModule]:
 * [PickedPostScreenTextReader] (the app's own text, with Claude choosing the post out of it) is the
 * one the double tap drives. [OcrContentScreenTextReader] and [OcrScreenTextReader] photograph the
 * screen for the on-device model instead, and nothing injects them today.
 */
interface ScreenTextReader {

    /**
     * Read the screen's text, invoking [onScreenCaptured] the moment the reader is done with the
     * screen itself and before the slow interpretation begins. The caller must draw nothing over the
     * screen until then: that is the difference between the vision model
     * transcribing the post and transcribing Deckard's own speech bubble. A reader that fails before
     * it ever reads the screen never calls it.
     *
     * Called on the main thread: what the caller does with it puts windows on the screen.
     */
    suspend fun read(onScreenCaptured: () -> Unit): ScreenReadResult
}
