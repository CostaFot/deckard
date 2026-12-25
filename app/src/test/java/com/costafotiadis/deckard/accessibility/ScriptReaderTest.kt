package com.costafotiadis.deckard.accessibility

import com.costafotiadis.deckard.slop.wordCount
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.testTimeSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.random.Random
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

/** Goes through made-up videos that behave the way YouTube was seen to on a phone. */
@OptIn(ExperimentalCoroutinesApi::class)
class ScriptReaderTest {

    @Test
    fun `reads all that is said and closes what it opened, wherever the video is`() = runTest {
        for (at in 0..<LINES step 7) {
            val video = FakeVideo(testTimeSource, at)

            assertEquals("at line $at", VideoScript.Found(video.script, isWhole = true), video.readAndGoBack())
            assertEquals("at line $at", Shown.Page, video.shown)
        }
    }

    @Test
    fun `leaves open what was open, and has it where it was`() = runTest {
        val description = FakeVideo(testTimeSource, at = 20, Shown.Description)
        assertEquals(VideoScript.Found(description.script, isWhole = true), description.readAndGoBack())
        assertEquals(Shown.Description, description.shown)
        assertEquals(0, description.screen)

        val transcript = FakeVideo(testTimeSource, at = 20, Shown.Transcript)
        assertEquals(VideoScript.Found(transcript.script, isWhole = true), transcript.readAndGoBack())
        assertEquals(Shown.Transcript, transcript.shown)
        assertTrue(transcript.isWithTheVideo)
    }

    @Test
    fun `finds the start of a transcript that does not say that it is there`() = runTest {
        for (at in listOf(0, 1, 5, 30)) {
            val video = FakeVideo(testTimeSource, at, hidesItsStart = true)

            assertEquals("at line $at", VideoScript.Found(video.script, isWhole = true), video.readAndGoBack())
        }
    }

    @Test
    fun `reads on when the transcript closes at its start`() = runTest {
        for (at in listOf(0, 5, 30, 90)) {
            val video = FakeVideo(testTimeSource, at, closesAtStart = true)

            assertEquals("at line $at", VideoScript.Found(video.script, isWhole = true), video.readAndGoBack())
            assertEquals("at line $at", Shown.Page, video.shown)
        }
    }

    @Test
    fun `reads no more of a long video than will be judged`() = runTest {
        for (at in listOf(0, 40, 90)) {
            val video = FakeVideo(testTimeSource, at)

            val found = video.readAndGoBack(enough = 300) as VideoScript.Found

            assertTrue("$found", !found.isWhole && found.text in video.script && wordCount(found.text) in 300..400)
            assertEquals(Shown.Page, video.shown)
        }
    }

    @Test
    fun `waits for a button that comes later than the rest, before it says that there is none`() = runTest {
        val late = FakeVideo(testTimeSource, at = 0, buttonAfter = 1_800.milliseconds)
        assertEquals(VideoScript.Found(late.script, isWhole = true), late.readAndGoBack())

        val none = FakeVideo(testTimeSource, at = 0, buttonAfter = Duration.INFINITE)
        assertEquals(VideoScript.Missing, none.readAndGoBack())
        assertEquals(Shown.Page, none.shown)
    }

    @Test
    fun `does not say that there is none when nothing opens`() = runTest {
        assertEquals(VideoScript.OutOfReach, FakeVideo(testTimeSource, at = 0, isStuck = true).readAndGoBack())
    }

    private suspend fun FakeVideo.readAndGoBack(enough: Int = Int.MAX_VALUE): VideoScript {
        val reader = ScriptReader(this, look()!!, time)
        return reader.read(enough).also { reader.goBack() }
    }
}

private const val LINES = 120
private const val TOP = 903
private const val HEIGHT_OF_LIST = 1_497
private const val SEARCH = 173
private const val GAP = 48
private const val SCREENS = 5

private const val TITLE = 1
private const val BUTTON = 2
private const val CLOSE = 3
private const val BACK = 4
private const val FOLLOW = 5
private const val LIST = 6

private enum class Shown { Page, Description, Transcript }

/**
 * A video that is at line [at] and goes on playing. Its transcript goes to the line that is being said with every new one, unless a
 * finger has moved it to where that is out of sight, and that is forgotten when the line comes by. A step of a screen takes 250 ms.
 * That this is the end it only says a moment after it got there. The description has the button to the transcript near its end,
 * some time [after][buttonAfter] it was opened. The transcript may
 * [hide where it starts][hidesItsStart], by not staying where the field above it can be seen, or
 * [close][closesAtStart] when it is sent past that.
 */
