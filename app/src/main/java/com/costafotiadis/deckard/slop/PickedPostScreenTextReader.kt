package com.costafotiadis.deckard.slop

import com.costafotiadis.common.result.fold
import com.costafotiadis.deckard.accessibility.ScreenTextCapturer
import com.costafotiadis.logging.logDebug
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.measureTimedValue

/**
 * [ScreenTextReader] that takes the text straight from the app in front and leaves the choosing to a
 * [PostPicker]. No screenshot and no model on the phone, and it gets a post the feed has collapsed
 * whole, which no picture of the screen can.
 */
@Singleton
class PickedPostScreenTextReader @Inject constructor(
    private val screenTextCapturer: ScreenTextCapturer,
    private val postPicker: PostPicker,
) : ScreenTextReader {

    override suspend fun read(onScreenCaptured: () -> Unit): ScreenReadResult {
        if (!screenTextCapturer.isAvailable) {
            return ScreenReadResult.Unavailable(ScreenReadFailure.NoAccessibilityService)
        }
        if (!postPicker.isReady) {
            return ScreenReadResult.Unavailable(ScreenReadFailure.NoClaudeKey)
        }
        val screen = screenTextCapturer.capture()
        onScreenCaptured()
        if (screen == null || screen.items.isEmpty()) {
            return ScreenReadResult.Unavailable(ScreenReadFailure.NoTextFound)
        }
        val (picked, took) = measureTimedValue { postPicker.pick(screen) }
        return picked.fold(
            ifError = {
                logDebug { "picker failed after $took: $it" }
                ScreenReadResult.Unavailable(ScreenReadFailure.PickerUnreachable)
            },
            ifSuccess = { post ->
                logDebug { "picked ${wordCount(post.orEmpty())} words in $took" }
                post?.let(ScreenReadResult::Text) ?: ScreenReadResult.Unavailable(ScreenReadFailure.NoPostFound)
            },
        )
    }
}
