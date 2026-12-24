package com.costafotiadis.deckard.accessibility

import kotlinx.coroutines.Deferred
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
    private var handler: (suspend (Deferred<ScreenBox>?) -> ScreenText?)? = null

    /** True while the accessibility service is connected and able to read the window in front. */
    val isAvailable: Boolean get() = handler != null

    fun setHandler(handler: (suspend (Deferred<ScreenBox>?) -> ScreenText?)?) {
        this.handler = handler
    }

    suspend fun capture(aim: Deferred<ScreenBox>? = null): ScreenText? = handler?.invoke(aim)
}
