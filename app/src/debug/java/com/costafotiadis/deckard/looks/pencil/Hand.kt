package com.costafotiadis.deckard.looks.pencil

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.vector.PathParser
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** Smooth noise along a line: the same [seed] always wobbles the same way. */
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

/**
 * A line as a hand would draw it: sampled off [path], pushed a little off course, and pressed harder in
 * the middle than where the pencil lands and lifts. [width] is how thick it is at its thickest.
 */
class HandStroke(path: Path, private val width: Float, seed: Int, shake: Float = 0.12f, private val taper: Boolean = true) {

    private val points: List<Offset>

    /** How long the line is, in pixels. */
    val length: Float

    init {
        val measure = PathMeasure().apply { setPath(path, false) }
        length = measure.length.coerceAtLeast(1f)
        val step = 3f
        val count = (length / step).toInt().coerceAtLeast(1)
        points = List(count + 1) { i ->
            val at = length * i / count
            val p = measure.getPosition(at)
            val along = measure.getTangent(at)
            val off = wobble(at / (width * 9f), seed) * width * shake * 4f
            Offset(p.x - along.y * off, p.y + along.x * off)
        }
    }

    /** Where the tip is once [progress] of the line has been drawn. */
    fun tip(progress: Float): Offset {
        val at = progress.coerceIn(0f, 1f) * (points.size - 1)
        val i = at.toInt().coerceAtMost(points.size - 1)
        val next = points[min(i + 1, points.size - 1)]
        val f = at - i
        return Offset(points[i].x + (next.x - points[i].x) * f, points[i].y + (next.y - points[i].y) * f)
    }

    private fun pressure(i: Int): Float {
        if (!taper) return 1f
        val at = i * 3f
        val landing = (at / (width * 2.2f)).coerceIn(0f, 1f)
        val lifting = ((length - at) / (width * 3.5f)).coerceIn(0f, 1f)
        return (0.62f + 0.38f * landing) * (0.45f + 0.55f * lifting) * (1f + 0.10f * wobble(at / (width * 5f), 7))
    }

    /** Draw the first [progress] of the line. */
    fun draw(scope: DrawScope, progress: Float, color: Color, blend: BlendMode = BlendMode.SrcOver) {
        if (progress <= 0f) return
        val last = ((points.size - 1) * progress.coerceAtMost(1f)).toInt()
        if (last == 0) {
            scope.drawCircle(color, width * 0.5f, points[0], blendMode = blend)
            return
        }
        for (i in 0 until last) {
            scope.drawLine(color, points[i], points[i + 1], width * pressure(i), StrokeCap.Round, blendMode = blend)
        }
    }
}

/** The tooth of the paper: what a pencil misses. Tiled over everything drawn with [grained]. */
class Grain(seed: Int, miss: Float) {

    private val brush = ShaderBrush(ImageShader(tile(seed, miss), TileMode.Repeated, TileMode.Repeated))

    private fun tile(seed: Int, miss: Float): ImageBitmap {
        val random = Random(seed)
        val side = 192
        val cells = side / 2
        val coarse = FloatArray(cells * cells) { random.nextFloat() }
        fun at(x: Int, y: Int) = coarse[(y + cells) % cells * cells + (x + cells) % cells]
        val pixels = IntArray(side * side) { i ->
            val x = i % side
            val y = i / side
            val near = (at(x / 2, y / 2) * 2f + at(x / 2 + 1, y / 2) + at(x / 2, y / 2 + 1)) / 4f
            val fine = random.nextFloat() * 0.25f
            val alpha = (1f - ((miss - near + fine) * 2.4f).coerceIn(0f, 0.82f))
            (alpha * 255f).toInt() shl 24
        }
        return android.graphics.Bitmap
            .createBitmap(pixels, side, side, android.graphics.Bitmap.Config.ARGB_8888)
            .asImageBitmap()
    }

    /** Draw [marks] inside [area] and take the grain of the paper out of them. */
    fun grained(scope: DrawScope, area: Rect, alpha: Float = 1f, marks: DrawScope.() -> Unit) = with(scope) {
        drawIntoCanvas { it.saveLayer(area, Paint().apply { this.alpha = alpha }) }
        marks()
        drawRect(brush, area.topLeft, Size(area.width, area.height), blendMode = BlendMode.DstIn)
        drawIntoCanvas { it.restore() }
    }
}

/** The shapes of one letter, one string for each time the pencil goes down, and how far to the next. */
private class Letter(val advance: Float, vararg val strokes: String)

/**
 * A teacher's print, drawn one line at a time so that it can be written and not just appear. The
 * letters stand on 100, small ones reach up to 50 and capitals to 6.
 */
