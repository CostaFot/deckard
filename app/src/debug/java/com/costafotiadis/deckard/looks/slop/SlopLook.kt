package com.costafotiadis.deckard.looks.slop

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.costafotiadis.deckard.looks.AppScreensModel
import com.costafotiadis.deckard.looks.FakePost
import com.costafotiadis.deckard.looks.LookUi
import com.costafotiadis.deckard.looks.PostBounds
import com.costafotiadis.deckard.looks.Stage
import com.costafotiadis.deckard.looks.hit
import com.costafotiadis.deckard.looks.mix
import com.costafotiadis.deckard.looks.ramp
import com.costafotiadis.deckard.looks.shade
import com.costafotiadis.deckard.looks.springy
import com.costafotiadis.deckard.looks.word.flex
import com.costafotiadis.deckard.slop.SlopLabel
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * The word taken at its word. Pink goo clings to the edge of the screen, runs along the top of the post
 * while he waits, and then pours over as much of it as a machine wrote. A person's post is left shining.
 */
object SlopLook : LookUi {

    @Composable
    override fun Tab(stage: Stage) {
        val goo = remember { Goo() }
        Canvas(Modifier.fillMaxSize()) { if (!stage.running) lump(goo, size.height / 2f, 1f, 0f) }
    }

    @Composable
    override fun Overlay(stage: Stage) {
        val goo = remember { Goo() }
        val judged by remember { derivedStateOf { stage.sinceJudged >= 0f } }
        Box(Modifier.fillMaxSize()) {
            Canvas(Modifier.fillMaxSize()) { play(stage, goo) }
            if (judged && stage.bounds != PostBounds.None) Said(stage)
        }
    }

    @Composable
    override fun Setup(model: AppScreensModel) = SlopSetup(model)

    @Composable
    override fun Settings(model: AppScreensModel) = SlopSettings(model)
}

/** What is written on goo, and what is written on nothing. */
internal val Wine = Color(0xFF4A0A2A)
internal val Pink = Color(0xFFF06BA8)

/** Where along the post each run of goo is, as a share of its width, how far it gets, and how thick it is, in dp. */
private val runs = listOf(
    Triple(0.045f, 22f, 6.5f),
    Triple(0.13f, 46f, 8.5f),
    Triple(0.235f, 14f, 6f),
    Triple(0.36f, 33f, 7.5f),
    Triple(0.47f, 9f, 6f),
    Triple(0.60f, 27f, 7f),
    Triple(0.715f, 58f, 9f),
    Triple(0.815f, 18f, 6.5f),
    Triple(0.945f, 36f, 7.5f),
)

/** What hangs on the edge between two checks, [out] of 1 of it. */
private fun DrawScope.lump(goo: Goo, middle: Float, out: Float, seconds: Float) {
    val u = density
    val x = mix(-26f, 0f, out) * u
    goo.draw(
        this,
        Rect(x - 40f * u, middle - 40f * u, x + 6f * u, middle + 18f * u),
        listOf(
            Drip(x + 4f * u, middle - 22f * u, 10f * u, 9f * u),
            Drip(x + 8f * u, middle + 6f * u, 32f * u, 6.5f * u),
        ),
        seconds,
        round = 8f,
    )
}

/** The part of the post a machine wrote, or nothing at all. */
internal fun slopped(post: FakePost, bounds: PostBounds, u: Float, right: Float): Rect? {
    if (post.label == SlopLabel.HUMAN) return null
    val written = post.passages.indices.filter { post.passages[it].byMachine }.mapNotNull { bounds.passages.getOrNull(it) }
    val top = written.minOfOrNull { it.top } ?: bounds.text.top
    val bottom = written.maxOfOrNull { it.bottom } ?: bounds.text.bottom
    return Rect(6f * u, top - 9f * u, right - 6f * u, bottom + 8f * u)
}

