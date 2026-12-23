package com.costafotiadis.deckard.looks.pencil

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.sp
import com.costafotiadis.deckard.R
import com.costafotiadis.deckard.looks.AppScreensModel
import com.costafotiadis.deckard.looks.FakePost
import com.costafotiadis.deckard.looks.LookUi
import com.costafotiadis.deckard.looks.PostBounds
import com.costafotiadis.deckard.looks.Stage
import com.costafotiadis.deckard.looks.hit
import com.costafotiadis.deckard.looks.mix
import com.costafotiadis.deckard.looks.ramp
import com.costafotiadis.deckard.slop.SlopLabel
import kotlin.math.PI
import kotlin.math.sin

/** The one red he marks everything in. It reads on white and on black, so it never has to know which. */
val PencilRed = Color(0xFFE23B2C)

/** The hand everything longer than a word is written in. */
val Handwriting = FontFamily(Font(R.font.looks_mynerve))

/**
 * He marks the post the way a teacher marks homework: a bracket down the side of what he is reading, the
 * tip of the pencil following the lines, and then a word across the corner. Tapping the word puts a slip
 * of paper on the page with the rest of it.
 */
object PencilLook : LookUi {

    @Composable
    override fun Tab(stage: Stage) {
        val stamp = barrelStamp()
        Canvas(Modifier.fillMaxSize()) {
            if (stage.running) return@Canvas
            pencil(tip = home(density, size.height / 2f), degrees = HOME_DEGREES, stamp = stamp)
        }
    }

    @Composable
    override fun Overlay(stage: Stage) {
        val density = LocalDensity.current.density
        val stamp = barrelStamp()
        val grain = remember { Grain(seed = 11, miss = 0.36f) }
        val marks = remember(stage.bounds, stage.post) { Marks(stage.bounds, stage.post, density) }
        val judged by remember { derivedStateOf { stage.sinceJudged >= 0f } }
        val opened by remember { derivedStateOf { stage.sinceOpened >= 0f } }

        Box(Modifier.fillMaxSize()) {
            Canvas(Modifier.fillMaxSize()) {
                grain.grained(this, Rect(Offset.Zero, size)) {
                    marks.reading.draw(this, stage.sinceFound, PencilRed)
                    marks.verdict.draw(this, stage.sinceJudged, PencilRed)
                    marks.rubbing.draw(this, stage.sinceClosed, Color.Black, BlendMode.Clear)
                }
                val held = marks.pencil(stage, size.height)
                pencil(held.tip, held.degrees, held.lift, stamp)
            }
            if (judged) {
                val area = marks.word
                with(LocalDensity.current) {
                    Box(
                        Modifier
                            .offset { IntOffset(area.left.toInt(), area.top.toInt()) }
                            .size(area.width.toDp(), area.height.toDp())
                            .hit(stage, "word") { stage.toggleDetails() },
                    )
                }
            }
            if (opened) Slip(stage)
        }
    }

    @Composable
    override fun Setup(model: AppScreensModel) = PencilSetup(model)

    @Composable
    override fun Settings(model: AppScreensModel) = PencilSettings(model)
}

private const val HOME_DEGREES = -3f

private fun home(u: Float, middle: Float) = Offset((25f - PENCIL_LENGTH) * u, middle + 2f * u)

/** The gold lettering down the side of the pencil. */
@Composable
fun barrelStamp() = rememberTextMeasurer().measure(
    text = "DECKARD  2B",
    style = TextStyle(
        color = Color(0xFFF7DDA6),
        fontSize = 6.6.sp,
        letterSpacing = 1.2.sp,
        fontWeight = FontWeight.SemiBold,
        fontFamily = FontFamily.SansSerif,
    ),
)

/** Where the pencil is: its tip, which way it leans, how far off the page it is held, and how big it is. */
internal class Held(val tip: Offset, val degrees: Float, val lift: Float, val size: Float = 1f)

/** Every mark one verdict takes, laid out against the post it is about. */
internal class Marks(bounds: PostBounds, post: FakePost, private val u: Float) {

    private val text = bounds.text

    /** The bracket down the side of what he found. */
    val reading = Writing(pixelsPerMilli = 1.7f * u, lift = 90f)

    /** The word, and what goes with it. */
    val verdict = Writing(pixelsPerMilli = 0.95f * u, lift = 42f)

    /** The rubber going over all of it. */
    val rubbing = Writing(pixelsPerMilli = 9f * u, lift = 0f)

    /** The word and the ring round it, which is what there is to tap. */
    var word: Rect = Rect.Zero
        private set

