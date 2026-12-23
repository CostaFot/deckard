package com.costafotiadis.deckard.looks.paper

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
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
import com.costafotiadis.deckard.looks.pencil.Handwriting
import com.costafotiadis.deckard.looks.ramp
import com.costafotiadis.deckard.looks.shade
import com.costafotiadis.deckard.looks.springy
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The post is set again in the hand of whoever wrote it: what a person wrote turns into handwriting on a
 * page of a notebook, what a machine wrote comes out of a dot-matrix printer. While he waits, a sheet of
 * tracing paper lies over the post with a slot in it that runs down the lines.
 */
object PaperLook : LookUi {

    @Composable
    override fun Tab(stage: Stage) {
        val paper = stationery()
        Canvas(Modifier.fillMaxSize()) { if (!stage.running) corner(paper, size.height / 2f, 0f) }
    }

    @Composable
    override fun Overlay(stage: Stage) {
        val paper = stationery()
        val measurer = rememberTextMeasurer()
        val density = LocalDensity.current
        var room by remember { mutableStateOf(Size.Zero) }
        val pages = remember(stage.post, stage.bounds, room, density) {
            if (room == Size.Zero || stage.bounds == PostBounds.None) emptyList() else setAgain(stage.post, stage.bounds, room, measurer, density)
        }
        val judged by remember { derivedStateOf { stage.sinceJudged >= 0f } }
        Box(Modifier.fillMaxSize().onSizeChanged { room = Size(it.width.toFloat(), it.height.toFloat()) }) {
            Canvas(Modifier.fillMaxSize()) { play(stage, paper, pages) }
            if (judged && pages.isNotEmpty()) OnThePage(stage, paper, pages)
        }
    }

    @Composable
    override fun Setup(model: AppScreensModel) = PaperSetup(model)

    @Composable
    override fun Settings(model: AppScreensModel) = PaperSettings(model)
}

private const val HAND_PITCH = 21.2f
private const val HAND_FIRST = 60f
private const val PRINT_PITCH = 1.2f
private const val PRINT_LEADING = 17.6f
private const val PRINT_FIRST = 54f
private const val PRINT_HEADING = 3.7f
private const val EXTRA = 86f

/** One page of the answer: everything one author wrote, set and measured, before any of it is on paper. */
private class Page(
    val machine: Boolean,
    val area: Rect,
    val textTop: Float,
    val heading: String,
    val written: TextLayoutResult?,
    val title: TextLayoutResult?,
    val printed: List<DotLine>,
    val first: Boolean,
    val last: Boolean,
) {
    /** A page with another one under it was torn off there. */
    val torn: Boolean = !last

    /** The same page with [by] more pixels of empty paper at the end, so that nothing of the post shows under it. */
    fun longer(by: Float) = Page(
        machine,
        Rect(area.left, area.top, area.right, area.bottom + by),
        textTop,
        heading,
        written,
        title,
        printed,
        first,
        last,
    )
}

/** The style of handwriting whose lines are [pitch] apart. */
internal fun handwritten(size: Float, pitch: Float, color: Color) = TextStyle(
    color = color,
    fontFamily = Handwriting,
    fontSize = size.sp,
    lineHeight = pitch.sp,
    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
)

private fun setAgain(post: FakePost, bounds: PostBounds, room: Size, measurer: TextMeasurer, density: Density): List<Page> {
    val u = density.density
    val left = 8f * u
    val right = room.width - 8f * u
    var top = bounds.text.top - 11f * u
    val pages = post.passages.mapIndexed { i, passage ->
        val share = if (passage.byMachine) "${post.machine}% AI" else "${post.human}% human"
        val last = i == post.passages.lastIndex
        val tucked = if (i > 0) 9f * u else 0f
        val page = if (passage.byMachine) {
            val columns = ((right - left - 2f * (STRIP + 8f) * u) / (PRINT_PITCH * DOTS_ACROSS * u)).toInt()
            val lines = wrapped(passage.text, columns).map { DotLine(it, PRINT_PITCH * u) }
            val textTop = top + tucked + PRINT_FIRST * u
            val bottom = textTop + lines.size * PRINT_LEADING * u + 13f * u
            Page(true, Rect(left, top, right, bottom), textTop, share, null, null, lines, first = i == 0, last = last)
        } else {
            val width = (right - left - 34f * u).toInt()
            val text = measurer.measure(passage.text, handwritten(18f, HAND_PITCH, Color.Black), constraints = Constraints(maxWidth = width))
            val title = measurer.measure(share, handwritten(37f, 44f, Color.Black))
            val textTop = top + HAND_FIRST * u - text.firstBaseline
            val bottom = textTop + text.getLineBaseline(text.lineCount - 1) + (if (last) 17f else 15f) * u
            Page(false, Rect(left, top, right, bottom), textTop, share, text, title, emptyList(), first = i == 0, last = last)
        }
        top = page.area.bottom - 9f * u
        page
    }
    val short = bounds.text.bottom + 11f * u - pages.last().area.bottom
    return if (short <= 0f) pages else pages.dropLast(1) + pages.last().longer(short)
}

