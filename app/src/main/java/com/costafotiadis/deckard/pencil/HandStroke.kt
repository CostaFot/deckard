package com.costafotiadis.deckard.pencil

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

/**
 * A line as a hand would draw it: sampled off [path], pushed a little off course by [shake], and pressed
 * harder in the middle than where the pencil lands and lifts. [width] is how thick it is at its thickest,
 * in pixels, and the same [seed] always comes out the same.
 */
internal class HandStroke(path: Path, private val width: Float, seed: Int, shake: Float = 0.12f) {

    private val points: List<Offset>
    private val step: Float

    /** How long the line is, in pixels. */
    val length: Float

    init {
        val measure = PathMeasure().apply { setPath(path, false) }
        length = measure.length.coerceAtLeast(1f)
        val count = (length / (width * 0.4f).coerceIn(2f, 8f)).toInt().coerceAtLeast(1)
        step = length / count
        points = List(count + 1) { i ->
            val at = step * i
            val on = measure.getPosition(at)
            val along = measure.getTangent(at)
            val off = wobble(at / (width * 9f), seed) * width * shake * 4f
            Offset(on.x - along.y * off, on.y + along.x * off)
        }
    }

    /** Where the tip is once [progress] of the line has been drawn. */
    fun tip(progress: Float): Offset {
        val at = progress.coerceIn(0f, 1f) * points.lastIndex
        val i = at.toInt().coerceAtMost(points.lastIndex)
        val next = points[(i + 1).coerceAtMost(points.lastIndex)]
        return points[i] + (next - points[i]) * (at - i)
    }

    /** Draws the first [progress] of the line. */
    fun draw(scope: DrawScope, progress: Float, color: Color) {
        if (progress <= 0f) return
        val last = (points.lastIndex * progress.coerceAtMost(1f)).toInt()
        if (last == 0) scope.drawCircle(color, width * 0.5f, points[0])
        for (i in 0 until last) {
            scope.drawLine(color, points[i], points[i + 1], width * pressure(step * i), StrokeCap.Round)
        }
    }

    private fun pressure(at: Float): Float {
        val landing = (at / (width * 2.2f)).coerceIn(0f, 1f)
        val lifting = ((length - at) / (width * 3.5f)).coerceIn(0f, 1f)
        return (0.62f + 0.38f * landing) * (0.45f + 0.55f * lifting) * (1f + 0.10f * wobble(at / (width * 5f), 7))
    }
}

/** Smooth noise along a line, from -1 to 1: the same [seed] always wobbles the same way. */
private fun wobble(at: Float, seed: Int): Float {
    fun corner(i: Int): Float {
        var h = i * 374_761_393 + seed * 668_265_263
        h = (h xor (h ushr 13)) * 1_274_126_177
        return ((h xor (h ushr 16)) and 0xFFFF) / 65_535f * 2f - 1f
    }
    val cell = floor(at).toInt()
    val f = at - cell
    val s = f * f * (3f - 2f * f)
    return corner(cell) * (1f - s) + corner(cell + 1) * s
}

/** A smooth path through [points]. */
internal fun smooth(points: List<Offset>): Path = Path().apply {
    moveTo(points[0].x, points[0].y)
    for (i in 1..points.lastIndex) {
        val from = points[i - 1]
        val to = points[i]
        val before = points[(i - 2).coerceAtLeast(0)]
        val after = points[(i + 1).coerceAtMost(points.lastIndex)]
        val leaving = from + (to - before) / 6f
        val arriving = to - (after - from) / 6f
        cubicTo(leaving.x, leaving.y, arriving.x, arriving.y, to.x, to.y)
    }
}

/** A ring round [area], closed the way a hand closes one: past where it began, and not quite on it. */
internal fun ring(area: Rect): Path = Path().apply {
    val steps = 72
    repeat(steps + 1) { i ->
        val f = i / steps.toFloat()
        val angle = -2.2f + f * 1.16f * 2f * PI.toFloat()
        val grow = 1f + 0.07f * f + 0.03f * sin(angle * 2f + 9f)
        val x = area.center.x + cos(angle) * area.width / 2f * grow
        val y = area.center.y + sin(angle) * area.height / 2f * grow
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
}