    init {
        reading.add(listOf(bracket()), speed = 1.2f)
        when (post.label) {
            SlopLabel.AI -> {
                verdict.add(listOf(strike(text)), speed = 3.4f)
                write("Slop", tilt = -7f, ringed = true)
            }

            SlopLabel.ASSISTED -> {
                val passages = bounds.passages.ifEmpty { listOf(text) }
                post.passages.zip(passages).forEach { (passage, at) ->
                    if (passage.byMachine) {
                        verdict.add(listOf(strike(at)), speed = 3.4f)
                    } else {
                        verdict.add(listOf(tick(Offset(at.right - 30f * u, at.bottom - 8f * u), 30f * u)), speed = 1.4f)
                    }
                }
                write("Mixed", tilt = -5f, ringed = true)
            }

            SlopLabel.HUMAN -> {
                verdict.add(listOf(tick(Offset(text.right - 104f * u, text.bottom - 46f * u), 124f * u)), speed = 2.2f)
                write("Human", tilt = -5f, ringed = false)
            }
        }
        rubbing.add(listOf(scrub()))
    }

    private fun bracket(): HandStroke {
        val margin = text.left - 7f * u
        val top = text.top - 2f * u
        val bottom = text.bottom + 2f * u
        return HandStroke(
            handPath(
                listOf(
                    Offset(margin + 11f * u, top),
                    Offset(margin + 1.5f * u, top + 5f * u),
                    Offset(margin, top + 26f * u),
                    Offset(margin + 1.2f * u, (top + bottom) / 2f),
                    Offset(margin - 0.6f * u, bottom - 26f * u),
                    Offset(margin + 2f * u, bottom - 5f * u),
                    Offset(margin + 12f * u, bottom),
                ),
            ),
            width = 3.6f * u,
            seed = 5,
            shake = 0.05f,
        )
    }

    private fun strike(at: Rect) = HandStroke(
        handPath(
            listOf(
                Offset(at.left + 12f * u, at.top + 7f * u),
                Offset(at.left + at.width * 0.42f, at.top + at.height * 0.38f),
                Offset(at.left + at.width * 0.80f, at.bottom - minOf(58f * u, at.height * 0.2f)),
            ),
        ),
        width = 4.8f * u,
        seed = 2,
        shake = 0.05f,
    )

    private fun tick(foot: Offset, tall: Float) = HandStroke(
        handPath(
            listOf(
                Offset(foot.x - tall * 0.34f, foot.y - tall * 0.40f),
                Offset(foot.x - tall * 0.12f, foot.y - tall * 0.12f),
                Offset(foot.x, foot.y),
                Offset(foot.x + tall * 0.20f, foot.y - tall * 0.48f),
                Offset(foot.x + tall * 0.62f, foot.y - tall * 1.02f),
            ),
        ),
        width = 5.4f * u,
        seed = 4,
        shake = 0.04f,
    )

    private fun write(what: String, tilt: Float, ringed: Boolean) {
        val tall = 58f * u
        val weight = 5.6f * u
        val measured = Lettering(what, Offset.Zero, tall, weight).width
        val centre = Offset(text.right - measured / 2f - 16f * u, text.bottom + 14f * u)
        val lettering = Lettering(what, Offset(centre.x - measured / 2f, centre.y + tall * 0.36f), tall, weight, tilt = tilt)
        word = Rect(
            left = centre.x - measured / 2f - 24f * u,
            top = centre.y - 46f * u,
            right = centre.x + measured / 2f + 24f * u,
            bottom = centre.y + 44f * u,
        )
        verdict.add(lettering.strokes)
        if (ringed) {
            verdict.add(listOf(ringAround(word, 4.2f * u, seed = 9)), speed = 2.6f)
        } else {
            verdict.add(
                listOf(
                    HandStroke(
                        handPath(
                            listOf(
                                Offset(word.left + 14f * u, centre.y + 34f * u),
                                Offset(centre.x, centre.y + 27f * u),
                                Offset(word.right - 10f * u, centre.y + 24f * u),
                            ),
                        ),
                        width = 4.4f * u,
                        seed = 6,
                        shake = 0.05f,
                    ),
                ),
                speed = 1.6f,
            )
        }
    }

    private fun scrub(): HandStroke {
        val top = text.top - 10f * u
        val bottom = word.bottom + 14f * u
        val rows = ((bottom - top) / (26f * u)).toInt().coerceAtLeast(2)
        val points = (0..rows).map { row ->
            val x = if (row % 2 == 0) text.left - 20f * u else text.right + 20f * u
            Offset(x, mix(top, bottom, row / rows.toFloat()))
        }
        return HandStroke(handPath(points), width = 62f * u, seed = 1, shake = 0f, taper = false)
    }

