package com.costafotiadis.deckard.accessibility

import android.graphics.Rect
import android.graphics.RectF
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityNodeInfo.EXTRA_DATA_TEXT_CHARACTER_LOCATION_ARG_LENGTH
import android.view.accessibility.AccessibilityNodeInfo.EXTRA_DATA_TEXT_CHARACTER_LOCATION_ARG_START_INDEX
import android.view.accessibility.AccessibilityNodeInfo.EXTRA_DATA_TEXT_CHARACTER_LOCATION_KEY
import android.view.accessibility.AccessibilityWindowInfo
import androidx.core.os.BundleCompat
import com.costafotiadis.logging.logDebug
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The screen as [window] has read it, which is another one once he has changed something there himself ([follow]). The
 * [service] says when an app has scrolled or changed something, and then the text is looked up again to see if it has moved.
 */
internal class ScreenInFront(private val service: DeckardAccessibilityService, @Volatile private var window: WindowReader) : ReadScreen {

    private val windowsAtFirst = service.windows.map { it.id }.toSet()

    /** The texts [near] which it is told by whether anything has moved, and where they were when the screen was read. */
    private var known: List<LiveText> = emptyList()

    @Volatile
    private var near: ScreenBox? = null

    /** A text the app has only said for a moment, and the lines it is in. It is not to be asked for either of them again. */
    @Volatile
    private var heard: Pair<LiveText, List<TextLine>>? = null

    /** From here on everything is to stay where it is in this [window]. */
    fun follow(window: WindowReader) {
        this.window = window
        near = null
    }

    /** This [text] is on the screen in these [lines], although the app says nothing of it any more. */
    fun remember(text: LiveText, lines: List<TextLine>) {
        heard = text to lines
        near = null
    }

    override suspend fun linesIn(area: ScreenBox): List<TextLine> = withContext(Dispatchers.Default) {
        service.awaitBack()
        (heard?.second.orEmpty() + textsNow(area).flatMap { it.node.lines() }).filter { (it.box.top + it.box.bottom) / 2 in area.top..area.bottom }
    }

    /**
     * An app is quick to say that a list has scrolled, but not every one does, and Chrome says that something has changed
     * when a scroll begins and nothing after that. So there is a look now and then as well.
     */
    override suspend fun awaitMoved(area: () -> ScreenBox?): Unit = withContext(Dispatchers.Default) {
        val changes = service.changes()
        val nowAndThen = flow {
            while (true) {
                emit(Unit)
                delay(NOW_AND_THEN_MILLIS)
            }
        }
        merge(
            changes.map { it.hasScrolled(area()) },
            merge(changes.map { }, nowAndThen).conflate().map {
                delay(SOON_MILLIS)
                service.awaitBack()
                !isInFront(area()) || !isInPlace(area())
            },
        ).first { it }
    }

    /** Whether a list or a page with the [area] in it has scrolled. One that does not say how far may not have moved at all. */
    private fun AccessibilityEvent.hasScrolled(area: ScreenBox?): Boolean {
        val hasMoved = eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED && (scrollDeltaX !in NOT_SAID..0 || scrollDeltaY !in NOT_SAID..0)
        return hasMoved && windowId == window.id && source?.box()?.hasMiddleOf(area ?: window.aroundMiddle) == true
    }

    /** Whether the window is still the one being used, with nothing new over the [area] in it but Deckard. */
    private fun isInFront(area: ScreenBox?): Boolean {
        val windows = service.windows
        val own = windows.firstOrNull { it.id == window.id } ?: return false
        val others = windows.filter { it.id != own.id && it.type != AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY }
        return others.none { it.isFocused || it.layer > own.layer && it.id !in windowsAtFirst && it.box().hasMiddleOf(area ?: window.aroundMiddle) }
    }

    /**
     * Whether the text in the [area] is where it was. A list that was scrolled there and back has made new nodes for
     * it, and a web page does that now and then, so when none of the ones it knows are left it looks for the
     * same text in the same places.
     */
    private fun isInPlace(area: ScreenBox?): Boolean {
        val around = area ?: window.aroundMiddle
        if (around != near) {
            near = around
            known = (listOfNotNull(heard?.first) + window.texts).on(around).sortedByDescending { it.text.length }.take(FEW)
        }
        if (known.isEmpty()) return true
        val now = known.filter { it.node.refresh() && it.node.isVisibleToUser }
        if (now.isNotEmpty()) return now.all { it.node.box().isAt(it.box) }
        val read = textsNow(around)
        known = known.mapNotNull { old -> read.firstOrNull { it.text == old.text && it.box.isAt(old.box) } }
        logDebug { "${known.size} texts are where they were" }
        return known.isNotEmpty()
    }

    /** The texts in this [area] of the window as it is now. */
    private fun textsNow(area: ScreenBox): List<LiveText> = service.readAgain(window)?.texts.orEmpty().on(area)

    private fun List<LiveText>.on(area: ScreenBox): List<LiveText> = filter { it.box.meets(area) }

    private fun ScreenBox.isAt(other: ScreenBox): Boolean =
        abs(left - other.left) <= CLOSE && abs(right - other.right) <= CLOSE && abs(top - other.top) <= CLOSE && abs(bottom - other.bottom) <= CLOSE

    private fun AccessibilityWindowInfo.box(): ScreenBox = Rect().also(::getBoundsInScreen).toBox()

    private companion object {
        const val SOON_MILLIS = 60L
        const val NOW_AND_THEN_MILLIS = 400L
        const val NOT_SAID = -1
        const val CLOSE = 4

        /** The longest texts will do. Those that say little can change all by themselves, like the time on a video. */
        const val FEW = 3
    }
}

/** A node that says something, and where it was when it was read. */
internal class LiveText(val node: AccessibilityNodeInfo, val text: String, val box: ScreenBox)

internal fun AccessibilityNodeInfo.box(): ScreenBox = Rect().also(::getBoundsInScreen).toBox()

internal fun Rect.toBox() = ScreenBox(left, top, right, bottom)

/**
 * The lines of this text that are on the screen. Android has only so much room for an answer, and Chrome gives none
 * when it is asked for too many letters, so it is asked for [LETTERS] at a time.
 */
internal fun AccessibilityNodeInfo.lines(): List<TextLine> {
    val said = text?.toString().orEmpty()
    if (EXTRA_DATA_TEXT_CHARACTER_LOCATION_KEY !in availableExtraData) return emptyList()
    return linesOf(said, said.indices.step(LETTERS).flatMap { from -> lettersFrom(from, minOf(LETTERS, said.length - from)) })
}

private fun AccessibilityNodeInfo.lettersFrom(start: Int, count: Int): List<ScreenBox?> {
    val which = Bundle().apply {
        putInt(EXTRA_DATA_TEXT_CHARACTER_LOCATION_ARG_START_INDEX, start)
        putInt(EXTRA_DATA_TEXT_CHARACTER_LOCATION_ARG_LENGTH, count)
    }
    val places = if (refreshWithExtraData(EXTRA_DATA_TEXT_CHARACTER_LOCATION_KEY, which)) {
        BundleCompat.getParcelableArray(extras, EXTRA_DATA_TEXT_CHARACTER_LOCATION_KEY, RectF::class.java)
    } else {
        null
    }
    return List(count) { i ->
        (places?.getOrNull(i) as? RectF)?.let { ScreenBox(it.left.roundToInt(), it.top.roundToInt(), it.right.roundToInt(), it.bottom.roundToInt()) }
    }
}

private const val LETTERS = 1_000
