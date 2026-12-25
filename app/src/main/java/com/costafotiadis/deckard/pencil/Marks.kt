package com.costafotiadis.deckard.pencil

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.costafotiadis.deckard.slop.SlopLabel
import kotlin.math.PI
import kotlin.math.sin

/**
 * What the pencil does while he reads [post]: a bracket down the side of the text, and then along its lines
 * for as long as it takes. A text the screen does not show all of has the bracket left open at that end.
 * [u] is how many pixels a dp is, here and in all the other marks.
 */
internal class ReadingMarks(private val post: PostOnScreen, private val u: Float) {

    /** The bracket. */
    val writing = Writing(pace = 2f * u, lift = 0f).apply { add(listOf(bracket())) }

    /** How the pencil is held [t] milliseconds after it was put on the page. */
    fun held(t: Float): Held {
        writing.tip(t)?.takeIf { t < writing.end }?.let { return Held(it.at, WRITING_DEGREES, it.lift) }
        val since = t - writing.end
        val text = post.text
        val rows = (text.height / (46f * u)).toInt().coerceIn(2, 9)
        val row = (since / ROW_TAKES).toInt()
        val f = since / ROW_TAKES - row
        fun y(of: Int) = text.top + (of % rows + 0.75f) * text.height / rows
        val across = ramp(f, 0f, 0.8f)
        val back = ramp(f, 0.8f, 0.2f)
        val from = text.left + 6f * u
        val to = (text.right - 40f * u).coerceAtLeast(from)
        val line = Offset(mix(mix(from, to, across), from, back), mix(y(row), y(row + 1), back))
        val bracketEnd = writing.tip(writing.end)?.at ?: line
        return Held(mix(bracketEnd, line, ramp(since, 0f, 160f)), WRITING_DEGREES, 0.28f + 0.3f * sin(back * PI.toFloat()))
    }

    private fun bracket(): HandStroke {
        val margin = (post.text.left - 7f * u).coerceAtLeast(4f * u)
        val top = post.text.top - 2f * u
        val bottom = post.text.bottom + 2f * u
        val begin = if (post.startsAbove) {
            listOf(Offset(margin + 0.8f * u, top), Offset(margin, top + 26f * u))
        } else {
            listOf(Offset(margin + 11f * u, top), Offset(margin + 1.5f * u, top + 5f * u), Offset(margin, top + 26f * u))
        }
        val finish = if (post.goesOnBelow) {
            listOf(Offset(margin - 0.6f * u, bottom - 26f * u), Offset(margin + 0.6f * u, bottom))
        } else {
            listOf(Offset(margin - 0.6f * u, bottom - 26f * u), Offset(margin + 2f * u, bottom - 5f * u), Offset(margin + 12f * u, bottom))
        }
        val points = begin + Offset(margin + 1.2f * u, (top + bottom) / 2f) + finish
        return HandStroke(smooth(points), width = 3.6f * u, seed = 5, shake = 0.05f)
    }

    private companion object {
        const val ROW_TAKES = 380f
    }
}

/**
 * What the pencil makes of [post] once the verdict is there. What a machine wrote is crossed out, what a
 * person wrote is ticked, what the two wrote together gets a wavy line down the side, and [word] is the
 * verdict on all of it, which never ends up outside [page]. When the text is not a mixture there are no
 * [parts] to tell apart, and one mark does for all of it.
 */
