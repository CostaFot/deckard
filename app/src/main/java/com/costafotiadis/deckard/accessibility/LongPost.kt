package com.costafotiadis.deckard.accessibility

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlin.math.abs
import kotlin.math.sign
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource

/** A list in the app in front that can be read and moved. */
internal interface MovableList {

    /** What there is of it on the screen now, or null when it is gone. */
    suspend fun read(): ListView?

    /** Sends it most of a screen on, or back, and does not wait for it to get there. False when there is no more that way. */
    fun scroll(down: Boolean): Boolean

    /** Drags it so many pixels on, or back when that is less than none. */
    suspend fun drag(by: Int)

    /**
     * How many pixels of it are above the screen, going by the entry at the top of that: every one before it
     * counts for the same, however long it is. The list only says so once it has moved, and a little late.
     */
    val offset: Int?
}

/**
 * What is on the screen of a list at one moment, between the [top] and the [bottom] it is cut off at. That can be
 * at the edge of something that lies over the list, such as a bar to write a comment in, and what is further down
 * is left out: there can be more between it and the rest that cannot be seen. The list [drifted] so many pixels on
 * while it was being read.
 */
internal class ListView(all: List<TextPiece>, val top: Int, val bottom: Int, val drifted: Int = 0) {

    val pieces: List<TextPiece> = all.filter { it.top < bottom }
    val height: Int get() = bottom - top

    /**
     * Whether nothing can be missing between this [piece] and the rest of what is here. At the edges of a list
     * that moves, a line can come into sight after its turn to be read, and the one after it before that.
     */
    fun isSure(piece: TextPiece): Boolean = abs(drifted).let { piece.bottom > top + it && piece.top < bottom - it }

    /** Where each piece starts and ends that is not cut off there, unless it is there twice. */
    private val edges: Map<Pair<String, Boolean>, Int> by lazy {
        val inSight = top + 1..<bottom
        val starts = pieces.filter { it.top in inSight }.map { it.text to true to it.top }
        val ends = pieces.filter { it.bottom in inSight }.map { it.text to false to it.bottom }
        (starts + ends).groupBy({ it.first }, { it.second }).filterValues { it.size == 1 }.mapValues { it.value.single() }
    }

    /** How many pixels the list has moved on since [before], or null when there is nothing in both to tell it by. */
    fun movedSince(before: ListView): Int? = movesSince(before).map { it.second }.sorted().let { it.getOrNull(it.size / 2) }

    /**
     * The same as [movedSince], but only when plenty of the text on the screen in both says so. A line can be in
     * a story twice, and then it says nothing about how far the list has moved.
     */
    fun surelyMovedSince(before: ListView): Int? {
        val moves = movesSince(before)
        val texts = moves.map { it.second }.distinct().associateWith { by -> moves.filter { abs(it.second - by) <= 1 }.map { it.first }.distinct() }
        return texts.mapValues { (_, texts) -> texts.sumOf { it.length } }.filterValues { it >= PLENTY }.maxByOrNull { it.value }?.key
    }

    /** What the text in both says about how far the list has moved on, by the piece that says so. */
    private fun movesSince(before: ListView): List<Pair<String, Int>> = edges.mapNotNull { (edge, y) -> before.edges[edge]?.let { edge.first to it - y } }

    /** Whether most of what was on the screen [before] is on it now, and not just a line that is there twice. */
    fun isMostly(before: ListView): Boolean = before.edges.keys.count { it in edges } * 2 > before.edges.size

    private companion object {
        const val PLENTY = 100
    }
}

/**
 * All of a post that goes on past the edges of the screen, in an app that says no more than it draws. Its list
 * is scrolled to where the post starts and then to where it ends, and [goBack] puts it back where it was.
 *
 * A list takes a third of a second to come to rest when a screen reader sends it a screen on, but half of that
 * to get nearly there. What is on the screen can be read then, and the list sent on before it rests.
 */
