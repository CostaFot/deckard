package com.costafotiadis.deckard.looks.word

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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.costafotiadis.deckard.R
import com.costafotiadis.deckard.looks.AppScreensModel
import com.costafotiadis.deckard.looks.FakePost
import com.costafotiadis.deckard.looks.LookUi
import com.costafotiadis.deckard.looks.Stage
import com.costafotiadis.deckard.looks.hit
import com.costafotiadis.deckard.looks.mix
import com.costafotiadis.deckard.looks.ramp
import com.costafotiadis.deckard.looks.shade
import com.costafotiadis.deckard.looks.springy
import com.costafotiadis.deckard.slop.SlopLabel
import kotlin.math.PI
import kotlin.math.sin

/** What a machine wrote. */
val Machine = Color(0xFFDB3F2C)

/** What a person wrote. */
val Person = Color(0xFF0F8069)

/** The system's own type at one width and weight. */
@OptIn(ExperimentalTextApi::class)
fun flex(weight: Int, wide: Float = 100f) = FontFamily(
    Font(
        R.font.looks_roboto_flex,
        weight = FontWeight(weight),
        variationSettings = FontVariation.Settings(FontVariation.weight(weight), FontVariation.width(wide)),
    ),
)

/**
 * One word by the author's name and nothing else. It is one small pill the whole way through: it rests
 * at the edge as the tab, comes off it to look, goes and sits by the name, and fills with the verdict.
 * What it fills with is the split itself, so a mixed post is as red as it is machine.
 */
object WordLook : LookUi {

    @Composable
    override fun Tab(stage: Stage) {
        Canvas(Modifier.fillMaxSize()) {
            if (!stage.running) pill(restingAt(density, size.height / 2f), Ink)
        }
    }

    @Composable
    override fun Overlay(stage: Stage) {
        val density = LocalDensity.current.density
        val post = stage.post
        val measurer = rememberTextMeasurer()
        val word = remember(post) {
            measurer.measure(
                post.word,
                TextStyle(color = Color.White, fontSize = 13.sp, fontFamily = flex(700), letterSpacing = 0.1.sp),
            )
        }
        val judged by remember { derivedStateOf { stage.sinceJudged >= 0f } }
        val opened by remember { derivedStateOf { stage.sinceOpened >= 0f } }
        val path = remember(stage.bounds, word) { Journey(stage, word, density) }

        Box(Modifier.fillMaxSize()) {
            Canvas(Modifier.fillMaxSize()) {
                found(stage)
                val at = path.at(size.height)
                val fill = ramp(stage.sinceJudged, 60f, 420f) * (1f - path.leaving)
                val pop = 1f + 0.10f * sin(ramp(stage.sinceJudged, 0f, 420f) * PI.toFloat())
                scale(pop, at.center) {
                    pill(at, Ink)
                    if (fill > 0f) split(at, post, fill)
                    dots(at, stage.now, 1f - ramp(stage.sinceJudged, 0f, 160f), 1f - path.resting)
                    val shown = ramp(stage.sinceJudged, 180f, 240f) * (1f - path.leaving)
                    if (shown > 0f) {
                        drawText(
                            word,
                            topLeft = Offset(at.center.x - word.size.width / 2f, at.center.y - word.size.height / 2f),
                            alpha = shown,
                        )
                    }
                }
            }
            if (judged) {
                val at = path.byName(word.size.width + 20f * density)
                with(LocalDensity.current) {
                    Box(
                        Modifier
                            .offset { IntOffset((at.left - 8f * density).toInt(), (at.top - 12f * density).toInt()) }
                            .size((at.width + 16f * density).toDp(), (at.height + 24f * density).toDp())
                            .hit(stage, "word") { stage.toggleDetails() },
                    )
                }
            }
            if (opened) Details(stage, path.byName(word.size.width + 20f * density))
        }
    }

    @Composable
    override fun Setup(model: AppScreensModel) = WordSetup(model)

    @Composable
    override fun Settings(model: AppScreensModel) = WordSettings(model)
}

private val Ink = Color(0xFF1B1E23)

private fun restingAt(u: Float, middle: Float) = Rect(Offset(3f * u, middle - 26f * u), Size(7f * u, 52f * u))

/** Where the pill is at every moment, from the edge to the name and home again. */
private class Journey(private val stage: Stage, private val word: TextLayoutResult, private val u: Float) {

    /** How far off the name and back towards the edge it is. */
    val leaving: Float get() = if (stage.closedAt == Stage.NEVER) 0f else ramp(stage.sinceClosed, 0f, 420f)

    /** How much it still looks like the tab. */
    val resting: Float get() = maxOf(1f - ramp(stage.now, 0f, 260f), leaving)

