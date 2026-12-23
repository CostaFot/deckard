package com.costafotiadis.deckard.looks.pencil

import android.graphics.BlurMaskFilter
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.LastBaseline
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.costafotiadis.deckard.looks.AppScreensModel
import com.costafotiadis.deckard.looks.Choice
import com.costafotiadis.deckard.looks.Need
import com.costafotiadis.deckard.looks.Stage
import com.costafotiadis.deckard.looks.feed.StatusBar
import com.costafotiadis.deckard.looks.hit
import com.costafotiadis.deckard.looks.mix
import com.costafotiadis.deckard.looks.ramp
import com.costafotiadis.deckard.looks.springy
import com.costafotiadis.deckard.slop.SlopLabel
import kotlin.math.roundToInt
import kotlin.math.sin

/** An exercise book by day, a blackboard by night. */
private class School(
    val page: Color,
    val rule: Color,
    val margin: Color,
    val ink: Color,
    val faint: Color,
    val mark: Color,
    val miss: Float,
)

private val ExerciseBook = School(
    page = Color(0xFFFCFDFB),
    rule = Color(0xFFC9DBEE),
    margin = Color(0xFFF0A79F),
    ink = Color(0xFF26304D),
    faint = Color(0xFF66708C),
    mark = PencilRed,
    miss = 0.36f,
)

private val Blackboard = School(
    page = Color(0xFF26332E),
    rule = Color(0x0FFFFFFF),
    margin = Color(0x24FFFFFF),
    ink = Color(0xFFEFF2EA),
    faint = Color(0xFFA9B8AF),
    mark = Color(0xFFFF8574),
    miss = 0.46f,
)

@Composable
private fun school(): School = if (isSystemInDarkTheme()) Blackboard else ExerciseBook

private val RULE = 30.dp

private fun hand(size: TextUnit, color: Color) = TextStyle(
    fontFamily = Handwriting,
    fontSize = size,
    lineHeight = RULE.value.sp,
    color = color,
)

/** Handwriting that stands on the rules of the page, whatever its size. */
@Composable
private fun Written(text: String, size: Int, color: Color, modifier: Modifier = Modifier) {
    Text(text = text, style = hand(size.sp, color), modifier = modifier.onRules())
}

/** Takes up a whole number of rules, with each baseline on one of them. */
private fun Modifier.onRules(): Modifier = layout { measurable, constraints ->
    val text = measurable.measure(constraints)
    val rule = RULE.toPx()
    val first = text[FirstBaseline]
    val lines = 1 + ((text[LastBaseline] - first) / rule).roundToInt()
    layout(text.width, (lines * rule).roundToInt()) { text.place(0, rule.roundToInt() - first) }
}

/** What he says about the work once the slip is on the page. */
private fun note(label: SlopLabel): String = when (label) {
    SlopLabel.AI -> "See me."
    SlopLabel.ASSISTED -> "The start is your own."
    SlopLabel.HUMAN -> "All your own work."
}

private val SLIP_TOP = 12.dp

/** The slip of paper with the rest of the verdict, laid on the page when the word is tapped. */
@Composable
fun Slip(stage: Stage) {
    val school = school()
    val post = stage.post
    val u = LocalDensity.current.density
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        Column(
            modifier = Modifier
                .graphicsLayer {
                    val on = springy(stage.sinceOpened, 0f, stiffness = 11f, damping = 9f)
                    val off = if (stage.closedAt == Stage.NEVER) 0f else ramp(stage.sinceClosed, 0f, 260f)
                    translationY = (1f - on + off) * 330f * u
                    rotationZ = mix(7f, -1.6f, on)
                }
                .padding(bottom = 26.dp)
                .width(352.dp)
                .drawBehind { slip(school) }
                .padding(start = 56.dp, end = 16.dp, top = SLIP_TOP, bottom = 24.dp),
        ) {
            Written(note(post.label), 27, school.mark)
            Written("${post.human}% human, says Pangram 4.0.", 20, school.ink)
            Written("${post.confidence} confidence, ${post.words} words.", 20, school.ink)
            Spacer(Modifier.height(14.dp))
            HatchedBar(post.machine / 100f, school)
            Spacer(Modifier.height(RULE - 14.dp - 20.dp + 4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(17.dp)) {
                Underlined("Full analysis", school, Modifier.hit(stage, "analysis") {})
                Underlined("Copy link", school, Modifier.hit(stage, "copy") {})
                Underlined("Rub out", school, Modifier.hit(stage, "rub") { stage.close() })
            }
        }
    }
}