private fun DrawScope.play(stage: Stage, paper: Stationery, pages: List<Page>) {
    val u = density
    val t = stage.now
    val middle = size.height / 2f
    val closing = stage.closedAt != Stage.NEVER && stage.sinceClosed >= 0f
    val gone = if (closing) ramp(stage.sinceClosed, 0f, 380f) else 0f

    val tucked = if (closing) 1f - ramp(stage.sinceClosed, 330f, 240f) else ramp(t, 0f, 140f)
    if (tucked < 1f) corner(paper, middle, tucked)

    val set = ramp(stage.sinceJudged, 0f, 150f)
    if (set < 1f && t > 90f) tracingPaper(stage, paper, middle, 1f - set)
    if (set <= 0f || pages.isEmpty()) return
    withTransform({
        translate(left = -gone * (size.width + 60f * u))
        rotate(-gone * 5f, Offset(0f, middle))
    }) {
        val landing = (1f - springy(stage.sinceJudged, 0f, stiffness = 20f, damping = 13f)) * -9f * u
        pages.reversed().forEach { page ->
            val more = if (page.last && stage.openedAt != Stage.NEVER) ramp(stage.sinceOpened, 0f, 240f) * EXTRA * u else 0f
            val area = Rect(page.area.left, page.area.top, page.area.right, page.area.bottom + more)
            withTransform({
                translate(top = landing)
                if (!page.machine) rotate(-0.7f, area.center)
            }) {
                if (page.machine) printout(page, area, paper, set, stage.sinceJudged) else note(page, area, paper, set, stage.sinceJudged)
            }
        }
        val seam = pages.firstOrNull { it.torn }
        if (seam != null) {
            val on = ramp(stage.sinceJudged, 60f, 160f)
            if (on > 0f) {
                withTransform({ scale(mix(1.25f, 1f, on), mix(1.25f, 1f, on), Offset(seam.area.right - 64f * u, seam.area.bottom)) }) {
                    tape(Offset(seam.area.right - 58f * u, seam.area.bottom + 1f * u), 62f, -9f, paper)
                }
            }
        }
    }
}

/** What is left sticking out at the edge: the corner of a page that is half notebook and half printout. */
private fun DrawScope.corner(paper: Stationery, middle: Float, tucked: Float) {
    val u = density
    val right = (18f - 26f * tucked) * u
    val print = Rect(right - 70f * u, middle - 42f * u, right, middle + 42f * u)
    val printed = fanfoldPath(print)
    shade(printed, blur = 6f, down = 1.5f, alpha = 74)
    barredFanfold(printed, print, paper, middle + 8f * u, 11f * u)
    drawPath(printed, paper.edge, style = Stroke(1f * u))
    val note = Rect(right - 70f * u, middle - 42f * u, right + 1.5f * u, middle - 1f * u)
    val written = notePath(note, torn = true)
    shade(written, blur = 3f, down = 1f, alpha = 50)
    ruledNote(written, note, paper, middle - 33f * u, 8f * u)
    drawPath(written, paper.edge, style = Stroke(1f * u))
}

