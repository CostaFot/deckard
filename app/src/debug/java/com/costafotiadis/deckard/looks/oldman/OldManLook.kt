package com.costafotiadis.deckard.looks.oldman

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.costafotiadis.deckard.R
import com.costafotiadis.deckard.looks.AppScreensModel
import com.costafotiadis.deckard.looks.FOUND_AT
import com.costafotiadis.deckard.looks.LookUi
import com.costafotiadis.deckard.looks.Stage
import com.costafotiadis.deckard.looks.hit
import com.costafotiadis.deckard.looks.mix
import com.costafotiadis.deckard.looks.ramp
import com.costafotiadis.deckard.looks.shade
import com.costafotiadis.deckard.looks.springy
import com.costafotiadis.deckard.slop.SlopLabel
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/** The type he speaks in, which is also the one the site is set in. */
@OptIn(ExperimentalTextApi::class)
fun bricolage(weight: Int, wide: Float = 100f) = FontFamily(
    Font(
        R.font.looks_bricolage,
        weight = FontWeight(weight),
        variationSettings = FontVariation.Settings(FontVariation.weight(weight), FontVariation.width(wide)),
    ),
)

/**
 * Deckard himself, drawn. The tip of his hat is the tab; he leans in to look for the post, climbs up
 * behind it to read it over the top edge, and his face, his hat and what he says are the verdict. He
 * stands on what is above the post, so the post stays readable.
 */
object OldManLook : LookUi {

    @Composable
    override fun Tab(stage: Stage) {
        Canvas(Modifier.fillMaxSize()) {
            if (!stage.running) hatAlone(hatAtEdge(density, size.height / 2f, 0f), HAT_UNIT * density, turn = 90f)
        }
    }

    @Composable
    override fun Overlay(stage: Stage) {
        val judged by remember { derivedStateOf { stage.sinceJudged >= 60f } }
        val waiting by remember { derivedStateOf { stage.sinceFound >= 620f && stage.sinceJudged < 160f } }
        Box(Modifier.fillMaxSize()) {
            Canvas(Modifier.fillMaxSize()) { play(stage) }
            if (waiting) Waiting(stage)
            if (judged) Remark(stage) { stage.sinceJudged }
        }
    }

    @Composable
    override fun Setup(model: AppScreensModel) = OldManSetup(model)

    @Composable
    override fun Settings(model: AppScreensModel) = OldManSettings(model)
}

private const val HAT_UNIT = 0.62f
private const val UNIT = 0.68f
internal const val STANDS_AT = 78f

private fun hatAtEdge(u: Float, middle: Float, pulled: Float) =
    Offset((-108f - pulled * 60f) * HAT_UNIT * u, middle)

/** How far out of 1 he is into a blink; he blinks every few seconds and never twice in the same rhythm. */
private fun blink(t: Float): Float {
    val at = (t % 3_100f)
    val f = maxOf(1f - abs(at - 1_900f) / 85f, 1f - abs(at - 2_870f) / 85f)
    return f.coerceIn(0f, 1f)
}

/**
 * All of him, from the edge of the screen to the top of the post and back. His eyes go along the lines while
 * he reads, or stay on [watched] when there is something to watch.
 */
internal fun DrawScope.play(stage: Stage, watched: Offset? = null) {
    val u = density
    val t = stage.now
    val unit = UNIT * u
    val middle = size.height / 2f
    val ledge = stage.bounds.whole.top
    val closing = stage.closedAt != Stage.NEVER && stage.sinceClosed >= 0f

    val tucked = ramp(t, 0f, 150f)
    if (tucked < 1f) hatAlone(hatAtEdge(u, middle, tucked), HAT_UNIT * u, turn = 90f)

    if (t in 130f..LEAVES_THE_EDGE) {
        val inwards = springy(t, 150f, stiffness = 12f, damping = 9f)
        val out = ramp(stage.sinceFound, 0f, 170f)
        val glance = searching(t)
        wizard(
            at = Offset(mix(-120f, 38f, inwards - out) * u, middle + sin(t / 300f) * 2f * u),
            unit = unit * 1.12f,
            mood = Mood.Looking.copy(lookX = glance.x, lookY = glance.y).blinking(if (t > 900f) 0f else blink(t + 1_230f)),
            turn = mix(-20f, 14f, inwards),
        )
    }

    if (stage.sinceFound >= 200f) {
        val up = springy(stage.sinceFound, 210f, stiffness = 15f, damping = 9f)
        val duck = sin(ramp(stage.sinceJudged, -20f, 200f) * PI.toFloat()) * 12f
        val stand = springy(stage.sinceJudged, 110f, stiffness = 15f, damping = 8f)
        val down = if (closing) ramp(stage.sinceClosed, 80f, 260f) else 0f
        val shown = mix(mix(-170f, 21f, up), 66f, stand) - duck
        val reading = watched?.let { towards(it, Offset(STANDS_AT * u, ledge - 30f * u)) } ?: eyes(stage.sinceFound)
        val waiting = Mood.Reading.copy(lookX = reading.x, lookY = reading.y)
        val judged = waiting.towards(Mood.of(stage.post.label), ramp(stage.sinceJudged, 90f, 200f))
        val mood = if (watched == null) judged else judged.copy(lookX = reading.x, lookY = reading.y)
        wizard(
            at = Offset(STANDS_AT * u, ledge - (shown - down * 240f) * unit),
            unit = unit,
            mood = mood.blinking(blink(t)),
            turn = sin(t / 900f) * 1.4f + stand * -2f,
            ledge = ledge,
            grip = ramp(stage.sinceFound, 330f, 160f) * (1f - ramp(down, 0f, 0.6f)),
        )
    }
    if (closing) {
        val back = springy(stage.sinceClosed, 300f, stiffness = 14f, damping = 9f)
        hatAlone(hatAtEdge(u, middle, 1f - back), HAT_UNIT * u, turn = 90f)
    }
}

