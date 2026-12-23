package com.costafotiadis.deckard.pencil

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.vector.PathParser
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** The shapes of one letter, one string for each time the pencil goes down, and how far to the next. */
private class Letter(val advance: Float, vararg val strokes: String)

/**
 * A teacher's print, drawn one line at a time so that it can be written and not just appear. The letters
 * stand on 100, small ones reach up to 50 and capitals to 6. There are only as many as the words he writes
 * have between them.
 */
private val alphabet: Map<Char, Letter> = mapOf(
    'H' to Letter(70f, "M10 7 C9 38 9 70 8 100", "M57 5 C56 38 57 70 59 101", "M9 55 C25 51 42 50 57 51"),
    'M' to Letter(84f, "M7 100 C9 68 11 38 14 8 C20 33 28 54 38 74 C47 54 56 31 65 7 C67 39 70 70 74 101"),
    'S' to Letter(56f, "M47 20 C42 8 27 4 17 10 C4 18 7 36 21 43 C34 50 49 55 49 75 C49 93 32 102 18 98 C10 95 5 90 3 83"),
    'a' to Letter(56f, "M40 62 C32 48 13 50 7 67 C1 86 11 102 24 98 C35 94 39 79 41 55 C39 74 40 88 44 95 C47 100 52 99 56 93"),
    'd' to Letter(56f, "M40 62 C31 48 12 50 7 68 C2 88 12 102 25 98 C35 94 40 78 42 3 C40 40 40 74 43 93 C46 101 52 99 56 94"),
    'e' to Letter(46f, "M7 76 C20 78 38 74 38 63 C37 50 20 48 11 59 C1 72 4 93 18 99 C28 102 38 96 43 87"),
    'i' to Letter(24f, "M9 53 C7 70 7 84 10 94 C12 100 17 100 22 95", "M11 33 L12 35"),
    'l' to Letter(24f, "M10 3 C9 32 7 62 9 86 C10 97 15 101 22 96"),
    'm' to Letter(
        76f,
        "M6 54 C8 70 8 84 8 100 C8 82 13 60 23 54 C33 49 36 62 36 76 L35 99 " +
            "C35 82 41 60 51 54 C62 49 66 62 65 78 C65 89 67 96 72 100",
    ),
    'n' to Letter(52f, "M7 54 C9 70 9 84 8 100 C8 82 13 60 25 53 C37 48 41 62 41 76 C41 88 42 96 48 99"),
    'o' to Letter(48f, "M33 55 C24 47 10 52 6 67 C2 85 12 102 26 99 C41 96 47 78 40 64 C37 57 30 53 22 54"),
    'p' to Letter(52f, "M8 54 C10 80 10 112 9 139", "M10 66 C17 49 38 46 43 63 C48 82 36 101 22 99 C16 98 12 94 10 89"),
    'u' to Letter(56f, "M7 54 C4 72 4 89 13 96 C24 104 37 90 41 54 C39 72 39 87 43 95 C46 100 52 99 56 93"),
    'x' to Letter(46f, "M5 53 C15 67 27 85 38 100", "M39 52 C28 68 15 85 4 100"),
)

/** Whether he knows how to write every letter of [word]. */
internal fun canWrite(word: String): Boolean = word.all { it in alphabet }

/** How wide [word] comes out when its capitals are [tall] high. */
internal fun widthOf(word: String, tall: Float): Float = word.sumOf { alphabet.getValue(it).advance.toDouble() }.toFloat() * tall / 100f

/**
 * The lines [word] is written with, in the order the pencil draws them. It is [tall] pixels high, stands on
 * [origin], climbs by [tilt] degrees, and [weight] is how thick the pencil is.
 */
internal fun lettering(word: String, origin: Offset, tall: Float, weight: Float, tilt: Float): List<HandStroke> {
    val scale = tall / 100f
    val across = cos(tilt * PI.toFloat() / 180f)
    val up = sin(tilt * PI.toFloat() / 180f)
    val lines = mutableListOf<HandStroke>()
    var x = 0f
    word.forEachIndexed { index, char ->
        val letter = alphabet.getValue(char)
        letter.strokes.forEach { data ->
            val placed = PathParser().parsePathString(data).toPath().through { on ->
                val px = (on.x + x + (on.y - 100f) * LEAN) * scale
                val py = (on.y - 100f) * scale
                Offset(origin.x + px * across - py * up, origin.y + px * up + py * across)
            }
            lines += HandStroke(placed, weight, seed = 93 + index * 7 + lines.size)
        }
        x += letter.advance
    }
    return lines
}

/** This path with every point of it put through [place]. */
private fun Path.through(place: (Offset) -> Offset): Path {
    val measure = PathMeasure().also { it.setPath(this, false) }
    val count = (measure.length / 3f).toInt().coerceAtLeast(2)
    return Path().apply {
        repeat(count + 1) { i ->
            val at = place(measure.getPosition(measure.length * i / count))
            if (i == 0) moveTo(at.x, at.y) else lineTo(at.x, at.y)
        }
    }
}

/** How far the letters lean over, as a share of their height. */
private const val LEAN = -0.10f
