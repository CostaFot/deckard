package com.costafotiadis.deckard.pencil

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import kotlin.math.PI
import kotlin.math.sin

/** Where the point of the pencil is, and how far off the page, from 0 on it to 1 well above it. */
internal data class Tip(val at: Offset, val lift: Float)

/**
 * Lines with a time each, so that they are drawn one after another and a pencil can be followed from one to
 * the next. Times are in milliseconds from when the first of them is begun. The pencil does [pace] pixels a
 * millisecond, and needs [lift] of them to get from the end of one line to the start of another.
 */
internal class Writing(private val pace: Float, private val lift: Float) {

    private class Move(val stroke: HandStroke, val from: Float, val length: Float)

    private val moves = mutableListOf<Move>()

    /** When the last line is finished. */
    var end = 0f
        private set

    /** Adds [strokes] one after another, drawn [speed] times as fast as usual. */
    fun add(strokes: List<HandStroke>, speed: Float = 1f) = strokes.forEach { stroke ->
        val from = if (moves.isEmpty()) 0f else end + lift
        val length = (stroke.length / (pace * speed)).coerceAtLeast(60f)
        moves += Move(stroke, from, length)
        end = from + length
    }

    /** Draws whatever has been written by [t]. */
    fun draw(scope: DrawScope, t: Float, color: Color) =
        moves.forEach { it.stroke.draw(scope, ease((t - it.from) / it.length), color) }

    /** Where the tip is at [t], or null before the first line is begun. */
    fun tip(t: Float): Tip? {
        val i = moves.indexOfLast { it.from <= t }
        val move = moves.getOrNull(i) ?: return null
        val f = (t - move.from) / move.length
        val next = moves.getOrNull(i + 1)
        if (f <= 1f || next == null) return Tip(move.stroke.tip(ease(f)), 0f)
        val across = ((t - move.from - move.length) / lift).coerceIn(0f, 1f)
        val from = move.stroke.tip(1f)
        return Tip(from + (next.stroke.tip(0f) - from) * across, sin(across * PI.toFloat()))
    }

    private fun ease(f: Float): Float {
        val x = f.coerceIn(0f, 1f)
        return x * x * (3f - 2f * x) * 0.6f + x * 0.4f
    }
}