private const val LEAVES_THE_EDGE = FOUND_AT + 175f

/** Up, down, across: the eyes of somebody who has lost his place. */
private fun searching(t: Float): Offset {
    val stops = listOf(Offset(0.9f, -0.7f), Offset(0.6f, 0.9f), Offset(1f, 0f), Offset(0.8f, -0.9f), Offset(0.9f, 0.5f))
    val at = ((t - 250f) / 260f).coerceAtLeast(0f)
    val i = at.toInt().coerceAtMost(stops.size - 1)
    val next = stops[(i + 1).coerceAtMost(stops.size - 1)]
    val f = ramp(at - i, 0.55f, 0.4f)
    return Offset(mix(stops[i].x, next.x, f), mix(stops[i].y, next.y, f))
}

/** Which way to look from [face] to see [target], both in pixels. */
private fun DrawScope.towards(target: Offset, face: Offset): Offset {
    val far = 170f * density
    return Offset(((target.x - face.x) / far).coerceIn(-1f, 1f), ((target.y - face.y) / far).coerceIn(-1f, 1f))
}

/** Left to right along a line, back, and a little further down each time. */
private fun eyes(t: Float): Offset {
    val line = (t - 500f).coerceAtLeast(0f) / 430f
    val f = line - line.toInt()
    val x = if (f < 0.84f) mix(-0.9f, 0.95f, f / 0.84f) else mix(0.95f, -0.9f, (f - 0.84f) / 0.16f)
    return Offset(x, 0.45f + 0.09f * (line.toInt() % 6))
}

/** How what he says is dressed. */
internal class Speech(val paper: Color, val ink: Color, val muted: Color, val edge: Color, val chip: Color)

@Composable
internal fun speech(): Speech = if (isSystemInDarkTheme()) {
    Speech(Color(0xFF23283D), Color(0xFFF1F2F8), Color(0xFFA9B0C9), Color(0xFFFFFFFF), Color(0xFF333A57))
} else {
    Speech(Color(0xFFFFFFFF), Color(0xFF1C2036), Color(0xFF636A85), Color(0xFFFFFFFF), Color(0xFFE9ECF6))
}

private val TAIL = 13.dp

/** A bubble whose tail comes out low on the left, where he is. */
internal fun DrawScope.bubble(speech: Speech, round: Float = 22f, tailUp: Float = 34f) {
    val u = density
    val left = TAIL.toPx()
    val box = Path().apply { addRoundRect(RoundRect(Rect(left, 0f, size.width, size.height), CornerRadius(round * u))) }
    val foot = size.height - tailUp * u
    val tail = Path().apply {
        moveTo(left + 2f * u, foot - 13f * u)
        quadraticTo(left - 2f * u, foot - 2f * u, 0.8f * u, foot + 6f * u)
        quadraticTo(left * 0.6f, foot + 9f * u, left + 6f * u, foot + 7f * u)
        close()
    }
    val whole = Path().apply { op(box, tail, PathOperation.Union) }
    shade(whole, blur = 14f, down = 5f, alpha = 70)
    drawPath(whole, speech.edge, style = Stroke(5f * u, join = StrokeJoin.Round))
    drawPath(whole, speech.paper)
}

/**
 * Puts the bottom of this on [y] pixels down the screen, however tall it turns out, and lets it hang lower
 * when it would otherwise go off the top.
 */
private fun Modifier.standingOn(x: Float, y: Float): Modifier = layout { measurable, constraints ->
    val placed = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
    val top = (y - placed.height).coerceAtLeast(ROOF.toPx())
    layout(constraints.maxWidth, constraints.maxHeight) { placed.place(x.toInt(), top.toInt()) }
}

private val ROOF = 52.dp