/** A milky sheet with a clear slot in it: first at the edge, trying lines, then over the whole post, reading them. */
private fun DrawScope.tracingPaper(stage: Stage, paper: Stationery, middle: Float, shown: Float) {
    val u = density
    val t = stage.now
    val text = stage.bounds.text
    val out = springy(t, 90f, stiffness = 13f, damping = 10f)
    val hunt = ramp(t, 260f, 420f) - 1.9f * ramp(t, 720f, 460f) + 0.5f * ramp(t, 1_190f, 210f)
    val y = middle - hunt * 118f * u
    val small = Rect(Offset(mix(-140f, -46f, out) * u, y - 62f * u), Size(142f * u, 124f * u))
    val whole = Rect(8f * u, text.top - 11f * u, size.width - 8f * u, text.bottom + 11f * u)
    val f = springy(stage.sinceFound, 0f, stiffness = 14f, damping = 12f)
    val area = Rect(mix(small.left, whole.left, f), mix(small.top, whole.top, f), mix(small.right, whole.right, f), mix(small.bottom, whole.bottom, f))

    val slot = 25f * u
    val pass = (stage.sinceFound - 260f).coerceAtLeast(0f) / 1_150f
    val back = abs((pass % 2f) - 1f)
    val from = area.top + 9f * u
    val to = area.bottom - 9f * u - slot
    val trying = (area.top + area.bottom - slot) / 2f
    val slotTop = mix(trying, mix(to, from, back), ramp(stage.sinceFound, 60f, 200f))
    val sheet = Path().apply { addRoundRect(RoundRect(area, CornerRadius(5f * u))) }
    val gap = Path().apply {
        addRoundRect(RoundRect(Rect(area.left + 5f * u, slotTop, area.right - 5f * u, slotTop + slot), CornerRadius(5f * u)))
    }
    val cut = Path().apply { op(sheet, gap, PathOperation.Difference) }
    clipPath(sheet, ClipOp.Difference) { shade(sheet, blur = 11f, down = 4f, alpha = (70 * shown).toInt()) }
    clipPath(gap) { shade(cut, blur = 3.5f, down = 1.6f, alpha = (120 * shown).toInt()) }
    drawPath(cut, paper.blank.copy(alpha = 0.82f * shown))
    drawPath(sheet, paper.edge.copy(alpha = paper.edge.alpha * 1.6f * shown), style = Stroke(1f * u))
}

private fun DrawScope.note(page: Page, area: Rect, paper: Stationery, shown: Float, t: Float) {
    val u = density
    val text = page.written ?: return
    val title = page.title ?: return
    val shape = notePath(area, page.torn)
    shade(shape, blur = 12f, down = 4f, alpha = (76 * shown).toInt())
    val first = page.textTop + text.firstBaseline
    ruledNote(shape, area, paper, first - HAND_PITCH * u + 4f * u, HAND_PITCH * u)
    drawPath(shape, paper.edge, style = Stroke(1f * u))
    val at = Offset(area.left + 23f * u, page.textTop)

    val titled = ramp(t, 40f, 330f)
    val titleAt = Offset(at.x - 1f * u, first - HAND_PITCH * 1.13f * u - title.firstBaseline)
    clipRect(right = titleAt.x + title.size.width * titled + 1f) {
        drawText(title, paper.ink, titleAt, drawStyle = Fill)
        drawText(title, paper.ink, titleAt, drawStyle = Stroke(1.1f * u))
    }
    val writing = (t - 240f) / (1_250f / text.lineCount).coerceAtMost(150f)
    if (writing >= text.lineCount) {
        drawText(text, paper.ink, at)
    } else {
        repeat(text.lineCount) { line ->
            val done = (writing - line).coerceIn(0f, 1f)
            if (done <= 0f) return@repeat
            val baseline = at.y + text.getLineBaseline(line)
            clipRect(
                top = baseline - HAND_PITCH * 0.76f * u,
                right = at.x + text.getLineRight(line) * done,
                bottom = baseline + HAND_PITCH * 0.24f * u,
            ) { drawText(text, paper.ink, at) }
        }
    }
    if (page.first) cross(area, first - HAND_PITCH * 1.75f * u, paper.ink, ramp(t, 380f, 180f))
}

private fun DrawScope.cross(area: Rect, y: Float, color: Color, shown: Float) {
    val u = density
    val x = area.right - 21f * u
    val r = 5.5f * u
    val pen = 1.9f * u
    drawLine(color, Offset(x - r, y - r * 0.9f), Offset(mix(x - r, x + r, shown), mix(y - r * 0.9f, y + r, shown)), pen * shown, StrokeCap.Round)
    drawLine(color, Offset(x + r, y - r), Offset(mix(x + r, x - r * 1.1f, shown), mix(y - r, y + r * 0.9f, shown)), pen * shown, StrokeCap.Round)
}