private fun DrawScope.play(stage: Stage, goo: Goo) {
    val u = density
    val t = stage.now
    val seconds = t / 1_000f
    val middle = size.height / 2f
    val text = stage.bounds.text
    val closing = stage.closedAt != Stage.NEVER && stage.sinceClosed >= 0f
    val away = if (closing) ramp(stage.sinceClosed, 0f, 520f) else 0f

    if (closing) lump(goo, middle, springy(stage.sinceClosed, 420f, stiffness = 14f, damping = 9f), seconds)
    if (stage.sinceFound < 0f) {
        searching(goo, t, middle, seconds)
        return
    }

    val left = 6f * u
    val right = size.width - 6f * u
    val lipTop = text.top - 13f * u
    val spread = ramp(stage.sinceFound, 40f, 520f)
    val leaves = ramp(stage.sinceFound, 0f, 260f)
    if (leaves < 1f) {
        lump(goo, middle, 1f - leaves, seconds)
    }
    val lip = Rect(left - 20f * u, lipTop, mix(left, right, spread), lipTop + mix(4f, 12f, ramp(stage.sinceFound, 300f, 700f)) * u)
    val covered = slopped(stage.post, stage.bounds, u, size.width)
    val waiting = stage.sinceFound.coerceAtMost(2_400f)
    val beads = runs.map { (at, far, thick) ->
        val x = mix(left, right, at)
        val on = ramp(stage.sinceFound, 120f + at * 420f, 500f)
        val swell = 5f + (3.5f + far * 0.16f) * (waiting / 2_400f) + 2f * sin(seconds * 3f + at * 9f)
        Drip(x, lipTop + 5f * u, swell * on * u, thick * 0.72f * on * u)
    }
    if (covered == null) {
        val back = ramp(stage.sinceJudged, 0f, 420f)
        if (back < 1f) {
            val drawnIn = Rect(lip.left, lip.top, mix(lip.right, lip.left - 20f * u, back), lip.bottom)
            goo.draw(this, drawnIn, beads.filter { it.x < drawnIn.right }.map { it.copy(length = it.length * (1f - back)) }, seconds, round = 7f)
        }
        shine(stage)
        return
    }
    val pour = ramp(stage.sinceJudged, 0f, 780f)
    val top = mix(lip.top, covered.top, ramp(stage.sinceJudged, 140f, 700f))
    val more = if (stage.openedAt == Stage.NEVER) 0f else ramp(stage.sinceOpened, 0f, 300f)
    val floor = maxOf(covered.bottom, covered.top + (108f + 76f * more) * u)
    val bottom = mix(lip.bottom, floor, pour)
    val pool = Rect(mix(lip.left, left, pour), top + away * size.height, right, bottom + away * size.height)
    val hanging = runs.mapIndexed { i, (at, far, thick) ->
        val ahead = sin(pour * PI.toFloat()) * (18f + far * 0.5f)
        val rest = far * ramp(stage.sinceJudged, 420f + i * 40f, 1_500f) + 1.8f * sin(seconds * 0.9f + i)
        val swell = beads[i].length * (1f - pour)
        Drip(mix(left, right, at), pool.bottom - 6f * u, swell + (ahead + rest + 5f * pour) * u, mix(beads[i].radius, thick * u, pour))
    }
    val readable = covered.top + (88f + 90f * more) * u
    goo.draw(this, pool, hanging, seconds, round = mix(7f, 17f, pour), clear = 0.17f, clearFrom = readable)
}

/** One lump that comes off the edge and slides up and down it, looking for something to land on. */
private fun DrawScope.searching(goo: Goo, t: Float, middle: Float, seconds: Float) {
    val u = density
    val slide = ramp(t, 160f, 420f) - 2f * ramp(t, 620f, 460f) + 1f * ramp(t, 1_120f, 280f)
    val fast = abs(ramp(t + 40f, 160f, 420f) - ramp(t, 160f, 420f) + ramp(t + 40f, 620f, 460f) - ramp(t, 620f, 460f)) * 160f
    val y = middle - slide * 130f * u
    val out = 1f + 0.35f * springy(t, 60f)
    goo.draw(
        this,
        Rect(-40f * u, y - (30f + fast) * u, 5f * u * out, y + (30f + fast) * u),
        listOf(
            Drip(5f * u, y - 9f * u, 12f * u, 13f * out * u),
            Drip(5f * u, middle, (y - middle) * 0.6f, 4f * u),
        ).take(if (y > middle) 2 else 1),
        seconds,
        round = 9f,
    )
}

/** Light running over a clean pane, and a couple of glints where it caught. */
private fun DrawScope.shine(stage: Stage) {
    val u = density
    val area = stage.bounds.whole
    val sweep = ramp(stage.sinceJudged, 240f, 900f)
    if (sweep > 0f && sweep < 1f) {
        clipRect(area.left, area.top, area.right, area.bottom) {
            val x = mix(-160f * u, area.right + 160f * u, sweep)
            val glow = Color(0xFF8FD3FF)
            drawRect(
                Brush.linearGradient(
                    0f to glow.copy(alpha = 0f),
                    0.42f to glow.copy(alpha = 0.34f),
                    0.5f to Color.White.copy(alpha = 0.75f),
                    0.58f to glow.copy(alpha = 0.34f),
                    1f to glow.copy(alpha = 0f),
                    start = Offset(x - 75f * u, area.top),
                    end = Offset(x + 75f * u, area.top + 60f * u),
                ),
                area.topLeft,
                area.size,
            )
        }
    }
}

/** A four-pointed glint. */
internal fun DrawScope.glint(at: Offset, r: Float, color: Color) {
    val star = Path().apply {
        moveTo(at.x, at.y - r)
        quadraticTo(at.x + r * 0.13f, at.y - r * 0.13f, at.x + r, at.y)
        quadraticTo(at.x + r * 0.13f, at.y + r * 0.13f, at.x, at.y + r)
        quadraticTo(at.x - r * 0.13f, at.y + r * 0.13f, at.x - r, at.y)
        quadraticTo(at.x - r * 0.13f, at.y - r * 0.13f, at.x, at.y - r)
        close()
    }
    drawPath(star, color)
}

