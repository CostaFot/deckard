package com.costafotiadis.deckard.accessibility

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.testTimeSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.exp
import kotlin.random.Random
import kotlin.time.TimeSource

/** Scrolls through made-up lists that behave the way Reddit's was seen to on a phone. */
@OptIn(ExperimentalCoroutinesApi::class)
class LongPostTest {

    private val story = post(List(40) { Line("Paragraph $it of a story that goes on for a good while" + MORE, Random(it).nextInt(50, 700)) })
    private val comments = List(8) { comment("someone$it", Line("What $it has to say about that.", 90)) }

    @Test
    fun `reads all of a story and puts it back, wherever it was`() = runTest {
        for (start in 0..story.height - SCREEN step 97) {
            val list = FakeList(listOf(story) + comments, start, testTimeSource)

            assertEquals("from $start", story.texts, list.readAndGoBack(this))
            assertTrue("back at ${list.position}, was at $start", abs(list.position - start) <= 2)
            assertFalse("pulled at from $start", list.isPulled)
        }
    }

    @Test
    fun `is not misled by lines that are there more than once`() = runTest {
        val links = Line("First | Previous | Next", 50)
        val chapter = List(30) { listOf(Line("Paragraph $it" + MORE, Random(it).nextInt(50, 400)), Line("=====", 47), Line(if (it % 2 == 0) "Emma" else "Thalmin", 47)) }
        val post = post(listOf(links) + chapter.flatten() + links)
        for (start in 0..post.height - SCREEN step 97) {
            val list = FakeList(listOf(post) + comments, start, testTimeSource)

            assertEquals("from $start", post.texts, list.readAndGoBack(this))
            assertTrue("back at ${list.position}, was at $start", abs(list.position - start) <= 2)
        }
    }

    @Test
    fun `reads a long comment and none of the ones around it`() = runTest {
        val long = comment("historian", *Array(14) { Line("Point $it of a thorough answer" + MORE, 300 + 40 * it) })
        val entries = listOf(post(listOf(Line("A question.", 100)))) + comments.take(5) + long + comments.drop(5)
        val top = entries.takeWhile { it !== long }.sumOf { it.height }
        for (start in listOf(top - 900, top - 30, top + 40, top + 2_000, top + long.height - 1_500)) {
            val list = FakeList(entries, start, testTimeSource)

            assertEquals("from $start", long.texts, list.readAndGoBack(this, middle = if (start < top) SCREEN else SCREEN / 2))
            assertTrue("back at ${list.position}, was at $start", abs(list.position - start) <= 2)
        }
    }

    @Test
    fun `reads the comment under a long story, with the end of that at the top of the screen`() = runTest {
        val comment = comment("author", *Array(12) { Line("Thanks for reading, and $it more things to say" + MORE, 60 + 60 * (it % 3)) })
        for (start in story.height - 900..story.height + comment.height - 1_300 step 61) {
            val list = FakeList(listOf(story, comment) + comments, start, testTimeSource)

            assertEquals("from $start", comment.texts, list.readAndGoBack(this))
            assertTrue("back at ${list.position}, was at $start", abs(list.position - start) <= 2)
        }
    }

    @Test
    fun `reads a post with a paragraph longer than the screen`() = runTest {
        val post = post(listOf(Line("One wall of text" + MORE, 7_000), Line("And a line to end with.", 60)))
        for (start in listOf(0, 120, 1_500, 3_000, post.height - SCREEN)) {
            val list = FakeList(listOf(post) + comments, start, testTimeSource)

            assertEquals("from $start", post.texts, list.readAndGoBack(this))
            assertTrue("back at ${list.position}, was at $start", abs(list.position - start) <= 2)
            assertFalse("pulled at from $start", list.isPulled)
        }
    }

    @Test
    fun `reads a post with pictures in between`() = runTest {
        val lines = List(12) { listOf(Line("Step $it of a guide" + MORE, 60 + 90 * (it % 3)), Line("", 300 + 80 * it)) }
        val post = post(lines.flatten())
        for (start in 0..post.height - SCREEN step 97) {
            val list = FakeList(listOf(post) + comments, start, testTimeSource)

            assertEquals("from $start", post.texts, list.readAndGoBack(this))
            assertTrue("back at ${list.position}, was at $start", abs(list.position - start) <= 2)
        }
    }

    @Test
    fun `says nothing when some of it could be missing`() = runTest {
        val lines = List(60) { listOf(Line("Paragraph $it" + MORE, 400), Line("=====", 47)) }
        for (post in listOf(story, post(lines.flatten()))) {
            val list = FakeList(listOf(post) + comments, start = 3_000, testTimeSource, jumpsBy = 5_000)

            assertNull(list.readAndGoBack(this))
        }
    }

    @Test
    fun `what was seen later goes before or after what is known`() {
        val known = pieces("=====", "The second one", "The third one", "=====")

        assertJoined(listOf("The first one", "=====", "The second one", "The third one", "====="), known, "The first one", "=====", "The second one")
        assertJoined(listOf("=====", "The second one", "The third one", "=====", "The fourth one"), known, "The third one", "=====", "The fourth one")
        assertJoined(listOf("=====", "The second one", "The third one", "====="), known, "The second one", "The third one")
        assertJoined(listOf("before", "=====", "The second one", "The third one", "=====", "after"), known, "before", "=====", "The second one", "The third one", "=====", "after")
    }

    @Test
    fun `only a line that is there once says where that is`() {
        val known = pieces("The first one", "=====", "The second one", "=====")

        assertJoined(null, known, "=====", "The third one")
        assertJoined(null, known, "The first one", "The second one", "=====", "The third one")
        assertJoined(null, known, "The fourth one", "The fifth one")
        assertJoined(null, known)

        val spoken = pieces("What he had to say", "Prime Minister", "What she had to say")
        assertJoined(listOf("Prime Minister", "What he had to say", "Prime Minister", "What she had to say"), spoken, "Prime Minister", "What he had to say")
    }