private fun DrawScope.printout(page: Page, area: Rect, paper: Stationery, shown: Float, t: Float) {
    val u = density
    val shape = fanfoldPath(area)
    clipPath(shape, ClipOp.Difference) { shade(shape, blur = 12f, down = 4f, alpha = (76 * shown).toInt()) }
    val bars = PRINT_LEADING * 2f * u
    val lift = (PRINT_LEADING - 7f * PRINT_PITCH) / 2f * u
    var firstBar = page.textTop - lift
    while (firstBar > area.top) firstBar -= bars * 2f
    barredFanfold(shape, area, paper, firstBar, bars)
    drawPath(shape, paper.edge, style = Stroke(1f * u))

    val x = area.left + (STRIP + 8f) * u
    val heading = DotLine(page.heading, PRINT_HEADING * u)
    val headingTop = page.textTop - (PRINT_FIRST - 14f) * u
    printed(heading, Offset(x, headingTop), paper, ((t - 40f) / 230f), backwards = false, head = 9f * PRINT_HEADING * u)

    val real = page.printed.count { it.text.isNotEmpty() }
    val each = (1_100f / real).coerceAtMost(120f)
    var y = page.textTop
    var struck = 0
    page.printed.forEach { line ->
        if (line.text.isEmpty()) {
            y += PRINT_LEADING * u
            return@forEach
        }
        printed(line, Offset(x, y), paper, (t - 250f) / each - struck, backwards = struck % 2 == 1, head = 13f * u)
        struck++
        y += PRINT_LEADING * u
    }
    val close = DotLine("x", 2.6f * u)
    if (page.first && t > 330f) close.draw(this, Offset(area.right - (STRIP + 8f) * u - close.width, headingTop + 4f * u), paper.ribbon)
}

/** One line as far as the head has got, with the head itself while it is on its way. */
private fun DrawScope.printed(line: DotLine, at: Offset, paper: Stationery, progress: Float, backwards: Boolean, head: Float) {
    val u = density
    if (progress <= 0f) return
    val ink = paper.ribbon
    if (progress >= 1f) {
        line.draw(this, at, ink)
        return
    }
    val edge = at.x + line.width * (if (backwards) 1f - progress else progress)
    clipRect(left = if (backwards) edge else 0f, right = if (backwards) size.width else edge) { line.draw(this, at, ink) }
    drawRoundRect(
        ink,
        Offset(edge - 4f * u, at.y + line.pitch * 3.5f - head / 2f),
        Size(8f * u, head),
        CornerRadius(2f * u),
    )
}

/** What can be tapped on the page, and what more there is to say once it has been. */
@Composable
private fun OnThePage(stage: Stage, paper: Stationery, pages: List<Page>) {
    val density = LocalDensity.current
    val last = pages.last()
    val top = pages.first().area
    val opened by remember { derivedStateOf { stage.openedAt != Stage.NEVER } }
    fun dp(px: Float) = with(density) { px.toDp() }
    Box(
        Modifier
            .offsetTo(top.left, top.top)
            .size(dp(top.width), dp(last.area.bottom - top.top))
            .hit(stage, "a page") { stage.toggleDetails() },
    )
    Box(
        Modifier
            .offsetTo(top.right - 50f * density.density, top.top)
            .size(48.dp)
            .hit(stage, "b close") { stage.close() },
    )
    if (!opened) return
    val post = stage.post
    val facts = "Pangram 4.0, ${post.words} words, ${post.confidence.lowercase()} confidence"
    Column(
        Modifier
            .offsetTo(last.area.left + 27f * density.density, last.area.bottom - 1f * density.density)
            .width(dp(last.area.width) - 54.dp)
            .graphicsLayer {
                alpha = ramp(stage.sinceOpened, 130f, 200f) * (if (stage.closedAt == Stage.NEVER) 1f else 1f - ramp(stage.sinceClosed, 0f, 90f))
            },
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (last.machine) {
            DotText(facts, 1.02.dp, paper.faint)
        } else {
            Text(facts, style = handwritten(16f, 20f, paper.ink.copy(alpha = 0.75f)), maxLines = 1)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Key("Full analysis", last.machine, paper, Modifier.hit(stage, "c analysis") {})
            Key("Copy link", last.machine, paper, Modifier.hit(stage, "d copy") {})
            Key("Throw away", last.machine, paper, Modifier.hit(stage, "e away") { stage.close() })
        }
    }
}

private fun Modifier.offsetTo(x: Float, y: Float) = offset { IntOffset(x.roundToInt(), y.roundToInt()) }

@Composable
private fun Key(text: String, machine: Boolean, paper: Stationery, modifier: Modifier = Modifier) {
    val ink = if (machine) paper.ribbon else paper.ink
    Box(modifier.border(1.4.dp, ink, RoundedCornerShape(if (machine) 2.dp else 14.dp)).padding(horizontal = 9.dp, vertical = if (machine) 10.dp else 5.dp)) {
        if (machine) DotText(text, 1.12.dp, ink) else Text(text, style = handwritten(17f, 22f, ink), maxLines = 1)
    }
}
