package com.costafotiadis.deckard.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.accessibilityservice.GestureDescription.StrokeDescription
import android.graphics.Path
import android.graphics.Rect
import android.graphics.Region
import android.view.ViewConfiguration
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.costafotiadis.logging.logDebug
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.math.sign

/**
 * The list at [node] in the app in front, on a display [width] by [height] pixels, which nothing lies over
 * until [bottom]. A screen reader's way of scrolling is the fast one and only goes by the screen, so the rest
 * is done the way a finger does it.
 */
internal class LiveList(
    private val service: AccessibilityService,
    private val node: AccessibilityNodeInfo,
    private val width: Int,
    private val height: Int,
    private val bottom: Int,
    private val forgetLastRead: () -> Unit,
) : MovableList {

    private val bounds = Rect().also(node::getBoundsInScreen)

    @Volatile
    override var offset: Int? = null
        private set

    /** Takes what the app says when something in it has scrolled. */
    fun onScrolled(event: AccessibilityEvent) {
        if (event.windowId == node.windowId && event.source == node) offset = event.scrollY
    }

    override suspend fun read(): ListView? {
        forgetLastRead()
        if (!node.refresh() || !node.isVisibleToUser) return null
        val reader = WindowReader(node, width, height)
        return ListView(textPieces(reader.nodes), bounds.top, bottom, drifted = reader.drifted())
    }

    /** How many pixels the list has moved on since it was read, going by the first text that was not cut off. */
    private fun WindowReader.drifted(): Int {
        val read = nodes.nodes
        val index = read.indexOfFirst { it.readable && it.longerText() != null && it.top > bounds.top && it.bottom < bottom }
        val text = if (index >= 0) nodeAt(index) else return 0
        return if (text.refresh() && text.isVisibleToUser) read[index].top - Rect().also(text::getBoundsInScreen).top else height
    }

    override fun scroll(down: Boolean): Boolean =
        node.performAction(if (down) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)

    /**
     * The finger goes the last pixel slowly. The list would go on by itself if it were lifted at once, and
     * Android guesses where a fast one is off to and only puts that right when it moves again.
     */
    override suspend fun drag(by: Int) {
        val far = by + by.sign * ViewConfiguration.get(service).scaledTouchSlop
        val (x, y) = freePlace(atBottom = by > 0) ?: return
        val nearly = y - far + by.sign
        val move = StrokeDescription(
            Path().apply {
                moveTo(x, y)
                lineTo(x, nearly)
            },
            0,
            DRAG_MILLIS,
            true,
        )
        if (perform(move)) {
            perform(
                move.continueStroke(
                    Path().apply {
                        moveTo(x, nearly)
                        lineTo(x, y - far)
                    },
                    0,
                    HOLD_MILLIS,
                    false,
                ),
            )
        }
    }

    /** Where to put a finger down on the list and not on something that lies over it, such as Deckard. */
    private fun freePlace(atBottom: Boolean): Pair<Float, Float>? {
        val window = service.windows.firstOrNull { it.id == node.windowId } ?: return null
        val over = service.windows.filter { it.layer > window.layer }.map { Region().also(it::getRegionInScreen) }
        val y = if (atBottom) bounds.bottom - bounds.height() / 6 else bounds.top + bounds.height() / 12
        val x = PLACES.map { bounds.left + (bounds.width() * it).toInt() }.firstOrNull { x -> over.none { it.contains(x, y) } }
        return x?.let { it.toFloat() to y.toFloat() }
    }

    private suspend fun perform(stroke: StrokeDescription): Boolean = suspendCancellableCoroutine { continuation ->
        val callback = object : AccessibilityService.GestureResultCallback() {
            override fun onCompleted(gesture: GestureDescription?) = continuation.resume(true)
            override fun onCancelled(gesture: GestureDescription?) = continuation.resume(false)
        }
        val isSent = service.dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), callback, null)
        if (!isSent) {
            logDebug { "the drag was refused" }
            continuation.resume(false)
        }
    }

    private companion object {
        const val DRAG_MILLIS = 120L
        const val HOLD_MILLIS = 120L
        val PLACES = listOf(0.75, 0.9, 0.5, 0.25, 0.1)
    }
}