    fun byName(width: Float): Rect {
        val name = stage.bounds.name
        return Rect(Offset(name.right + 8f * u, name.center.y - 12f * u), Size(width, 24f * u))
    }

    fun at(height: Float): Rect {
        val rest = restingAt(u, height / 2f)
        val off = springy(stage.now, 0f, stiffness = 14f, damping = 11f)
        val look = Rect(
            Offset(15f * u, height / 2f - 14f * u + sin(stage.now / 210f) * 9f * u * ramp(stage.now, 300f, 300f)),
            Size(46f * u, 28f * u),
        )
        val go = ramp(stage.sinceFound, 0f, 520f)
        val grown = springy(stage.sinceJudged, 0f, stiffness = 20f, damping = 12f)
        val there = byName(mix(40f * u, word.size.width + 20f * u, grown))
        val between = lerp(lerp(rest, look, off), there, go)
        val arc = sin(go * PI.toFloat()) * 46f * u
        val out = between.translate(Offset(arc, 0f))
        return lerp(out, rest, leaving)
    }

    private fun lerp(a: Rect, b: Rect, f: Float) =
        Rect(mix(a.left, b.left, f), mix(a.top, b.top, f), mix(a.right, b.right, f), mix(a.bottom, b.bottom, f))
}

private fun DrawScope.pill(at: Rect, color: Color) {
    val u = density
    val round = CornerRadius(minOf(at.width, at.height) / 2f)
    shade(Path().apply { addRoundRect(RoundRect(at, round)) }, blur = 5f, down = 1.6f, alpha = 70)
    drawRoundRect(color, at.topLeft, at.size, round)
    drawRoundRect(Color.White, at.inflate(0.6f * u).topLeft, at.inflate(0.6f * u).size, round, style = Stroke(1.5f * u))
}

/** The pill filled from the left with as much of each colour as there is of each author. */
private fun DrawScope.split(at: Rect, post: FakePost, fill: Float) {
    val clip = Path().apply { addRoundRect(RoundRect(at, CornerRadius(at.height / 2f))) }
    val person = at.width * post.human / 100f
    clipPath(clip) {
        val reach = at.width * fill
        drawRect(Person, at.topLeft, Size(minOf(person, reach), at.height))
        if (reach > person) drawRect(Machine, Offset(at.left + person, at.top), Size(reach - person, at.height))
    }
}

private fun DrawScope.dots(at: Rect, t: Float, alpha: Float, shown: Float) {
    if (alpha <= 0f || shown <= 0f) return
    val u = density
    repeat(3) { i ->
        val beat = 0.5f + 0.5f * sin(t / 150f - i * 0.9f)
        drawCircle(
            color = Color.White.copy(alpha = alpha * shown * (0.42f + 0.58f * beat)),
            radius = (2.1f + 0.7f * beat) * u,
            center = Offset(at.center.x + (i - 1) * 8.4f * u, at.center.y),
        )
    }
}

/** A line round the post he settled on, there just long enough to be seen. */
private fun DrawScope.found(stage: Stage) {
    val t = stage.sinceFound
    if (t < 0f || t > 1_500f) return
    val u = density
    val shown = ramp(t, 0f, 220f) * (1f - ramp(t, 800f, 600f))
    val at = stage.bounds.whole.inflate(mix(4f, -5f, ramp(t, 0f, 420f)) * u)
    val round = CornerRadius(18f * u)
    drawRoundRect(Color.White.copy(alpha = 0.55f * shown), at.topLeft, at.size, round, style = Stroke(4.5f * u))
    drawRoundRect(Ink.copy(alpha = 0.8f * shown), at.topLeft, at.size, round, style = Stroke(2f * u))
}

/** How the two screens and the details are dressed: the phone's own light and dark. */
internal class Plain(val ground: Color, val card: Color, val ink: Color, val muted: Color, val line: Color, val chip: Color)

@Composable
internal fun plain(): Plain = if (isSystemInDarkTheme()) {
    Plain(
        ground = Color(0xFF0F1113),
        card = Color(0xFF1C1F24),
        ink = Color(0xFFEDEFF1),
        muted = Color(0xFF9DA4AF),
        line = Color(0xFF2B3037),
        chip = Color(0xFF2C3138),
    )
} else {
    Plain(
        ground = Color(0xFFF1F2F5),
        card = Color(0xFFFFFFFF),
        ink = Color(0xFF16181C),
        muted = Color(0xFF5E6672),
        line = Color(0xFFE4E7EB),
        chip = Color(0xFFECEEF2),
    )
}