    private fun assertJoined(expected: List<String>?, known: List<TextPiece>, vararg seen: String) =
        assertEquals(expected, known.joinedWith(pieces(*seen))?.map { it.text })

    private suspend fun FakeList.readAndGoBack(scope: TestScope, middle: Int = SCREEN / 2): List<String>? {
        val first = read()
        val post = LongPost(this, first, redditEntry(first.pieces, TOP + middle)!!, scope.testTimeSource)
        return post.read()?.map { it.text }.also { post.goBack() }
    }

    private fun pieces(vararg texts: String) = texts.map { TextPiece(it, 0, 50, nodes = emptyList()) }
}

private const val TOP = 280
private val MORE = " and on".repeat(30)
private const val SCREEN = 2_120
private const val BAR = 2_232

/** A paragraph or a label, or a picture when there is no [text]. */
private class Line(val text: String, val height: Int)

private class Entry(val lines: List<Line>) {
    val height = lines.sumOf { it.height + GAP } + GAP
    val texts = lines.map { it.text }.filter { it.isNotEmpty() }

    private companion object {
        const val GAP = 40
    }

    /** How far down the entry each of its lines is. */
    val places = lines.runningFold(GAP) { y, line -> y + line.height + GAP }
}

private fun post(lines: List<Line>) =
    Entry(listOf(Line("Posted by u/someone, 3 hours ago", 90)) + lines + Line("96 votes, 17 comments", 100))

private fun comment(name: String, vararg lines: Line) =
    Entry(listOf(Line("Level 1 comment by $name, 3 hours ago", 90)) + lines + Line("5 votes", 60))

/**
 * A list with [entries], [start] pixels down, and a bar over the end of it. It only says what it draws, one piece
 * after the other, so that a piece can be gone or somewhere else by the time it is asked for, and the label at
 * the end of an entry can have come out from under the bar when the line before that was still there. A step of
 * most of a screen takes 300 ms, and ten times a second it says where it is: 500 for every entry above the
 * screen, and how much of the first one on it is. [jumpsBy] is how far a step goes when it goes wrong.
 */
private class FakeList(
    private val entries: List<Entry>,
    start: Int,
    private val time: TimeSource.WithComparableMarks,
    private val jumpsBy: Int? = null,
) : MovableList {

    private val started = time.markNow()
    private val end = entries.sumOf { it.height } - SCREEN
    private var from = start
    private var to = start
    private var sent = 0L
    private var hasMoved = false

    /** Whether it was sent past its top, which is how Reddit is asked for something new. */
    var isPulled = false
        private set

    val position get() = positionAt(now())

    override val offset: Int?
        get() = if (hasMoved) saidAt(positionAt(now() / 100 * 100)) else null

    override suspend fun read(): ListView {
        delay(5)
        val from = position
        val rows = rowsAt(from)
        val pieces = rows.flatMap { (entry, _, row) ->
            val drawn = entry.lines.indices.filter { isDrawn(entry, it) || it == entry.lines.lastIndex }
            drawn.filter { entry.lines[it].text.isNotEmpty() }.mapNotNull { line ->
                delay(4)
                val top = topOf(entry, line)
                val bottom = top + entry.lines[line].height
                TextPiece(entry.lines[line].text, top.coerceAtLeast(TOP), bottom.coerceAtMost(TOP + SCREEN), emptyList(), row = row).takeIf { isDrawn(entry, line) }
            }
        }
        return ListView(pieces, TOP, BAR, drifted = position - from)
    }

    private fun rowsAt(at: Int): List<Triple<Entry, Int, ListRow>> {
        val tops = entries.runningFold(TOP - at) { top, entry -> top + entry.height }
        return entries.zip(tops) { entry, top ->
            val bottom = top + entry.height
            val row = ListRow(top.coerceAtLeast(TOP), bottom.coerceAtMost(TOP + SCREEN), list = 1, goesOnAbove = at > 0 && top <= TOP, goesOnBelow = at < end && bottom >= TOP + SCREEN)
            Triple(entry, top, row)
        }
    }

    private fun topOf(entry: Entry, line: Int): Int = rowsAt(position).first { it.first === entry }.second + entry.places[line]

    private fun isDrawn(entry: Entry, line: Int): Boolean = topOf(entry, line).let { it < BAR && it + entry.lines[line].height > TOP }

    override fun scroll(down: Boolean): Boolean {
        val at = position
        val step = jumpsBy ?: 1_784
        if (!down && at - step < 0) isPulled = true
        if (down && at == end) return false
        moveTo(if (down) at + step else at - step)
        return true
    }

    override suspend fun drag(by: Int) {
        check(position == to) { "dragged while it moves" }
        if (position + by < 0) isPulled = true
        delay(240)
        moveTo(position + by)
        from = to
    }

    private fun moveTo(place: Int) {
        from = position
        to = place.coerceIn(0, end)
        sent = now()
        hasMoved = true
    }

    private fun now() = started.elapsedNow().inWholeMilliseconds

    private fun positionAt(at: Long): Int {
        val passed = 0.0387 * (at - sent).coerceAtLeast(0)
        return if (at - sent > 300) to else to - ((to - from) * (1 + passed) * exp(-passed)).toInt()
    }

    private fun saidAt(position: Int): Int {
        var above = position
        entries.forEachIndexed { i, entry -> if (above < entry.height) return i * 500 + above else above -= entry.height }
        return entries.size * 500
    }
}
