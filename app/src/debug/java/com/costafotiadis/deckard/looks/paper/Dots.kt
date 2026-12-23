package com.costafotiadis.deckard.looks.paper

import android.graphics.Paint
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import kotlin.math.ceil

/** Five columns of seven pins for every character, the way a printer's head strikes them; the top pin is the lowest bit. */
private val glyphs: Map<Char, IntArray> = mapOf(
    ' ' to intArrayOf(0, 0, 0, 0, 0),
    '!' to intArrayOf(0x00, 0x00, 0x5F, 0x00, 0x00),
    '"' to intArrayOf(0x00, 0x07, 0x00, 0x07, 0x00),
    '$' to intArrayOf(0x24, 0x2A, 0x7F, 0x2A, 0x12),
    '%' to intArrayOf(0x23, 0x13, 0x08, 0x64, 0x62),
    '\'' to intArrayOf(0x00, 0x00, 0x07, 0x00, 0x00),
    '(' to intArrayOf(0x00, 0x1C, 0x22, 0x41, 0x00),
    ')' to intArrayOf(0x00, 0x41, 0x22, 0x1C, 0x00),
    '+' to intArrayOf(0x08, 0x08, 0x3E, 0x08, 0x08),
    ',' to intArrayOf(0x00, 0x80, 0x70, 0x30, 0x00),
    '-' to intArrayOf(0x08, 0x08, 0x08, 0x08, 0x08),
    '.' to intArrayOf(0x00, 0x60, 0x60, 0x00, 0x00),
    '/' to intArrayOf(0x20, 0x10, 0x08, 0x04, 0x02),
    '0' to intArrayOf(0x3E, 0x41, 0x41, 0x41, 0x3E),
    '1' to intArrayOf(0x00, 0x42, 0x7F, 0x40, 0x00),
    '2' to intArrayOf(0x42, 0x61, 0x51, 0x49, 0x46),
    '3' to intArrayOf(0x22, 0x41, 0x49, 0x49, 0x36),
    '4' to intArrayOf(0x18, 0x14, 0x12, 0x7F, 0x10),
    '5' to intArrayOf(0x27, 0x45, 0x45, 0x45, 0x39),
    '6' to intArrayOf(0x3C, 0x4A, 0x49, 0x49, 0x30),
    '7' to intArrayOf(0x01, 0x71, 0x09, 0x05, 0x03),
    '8' to intArrayOf(0x36, 0x49, 0x49, 0x49, 0x36),
    '9' to intArrayOf(0x06, 0x49, 0x49, 0x29, 0x1E),
    ':' to intArrayOf(0x00, 0x00, 0x36, 0x00, 0x00),
    ';' to intArrayOf(0x00, 0x40, 0x34, 0x00, 0x00),
    '>' to intArrayOf(0x00, 0x41, 0x22, 0x14, 0x08),
    '?' to intArrayOf(0x02, 0x01, 0x59, 0x09, 0x06),
    'A' to intArrayOf(0x7E, 0x11, 0x11, 0x11, 0x7E),
    'B' to intArrayOf(0x7F, 0x49, 0x49, 0x49, 0x36),
    'C' to intArrayOf(0x3E, 0x41, 0x41, 0x41, 0x22),
    'D' to intArrayOf(0x7F, 0x41, 0x41, 0x41, 0x3E),
    'E' to intArrayOf(0x7F, 0x49, 0x49, 0x49, 0x41),
    'F' to intArrayOf(0x7F, 0x09, 0x09, 0x09, 0x01),
    'G' to intArrayOf(0x3E, 0x41, 0x49, 0x49, 0x7A),
    'H' to intArrayOf(0x7F, 0x08, 0x08, 0x08, 0x7F),
    'I' to intArrayOf(0x00, 0x41, 0x7F, 0x41, 0x00),
    'J' to intArrayOf(0x20, 0x40, 0x41, 0x3F, 0x01),
    'K' to intArrayOf(0x7F, 0x08, 0x14, 0x22, 0x41),
    'L' to intArrayOf(0x7F, 0x40, 0x40, 0x40, 0x40),
    'M' to intArrayOf(0x7F, 0x02, 0x0C, 0x02, 0x7F),
    'N' to intArrayOf(0x7F, 0x04, 0x08, 0x10, 0x7F),
    'O' to intArrayOf(0x3E, 0x41, 0x41, 0x41, 0x3E),
    'P' to intArrayOf(0x7F, 0x09, 0x09, 0x09, 0x06),
    'Q' to intArrayOf(0x3E, 0x41, 0x51, 0x21, 0x5E),
    'R' to intArrayOf(0x7F, 0x09, 0x19, 0x29, 0x46),
    'S' to intArrayOf(0x46, 0x49, 0x49, 0x49, 0x31),
    'T' to intArrayOf(0x01, 0x01, 0x7F, 0x01, 0x01),
    'U' to intArrayOf(0x3F, 0x40, 0x40, 0x40, 0x3F),
    'V' to intArrayOf(0x1F, 0x20, 0x40, 0x20, 0x1F),
    'W' to intArrayOf(0x3F, 0x40, 0x38, 0x40, 0x3F),
    'X' to intArrayOf(0x63, 0x14, 0x08, 0x14, 0x63),
    'Y' to intArrayOf(0x07, 0x08, 0x70, 0x08, 0x07),
    'Z' to intArrayOf(0x61, 0x51, 0x49, 0x45, 0x43),
    'a' to intArrayOf(0x20, 0x54, 0x54, 0x54, 0x78),
    'b' to intArrayOf(0x7F, 0x48, 0x44, 0x44, 0x38),
    'c' to intArrayOf(0x38, 0x44, 0x44, 0x44, 0x20),
    'd' to intArrayOf(0x38, 0x44, 0x44, 0x48, 0x7F),
    'e' to intArrayOf(0x38, 0x54, 0x54, 0x54, 0x18),
    'f' to intArrayOf(0x08, 0x7E, 0x09, 0x01, 0x02),
    'g' to intArrayOf(0x18, 0xA4, 0xA4, 0xA4, 0x7C),
    'h' to intArrayOf(0x7F, 0x08, 0x04, 0x04, 0x78),
    'i' to intArrayOf(0x00, 0x44, 0x7D, 0x40, 0x00),
    'j' to intArrayOf(0x40, 0x80, 0x84, 0x7D, 0x00),
    'k' to intArrayOf(0x7F, 0x10, 0x28, 0x44, 0x00),
    'l' to intArrayOf(0x00, 0x41, 0x7F, 0x40, 0x00),
    'm' to intArrayOf(0x7C, 0x04, 0x18, 0x04, 0x78),
    'n' to intArrayOf(0x7C, 0x08, 0x04, 0x04, 0x78),
    'o' to intArrayOf(0x38, 0x44, 0x44, 0x44, 0x38),
    'p' to intArrayOf(0xFC, 0x24, 0x24, 0x24, 0x18),
    'q' to intArrayOf(0x18, 0x24, 0x24, 0x24, 0xFC),
    'r' to intArrayOf(0x7C, 0x08, 0x04, 0x04, 0x08),
    's' to intArrayOf(0x48, 0x54, 0x54, 0x54, 0x20),
    't' to intArrayOf(0x04, 0x3F, 0x44, 0x40, 0x20),
    'u' to intArrayOf(0x3C, 0x40, 0x40, 0x20, 0x7C),
    'v' to intArrayOf(0x1C, 0x20, 0x40, 0x20, 0x1C),
    'w' to intArrayOf(0x3C, 0x40, 0x30, 0x40, 0x3C),
    'x' to intArrayOf(0x44, 0x28, 0x10, 0x28, 0x44),
    'y' to intArrayOf(0x1C, 0xA0, 0xA0, 0xA0, 0x7C),
    'z' to intArrayOf(0x44, 0x64, 0x54, 0x4C, 0x44),
)