/** The one sentence the details lead with. */
internal fun sentence(label: SlopLabel): String = when (label) {
    SlopLabel.AI -> "A machine wrote all of it."
    SlopLabel.ASSISTED -> "A person started it, a machine finished it."
    SlopLabel.HUMAN -> "A person wrote all of it."
}

/** What the word opens into: the same split, big enough to read. */
@Composable
private fun Details(stage: Stage, word: Rect) {
    val plain = plain()
    val post = stage.post
    val u = LocalDensity.current.density
    val screen = LocalConfiguration.current.screenWidthDp * u
    val width = 312f * u
    val left = (word.center.x - 74f * u).coerceIn(12f * u, screen - width - 12f * u)
    val caret = word.center.x - left
    Column(
        Modifier
            .offset { IntOffset(left.toInt(), (word.bottom + 3f * u).toInt()) }
            .graphicsLayer {
                val on = springy(stage.sinceOpened, 0f, stiffness = 17f, damping = 13f)
                val off = if (stage.closedAt == Stage.NEVER) 0f else ramp(stage.sinceClosed, 0f, 160f)
                transformOrigin = TransformOrigin(caret / size.width, 0f)
                scaleX = mix(0.3f, 1f, on)
                scaleY = mix(0.3f, 1f, on)
                alpha = ramp(stage.sinceOpened, 0f, 120f) * (1f - off)
            }
            .width(312.dp)
            .drawBehind { popover(plain, caret) }
            .padding(top = CARET, start = 6.dp, end = 6.dp, bottom = 6.dp),
    ) {
        Row(
            Modifier
                .padding(top = 6.dp)
                .fillMaxWidth()
                .height(78.dp)
                .clip(RoundedCornerShape(18.dp)),
        ) {
            if (post.human > 0) Share("${post.human}%", "a person", Person, Modifier.weight(post.human.toFloat()))
            if (post.machine > 0) Share("${post.machine}%", "a machine", Machine, Modifier.weight(post.machine.toFloat()))
        }
        Column(Modifier.padding(start = 14.dp, end = 12.dp, top = 14.dp, bottom = 10.dp)) {
            Text(sentence(post.label), color = plain.ink, fontSize = 17.sp, lineHeight = 22.sp, fontFamily = flex(600))
            Text(
                text = "Pangram 4.0, ${post.words} words, ${post.confidence.lowercase()} confidence",
                color = plain.muted,
                maxLines = 1,
                fontSize = 13.sp,
                lineHeight = 19.sp,
                fontFamily = flex(400),
                modifier = Modifier.padding(top = 3.dp),
            )
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Chip("Full analysis", plain.ink, plain.card, Modifier.hit(stage, "analysis") {})
                Chip("Copy link", plain.chip, plain.ink, Modifier.hit(stage, "copy") {})
                Chip("Hide", plain.chip, plain.ink, Modifier.hit(stage, "hide") { stage.close() })
            }
        }
    }
}

private val CARET = 9.dp

private fun DrawScope.popover(plain: Plain, caret: Float) {
    val u = density
    val top = CARET.toPx()
    val shape = Path().apply {
        addRoundRect(RoundRect(Rect(0f, top, size.width, size.height), CornerRadius(24f * u)))
    }
    val tip = Path().apply {
        moveTo(caret - 10f * u, top + 1f * u)
        lineTo(caret - 1.6f * u, 1.4f * u)
        quadraticTo(caret, 0f, caret + 1.6f * u, 1.4f * u)
        lineTo(caret + 10f * u, top + 1f * u)
        close()
    }
    val whole = Path().apply {
        op(shape, tip, androidx.compose.ui.graphics.PathOperation.Union)
    }
    shade(whole, blur = 22f, down = 9f, alpha = 72)
    shade(whole, blur = 2f, down = 0.6f, alpha = 50)
    drawPath(whole, plain.card)
}

@Composable
private fun Share(share: String, who: String, color: Color, modifier: Modifier) {
    Column(
        modifier = modifier.fillMaxHeight().background(color).padding(horizontal = 14.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(share, color = Color.White, fontSize = 29.sp, lineHeight = 32.sp, fontFamily = flex(800, 112f), maxLines = 1)
        Text(who, color = Color.White, fontSize = 14.sp, lineHeight = 18.sp, fontFamily = flex(500), maxLines = 1)
    }
}

@Composable
internal fun Chip(text: String, ground: Color, ink: Color, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .height(38.dp)
            .clip(RoundedCornerShape(19.dp))
            .background(ground)
            .padding(horizontal = 13.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = ink, fontSize = 13.5.sp, fontFamily = flex(600), maxLines = 1)
    }
}