internal class LongPost(
    private val list: MovableList,
    private val first: ListView,
    entry: List<TextPiece>,
    private val time: TimeSource.WithComparableMarks = TimeSource.Monotonic,
) {
    private var seen = entry
    private var now = first
    private var isStartSeen = entry.startsOnScreen
    private var isEndSeen = entry.endsAbove(first.bottom)
    private var isRead = false
    private var hasGap = false
    private var isLost = false

    /** About how many pixels the list is further on than it was at first. */
    private var moved = 0

    /** What the list would have said at first of how much of it is above the screen, if the post had been at the top of that. */
    private var home: Int? = 0.takeIf { first.isPostOnTop && !entry.first().row!!.goesOnAbove }

    /**
     * The pieces of it from its start to its end, or null when some could be missing. Unless this is the very top
     * of the list it is dragged first, since how far that goes is certain and tells where to go back to.
     */
    suspend fun read(): List<TextPiece>? {
        if (isStartSeen && isEndSeen) return seen
        if (home == null) {
            drag(if (isStartSeen) farthest else -NUDGE)
            settled()
            closeGap(down = isStartSeen)
        }
        while (!isStartSeen && !isLost && goUp()) closeGap(down = false)
        hurryBack()
        while (!isEndSeen && !isLost && step(down = true)) closeGap(down = true)
        return seen.takeIf { isStartSeen && isEndSeen && !isLost }
    }

    /**
     * Puts the list back where it was, to the pixel or very nearly, however far that is. If nobody knows how far,
     * it has only gone on since, and where it was comes by on the way up.
     */
    suspend fun goBack() {
        isRead = true
        hurryBack()
        repeat(MAX_MOVES) {
            settled()
            val off = now.movedSince(first)?.takeIf { now.isMostly(first) } ?: moved.takeIf { home != null }
            when {
                off == null -> if (!goUp()) return
                abs(off) <= CLOSE_ENOUGH -> return
                abs(off) <= farthest -> drag(-off)
                off < 0 -> step(down = true)
                else -> goUp()
            }
        }
    }

    /**
     * Sends it most of a long way back to where it was without reading it, going by what the list says of where
     * it is. That is a little behind, so the last of the way is left out.
     */
    private suspend fun hurryBack() {
        if (abs(moved) <= now.height * FAR) return
        settled()
        val down = moved < 0
        if (!now.isPostOnTop) step(down).also { settled() }
        val from = home ?: return
        while ((if (down) -moved else moved) > now.height * FAR && list.scroll(down)) {
            delay(BETWEEN_STEPS)
            moved = (list.offset ?: return) - from
        }
        now = calmView()
        settled()
    }

    /**
     * Moves up by most of a screen, or as far as there is. A list that is sent past its top takes that for
     * somebody pulling at it to refresh, so close to there it is dragged, just as far as it needs to go. That
     * starts early, since what a list says of where it is comes a step late and takes no notice of how long the
     * entries above are.
     */
    private suspend fun goUp(): Boolean {
        if ((list.offset ?: 0) <= now.height * FAR) settled()
        val above = list.offset ?: return false
        return if (above > now.height * ENOUGH_FOR_A_STEP) step(down = false) else above > 0 && drag(-above)
    }

    /** Moves most of a screen on or back, and reads what is there. False when it did not get anywhere. */
    private suspend fun step(down: Boolean): Boolean {
        val from = moved
        val said = list.offset
        if (!list.scroll(down)) return false
        val sent = time.markNow()
        delay(NEARLY_THERE)
        do look(otherwise = if (down) farthest else -farthest) while (moved == from && list.offset == said && sent.elapsedNow() < STUCK)
        return moved != from || list.offset != said
    }

    /**
     * Looks again when it was not certain that what came last follows on from what is known, as with nothing but
     * a picture in sight both times. With the list at rest, or some of the way back, there should be enough of
     * both on the screen. If not, the post is given up.
     */
    private suspend fun closeGap(down: Boolean) {
        if (hasGap) rest()
        if (!hasGap) return
        val known = seen.size
        repeat(2) { if (hasGap) drag(if (down) -now.height / 3 else now.height / 3) }
        isLost = hasGap || seen.size == known
    }

    private suspend fun drag(by: Int): Boolean {
        val from = moved
        rest()
        val far = by.coerceIn(-farthest, farthest)
        list.drag(far)
        look(otherwise = far)
        rest()
        return moved != from
    }

    /** Waits for the list to come to rest, for at [least] so long. */
    private suspend fun rest(least: Duration = AT_REST) {
        var stopped = time.markNow()
        while (stopped.elapsedNow() < least) {
            val before = moved to list.offset
            look(otherwise = 0)
            if (moved to list.offset != before) stopped = time.markNow()
        }
    }

    /**
     * Waits until the list is at rest and has said where that is. As long as it is the post that is at the top of
     * the screen, that is exact. The first time it has only been dragged.
     */
    private suspend fun settled() {
        rest(SAYS_WHERE)
        val surely = now.surelyMovedSince(first)
        val said = list.offset?.takeIf { now.isPostOnTop }
        if (home == null && said != null) home = said - (surely ?: moved)
        moved = home?.let { said?.minus(it) } ?: surely ?: moved
    }

    /**
     * Reads what is on the screen now and adds what is new of the post. The list has moved as far as [otherwise]
     * says when there is nothing to tell that by.
     */
    private suspend fun look(otherwise: Int) {
        val next = calmView()
        val by = next.movedSince(now)?.takeIf { it == 0 || otherwise == 0 || it.sign == otherwise.sign } ?: otherwise
        now = next
        moved += by
        if (!isRead) hasGap = next.post()?.let(::add) != true
    }

    /** What is on the screen, once the list has all but stopped. */
    private suspend fun calmView(): ListView {
        val start = time.markNow()
        while (true) {
            currentCoroutineContext().ensureActive()
            val view = list.read() ?: throw ListGoneException()
            if (abs(view.drifted) <= A_LITTLE || start.elapsedNow() > STUCK) return view
        }
    }

    /** Adds this [part] of the post, unless there can be more between it and what is known. */
    private fun add(part: List<TextPiece>): Boolean {
        val sure = part.filter(now::isSure)
        seen = seen.joinedWith(sure) ?: return false
        if (part.startsOnScreen && sure.first() === part.first()) isStartSeen = true
        if (part.endsAbove(now.bottom) && sure.last() === part.last()) isEndSeen = true
        return true
    }

    /** What is in here of the post, which is the entry with the most text that is known already. */
    private fun ListView.post(): List<TextPiece>? {
        val known = seen.mapTo(HashSet()) { it.text }
        fun List<TextPiece>.shared() = filter { it.text in known }.sumOf { it.text.length }
        return pieces.filter { it.row != null }.groupBy { it.row }.values.maxByOrNull { it.shared() }?.takeIf { it.shared() > 0 }
    }

    private val ListView.isPostOnTop: Boolean get() = post()?.first()?.row?.let { it.top <= top } == true

    /** How far it can be dragged in one go, with enough of what was on the screen still there to go by. */
    private val farthest: Int get() = (now.height * MOST_OF_IT).toInt()

    private companion object {
        const val NUDGE = 100
        const val CLOSE_ENOUGH = 2
        const val A_LITTLE = 60
        const val MAX_MOVES = 40
        const val MOST_OF_IT = 0.8
        const val FAR = 2.5
        const val ENOUGH_FOR_A_STEP = 1.5
        val NEARLY_THERE = 130.milliseconds
        val BETWEEN_STEPS = 60.milliseconds
        val STUCK = 400.milliseconds
        val AT_REST = 50.milliseconds
        val SAYS_WHERE = 120.milliseconds
    }
}

