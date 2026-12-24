package com.costafotiadis.deckard.mascot

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.Rect
import android.view.MotionEvent
import android.view.View
import com.costafotiadis.deckard.accessibility.ScreenBox
import com.costafotiadis.logging.logDebug
import kotlin.math.hypot

/**
 * Spike for COS-456: dims the screen and takes a line drawn over it, either one that goes on from his hat or one
 * that starts anywhere. [onDrawn] is told the box around what was drawn: the loop in it when it comes back
 * to where it was before, and otherwise the point where it ended.
 */
@SuppressLint("ViewConstructor")
internal class LoopView(context: Context, private val onDrawn: (ScreenBox) -> Unit) : View(context) {

    private val u = resources.displayMetrics.density
    private val points = mutableListOf<PointF>()
    private val path = Path()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(200, 40, 30)
        style = Paint.Style.STROKE
        strokeWidth = 5 * u
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }

    fun drawTo(x: Float, y: Float) {
        if (points.isEmpty()) path.moveTo(x, y) else path.lineTo(x, y)
        points += PointF(x, y)
        invalidate()
    }

    /** The finger is up. Nothing drawn from his hat means that the drawing is still to come. */
    fun lift(fromHat: Boolean) {
        val length = points.zipWithNext { a, b -> hypot(a.x - b.x, a.y - b.y) }.sum()
        if (fromHat && length < 40 * u) {
            points.clear()
            path.reset()
            return invalidate()
        }
        onDrawn(shape(length).also { logDebug { "loop: ${points.size} points, ${length.toInt()} px, aimed at $it" } })
    }

    private fun shape(length: Float): ScreenBox {
        val loop = comingBack(length) ?: points.takeLast(1)
        return ScreenBox(loop.minOf { it.x }.toInt(), loop.minOf { it.y }.toInt(), loop.maxOf { it.x }.toInt(), loop.maxOf { it.y }.toInt())
    }

    /** The line from where it came closest to its own end, which leaves out the way there from his hat, if that makes a loop. */
    private fun comingBack(length: Float): List<PointF>? {
        val end = points.last()
        var rest = 0f
        var best: Int? = null
        var closest = length / 4
        for (i in points.size - 2 downTo 0) {
            rest += hypot(points[i].x - points[i + 1].x, points[i].y - points[i + 1].y)
            val gap = hypot(points[i].x - end.x, points[i].y - end.y)
            if (rest > length / 3 && gap < closest) {
                closest = gap
                best = i
            }
        }
        return best?.let { points.subList(it, points.size) }
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(Color.argb(90, 0, 0, 0))
        canvas.drawPath(path, paint)
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        if (android.provider.Settings.Global.getInt(context.contentResolver, "deckard_edges", 0) == 1) systemGestureExclusionRects = listOf(Rect(0, 0, right - left, bottom - top))
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        findOnBackInvokedDispatcher()?.registerOnBackInvokedCallback(0) { logDebug { "loop: back came here and not to the app" } }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                for (i in 0 until event.historySize) drawTo(event.getHistoricalX(i), event.getHistoricalY(i))
                drawTo(event.x, event.y)
            }

            MotionEvent.ACTION_UP -> lift(fromHat = false)

            MotionEvent.ACTION_CANCEL -> {
                logDebug { "loop: cancelled after ${points.size} points" }
                points.clear()
                path.reset()
                invalidate()
            }
        }
        return true
    }
}