/** How many dots a character takes across, the gap after it included. */
const val DOTS_ACROSS = 6

/** One line of dot-matrix print with its dots worked out, [pitch] pixels from one to the next. */
class DotLine(val text: String, val pitch: Float) {
    val width: Float = (text.length * DOTS_ACROSS - 1).coerceAtLeast(0) * pitch

    private val points: FloatArray = buildList {
        text.forEachIndexed { at, char ->
            (glyphs[char] ?: glyphs.getValue('?')).forEachIndexed { column, pins ->
                repeat(8) { pin ->
                    if (pins shr pin and 1 == 1) {
                        add((at * DOTS_ACROSS + column + 0.5f) * pitch)
                        add((pin + 0.5f) * pitch)
                    }
                }
            }
        }
    }.toFloatArray()

    /** Strikes the line with its top left corner at [at]; [size] is how wide a dot is next to the gap between two. */
    fun draw(scope: DrawScope, at: Offset, color: Color, size: Float = 1.12f) = scope.drawIntoCanvas { canvas ->
        val paint = Paint().apply {
            isAntiAlias = true
            this.color = color.toArgb()
            strokeWidth = pitch * size
            strokeCap = Paint.Cap.ROUND
        }
        canvas.nativeCanvas.save()
        canvas.nativeCanvas.translate(at.x, at.y)
        canvas.nativeCanvas.drawPoints(points, paint)
        canvas.nativeCanvas.restore()
    }
}

/** Breaks [text] into lines of at most [columns] characters; an empty line stands between paragraphs. */
fun wrapped(text: String, columns: Int): List<String> = text.split("\n\n").flatMapIndexed { i, paragraph ->
    val lines = mutableListOf<String>()
    var line = ""
    paragraph.split(' ', '\n').forEach { word ->
        if (line.isNotEmpty() && line.length + 1 + word.length > columns) {
            lines += line
            line = word
        } else {
            line = if (line.isEmpty()) word else "$line $word"
        }
    }
    lines += line
    if (i > 0) listOf("") + lines else lines
}

/** Print that takes part in layout like any other text. */
@Composable
fun DotText(text: String, pitch: Dp, color: Color, modifier: Modifier = Modifier, leading: Float = 14f, dot: Float = 1.12f) {
    fun lines(px: Float, room: Int): List<String> =
        if (room == Int.MAX_VALUE) listOf(text) else wrapped(text, (room / (px * DOTS_ACROSS)).toInt().coerceAtLeast(1))
    Spacer(
        modifier
            .layout { measurable, constraints ->
                val px = pitch.toPx()
                val set = lines(px, if (constraints.hasBoundedWidth) constraints.maxWidth else Int.MAX_VALUE)
                val width = ceil(set.maxOf { it.length } * DOTS_ACROSS * px).toInt()
                val height = ceil(((set.size - 1) * leading + 8f) * px).toInt()
                val placed = measurable.measure(
                    constraints.copy(minWidth = width, maxWidth = width, minHeight = height, maxHeight = height),
                )
                layout(width, height) { placed.place(0, 0) }
            }
            .drawWithCache {
                val px = pitch.toPx()
                val set = lines(px, ceil(size.width).toInt() + 1).map { DotLine(it, px) }
                onDrawBehind { set.forEachIndexed { i, line -> line.draw(this, Offset(0f, i * leading * px), color, dot) } }
            },
    )
}