private fun DrawScope.slip(school: School) {
    val u = density
    val torn = Path().apply {
        moveTo(0f, 7f * u)
        var x = 0f
        var i = 0
        while (x < size.width) {
            x += (5f + 3f * sin(i * 2.3f)) * u
            lineTo(x.coerceAtMost(size.width), (5f + 3.2f * sin(i * 1.7f) + 1.6f * sin(i * 4.1f)) * u)
            i++
        }
        lineTo(size.width, size.height)
        lineTo(0f, size.height)
        close()
    }
    drawIntoCanvas { canvas ->
        listOf(Triple(18f, 9f, 70), Triple(3f, 1.5f, 60)).forEach { (blur, down, alpha) ->
            canvas.nativeCanvas.save()
            canvas.nativeCanvas.translate(0f, down * u)
            canvas.nativeCanvas.drawPath(
                torn.asAndroidPath(),
                android.graphics.Paint().apply {
                    isAntiAlias = true
                    color = android.graphics.Color.argb(alpha, 0, 0, 0)
                    maskFilter = BlurMaskFilter(blur * u, BlurMaskFilter.Blur.NORMAL)
                },
            )
            canvas.nativeCanvas.restore()
        }
    }
    clipPath(torn) { page(school, firstRule = (SLIP_TOP + RULE).toPx() + 4f * u, from = 0f) }
}

/** Paper with its rules and margin, or a board with neither to speak of. */
private fun DrawScope.page(school: School, firstRule: Float, from: Float) {
    val u = density
    drawRect(school.page)
    var y = firstRule
    while (y < size.height) {
        drawLine(school.rule, Offset(0f, y), Offset(size.width, y), 1.1f * u)
        y += RULE.toPx()
    }
    drawLine(school.margin, Offset(44f * u, from), Offset(44f * u, size.height), 1.3f * u)
}

/** A bar filled in with strokes of the pencil, as far as a machine wrote it. */
@Composable
private fun HatchedBar(machine: Float, school: School) {
    val grain = remember(school) { Grain(seed = 23, miss = school.miss) }
    Canvas(Modifier.fillMaxWidth().height(20.dp)) {
        val u = density
        grain.grained(this, Rect(Offset.Zero, size)) {
            var x = 3f * u
            var i = 0
            while (x < size.width * machine - 6f * u) {
                val line = handPath(
                    listOf(
                        Offset(x, size.height - 3f * u),
                        Offset(x + 5f * u, size.height * 0.45f + sin(i * 1.3f) * u),
                        Offset(x + 9f * u + sin(i * 2.1f) * u, 3f * u),
                    ),
                )
                HandStroke(line, 2.6f * u, seed = i, shake = 0.05f).draw(this, 1f, school.mark)
                x += 5.4f * u
                i++
            }
            boxOf(Rect(2f * u, 2f * u, size.width - 2f * u, size.height - 2f * u), u).forEachIndexed { side, line ->
                HandStroke(line, 1.9f * u, seed = side + 2, shake = 0.03f).draw(this, 1f, school.ink)
            }
        }
    }
}