private val alphabet: Map<Char, Letter> = mapOf(
    'S' to Letter(56f, "M47 20 C42 8 27 4 17 10 C4 18 7 36 21 43 C34 50 49 55 49 75 C49 93 32 102 18 98 C10 95 5 90 3 83"),
    'M' to Letter(84f, "M7 100 C9 68 11 38 14 8 C20 33 28 54 38 74 C47 54 56 31 65 7 C67 39 70 70 74 101"),
    'H' to Letter(70f, "M10 7 C9 38 9 70 8 100", "M57 5 C56 38 57 70 59 101", "M9 55 C25 51 42 50 57 51"),
    'D' to Letter(68f, "M12 8 C11 40 11 70 11 99", "M3 11 C30 2 59 18 61 50 C62 82 38 103 4 99"),
    'A' to Letter(68f, "M4 101 C14 70 24 38 33 6 C43 38 52 70 62 101", "M15 66 C28 63 40 62 52 63"),
    'I' to Letter(26f, "M12 7 C11 38 11 70 12 100"),
    'a' to Letter(56f, "M40 62 C32 48 13 50 7 67 C1 86 11 102 24 98 C35 94 39 79 41 55 C39 74 40 88 44 95 C47 100 52 99 56 93"),
    'c' to Letter(44f, "M38 61 C30 47 12 51 7 68 C2 88 14 103 28 99 C35 97 39 93 43 87"),
    'd' to Letter(56f, "M40 62 C31 48 12 50 7 68 C2 88 12 102 25 98 C35 94 40 78 42 3 C40 40 40 74 43 93 C46 101 52 99 56 94"),
    'e' to Letter(46f, "M7 76 C20 78 38 74 38 63 C37 50 20 48 11 59 C1 72 4 93 18 99 C28 102 38 96 43 87"),
    'g' to Letter(52f, "M39 62 C31 48 12 50 7 67 C2 86 12 101 24 97 C35 93 39 78 40 54 C41 80 43 110 38 127 C33 142 14 142 7 129"),
    'i' to Letter(24f, "M9 53 C7 70 7 84 10 94 C12 100 17 100 22 95", "M11 33 L12 35"),
    'k' to Letter(48f, "M10 3 C9 36 9 70 9 100", "M39 53 C29 63 19 72 10 78 C22 80 32 90 42 101"),
    'l' to Letter(24f, "M10 3 C9 32 7 62 9 86 C10 97 15 101 22 96"),
    'm' to Letter(76f, "M6 54 C8 70 8 84 8 100 C8 82 13 60 23 54 C33 49 36 62 36 76 L35 99 C35 82 41 60 51 54 C62 49 66 62 65 78 C65 89 67 96 72 100"),
    'n' to Letter(52f, "M7 54 C9 70 9 84 8 100 C8 82 13 60 25 53 C37 48 41 62 41 76 C41 88 42 96 48 99"),
    'o' to Letter(48f, "M33 55 C24 47 10 52 6 67 C2 85 12 102 26 99 C41 96 47 78 40 64 C37 57 30 53 22 54"),
    'p' to Letter(52f, "M8 54 C10 80 10 112 9 139", "M10 66 C17 49 38 46 43 63 C48 82 36 101 22 99 C16 98 12 94 10 89"),
    'r' to Letter(38f, "M8 54 C10 70 10 84 9 100 C9 80 15 57 34 56"),
    's' to Letter(42f, "M35 61 C29 49 14 49 10 59 C7 70 20 73 28 78 C38 85 34 99 20 100 C13 100 7 97 4 91"),
    't' to Letter(38f, "M18 18 C16 44 13 70 15 87 C16 98 24 102 34 96", "M3 50 C13 48 25 47 34 47"),
    'u' to Letter(56f, "M7 54 C4 72 4 89 13 96 C24 104 37 90 41 54 C39 72 39 87 43 95 C46 100 52 99 56 93"),
    'x' to Letter(46f, "M5 53 C15 67 27 85 38 100", "M39 52 C28 68 15 85 4 100"),
    ' ' to Letter(30f),
    '%' to Letter(58f, "M46 14 C34 42 20 72 8 100", "M18 16 C6 14 3 38 14 40 C25 40 28 18 18 16", "M44 70 C32 68 30 96 41 98 C53 98 55 72 44 70"),
)

/** A word in [alphabet], [size] pixels tall, standing on [origin] and leaning by [lean]. */
class Lettering(text: String, origin: Offset, size: Float, weight: Float, lean: Float = -0.10f, tilt: Float = 0f, seed: Int = 3) {

    /** One line per time the pencil goes down, in the order it is written. */
    val strokes: List<HandStroke>

    /** How wide the word came out. */
    val width: Float

