package com.costafotiadis.deckard.accessibility

import android.view.accessibility.AccessibilityNodeInfo
import androidx.compose.ui.geometry.Offset
import kotlin.math.abs

/** YouTube in the window that was [last] read, used the way a screen reader does it. */
internal class LiveVideo(private val service: DeckardAccessibilityService, private var last: WindowReader) : VideoApp {

    override suspend fun look(): VideoScreen? {
        last = service.readAgain(last)?.takeIf(service::isInUse) ?: throw ListGoneException()
        return last.nodes.videoScreen()
    }

    override fun press(node: Int) {
        last.nodeAt(node).performAction(AccessibilityNodeInfo.ACTION_CLICK)
    }

    override fun scroll(list: Int, down: Boolean) {
        last.nodeAt(list).performAction(if (down) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)
    }

    override suspend fun drag(list: Int, part: Float) {
        val box = last.nodes.nodes[list]
        val height = box.bottom - box.top
        val from = Offset(box.right * BESIDE_EVERYTHING, box.top + height * (1 + part) / 2)
        val millis = abs(part) * if (part > 0) MILLIS_FOR_ALL else MILLIS_FOR_ALL_BACK
        service.perform(Swipe(from, from.copy(y = from.y - height * part), millis.toLong()).stroke())
    }

    private companion object {
        const val BESIDE_EVERYTHING = 0.93f
        const val MILLIS_FOR_ALL = 420

        /** Slower, so that the list does not go on by itself afterwards. At its start that would take the panel along. */
        const val MILLIS_FOR_ALL_BACK = 1_400
    }
}