/** The four sides of a box, each drawn on its own and none of them quite meeting the next. */
private fun boxOf(at: Rect, u: Float): List<Path> {
    val over = 1.6f * u
    fun side(a: Offset, b: Offset, bow: Offset) =
        handPath(listOf(a, Offset((a.x + b.x) / 2f + bow.x, (a.y + b.y) / 2f + bow.y), b))
    return listOf(
        side(Offset(at.left - over, at.top), Offset(at.right + over * 0.6f, at.top + 0.6f * u), Offset(0f, -0.7f * u)),
        side(Offset(at.right, at.top - over), Offset(at.right - 0.5f * u, at.bottom + over), Offset(0.6f * u, 0f)),
        side(Offset(at.right + over, at.bottom), Offset(at.left - over * 0.5f, at.bottom + 0.4f * u), Offset(0f, 0.6f * u)),
        side(Offset(at.left, at.bottom + over), Offset(at.left + 0.5f * u, at.top - over), Offset(-0.5f * u, 0f)),
    )
}

@Composable
private fun Underlined(text: String, school: School, modifier: Modifier = Modifier) {
    Written(
        text = text,
        size = 20,
        color = school.ink,
        modifier = modifier.drawBehind {
            val u = density
            val line = handPath(
                listOf(
                    Offset(0f, size.height + 4.6f * u),
                    Offset(size.width * 0.5f, size.height + 5.8f * u),
                    Offset(size.width, size.height + 4.2f * u),
                ),
            )
            HandStroke(line, 1.7f * u, seed = text.length, shake = 0.06f).draw(this, 1f, school.ink)
        },
    )
}

/** A word in the pencil's own lettering, [tall] dp from the line to the top of a capital. */
@Composable
private fun Lettered(text: String, tall: Float, school: School, modifier: Modifier = Modifier) {
    val u = LocalDensity.current.density
    val grain = remember(school) { Grain(seed = 11, miss = school.miss) }
    val word = remember(text, tall, u) {
        Lettering(text, Offset(10f * u, tall * 1.06f * u), tall * u, tall * 0.092f * u, tilt = -2f)
    }
    Canvas(modifier.size(width = (word.width / u + 24f).dp, height = (tall * 1.5f).dp)) {
        grain.grained(this, Rect(Offset.Zero, size)) {
            word.strokes.forEach { it.draw(this, 1f, school.mark) }
        }
    }
}

/** How far down the first rule is on a whole page, so that the text can be counted onto it. */
private val FIRST_RULE = 150.dp

@Composable
private fun PageFrame(title: String, tall: Float, content: @Composable ColumnScope.() -> Unit, over: @Composable BoxScope.() -> Unit = {}) {
    val school = school()
    Box(Modifier.fillMaxSize().drawBehind { page(school, FIRST_RULE.toPx() + 4f * density, from = 46f * density) }) {
        Lettered(title, tall, school, Modifier.padding(start = 56.dp, top = FIRST_RULE - (tall * 1.06f).dp))
        Column(Modifier.fillMaxSize().padding(start = 60.dp, end = 18.dp, top = FIRST_RULE)) { content() }
        over()
    }
}

/** The setup screen as a page of homework: two boxes to be ticked, and a pencil to pick up. */
@Composable
fun PencilSetup(model: AppScreensModel) {
    val school = school()
    PageFrame(
        title = "Deckard",
        tall = 64f,
        content = {
            Written("AI-slop detector", 24, school.ink)
            Spacer(Modifier.height(RULE))
            Written("He needs two things from you.", 20, school.faint)
            NeedRow(model.reading, model.canRead, school, seed = 3)
            Spacer(Modifier.height(RULE))
            NeedRow(model.drawing, model.canDraw, school, seed = 8)
            Spacer(Modifier.height(RULE))
            Written("Then double tap the pencil on the left edge, and he marks the post in the middle of the screen.", 20, school.ink)
            Spacer(Modifier.height(RULE))
            Underlined("What you can change", school)
        },
        over = {
            StatusBar(school.ink)
            StartPencil(if (model.running) "Stop Deckard" else "Start Deckard", Modifier.align(Alignment.BottomCenter))
        },
    )
}