    init {
        val scale = size / 100f
        var x = 0f
        val lines = mutableListOf<HandStroke>()
        text.forEachIndexed { index, char ->
            val letter = alphabet[char] ?: return@forEachIndexed
            letter.strokes.forEach { data ->
                val path = PathParser().parsePathString(data).toPath()
                val placed = place(path, x, scale, lean, tilt, origin)
                lines += HandStroke(placed, weight, seed = seed * 31 + index * 7 + lines.size)
            }
            x += letter.advance
        }
        strokes = lines
        width = x * scale
    }

    private fun place(path: Path, x: Float, scale: Float, lean: Float, tilt: Float, origin: Offset): Path {
        val measure = PathMeasure().apply { setPath(path, false) }
        val count = (measure.length / 3f).toInt().coerceAtLeast(2)
        val turnCos = cos(tilt * PI.toFloat() / 180f)
        val turnSin = sin(tilt * PI.toFloat() / 180f)
        return Path().apply {
            repeat(count + 1) { i ->
                val p = measure.getPosition(measure.length * i / count)
                val px = (p.x + x + (p.y - 100f) * lean) * scale
                val py = (p.y - 100f) * scale
                val at = Offset(origin.x + px * turnCos - py * turnSin, origin.y + px * turnSin + py * turnCos)
                if (i == 0) moveTo(at.x, at.y) else lineTo(at.x, at.y)
            }
        }
    }
}

/** A ring round something, closed the way a hand closes one: past where it began, and not quite on it. */
fun ringAround(area: Rect, weight: Float, seed: Int, turns: Float = 1.16f): HandStroke {
    val path = Path()
    val steps = 72
    repeat(steps + 1) { i ->
        val f = i / steps.toFloat()
        val angle = (-2.2f + f * turns * 2f * PI.toFloat())
        val grow = 1f + 0.07f * f + 0.03f * sin(angle * 2f + seed)
        val x = area.center.x + cos(angle) * area.width / 2f * grow
        val y = area.center.y + sin(angle) * area.height / 2f * grow
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    return HandStroke(path, weight, seed)
}

/** A smooth path through [points], for the marks that are not letters. */
fun handPath(points: List<Offset>): Path = Path().apply {
    moveTo(points[0].x, points[0].y)
    for (i in 1 until points.size) {
        val a = points[i - 1]
        val b = points[i]
        val before = points[(i - 2).coerceAtLeast(0)]
        val after = points[(i + 1).coerceAtMost(points.size - 1)]
        cubicTo(
            a.x + (b.x - before.x) / 6f,
            a.y + (b.y - before.y) / 6f,
            b.x - (after.x - a.x) / 6f,
            b.y - (after.y - a.y) / 6f,
            b.x,
            b.y,
        )
    }
}

/** Lines with a time each, so that a pencil can be followed from one to the next. */
class Writing(private val pixelsPerMilli: Float, private val lift: Float) {

    private class Move(val stroke: HandStroke, val from: Float, val length: Float)

    private val moves = mutableListOf<Move>()

    /** When the last line is finished. */
    var end = 0f
        private set

    /** Add [strokes] one after another, the first of them no earlier than [from]. */
    fun add(strokes: List<HandStroke>, from: Float = 0f, speed: Float = 1f): Writing = apply {
        var at = maxOf(from, if (moves.isEmpty()) 0f else end + lift)
        strokes.forEach { stroke ->
            val takes = (stroke.length / (pixelsPerMilli * speed)).coerceAtLeast(60f)
            moves += Move(stroke, at, takes)
            at += takes + lift
            end = at - lift
        }
    }

    /** Draw whatever has been written by [t]. */
    fun draw(scope: DrawScope, t: Float, color: Color, blend: BlendMode = BlendMode.SrcOver) {
        moves.forEach { move -> move.stroke.draw(scope, ease((t - move.from) / move.length), color, blend) }
    }

    /** Where the tip is at [t], and how far off the paper from 0 to 1; null before the first line. */
    fun tip(t: Float): Pair<Offset, Float>? {
        if (moves.isEmpty() || t < moves.first().from) return null
        val i = moves.indexOfLast { it.from <= t }
        val move = moves[i]
        val f = (t - move.from) / move.length
        if (f <= 1f) return move.stroke.tip(ease(f)) to 0f
        val next = moves.getOrNull(i + 1) ?: return move.stroke.tip(1f) to 0f
        val across = ((t - move.from - move.length) / (next.from - move.from - move.length)).coerceIn(0f, 1f)
        val a = move.stroke.tip(1f)
        val b = next.stroke.tip(0f)
        return Offset(a.x + (b.x - a.x) * across, a.y + (b.y - a.y) * across) to sin(across * PI.toFloat())
    }

    /** Where the first line starts. */
    fun start(): Offset = moves.first().stroke.tip(0f)

    private fun ease(f: Float): Float {
        val x = f.coerceIn(0f, 1f)
        return x * x * (3f - 2f * x) * 0.6f + x * 0.4f
    }
}
