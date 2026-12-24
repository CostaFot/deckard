package com.costafotiadis.deckard.accessibility

import kotlinx.coroutines.Deferred
import javax.inject.Inject
import javax.inject.Singleton

/**
 * On-demand screen text bridge. Only an [android.accessibilityservice.AccessibilityService] can read
 * another app's window, so the service registers its capture implementation here and the screen
 * reader ([com.costafotiadis.deckard.slop.PickedPostScreenTextReader]) calls [capture] at the moment
 * Deckard is summoned. With an aim that somebody has yet to take, there is more to come once they have
 * ([ScreenText.aimed]). Returns null when the service isn't connected or no app is in front.
 */
@Singleton
class ScreenTextCapturer @Inject constructor() {

    @Volatile
    private var handler: (suspend (aim: Deferred<ScreenPoint>?) -> ScreenText?)? = null

    /** True while the accessibility service is connected and able to read the window in front. */
    val isAvailable: Boolean get() = handler != null

    fun setHandler(handler: (suspend (aim: Deferred<ScreenPoint>?) -> ScreenText?)?) {
        this.handler = handler
    }

    suspend fun capture(aim: Deferred<ScreenPoint>? = null): ScreenText? = handler?.invoke(aim)
}