/** The number, on the goo or on the clean pane, and the rest of it once that is tapped. */
@Composable
private fun Said(stage: Stage) {
    val u = LocalDensity.current.density
    val opened by remember { derivedStateOf { stage.openedAt != Stage.NEVER } }
    val post = stage.post
    val width = with(LocalDensity.current) { (stage.bounds.whole.width).toDp() }
    val covered = slopped(post, stage.bounds, u, stage.bounds.whole.right)
    val screen = LocalWindowInfo.current.containerSize.height
    if (covered == null) {
        Clean(stage)
        return
    }
    Column(
        Modifier
            .offset { IntOffset((covered.left + 20f * u).roundToInt(), (covered.top + 17f * u).roundToInt()) }
            .width(width - 52.dp)
            .graphicsLayer {
                val on = ramp(stage.sinceJudged, 420f, 260f)
                alpha = on
                translationY = (1f - springy(stage.sinceJudged, 420f, stiffness = 15f, damping = 9f)) * -22f * u +
                    (if (stage.closedAt == Stage.NEVER) 0f else ramp(stage.sinceClosed, 0f, 520f) * screen)
            }
            .hit(stage, "goo") { stage.toggleDetails() },
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = "${post.machine}% slop",
            color = Wine,
            fontSize = 53.sp,
            lineHeight = 56.sp,
            fontFamily = flex(900, 112f),
            letterSpacing = (-1.8).sp,
            style = TextStyle(shadow = Shadow(Color(0xCCFFC9E0), Offset(0f, 1.5f * u), 1f)),
        )
        if (opened) Rest(stage, Wine, Color(0xFFFFD3E6))
    }
}

@Composable
private fun Clean(stage: Stage) {
    val u = LocalDensity.current.density
    val opened by remember { derivedStateOf { stage.openedAt != Stage.NEVER } }
    val name = stage.bounds.name
    fun leaving() = if (stage.closedAt == Stage.NEVER) 1f else 1f - ramp(stage.sinceClosed, 0f, 200f)
    if (opened) {
        Box(
            Modifier
                .offset { IntOffset((14f * u).roundToInt(), (name.center.y + 25f * u).roundToInt()) }
                .graphicsLayer {
                    val on = springy(stage.sinceOpened, 0f, stiffness = 17f, damping = 12f) * leaving()
                    transformOrigin = TransformOrigin(0.5f, 0f)
                    scaleX = on
                    scaleY = on
                }
                .pane(22f)
                .padding(18.dp),
        ) { Rest(stage, Sky, SkyPale, bye = "Done") }
    }
    Row(
        modifier = Modifier
            .offset { IntOffset((name.right + 10f * u).roundToInt(), (name.center.y - 16f * u).roundToInt()) }
            .graphicsLayer {
                val on = springy(stage.sinceJudged, 520f, stiffness = 16f, damping = 9f) * leaving()
                scaleX = on
                scaleY = on
            }
            .pane(16f)
            .hit(stage, "clean") { stage.toggleDetails() }
            .padding(start = 10.dp, end = 13.dp, top = 5.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Canvas(Modifier.size(17.dp)) {
            val turn = 0.82f + 0.18f * sin(stage.now / 260f)
            glint(Offset(size.width * 0.42f, size.height * 0.56f), size.width * 0.46f * turn, Shine)
            glint(Offset(size.width * 0.86f, size.height * 0.18f), size.width * 0.22f * (1.6f - turn), Shine)
        }
        Text("0% slop", color = Sky, fontSize = 16.sp, lineHeight = 21.sp, fontFamily = flex(850, 108f), letterSpacing = (-0.3).sp)
    }
}

private val Sky = Color(0xFF0B4A72)
private val SkyPale = Color(0xFFE1F1FB)
private val Shine = Color(0xFF1E9BE0)

/** Glass: white, with an edge that shows on white. */
private fun Modifier.pane(round: Float): Modifier = drawBehind {
    val shape = Path().apply { addRoundRect(RoundRect(Rect(Offset.Zero, size), CornerRadius(round * density))) }
    shade(shape, blur = 9f, down = 2.5f, alpha = 52)
    drawPath(shape, Color.White)
    drawPath(shape, Color(0xFFBFE1F5), style = Stroke(1.2f * density))
}

@Composable
private fun Rest(stage: Stage, ink: Color, chip: Color, bye: String = "Wipe it off") {
    val post = stage.post
    Column(Modifier.graphicsLayer { alpha = ramp(stage.sinceOpened, 160f, 220f) }, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = "Pangram 4.0, ${post.words} words, ${post.confidence.lowercase()} confidence",
            color = ink,
            fontSize = 14.5.sp,
            lineHeight = 19.sp,
            fontFamily = flex(600),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Blob("Full analysis", ink, chip, Modifier.hit(stage, "h analysis") {})
            Blob("Copy link", ink, chip, Modifier.hit(stage, "i copy") {})
            Blob(bye, ink, chip, Modifier.hit(stage, "j wipe") { stage.close() })
        }
    }
}

@Composable
internal fun Blob(text: String, ink: Color, chip: Color, modifier: Modifier = Modifier) {
    Box(modifier.clip(CircleShape).background(chip).padding(horizontal = 14.dp, vertical = 10.dp)) {
        Text(text, color = ink, fontSize = 14.5.sp, lineHeight = 18.sp, fontFamily = flex(750))
    }
}
