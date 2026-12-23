package com.costafotiadis.deckard.slop

import com.costafotiadis.common.result.fold
import com.costafotiadis.deckard.accessibility.RulesPost
import com.costafotiadis.deckard.accessibility.ScreenText
import com.costafotiadis.deckard.accessibility.ScreenTextCapturer
import com.costafotiadis.deckard.net.ServiceFailure
import com.costafotiadis.deckard.net.toServiceFailure
import com.costafotiadis.logging.logDebug
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.measureTimedValue

/**
 * [ScreenTextReader] that takes the text straight from the app in front. No screenshot and no model on
 * the phone, and it gets a post the feed has collapsed whole, which no picture of the screen can.
 *
 * In an app Deckard has rules for the post comes with the text ([RulesPost]), and [FindMode] says
 * whether a [PostPicker] goes over it as well. Any other app is the picker's from the start. With
 * [FindMode.Rules] nothing from an app that has rules is ever shown to the picker, not even a screen
 * the rules can make nothing of: that is what the setting promises, and one of those apps is email.
 */
@Singleton
class PickedPostScreenTextReader @Inject constructor(
    private val screenTextCapturer: ScreenTextCapturer,
    private val postPicker: PostPicker,
    private val findModeStore: FindModeStore,
) : ScreenTextReader {

    override suspend fun read(onScreenCaptured: () -> Unit): ScreenReadResult {
        if (!screenTextCapturer.isAvailable) {
            return ScreenReadResult.Unavailable(ScreenReadFailure.NoAccessibilityService)
        }
        val screen = screenTextCapturer.capture()
        onScreenCaptured()
        val post = screen?.post
        return when {
            screen == null || screen.items.isEmpty() -> ScreenReadResult.Unavailable(ScreenReadFailure.NoTextFound)
            post != null -> found(cleanedUp(post))
            screen.hasRules && isRulesOnly -> ScreenReadResult.Unavailable(ScreenReadFailure.NoPostFound)
            postPicker.isReady -> picked(screen)
            else -> ScreenReadResult.Unavailable(ScreenReadFailure.PickerFailed(ServiceFailure.NoKey))
        }
    }

    private val isRulesOnly: Boolean get() = findModeStore.selected.value == FindMode.Rules

    private suspend fun picked(screen: ScreenText): ScreenReadResult {
        val (picked, took) = measureTimedValue { postPicker.pick(screen) }
        return picked.fold(
            ifError = {
                logDebug { "picker failed after $took: $it" }
                ScreenReadResult.Unavailable(ScreenReadFailure.PickerFailed(it.toServiceFailure()))
            },
            ifSuccess = { text ->
                logDebug { "picked ${wordCount(text.orEmpty())} words in $took" }
                found(text.orEmpty())
            },
        )
    }

    /**
     * The text of a post the rules found, gone over by the picker if that is what was asked for and there
     * is anything in it that the rules are not certain of. When the picker has no answer, or would leave
     * nothing at all of the post, what the rules made of it stands.
     * So it does when the answer leaves out a piece the rules are certain of: the model now and then
     * drops the end of a long post, and then the rest of what it says about that post is no good either.
     */
    private suspend fun cleanedUp(post: RulesPost): String {
        if (isRulesOnly || !postPicker.isReady || post.certain.containsAll(post.pieces)) {
            logDebug { "rules found ${wordCount(post.text)} words" }
            return post.text
        }
        val (cleaned, took) = measureTimedValue { postPicker.cleanUp(post.pieces) }
        return cleaned.fold(
            ifError = {
                logDebug { "clean-up failed after $took: $it" }
                post.text
            },
            ifSuccess = { text ->
                val isWhole = text != null && post.certain.all { it in text }
                logDebug { "rules found ${wordCount(post.text)} words, cleaned up to ${wordCount(text.orEmpty())} in $took, whole: $isWhole" }
                if (isWhole) text else post.text
            },
        )
    }

    private fun found(text: String): ScreenReadResult =
        if (text.isBlank()) ScreenReadResult.Unavailable(ScreenReadFailure.NoPostFound) else ScreenReadResult.Text(text)
}
