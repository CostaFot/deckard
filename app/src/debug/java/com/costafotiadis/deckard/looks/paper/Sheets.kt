package com.costafotiadis.deckard.looks.paper

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import kotlin.math.sin

/** The two kinds of paper and what is put on them: ballpoint and ribbon by day, gel pen and phosphor by night. */
class Stationery(
    val note: Color,
    val rule: Color,
    val margin: Color,
    val ink: Color,
    val fanfold: Color,
    val bar: Color,
    val ribbon: Color,
    val faint: Color,
    val edge: Color,
    val blank: Color,
    val tape: Color,
    val hole: Color,
)

private val Day = Stationery(
    note = Color(0xFFFFFDF7),
    rule = Color(0xFFC3D6EF),
    margin = Color(0xFFF2A9A6),
    ink = Color(0xFF2340B8),
    fanfold = Color(0xFFFCFEFB),
    bar = Color(0xFFDCF0E0),
    ribbon = Color(0xFF26292F),
    faint = Color(0xFF6C7871),
    edge = Color(0x24000000),
    blank = Color(0xFFFFFFFF),
    tape = Color(0xB8F1E2A8),
    hole = Color(0xFFCBD6CE),
)

private val Night = Stationery(
    note = Color(0xFF17181D),
    rule = Color(0xFF2C3750),
    margin = Color(0xFF6B3434),
    ink = Color(0xFFF3EEFF),
    fanfold = Color(0xFF0E1613),
    bar = Color(0xFF15231D),
    ribbon = Color(0xFF9FF0C4),
    faint = Color(0xFF6E9C86),
    edge = Color(0x3DFFFFFF),
    blank = Color(0xFF1B1D22),
    tape = Color(0x669A8F5E),
    hole = Color(0xFF050807),
)

@Composable
fun stationery(): Stationery = if (isSystemInDarkTheme()) Night else Day

/** How far in from the side the holes of printer paper are, and how far apart, in dp. */
private const val HOLE_IN = 9.5f
private const val HOLE_APART = 21f

/** Where the text of a printout starts, past the strip with the holes, in dp. */
const val STRIP = 19f

/** A repeatable stand-in for chance: the same [i] always lands in the same place between -1 and 1. */
private fun jitter(i: Int, seed: Int): Float {
    val x = sin(i * 12.9898f + seed * 78.233f) * 43_758.547f
    return (x - kotlin.math.floor(x)) * 2f - 1f
}

/** The outline of a page of a notebook. With [torn], its bottom was ripped off by hand. */
fun DrawScope.notePath(area: Rect, torn: Boolean): Path {
    val u = density
    if (!torn) return Path().apply { addRoundRect(RoundRect(area, CornerRadius(4f * u))) }
    return Path().apply {
        moveTo(area.left, area.top + 4f * u)
        quadraticTo(area.left, area.top, area.left + 4f * u, area.top)
        lineTo(area.right - 4f * u, area.top)
        quadraticTo(area.right, area.top, area.right, area.top + 4f * u)
        lineTo(area.right, area.bottom + jitter(0, 3) * 2f * u)
        val steps = (area.width / (6.5f * u)).toInt()
        for (i in 1 until steps) {
            val slow = sin(i * 0.23f) * 2.6f + sin(i * 0.071f + 1f) * 3f
            lineTo(area.right - area.width * i / steps, area.bottom + (slow + jitter(i, 7) * 1.7f) * u)
        }
        lineTo(area.left, area.bottom + 1.5f * u)
        close()
    }
}

/** The outline of continuous paper, with the app showing through the holes along both sides. */
fun DrawScope.fanfoldPath(area: Rect): Path {
    val u = density
    val page = Path().apply { addRoundRect(RoundRect(area, CornerRadius(1.5f * u))) }
    val holes = Path().apply {
        var y = area.top + HOLE_APART * 0.5f * u
        while (y < area.bottom - 4f * u) {
            listOf(area.left + HOLE_IN * u, area.right - HOLE_IN * u).forEach { x -> addOval(Rect(Offset(x, y), 3.3f * u)) }
            y += HOLE_APART * u
        }
    }
    return Path().apply { op(page, holes, PathOperation.Difference) }
}

/** The rules and the margin of a notebook, the first rule at [firstRule] and the rest [pitch] pixels apart. */
fun DrawScope.ruledNote(shape: Path, area: Rect, paper: Stationery, firstRule: Float, pitch: Float) = clipPath(shape) {
    val u = density
    drawRect(paper.note, area.topLeft, Size(area.width, area.height + 12f * u))
    var y = firstRule
    while (y < area.bottom + 8f * u) {
        if (y > area.top + 6f * u) drawLine(paper.rule, Offset(area.left, y), Offset(area.right, y), 1f * u)
        y += pitch
    }
    drawLine(paper.margin, Offset(area.left + 13f * u, area.top), Offset(area.left + 13f * u, area.bottom + 12f * u), 1.2f * u)
}

/** The green bars of a printout, one every [pitch] pixels from [firstBar], and the perforation beside the holes. */
fun DrawScope.barredFanfold(shape: Path, area: Rect, paper: Stationery, firstBar: Float, pitch: Float) = clipPath(shape) {
    val u = density
    drawRect(paper.fanfold, area.topLeft, area.size)
    var y = firstBar
    while (y < area.bottom) {
        drawRect(paper.bar, Offset(area.left + STRIP * u, y), Size(area.width - 2f * STRIP * u, pitch))
        y += pitch * 2f
    }
    listOf(area.left + STRIP * u, area.right - STRIP * u).forEach { x ->
        drawLine(
            paper.faint.copy(alpha = 0.55f),
            Offset(x, area.top),
            Offset(x, area.bottom),
            1f * u,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.5f * u, 3f * u)),
        )
    }
}

/** Something to hold a torn page on with. */
fun DrawScope.tape(at: Offset, length: Float, degrees: Float, paper: Stationery) = rotate(degrees, at) {
    val u = density
    val half = Size(length * u / 2f, 10f * u)
    val strip = Path().apply {
        moveTo(at.x - half.width, at.y - half.height)
        lineTo(at.x + half.width, at.y - half.height)
        repeat(5) { i ->
            lineTo(at.x + half.width + (if (i % 2 == 0) 2.4f else 0f) * u, at.y - half.height + half.height * 2f * (i + 0.5f) / 5f)
        }
        lineTo(at.x + half.width, at.y + half.height)
        lineTo(at.x - half.width, at.y + half.height)
        repeat(5) { i ->
            lineTo(at.x - half.width - (if (i % 2 == 0) 2.4f else 0f) * u, at.y + half.height - half.height * 2f * (i + 0.5f) / 5f)
        }
        close()
    }
    drawPath(strip, paper.tape)
    drawPath(strip, paper.edge, style = Stroke(0.6f * u))
}