/** The button is the pencil itself, waiting to be picked up. */
@Composable
private fun StartPencil(label: String, modifier: Modifier) {
    Box(modifier.fillMaxWidth().padding(bottom = 46.dp).height(64.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val u = density
            pencil(
                tip = Offset(20f * u, size.height / 2f),
                degrees = 0f,
                long = size.width / u - 40f,
                thick = 25f,
            )
        }
        Text(
            text = label,
            color = Color(0xFFFFF3E2),
            fontSize = 21.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(start = 26.dp),
        )
    }
}

@Composable
private fun NeedRow(need: Need, done: Boolean, school: School, seed: Int) {
    val grain = remember(school) { Grain(seed = 31, miss = school.miss) }
    Box {
        Canvas(Modifier.size(1.dp)) {
            val u = density
            translate(-51f * u, 5f * u) {
                grain.grained(this, Rect(-8f * u, -20f * u, 60f * u, 60f * u)) {
                    val box = handPath(
                        listOf(
                            Offset(9f * u, 5f * u),
                            Offset(20f * u, 4f * u),
                            Offset(31f * u, 5.4f * u),
                            Offset(30f * u, 16f * u),
                            Offset(31f * u, 27f * u),
                            Offset(20f * u, 26f * u),
                            Offset(9.6f * u, 27.4f * u),
                            Offset(10f * u, 16f * u),
                            Offset(8.6f * u, 3.6f * u),
                        ),
                    )
                    HandStroke(box, 2f * u, seed, shake = 0.02f, taper = false).draw(this, 1f, school.ink)
                    if (done) {
                        val tick = handPath(
                            listOf(
                                Offset(11f * u, 11f * u),
                                Offset(16f * u, 18f * u),
                                Offset(19.5f * u, 23f * u),
                                Offset(26f * u, 7f * u),
                                Offset(38f * u, -11f * u),
                            ),
                        )
                        HandStroke(tick, 4.6f * u, seed, shake = 0.03f).draw(this, 1f, school.mark)
                    }
                }
            }
        }
        Column {
            Written(need.title, 26, school.ink)
            Written(need.why, 19, school.faint)
            if (!done) Underlined("Open settings", school)
        }
    }
}

/** The settings screen as a multiple choice paper, with the answers ringed. */
@Composable
fun PencilSettings(model: AppScreensModel) {
    val school = school()
    PageFrame(
        title = "Settings",
        tall = 52f,
        content = {
            Question("1.", "How does he find the text?", model.finding, model.found, school)
            Spacer(Modifier.height(RULE))
            Question("2.", "How much of it does he check?", model.limits, model.limit, school)
        },
        over = { StatusBar(school.ink) },
    )
}

@Composable
private fun Question(number: String, question: String, choices: List<Choice>, chosen: Int, school: School) {
    Box {
        Written(number, 24, school.ink, Modifier.graphicsLayer { translationX = -40f * density })
        Written(question, 24, school.ink)
    }
    val grain = remember(school) { Grain(seed = 17, miss = school.miss) }
    choices.forEachIndexed { index, choice ->
        Row {
            Box(
                Modifier.size(width = 38.dp, height = RULE).drawBehind {
                    if (index != chosen) return@drawBehind
                    val u = density
                    grain.grained(this, Rect(-14f * u, -4f * u, 44f * u, 54f * u)) {
                        ringAround(Rect(-2f * u, 7f * u, 27f * u, 38f * u), 3.2f * u, seed = index + 4).draw(this, 1f, school.mark)
                    }
                },
            ) {
                Written("${'a' + index})", 22, school.ink, Modifier.padding(start = 5.dp))
            }
            if (choices.size > 2) {
                Written(choice.title, 22, school.ink, Modifier.weight(1f))
                Written(choice.note.removePrefix("At most ").removeSuffix(" a check"), 19, school.faint)
            } else {
                Column {
                    Written(choice.title, 22, school.ink)
                    Written(choice.note, 19, school.faint)
                }
            }
        }
    }
}