@Composable
private fun Waiting(stage: Stage) {
    val speech = speech()
    val u = LocalDensity.current.density
    Box(
        Modifier
            .standingOn((STANDS_AT + 60f) * u, stage.bounds.whole.top - 20f * u)
            .graphicsLayer {
                val on = springy(stage.sinceFound, 620f, stiffness = 16f, damping = 11f) * (1f - ramp(stage.sinceJudged, -40f, 160f))
                transformOrigin = TransformOrigin(0f, 0.8f)
                scaleX = on
                scaleY = on
            }
            .drawBehind { bubble(speech, round = 19f, tailUp = 14f) }
            .padding(start = TAIL),
    ) {
        Canvas(Modifier.padding(horizontal = 16.dp, vertical = 14.dp).height(10.dp).fillMaxWidth(0.13f)) {
            repeat(3) { i ->
                val beat = 0.5f + 0.5f * sin(stage.now / 150f - i * 0.9f)
                drawCircle(
                    speech.muted.copy(alpha = 0.4f + 0.6f * beat),
                    3.4f * u,
                    Offset(size.width * (0.14f + 0.36f * i), size.height / 2f - (beat - 0.5f) * 4f * u),
                )
            }
        }
    }
}

/**
 * What he says about it, and the rest of the verdict once that is tapped. [since] is how long ago he opened
 * his mouth.
 */
@Composable
internal fun Remark(stage: Stage, since: () -> Float) {
    val speech = speech()
    val post = stage.post
    val mood = Mood.of(post.label)
    val u = LocalDensity.current.density
    val opened by remember { derivedStateOf { stage.sinceOpened >= 0f } }
    Box(
        Modifier
            .standingOn((STANDS_AT + 60f) * u, stage.bounds.whole.top - 14f * u)
            .graphicsLayer {
                val on = springy(since(), 190f, stiffness = 15f, damping = 10f)
                val off = if (stage.closedAt == Stage.NEVER) 0f else ramp(stage.sinceClosed, 0f, 160f)
                transformOrigin = TransformOrigin(0f, 0.8f)
                scaleX = on * (1f - off)
                scaleY = on * (1f - off)
            }
            .drawBehind { bubble(speech) }
            .padding(start = TAIL)
            .widthIn(max = 246.dp)
            .hit(stage, "remark") { stage.toggleDetails() },
    ) {
        Column(Modifier.padding(start = 16.dp, end = 14.dp, top = 13.dp, bottom = 13.dp)) {
            Text(
                text = post.remark,
                color = speech.ink,
                fontSize = 18.5.sp,
                fontFamily = bricolage(700),
                style = TextStyle(lineHeight = 22.5.sp, lineBreak = LineBreak.Heading),
            )
            Spacer(Modifier.height(9.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.clip(CircleShape).background(mood.hat).padding(horizontal = 11.dp, vertical = 3.dp)) {
                    Text(post.word, color = Color.White, fontSize = 14.sp, lineHeight = 19.sp, fontFamily = bricolage(750))
                }
                Text("${post.human}% human", color = speech.muted, fontSize = 14.5.sp, fontFamily = bricolage(500))
            }
            if (opened) More(stage, speech)
        }
    }
}

@Composable
private fun More(stage: Stage, speech: Speech) {
    val post = stage.post
    Column(
        Modifier
            .layout { measurable, constraints ->
                val placed = measurable.measure(constraints)
                val on = ramp(stage.sinceOpened, 0f, 260f)
                layout(placed.width, (placed.height * on).toInt()) { placed.place(0, 0) }
            }
            .graphicsLayer { alpha = ramp(stage.sinceOpened, 140f, 200f) },
    ) {
        Spacer(Modifier.height(13.dp))
        Row(Modifier.fillMaxWidth().height(12.dp).clip(CircleShape), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            if (post.human > 0) Box(Modifier.weight(post.human.toFloat()).fillMaxHeight().background(Mood.of(SlopLabel.HUMAN).hat))
            if (post.machine > 0) Box(Modifier.weight(post.machine.toFloat()).fillMaxHeight().background(Mood.of(SlopLabel.AI).hat))
        }
        Text(
            text = "Pangram 4.0 read ${post.words} words. ${post.confidence} confidence.",
            color = speech.muted,
            fontSize = 13.5.sp,
            lineHeight = 18.sp,
            fontFamily = bricolage(450),
            modifier = Modifier.padding(top = 9.dp),
        )
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Word("Full analysis", speech, Modifier.hit(stage, "analysis") {})
            Word("Copy link", speech, Modifier.hit(stage, "copy") {})
        }
        Word("Off you go", speech, Modifier.padding(top = 6.dp).hit(stage, "away") { stage.close() })
    }
}

@Composable
private fun Word(text: String, speech: Speech, modifier: Modifier = Modifier) {
    Box(modifier.clip(CircleShape).background(speech.chip).padding(horizontal = 13.dp, vertical = 8.dp)) {
        Text(text, color = speech.ink, fontSize = 14.sp, lineHeight = 18.sp, fontFamily = bricolage(650))
    }
}