    /** Where the pencil is at any moment of a run, from the edge of the screen and back to it. */
    fun pencil(stage: Stage, height: Float): Held {
        val home = home(u, height / 2f)
        val afterClose = stage.sinceClosed
        if (afterClose >= 0f && stage.closedAt != Stage.NEVER) {
            val held = turnedRound(afterClose)
            val away = ramp(afterClose, rubbing.end, 220f)
            return Held(
                tip = Offset(mix(held.tip.x, home.x, away), mix(held.tip.y, home.y, away)),
                degrees = mix(held.degrees, HOME_DEGREES, away),
                lift = held.lift,
            )
        }
        val leaving = ramp(stage.sinceJudged, verdict.end + 260f, 460f)
        val writing = verdict.tip(stage.sinceJudged)
        val now = when {
            writing != null -> Held(writing.first, WRITING_DEGREES, writing.second)
            stage.sinceFound >= 0f -> following(stage.sinceFound)
            else -> searching(stage.now, height)
        }
        val out = ramp(stage.now, 0f, 420f) * (1f - leaving)
        return Held(
            tip = Offset(mix(home.x, now.tip.x, out), mix(home.y, now.tip.y, out)),
            degrees = mix(HOME_DEGREES, now.degrees, out),
            lift = now.lift * out,
        )
    }

    /**
     * Where the pencil is when nobody holds it: it comes out from under [hand], follows the lines from [t]
     * on, writes what there is to write and goes back. Null while it is put away.
     */
    fun pencil(stage: Stage, t: Float, hand: Offset): Held? {
        if (stage.closedAt != Stage.NEVER && stage.sinceClosed >= 0f) {
            val away = ramp(stage.sinceClosed, rubbing.end - 60f, 160f)
            val held = turnedRound(stage.sinceClosed)
            return if (away < 1f) Held(held.tip, held.degrees, held.lift, 1f - away) else null
        }
        val out = ramp(t, -COMES_OUT_IN, COMES_OUT_IN) * (1f - ramp(stage.sinceJudged, verdict.end + 220f, 380f))
        if (out <= 0f) return null
        val now = verdict.tip(stage.sinceJudged)?.let { Held(it.first, WRITING_DEGREES, it.second) }
            ?: following(t.coerceAtLeast(0f))
        return Held(
            tip = Offset(mix(hand.x, now.tip.x, out), mix(hand.y, now.tip.y, out)),
            degrees = now.degrees,
            lift = mix(1f, now.lift, out),
            size = out,
        )
    }

    /** The rubber end going over the page, [t] after he was sent away. */
    private fun turnedRound(t: Float): Held {
        val rubber = rubbing.tip(t)?.first ?: rubbing.start()
        val reach = PENCIL_LENGTH * u
        return Held(Offset(rubber.x + reach * 0.62f, rubber.y - reach * 0.78f), 128f, 0.2f)
    }

    private fun searching(t: Float, height: Float): Held {
        val sway = sin(t / 340f)
        return Held(
            tip = Offset(text.left + (92f + sway * 54f) * u, height / 2f + sin(t / 230f) * 30f * u - 30f * u),
            degrees = WRITING_DEGREES + sway * 5f,
            lift = 0.8f,
        )
    }

    /** The tip runs along under the lines while he waits for the answer, as anybody reading would. */
    private fun following(t: Float): Held {
        reading.tip(t)?.takeIf { t < reading.end }?.let { return Held(it.first, WRITING_DEGREES, it.second) }
        val since = t - reading.end
        val rows = (text.height / (46f * u)).toInt().coerceIn(2, 9)
        val row = (since / ROW_TAKES).toInt()
        val f = since / ROW_TAKES - row
        fun y(r: Int) = text.top + (r % rows + 0.75f) * text.height / rows
        val from = text.left + 6f * u
        val to = text.right - 40f * u
        val across = ramp(f, 0f, 0.8f)
        val back = ramp(f, 0.8f, 0.2f)
        val start = reading.tip(reading.end)!!.first
        val join = ramp(since, 0f, 160f)
        val x = mix(mix(from, to, across), from, back)
        val line = mix(y(row), y(row + 1), back)
        return Held(
            tip = Offset(mix(start.x, x, join), mix(start.y, line, join)),
            degrees = WRITING_DEGREES,
            lift = 0.28f + 0.3f * sin(back * PI.toFloat()),
        )
    }

    private companion object {
        const val WRITING_DEGREES = 40f
        const val ROW_TAKES = 380f
        const val COMES_OUT_IN = 260f
    }
}