/** Thrown when the list being read is not there any more, because somebody has gone to another screen. */
internal class ListGoneException : Exception("The list is gone")

/**
 * These pieces of a post along with the ones [seen] later, which come in a row, or null when it is not certain
 * where those go. A line such as "=====" can be anywhere in a story, so it takes text that is only once in both
 * to say so, and then everything else that would be in both has to be the same. A name over what somebody says
 * can be the only one so far in each and still not be the same one, which is why the most text decides.
 */
internal fun List<TextPiece>.joinedWith(seen: List<TextPiece>): List<TextPiece>? {
    val known = placesOfTheOnlyOnes()
    val starts = seen.placesOfTheOnlyOnes().mapNotNull { (text, place) -> known[text]?.let { it - place to text.length } }
    val start = starts.groupBy({ it.first }, { it.second }).maxByOrNull { it.value.sum() }?.key ?: return null
    if (seen.indices.any { getOrNull(start + it)?.text !in setOf(null, seen[it].text) }) return null
    return seen.take(maxOf(0, -start)) + this + seen.drop(maxOf(0, size - start))
}

private fun List<TextPiece>.placesOfTheOnlyOnes(): Map<String, Int> =
    withIndex().groupBy({ it.value.text }, { it.index }).filter { (text, places) -> places.size == 1 && text.length >= TELLING }.mapValues { it.value.single() }

private const val TELLING = 10
