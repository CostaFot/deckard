package com.costafotiadis.deckard.mascot

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp

/**
 * A [greeting] from its first moment to its last: ten moments to a row, a tenth of a second between two of them, each
 * as he would be behind the card of the setup screen.
 */
@Composable
private fun Strip(greeting: Greeting) {
    val moments = (greeting.lasts / STEP).toInt() + 1
    Canvas(Modifier.size((WIDE * ACROSS).dp, (HIGH * ((moments - 1) / ACROSS + 1)).dp)) {
        drawRect(Color(0xFF11152B))
        repeat(moments) { i ->
            translate((i % ACROSS) * WIDE * density, (i / ACROSS) * HIGH * density) {
                val pose = greeting.at(i * STEP)
                val unit = 0.5f * density
                val ledge = (HIGH - 18) * density
                drawRect(Color(0xFF2A3158), Offset(3f * density, ledge), Size((WIDE - 6) * density, 15f * density))
                wizard(
                    at = Offset(WIDE / 2f * density, ledge - (62f + pose.rise) * unit),
                    unit = unit,
                    mood = pose.mood,
                    turn = pose.turn,
                    ledge = ledge,
                    grip = pose.grip,
                )
            }
        }
    }
}

@Preview(widthDp = WIDE * ACROSS)
@Composable
private fun Glad() = Strip(Greeting.Glad)

@Preview(widthDp = WIDE * ACROSS)
@Composable
private fun Reading() = Strip(Greeting.Reading)

@Preview(widthDp = WIDE * ACROSS)
@Composable
private fun Suspicious() = Strip(Greeting.Suspicious)

@Preview(widthDp = WIDE * ACROSS)
@Composable
private fun Weary() = Strip(Greeting.Weary)

@Preview(widthDp = WIDE * ACROSS)
@Composable
private fun Dozing() = Strip(Greeting.Dozing)

@Preview(widthDp = WIDE * ACROSS)
@Composable
private fun Grumpy() = Strip(Greeting.Grumpy)

@Preview(widthDp = WIDE * ACROSS)
@Composable
private fun Winking() = Strip(Greeting.Winking)

private const val STEP = 100f
private const val ACROSS = 10
private const val WIDE = 94
private const val HIGH = 142
