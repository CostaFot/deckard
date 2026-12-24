package com.costafotiadis.deckard.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.accessibilityservice.GestureDescription.StrokeDescription
import android.graphics.Path
import androidx.compose.ui.geometry.Offset
import com.costafotiadis.logging.logDebug
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/** A finger going [from] one point of the screen [to] another, and how many [millis] that took. */
internal data class Swipe(val from: Offset, val to: Offset, val millis: Long) {

    /** The same with no finger. A slow one is sped up a bit, since whoever made it is waiting to see something move. */
    fun stroke(): StrokeDescription {
        val path = Path().apply {
            moveTo(from.x.coerceAtLeast(0f), from.y.coerceAtLeast(0f))
            lineTo(to.x.coerceAtLeast(0f), to.y.coerceAtLeast(0f))
        }
        return StrokeDescription(path, 0, millis.coerceIn(FASTEST, SLOWEST))
    }

    private companion object {
        const val FASTEST = 40L
        const val SLOWEST = 400L
    }
}

/** Touches whatever is on the screen like a finger that goes along this [stroke], and waits for it. False when that was cut short. */
internal suspend fun AccessibilityService.perform(stroke: StrokeDescription): Boolean = suspendCancellableCoroutine { continuation ->
    val callback = object : AccessibilityService.GestureResultCallback() {
        override fun onCompleted(gesture: GestureDescription?) = continuation.resume(true)
        override fun onCancelled(gesture: GestureDescription?) = continuation.resume(false)
    }
    val isSent = dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), callback, null)
    if (!isSent) {
        logDebug { "a gesture was refused" }
        continuation.resume(false)
    }
}
