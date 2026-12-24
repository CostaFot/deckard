package com.costafotiadis.deckard.mascot

import android.os.SystemClock
import android.view.View
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import com.costafotiadis.deckard.R
import com.costafotiadis.deckard.accessibility.Swipe
import com.costafotiadis.deckard.accessibility.TextPlace
import com.costafotiadis.deckard.mascot.Visit.Companion.NEVER
import com.costafotiadis.deckard.pencil.wordArea
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * One visit of his and the [windows] it takes: one over the whole screen, with everything that is drawn in it and
 * no say in touches, invisible ones over what in that can be tapped, and one for what he says.
 *
 * The first of those has to be trusted. When it is not, he stays at the edge of the screen, in a window that
 * is no bigger than he is. A double tap on him there is one on the hat he is wearing ([onCalled]), and a swipe
 * over him or his word is done again for the app underneath ([swipe]).
 */
internal class VisitOnScreen(
    private val how: ReadMethod,
    private val windows: OverlayWindows,
    private val own: (View) -> Unit,
    private val openLink: (String) -> Unit,
    private val copy: (String) -> Unit,
    private val swipe: suspend (Swipe) -> Unit,
    private val onCalled: () -> Unit,
) : SpeechActions {

    private val visit = MutableStateFlow<Visit?>(null)
    private val page = windows.page
    private val u = windows.density
    private val swipes = MutableSharedFlow<Swipe>(extraBufferCapacity = 1)
    private val him = TapTarget(windows.context, ::tapped, swipes::tryEmit, onDoubleTapped = { if (visit.value?.isAtPost == false) onCalled() })
    private val word = TapTarget(windows.context, ::tapped, swipes::tryEmit).apply { accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE }
    private var isOutOfTheWay = false
    private var bubble: Bubble? = null
    private var hasMoved = false
    private var closedByTouchAt = 0L

    /** Where the text is that he is at. */
    var place: TextPlace? = null
        private set

    /** Whether the screen is still the size it was when he came. */
    val isOnThisScreen: Boolean get() = windows.page == page

    /** He leans in from the edge of the screen. Nothing of him may be seen before. */
    fun comeOut() {
        if (visit.value != null) return
        visit.value = Visit(startedAt = SystemClock.uptimeMillis(), how = how)
        val area = if (windows.isTrusted) Rect(0f, 0f, page.right, page.bottom) else edgeReach(page.center.y, u)
        val stage = OverlayView(windows.context) {
            val now by visit.collectAsState()
            now?.let { Stage(it, page, Modifier.showing(area, page)) }
        }
        windows.put(stage.also(own), area, isTouchable = !windows.isTrusted)
        him.contentDescription = windows.context.getString(R.string.tap_him)
        windows.put(him, edgeBody(page.center.y, u), isTouchable = true)
        putWordNowhere()
    }

    /** The text is at this [place]. */
    fun found(place: TextPlace) {
        comeOut()
        val post = place.on(page, u)
        if (hasMoved || post == null || !windows.isTrusted) return
        this.place = place
        happens { found(post, it) }
    }

    /** What is on the screen is not where it was. */
    fun moved() {
        hasMoved = true
        happens(Visit::lost)
    }

    fun answer(answer: Answer) {
        comeOut()
        happens { answered(answer, it) }
    }

    /** Has the right things to tap in the right places, and lets him speak when it is time, until he has gone. */
    @OptIn(ExperimentalCoroutinesApi::class)
    suspend fun stayUntilGone() = coroutineScope {
        val passingOn = launch { swipes.collect(::passOn) }
        visit.filterNotNull().mapLatest { visit ->
            val isLeaving = visit.leftAt != NEVER
            placeWhatCanBeTapped(visit)
            if (isLeaving || visit.openedAt == NEVER || bubble?.isAtPost != visit.isAtPost) bubble?.close()
            if (isLeaving) {
                visit.awaits(visit.goneAt)
            } else if (visit.openedAt != NEVER) {
                val isAsked = visit.openedAt <= visit.now
                visit.awaits(visit.openedAt)
                if (bubble == null) bubble = Bubble(visit, takesFocus = isAsked || !hasMoved)
            }
            isLeaving
        }.first { it }
        passingOn.cancel()
    }

    /** Lets the app have a swipe that was meant for it. */
    private suspend fun passOn(swipe: Swipe) {
        isOutOfTheWay = true
        visit.value?.let(::placeWhatCanBeTapped)
        delay(GETS_OUT_OF_THE_WAY_IN)
        swipe(swipe)
        isOutOfTheWay = false
        visit.value?.let(::placeWhatCanBeTapped)
    }

    fun clear() = windows.clear()

    override fun openAnalysis(link: String) {
        openLink(link)
        happens { left(it, inAHurry = true) }
    }

    override fun copyLink(link: String) = copy(link)

    override fun sendAway() = happens { left(it) }

    private fun placeWhatCanBeTapped(visit: Visit) {
        val isLeaving = visit.leftAt != NEVER
        val post = visit.post?.takeIf { visit.isAtPost }
        val body = post?.let { footing(it, page, u).body } ?: edgeBody(page.center.y, u)
        windows.put(him, body, isTouchable = !isOutOfTheWay && (!isLeaving || !visit.isAtPost))
        if (post == null) return putWordNowhere()
        val label = (visit.answer as? Answer.Judged)?.verdict?.label ?: return
        val written = windows.context.getString(label.word)
        windows.put(word, wordArea(written, post, page, u), isTouchable = !isOutOfTheWay && !isLeaving)
        word.contentDescription = written
    }

    /**
     * The window over the word is there before there is a word, or it would lie over what he says when that is up
     * already, and take the taps meant for it. He writes nothing when his windows are not trusted.
     */
    private fun putWordNowhere() {
        if (windows.isTrusted) windows.put(word, Rect(0f, 0f, 1f, 1f), isTouchable = false)
    }

    /** A tap starts with a touch outside the bubble, and when that has closed it already the tap was not for opening it. */
    private fun tapped() {
        if (SystemClock.uptimeMillis() - closedByTouchAt > A_TAP_LASTS) happens(Visit::tapped)
    }

    private fun touchedElsewhere() {
        val before = visit.value
        happens(Visit::touchedElsewhere)
        if (visit.value != before) closedByTouchAt = SystemClock.uptimeMillis()
    }

    private fun happens(what: Visit.(at: Float) -> Visit) = visit.update { it?.what(it.now) }

    private val Visit.now: Float get() = (SystemClock.uptimeMillis() - startedAt).toFloat()

    private suspend fun Visit.awaits(moment: Float) = delay((moment - now).toLong())

    /** What he says at this point of the [visit], and from then on for as long as it is not closed. */
    private inner class Bubble(visit: Visit, takesFocus: Boolean) {
        val isAtPost = visit.isAtPost
        private var isOpen by mutableStateOf(true)
        private val at = speechPlace(visit, page, u)
        private val view: OverlayView = OverlayView(windows.context, onBack = { happens(Visit::tapped) }, onTouchedElsewhere = ::touchedElsewhere) {
            val now by this@VisitOnScreen.visit.collectAsState()
            now?.let { Speech(it, isOpen, at.mouth, page, this@VisitOnScreen, onClosed = ::remove) }
        }

        init {
            windows.putFrom(view.also(own), at.left, at.bottom, takesFocus)
        }

        fun close() {
            isOpen = false
            if (bubble === this) bubble = null
        }

        private fun remove() = windows.remove(view)
    }

    private companion object {
        const val A_TAP_LASTS = 400L
        const val GETS_OUT_OF_THE_WAY_IN = 60L
    }
}

/** As much of something as big as the [page] as there is in this [area] of it. */
private fun Modifier.showing(area: Rect, page: Rect): Modifier = layout { measurable, _ ->
    val whole = measurable.measure(Constraints.fixed(page.right.roundToInt(), page.bottom.roundToInt()))
    layout(area.width.roundToInt(), area.height.roundToInt()) { whole.place(-area.left.roundToInt(), -area.top.roundToInt()) }
}
