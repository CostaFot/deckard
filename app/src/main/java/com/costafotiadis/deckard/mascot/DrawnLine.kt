package com.costafotiadis.deckard.mascot

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import kotlin.math.max
import kotlin.math.min

/**
 * The line somebody draws to show which text they mean, in pixels on the screen. It is drawn in one go, and one that
 * [isFromHat] began when his hat was held. [u] is how many pixels a dp is.
 */
@Stable
internal class DrawnLine(private val u: Float) {

    private val drawn = mutableStateListOf<Offset>()

    /** Every point of it so far. */
    val points: List<Offset> get() = drawn

    /** Whether there is a finger on the screen that is drawing it. */
    var isHeld by mutableStateOf(false)
        private set

    private var isFromHat = false

    /** Whether there is a line to see yet, and not only a finger that has been put down. */
    val hasBegun: Boolean get() = lengthOf(drawn) >= A_LINE * u

    /** A finger is put down [at] this point, or held there when it [isFromHat]. */
    fun begin(at: Offset, isFromHat: Boolean) {
        startOver()
        this.isFromHat = isFromHat
        isHeld = true
        drawn += at
    }

    fun goOnTo(at: Offset) {
        if (isHeld && at != drawn.last()) drawn += at
    }

    /** The finger is up, and this is the point that is meant. It is null for a hat that was held and nothing more: then there is a line to come. */
    fun end(): Offset? {
        if (!isHeld) return null
        isHeld = false
        return if (isFromHat && !hasBegun) null.also { startOver() } else whatIsMeant(drawn, isFromHat, u)
    }

    /** Whatever has been drawn does not count. */
    fun startOver() {
        isHeld = false
        drawn.clear()
    }
}

/**
 * The point on the screen that somebody means with this [line]. That is the middle of what they drew a circle around,
 * crossed out or underlined, and with a tap the point itself. One that goes on [fromHat] has the way there in it as
 * well, so there it is the middle of the circle at the end of it, or else the point where it ends.
 */
internal fun whatIsMeant(line: List<Offset>, fromHat: Boolean, u: Float): Offset =
    boxAround(if (fromHat) circleAtTheEnd(line, u) ?: line.takeLast(1) else line).center

/**
 * The part of the [line] from where it comes closest to its own end, if that is close for how far it goes round
 * in between. It has to be [A_LINE] dp long, or a finger that lingers at the end would have drawn a circle.
 */
private fun circleAtTheEnd(line: List<Offset>, u: Float): List<Offset>? {
    val end = line.last()
    var length = 0f
    var closest = Float.MAX_VALUE
    var start: Int? = null
    for (i in line.lastIndex - 1 downTo 0) {
        length += (line[i] - line[i + 1]).getDistance()
        val gap = (line[i] - end).getDistance()
        if (length >= A_LINE * u && gap < length * NEARLY_CLOSED && gap < closest) {
            closest = gap
            start = i
        }
    }
    return start?.let { line.subList(it, line.size) }
}

private fun lengthOf(line: List<Offset>): Float = line.zipWithNext { a, b -> (b - a).getDistance() }.sum()

private fun boxAround(points: List<Offset>): Rect =
    points.fold(Rect(points.first(), points.first())) { box, at ->
        Rect(min(box.left, at.x), min(box.top, at.y), max(box.right, at.x), max(box.bottom, at.y))
    }

/** The least there is to a line, in dp. Anything shorter is a finger that was put down. */
private const val A_LINE = 40f

/** How much of a circle can be missing, as a part of its length. */
private const val NEARLY_CLOSED = 0.25f