private class FakeVideo(
    val time: TimeSource.WithComparableMarks,
    private val at: Int,
    first: Shown = Shown.Page,
    private val buttonAfter: Duration = Duration.ZERO,
    private val hidesItsStart: Boolean = false,
    private val closesAtStart: Boolean = false,
    private val isStuck: Boolean = false,
) : VideoApp {

    private val said = List(LINES) { "Here is line $it of what somebody has to say about this" }
    private val heights = List(LINES) { listOf(78, 156, 234, 312, 390)[Random(it).nextInt(5)] }
    private val tops = heights.runningFold(SEARCH) { top, height -> top + height + GAP }
    private val end = tops.last() - HEIGHT_OF_LIST
    private val start = if (hidesItsStart) SEARCH else 0

    private val started = time.markNow()
    private var changed = time.markNow() - 1.seconds
    private var opened = started
    private var from = 0
    private var to = 0
    private var sent = started
    private var isHeld = false
    private var lineBefore = -1

    val script = said.joinToString(" ")

    var shown = first
        private set

    /** How many screens down the description is. */
    var screen = 0
        private set

    val isWithTheVideo get() = !isHeld

    init {
        follow()
    }

    override suspend fun look(): VideoScreen? {
        delay(60)
        keepUp()
        return when {
            changed.elapsedNow() < 200.milliseconds -> null
            changed.elapsedNow() < 300.milliseconds && shown == Shown.Transcript -> VideoScreen.OtherPanel(CLOSE)
            else -> when (shown) {
                Shown.Page -> VideoScreen.Page(TITLE)
                Shown.Description -> VideoScreen.Description(LIST, screen > 0, screen < SCREENS - 1, BUTTON.takeIf { screen == SCREENS - 2 && opened.elapsedNow() >= buttonAfter }, CLOSE)
                Shown.Transcript -> transcript()
            }
        }
    }

    override fun press(node: Int) {
        when (node) {
            TITLE -> if (!isStuck) show(Shown.Description)
            BUTTON -> show(Shown.Transcript)
            BACK -> show(Shown.Description)
            CLOSE -> show(Shown.Page)
            FOLLOW -> follow()
        }
    }

    override fun scroll(list: Int, down: Boolean) {
        if (shown == Shown.Description) {
            screen = (screen + if (down) 1 else -1).coerceIn(0, SCREENS - 1)
        } else {
            val position = position()
            if (closesAtStart && !down && position < HEIGHT_OF_LIST) show(Shown.Page) else move(position, position + if (down) HEIGHT_OF_LIST else -HEIGHT_OF_LIST)
        }
    }

    override suspend fun drag(list: Int, part: Float) {
        delay((abs(part) * 420).toLong())
        val there = (position() + part * HEIGHT_OF_LIST).roundToInt().coerceIn(start, end)
        move(there, there)
        isHeld = !isInSight(current())
    }

    private fun show(what: Shown) {
        if (what == Shown.Description && shown == Shown.Page) opened = time.markNow()
        if (what == Shown.Page) screen = 0
        if (what == Shown.Transcript) follow()
        shown = what
        changed = time.markNow()
    }

    private fun follow() {
        val there = (tops[current()] - GAP - 150).coerceIn(start, end)
        move(there, there)
        isHeld = false
        lineBefore = current()
    }

    private fun keepUp() {
        if (isInSight(current())) isHeld = false
        if (!isHeld && current() != lineBefore) follow()
    }

    private fun move(here: Int, there: Int) {
        from = here
        to = there.coerceIn(start, end)
        sent = time.markNow()
    }

    private fun position(): Int = from + ((to - from) * (sent.elapsedNow() / 250.milliseconds).coerceAtMost(1.0)).roundToInt()

    private fun current(): Int = (at + (started.elapsedNow() / 7.seconds).toInt()).coerceAtMost(LINES - 1)

    private fun isInSight(line: Int): Boolean = tops[line] + heights[line] > position() && tops[line] < position() + HEIGHT_OF_LIST

    private fun transcript(): VideoScreen.Transcript {
        val position = position()
        val lines = said.indices.filter(::isInSight).map { line ->
            val top = TOP + tops[line] - position
            TextPiece("${timeOf(line)} ${said[line]}", top.coerceAtLeast(TOP), (top + heights[line]).coerceAtMost(TOP + HEIGHT_OF_LIST), listOf(line))
        }
        return VideoScreen.Transcript(LIST, lines, goesOnAbove = position > 0, goesOnBelow = position < end || sent.elapsedNow() < 300.milliseconds, FOLLOW.takeIf { isHeld }, BACK, CLOSE)
    }

    private fun timeOf(line: Int): String {
        val seconds = 4 + 7 * line
        return if (seconds < 60) "$seconds seconds" else "${seconds / 60} minutes, ${seconds % 60} seconds"
    }
}
