package com.costafotiadis.deckard.accessibility

import javax.inject.Inject
import javax.inject.Singleton

/**
 * On-demand screen text bridge. Only an [android.accessibilityservice.AccessibilityService] can read
 * another app's window, so the service registers its capture implementation here and the screen
 * reader ([com.costafotiadis.deckard.slop.PickedPostScreenTextReader]) calls [capture] at the moment
 * Deckard is summoned. Returns null when the service isn't connected or no app is in front.
 */
@Singleton
class ScreenTextCapturer @Inject constructor() {

    @Volatile
    private var handler: (suspend () -> ScreenText?)? = null

    /** True while the accessibility service is connected and able to read the window in front. */
    val isAvailable: Boolean get() = handler != null

    fun setHandler(handler: (suspend () -> ScreenText?)?) {
        this.handler = handler
    }

    suspend fun capture(): ScreenText? = handler?.invoke()
}
