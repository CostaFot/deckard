package com.costafotiadis.deckard.accessibility

import com.costafotiadis.deckard.slop.wordCount
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlin.math.abs
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

/** What came of looking for the transcript of a video. */
sealed interface VideoScript {

    /** What is said in the video, from start to end if it [isWhole]. */
    data class Found(val text: String, val isWhole: Boolean) : VideoScript

    /** This video has none. */
    data object Missing : VideoScript

    /** There may well be one, but it did not come up. */
    data object OutOfReach : VideoScript
}

/** YouTube in front, to be looked at and used. Nodes are given by their number in what was looked at last. */
internal interface VideoApp {

    /** What is under the video now, or null when that is nothing known, as on the way from one to the next. */
    suspend fun look(): VideoScreen?

    fun press(node: Int)

    /** Sends a list most of a screen on, or back, and does not wait for it to get there. */
    fun scroll(list: Int, down: Boolean)

    /** Moves a list on the way a finger does, by about this much [of what there is of it on the screen][part], or back when that is negative. */
    suspend fun drag(list: Int, part: Float)
}

/**
 * Gets at what is said in a video the way a person does: over its description to the transcript, and through that from
 * end to end, since it only has the lines that are on the screen. [goBack] leaves the app the way it was [at first][first].
 */
internal class ScriptReader(
    private val app: VideoApp,
    private val first: VideoScreen,
    private val time: TimeSource.WithComparableMarks = TimeSource.Monotonic,
) {
    private var lines = emptyList<TextPiece>()
    private var isStartSeen = false
    private var isEndSeen = false
    private var hasNone = false
    private var isGap = false
    private var stepsUp = 0
    private var screensDown = 0

    /**
     * What is said, all of it or a bit more than [enough] words. Of a long video that is what comes before the lines it is
     * at now, and only when there is still room for more what comes after them.
     */
    suspend fun read(enough: Int): VideoScript {
        val opened = open(first) ?: return if (hasNone) VideoScript.Missing else VideoScript.OutOfReach
        val until = time.markNow() + READS_FOR
        val isTime = { !hasEnough(enough) && until.hasNotPassedNow() }
        add(opened)
        var now = opened
        while (!isStartSeen && isTime()) now = next(now, down = false) ?: break
        if (!isEndSeen && isTime()) now = backToVideo() ?: return found()
        while (!isEndSeen && isTime()) now = next(now, down = true) ?: break
        return found()
    }

    private fun found() = VideoScript.Found(lines.script(), isWhole = isStartSeen && isEndSeen)

    /** Closes what was opened, and nothing that was open before. */
    suspend fun goBack() {
        repeat(MAX_BACKS) {
            val now = waitFor(ANSWERS_WITHIN) { it != null } as? VideoScreen.Panel ?: return
            if (now::class == first::class) return putBack(now)
            val back = (now as? VideoScreen.Transcript)?.back.takeIf { first is VideoScreen.Description }
            app.press(back ?: now.close ?: return)
            waitFor(ANSWERS_WITHIN) { it != null && it::class != now::class }
        }
    }

    /** Has the list in this [panel], which was open before, where it was. A transcript that was with the video is with it again. */
    private suspend fun putBack(panel: VideoScreen.Panel) {
        var now: VideoScreen? = panel
        repeat(abs(screensDown)) {
            app.scroll((now as? VideoScreen.Description ?: return).list, down = screensDown < 0)
            delay(COMES_TO_REST_IN)
            now = app.look()
        }
        if (panel is VideoScreen.Transcript && (first as? VideoScreen.Transcript)?.follow == null) panel.follow?.let(app::press)
    }

    /** Opens the transcript from this [screen], or says null when it did not come up. */
    private suspend fun open(screen: VideoScreen?): VideoScreen.Transcript? {
        val until = time.markNow() + OPENS_WITHIN
        var now = screen
        while (until.hasNotPassedNow()) {
            now = when (now) {
                is VideoScreen.Transcript -> return now
                is VideoScreen.Page -> press(now, now.title)
                is VideoScreen.Description -> press(now, buttonIn(now) ?: return null)
                else -> waitFor(ANSWERS_WITHIN) { it != null && it !is VideoScreen.OtherPanel }
            }
        }
        return null
    }

    /**
     * The button to the transcript, somewhere in this [description], or null when it [has none][hasNone]. It is near the end,
     * but it can come later than the rest, so nobody says that there is none before all of it was gone over twice.
     */
    private suspend fun buttonIn(description: VideoScreen.Description): Int? {
        var now = description
        var down = true
        repeat(MAX_SCREENS) {
            now.button?.let { return it }
            hasNone = !down && !now.goesOnAbove
            if (hasNone) return null
            if (now.goesOnBelow || !down) {
                app.scroll(now.list, down)
                screensDown += if (down) 1 else -1
                delay(COMES_TO_REST_IN)
            } else {
                down = false
                delay(LOADS_IN)
            }
            now = app.look() as? VideoScreen.Description ?: return null
        }
        return null
    }

    /** Presses a [node] on this [screen], and waits for that to make a difference. */
    private suspend fun press(screen: VideoScreen, node: Int): VideoScreen? {
        app.press(node)
        return waitFor(ANSWERS_WITHIN) { it != null && it::class != screen::class && it !is VideoScreen.OtherPanel }
    }

    /**
     * Leaves out what was read on the way to the start, when that is a lot, by going to where the video is again. The panel can
     * have gone at the start, since some versions of YouTube take scrolling further back than that for closing it.
     */
    private suspend fun backToVideo(): VideoScreen.Transcript? {
        val now = app.look()
        val there = when {
            now !is VideoScreen.Transcript -> open(now)
            stepsUp < STEPS_WORTH_IT || now.follow == null -> return now
            else -> {
                app.press(now.follow)
                atRest()
            }
        }
        return there?.let { closeGap(it.also(::add), down = true) }
    }

    /** Goes on to the next lines, or back to the ones before, or says null when there is no getting to them. */
    private suspend fun next(from: VideoScreen.Transcript, down: Boolean): VideoScreen.Transcript? {
        val held = if (!down && !from.isInFirstMinute && ++stepsUp in STEPS_TO_HOLD_AT) hold(from) else from
        return step(held, down)?.let { closeGap(it, down) }
    }

    /** Goes back for what was missed on the way to this [screen]. Says null when that did not work out. */
    private suspend fun closeGap(screen: VideoScreen.Transcript, down: Boolean): VideoScreen.Transcript? {
        var now = screen
        repeat(MAX_BACKS) { if (isGap) now = step(now, !down) ?: return null }
        return now.takeUnless { isGap }
    }

    /**
     * Has the list stay where it is put, which takes a finger: else it goes back to the video as soon as the next line is said.
     * It lets go of it again when the line that is being said comes by, so that one has to be out of sight for this.
     */
    private suspend fun hold(screen: VideoScreen.Transcript): VideoScreen.Transcript {
        if (screen.follow != null) return screen
        app.drag(screen.list, A_BIT)
        return waitFor(HOLDS_WITHIN) { it is VideoScreen.Transcript && it.follow != null } as? VideoScreen.Transcript ?: screen
    }

    /**
     * Moves up to a screen on or back, and says what is there when that is nearly done. Null when it did not get anywhere.
     * The lines are read all the way, since those at the end need not have one in common with those at the start.
     *
     * A list that is not [held][hold] is taken on by a finger, and so is one that is nearly back at its start, in small
     * steps: whatever goes further than that pulls the whole panel down. When that brings nothing new either, this is the
     * start, which the list itself does not say as long as it can still get to what is above the lines.
     */
    private suspend fun step(from: VideoScreen.Transcript, down: Boolean): VideoScreen.Transcript? {
        val known = lines.size
        val isByFinger = if (down) from.follow == null else from.isInFirstMinute
        if (isByFinger) app.drag(from.list, if (down) MOST else -SOME) else app.scroll(from.list, down)
        var last = from
        var looksAtRest = 0
        val there = waitFor(ANSWERS_WITHIN) {
            val now = it as? VideoScreen.Transcript ?: return@waitFor false
            looksAtRest = if (now.isLike(last)) looksAtRest + 1 else 0
            add(now)
            last = now
            if (now.isLike(from)) isByFinger && looksAtRest > 1 else looksAtRest > 0 || now.lines.count { line -> from.lines.any { line.text == it.text } } <= 1
        } as? VideoScreen.Transcript ?: return null
        if (there.isLike(from) && lines.size == known) {
            if (down || !isByFinger) return null
            isStartSeen = true
        }
        return there
    }

    /** Adds the lines on this screen, unless there can be more between them and the ones that are known, which is a [gap][isGap]. */
    private fun add(screen: VideoScreen.Transcript) {
        val joined = if (lines.isEmpty()) screen.lines else lines.joinedWith(screen.lines)
        isGap = joined == null
        lines = joined ?: return
        if (!screen.goesOnAbove) isStartSeen = true
        if (!screen.goesOnBelow) isEndSeen = true
    }

    /** The transcript once it has stopped moving, or null when it has gone. */
    private suspend fun atRest(): VideoScreen.Transcript? {
        delay(COMES_TO_REST_IN)
        var last: VideoScreen.Transcript? = null
        return waitFor(ANSWERS_WITHIN) { now ->
            val isAtRest = now !is VideoScreen.Transcript || last?.let { now.isLike(it) } == true
            last = now as? VideoScreen.Transcript
            now != null && isAtRest
        } as? VideoScreen.Transcript
    }

    /** Looks until the screen [isRight] or it takes too long, and says what is there then. */
    private suspend fun waitFor(within: Duration, isRight: (VideoScreen?) -> Boolean): VideoScreen? {
        val until = time.markNow() + within
        while (true) {
            currentCoroutineContext().ensureActive()
            val now = app.look()
            if (isRight(now) || until.hasPassedNow()) return now
            delay(BETWEEN_LOOKS)
        }
    }

    private fun hasEnough(enough: Int): Boolean = lines.sumOf { wordCount(it.text) - WORDS_FOR_WHEN } > enough

    private fun VideoScreen.Transcript.isLike(other: VideoScreen.Transcript) =
        lines.first().let { line -> other.lines.first().let { it.text == line.text && it.top == line.top && it.bottom == line.bottom } }

    private companion object {
        const val MAX_BACKS = 3
        const val MAX_SCREENS = 24
        const val STEPS_WORTH_IT = 5
        val STEPS_TO_HOLD_AT = 3..7
        const val A_BIT = 0.15f
        const val SOME = 0.4f
        const val MOST = 0.6f

        /** "12 minutes, 31 seconds". Not much is lost when it is an hour more than that. */
        const val WORDS_FOR_WHEN = 4
        val OPENS_WITHIN = 12.seconds
        val READS_FOR = 25.seconds
        val ANSWERS_WITHIN = 2_500.milliseconds
        val HOLDS_WITHIN = 500.milliseconds
        val COMES_TO_REST_IN = 250.milliseconds
        val LOADS_IN = 600.milliseconds
        val BETWEEN_LOOKS = 20.milliseconds
    }
}