internal class VerdictMarks(
    post: PostOnScreen,
    page: Rect,
    label: SlopLabel,
    parts: List<MarkedPart>,
    word: String,
    private val u: Float,
) {
    /** All of the marks, in the order they are made. */
    val writing = Writing(pace = 0.95f * u, lift = 42f)

    /** Where the word is, which is also what there is to tap. */
    val word: Rect

    init {
        this.word = wordArea(word, post, page, u)
        val text = post.text
        when (label) {
            SlopLabel.AI -> writing.add(listOf(strike(text)), speed = 3.4f)
            SlopLabel.HUMAN -> {
                val tall = (124f * u).coerceAtMost(text.height)
                writing.add(listOf(tick(Offset(text.right - tall * 0.84f, text.bottom - tall * 0.37f), tall)), speed = 2.2f)
            }

            SlopLabel.ASSISTED -> parts.ifEmpty { listOf(MarkedPart(SlopLabel.ASSISTED, text)) }.forEach(::mark)
        }
        write(word, label)
    }

    private fun mark(part: MarkedPart) = when (part.label) {
        SlopLabel.AI -> writing.add(listOf(strike(part.area)), speed = 3.4f)
        SlopLabel.ASSISTED -> writing.add(listOf(wave(clearOfTheWord(part.area))), speed = 2.6f)
        SlopLabel.HUMAN ->
            writing.add(listOf(tick(clearOfTheWord(part.area).bottomRight + Offset(-30f, -8f) * u, 30f * u)), speed = 1.4f)
    }

    /**
     * As much of [area] as has its right end free for a mark: what is above the word, or when that is next to
     * nothing, what is left of it.
     */
    private fun clearOfTheWord(area: Rect): Rect = when {
        !area.overlaps(word) -> area
        word.top - area.top >= ROOM_FOR_A_MARK * u -> area.copy(bottom = word.top)
        else -> area.copy(right = (word.left - 4f * u).coerceAtLeast(area.left + 40f * u))
    }

    private fun strike(at: Rect): HandStroke {
        val points = listOf(
            Offset(at.left + 12f * u, at.top + 7f * u),
            Offset(at.left + at.width * 0.42f, at.top + at.height * 0.38f),
            Offset(at.left + at.width * 0.80f, at.bottom - (at.height * 0.2f).coerceAtMost(58f * u)),
        )
        return HandStroke(smooth(points), width = 4.8f * u, seed = 2, shake = 0.05f)
    }

    private fun tick(foot: Offset, tall: Float): HandStroke {
        val points = listOf(
            foot + Offset(-0.34f, -0.40f) * tall,
            foot + Offset(-0.12f, -0.12f) * tall,
            foot,
            foot + Offset(0.20f, -0.48f) * tall,
            foot + Offset(0.62f, -1.02f) * tall,
        )
        return HandStroke(smooth(points), width = 5.4f * u, seed = 4, shake = 0.04f)
    }

    private fun wave(at: Rect): HandStroke {
        val x = at.right - 2f * u
        val top = at.top + 5f * u
        val bottom = (at.bottom - 5f * u).coerceAtLeast(top + 12f * u)
        val turns = ((bottom - top) / (13f * u)).toInt().coerceAtLeast(2)
        val points = (0..turns).map { i ->
            val side = if (i % 2 == 0) -1f else 1f
            Offset(x + side * 5.2f * u, mix(top, bottom, i / turns.toFloat()))
        }
        return HandStroke(smooth(points), width = 4.4f * u, seed = 8, shake = 0.03f)
    }

    private fun write(what: String, label: SlopLabel) {
        val s = word.height / WORD_HEIGHT
        val tall = CAPITALS * s
        val tilt = if (label == SlopLabel.AI) -7f else -5f
        val origin = Offset(word.left + WORD_MARGIN * s, word.center.y + s + tall * 0.36f)
        writing.add(lettering(what, origin, tall, weight = 5.6f * s, tilt = tilt))
        if (label == SlopLabel.HUMAN) {
            val points = listOf(
                Offset(word.left + 14f * s, word.center.y + 35f * s),
                Offset(word.center.x, word.center.y + 28f * s),
                Offset(word.right - 10f * s, word.center.y + 25f * s),
            )
            writing.add(listOf(HandStroke(smooth(points), width = 4.4f * s, seed = 6, shake = 0.05f)), speed = 1.6f)
        } else {
            writing.add(listOf(HandStroke(ring(word), width = 4.2f * s, seed = 9)), speed = 2.6f)
        }
    }
}

/**
 * The rubber end of the pencil going over all of [area]. It is a rubber as wide as it has to be to be done in
 * [LASTS] milliseconds, however long the text is.
 */
internal class Rubbing(area: Rect, private val u: Float) {

    private val rows = (area.height / (26f * u)).toInt().coerceIn(2, 11)
    private val width = area.height / rows * 2.4f
    private val corners = (0..rows).map { row ->
        Offset(if (row % 2 == 0) area.left else area.right, mix(area.top, area.bottom, row / rows.toFloat()))
    }

    /** Takes away what has been rubbed out by [t]. */
    fun draw(scope: DrawScope, t: Float) {
        val done = progress(t)
        for (i in 0 until corners.lastIndex) {
            val to = (done - i).coerceAtMost(1f)
            if (to <= 0f) return
            scope.drawLine(Color.Black, corners[i], mix(corners[i], corners[i + 1], to), width, StrokeCap.Round, blendMode = BlendMode.Clear)
        }
    }

    /** How the pencil is held at [t]: the wrong way round. */
    fun held(t: Float): Held {
        val done = progress(t)
        val i = done.toInt().coerceAtMost(corners.lastIndex - 1)
        val rubber = mix(corners[i], corners[i + 1], done - i)
        return Held(rubber + Offset(0.62f, -0.78f) * (PENCIL_LENGTH.value * u), degrees = 128f, lift = 0.2f)
    }

    private fun progress(t: Float) = (t / LASTS).coerceIn(0f, 1f) * corners.lastIndex

    companion object {
        /** How long it takes. */
        const val LASTS = 420f
    }
}

/**
 * Where [word] goes: across the bottom right corner of the text, or as near to it as there is room on [page].
 * On a narrow text it is written smaller.
 */
internal fun wordArea(word: String, post: PostOnScreen, page: Rect, u: Float): Rect {
    val written = widthOf(word, CAPITALS) + 2f * WORD_MARGIN
    val s = u * (page.width * 0.62f / u / written).coerceAtMost(1f)
    val width = written * s
    val height = WORD_HEIGHT * s
    val right = (post.text.right + 8f * u).coerceAtMost(page.right - 8f * u).coerceAtLeast(page.left + 8f * u + width)
    val below = if (post.text.height < LEAST_TO_WRITE_ON * u) height - 6f * u else 14f * u + height * 0.49f
    val bottom = (post.text.bottom + below).coerceAtMost(page.bottom - 10f * u).coerceAtLeast(page.top + 8f * u + height)
    return Rect(right - width, bottom - height, right, bottom)
}

/** How much of a part there has to be to see, in dp, to put a mark at it. */
internal const val LEAST_MARKED = 28f

/** The least height, in dp, that a tick or a wavy line fits in. */
private const val ROOM_FOR_A_MARK = 22f

/** How high a text has to be for the word to go across the end of it. What is less than that, like a title, could not be read any more. */
private const val LEAST_TO_WRITE_ON = 60f

/** How high the capitals of the word are, and how much there is of it with the ring round it, in dp. */
private const val CAPITALS = 58f
private const val WORD_HEIGHT = 90f
private const val WORD_MARGIN = 24f

/** Which way the pencil points while it is on the page. */
internal const val WRITING_DEGREES = 40f
