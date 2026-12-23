package com.costafotiadis.deckard.mascot

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import com.costafotiadis.deckard.pencil.LEAST_MARKED
import com.costafotiadis.deckard.pencil.MarkedPart
import com.costafotiadis.deckard.pencil.PostOnScreen
import com.costafotiadis.deckard.pencil.joined
import com.costafotiadis.deckard.slop.SlopLabel

/** One paragraph of a made-up post, and who wrote it. */
internal data class Paragraph(val by: SlopLabel, val text: String)

/** A made-up app with a made-up post in it, for looking at Deckard over something without a phone. */
internal class FakePage(
    private val measurer: TextMeasurer,
    private val paragraphs: List<Paragraph>,
    private val top: Float,
    private val dark: Boolean,
    private val screen: Size,
    private val density: Density,
    private val bars: Float = 92f,
) {
    private val u = density.density
    private val ink = if (dark) Color(0xFFE3E3E3) else Color(0xFF1B1B1B)
    private val muted = if (dark) Color(0xFF8E8E8E) else Color(0xFF6B6B6B)
    private val ground = if (dark) Color(0xFF121212) else Color.White
    private val filler = if (dark) Color(0xFF2A2A2A) else Color(0xFFE9E9E9)

    private class Placed(val by: SlopLabel, val text: TextLayoutResult, val at: Offset) {
        val area get() = Rect(at, Size(text.size.width.toFloat(), text.size.height.toFloat()))
    }

    private val placed: List<Placed> = buildList {
        var y = (top + 58f) * u
        paragraphs.forEach {
            val laid = measurer.measure(
                text = it.text,
                style = TextStyle(fontSize = 15.sp, lineHeight = 21.sp, color = ink),
                constraints = Constraints.fixedWidth(((screen.width / u - 32f) * u).toInt()),
            )
            add(Placed(it.by, laid, Offset(16f * u, y)))
            y += laid.size.height + 12f * u
        }
    }
    private val bar = bars * u
    private val bottom = placed.last().area.bottom

    /** The post as the reader would hand it over. */
    val post: PostOnScreen
        get() {
            val whole = Rect(0f, top * u, screen.width, bottom + 46f * u)
            val text = Rect(16f * u, placed.first().area.top, screen.width - 16f * u, bottom)
            val seen = Rect(0f, bar, screen.width, screen.height)
            return PostOnScreen(
                whole = whole.intersect(seen),
                text = text.intersect(seen),
                startsAbove = text.top < seen.top,
                goesOnBelow = text.bottom > seen.bottom,
            )
        }

    /** Its paragraphs, by who wrote them. */
    val parts: List<MarkedPart>
        get() = placed.map { MarkedPart(it.by, it.area.intersect(Rect(0f, bar, screen.width, screen.height))) }
            .filter { it.area.height > 0f }
            .joined(least = LEAST_MARKED * u)

    /** Draws the app with the post in it. */
    fun draw(scope: DrawScope) = with(scope) {
        drawRect(ground)
        fillerPost(from = (top - 150f) * u)
        fillerPost(from = bottom + 62f * u)
        drawRect(filler, Offset(0f, (top - 8f) * u), Size(size.width, 8f * u))
        drawRect(filler, Offset(0f, bottom + 46f * u), Size(size.width, 8f * u))
        drawCircle(filler, 18f * u, Offset(34f * u, (top + 28f) * u))
        drawText(
            measurer.measure("Someone you follow", TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = ink)),
            topLeft = Offset(64f * u, (top + 10f) * u),
        )
        drawText(measurer.measure("2 h", TextStyle(fontSize = 12.sp, color = muted)), topLeft = Offset(64f * u, (top + 31f) * u))
        placed.forEach { drawText(it.text, topLeft = it.at) }
        repeat(4) { drawCircle(muted, 8f * u, Offset((40f + it * 100f) * u, bottom + 24f * u)) }
        if (bar == 0f) return
        drawRect(ground, size = Size(size.width, bar))
        drawText(
            measurer.measure("Feed", TextStyle(fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = ink)),
            topLeft = Offset(16f * u, 54f * u),
        )
        drawRect(filler, Offset(0f, bar), Size(size.width, u))
    }

    private fun DrawScope.fillerPost(from: Float) = repeat(4) { i ->
        drawRoundRect(filler, Offset(16f * u, from + (24f + i * 24f) * u), Size(size.width * (0.9f - i * 0.13f), 12f * u), CornerRadius(6f * u))
    }
}

/**
 * Shows [content] over a made-up post of [paragraphs] whose top edge is [top] dp down the screen, in an app
 * whose own bars take up the first [bars] dp of it.
 */
@Composable
internal fun OverFakePage(
    paragraphs: List<Paragraph>,
    top: Float,
    dark: Boolean,
    bars: Float,
    content: @Composable BoxScope.(FakePage, Rect) -> Unit,
) {
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val screen = with(density) { Size(SCREEN_WIDTH * this.density, SCREEN_HEIGHT * this.density) }
    val page = remember(paragraphs, top, dark, bars, density) { FakePage(measurer, paragraphs, top, dark, screen, density, bars) }
    Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) { page.draw(this) }
        content(page, Rect(Offset.Zero, screen))
    }
}

/** The size of the made-up screen, in dp. */
internal const val SCREEN_WIDTH = 411
internal const val SCREEN_HEIGHT = 891

/** Posts nobody wrote, for every verdict there is. */
internal object FakePosts {
    val machine = listOf(
        Paragraph(SlopLabel.AI, "I almost didn't share this. But leadership isn't about titles. It's about showing up."),
        Paragraph(SlopLabel.AI, "Last week a junior developer asked me a simple question. I didn't answer. I listened. And that changed everything."),
        Paragraph(SlopLabel.AI, "Here's what it taught me:\n\n→ Silence is a strategy.\n→ Growth starts where comfort ends.\n→ People don't quit jobs. They quit meetings."),
        Paragraph(SlopLabel.AI, "Agree? ♻️ Repost to help someone in your network."),
    )
    val person = listOf(
        Paragraph(SlopLabel.HUMAN, "Spent four hours today chasing a bug that turned out to be a trailing space in a config file. Four. The error said \"unknown host\" and I believed it like an idiot."),
        Paragraph(SlopLabel.HUMAN, "Anyway if your deploy only fails on the one machine nobody has touched since 2019, look at the file, not the network. My tea is cold and I am going to bed."),
    )
    val mixture = listOf(
        Paragraph(SlopLabel.HUMAN, "We moved the whole team off the old build server last month and honestly it went worse than I expected. Two people could not build at all for a day."),
        Paragraph(SlopLabel.ASSISTED, "Looking back, a gradual rollout would have reduced the risk considerably, and clearer communication ahead of the switch would have helped everyone prepare."),
        Paragraph(SlopLabel.AI, "The key takeaway? Migration isn't just a technical challenge. It's a cultural transformation that empowers teams to unlock their full potential."),
    )
    val polished = listOf(
        Paragraph(SlopLabel.ASSISTED, "Our little bakery turned ten this week. What began as a stall at the Saturday market has grown into a place where three generations of the same families meet for breakfast."),
        Paragraph(SlopLabel.ASSISTED, "We would like to thank everyone who has queued in the rain with us over the years. Your patience, and your appetite, made all of this possible."),
    )
    val long = List(6) { mixture }.flatten()
    val longMachine = List(5) { machine }.flatten()
}
