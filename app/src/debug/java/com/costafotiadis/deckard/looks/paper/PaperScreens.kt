package com.costafotiadis.deckard.looks.paper

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.costafotiadis.deckard.looks.AppScreensModel
import com.costafotiadis.deckard.looks.Choice
import com.costafotiadis.deckard.looks.Need
import com.costafotiadis.deckard.looks.feed.StatusBar
import com.costafotiadis.deckard.looks.shade

private val LINE = 17.dp

/** A form off a printer, which is a page a machine prints and a person fills in. */
@Composable
private fun Form(paper: Stationery, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().background(paper.fanfold)) {
        Canvas(Modifier.fillMaxSize()) {
            val u = density
            val bar = LINE.toPx() * 3f
            var y = 50f * u
            while (y < size.height) {
                drawRect(paper.bar, Offset(STRIP * u, y), Size(size.width - 2f * STRIP * u, bar))
                y += bar * 2f
            }
            listOf(STRIP * u, size.width - STRIP * u).forEach { x ->
                drawLine(
                    paper.faint.copy(alpha = 0.5f),
                    Offset(x, 0f),
                    Offset(x, size.height),
                    1f * u,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.5f * u, 3f * u)),
                )
            }
            var hole = 50f * u
            while (hole < size.height) {
                listOf(9.5f * u, size.width - 9.5f * u).forEach { x -> drawCircle(paper.hole, 3.6f * u, Offset(x, hole)) }
                hole += 25.5f * u
            }
        }
        content()
        StatusBar(paper.ribbon)
    }
}

/** The setup screen: he prints what he needs, and it gets ticked and signed by hand. */
@Composable
fun PaperSetup(model: AppScreensModel) {
    val paper = stationery()
    val ready = model.canRead && model.canDraw
    Form(paper) {
        Column(Modifier.fillMaxSize().padding(horizontal = 36.dp).padding(top = 72.dp)) {
            DotText("DECKARD", 8.1.dp, paper.ribbon, dot = 0.94f)
            Spacer(Modifier.height(20.dp))
            Scrap(paper, Modifier.offset(x = (-6).dp).rotate(-1.6f).fillMaxWidth(0.86f)) {
                Text("A person wrote this line.", style = handwritten(25f, 30f, paper.ink))
            }
            Spacer(Modifier.height(15.dp))
            DotText("A machine wrote this one.", 2.2.dp, paper.ribbon)
            Spacer(Modifier.height(20.dp))
            DotText("He sets any post again in the hand of whoever wrote it.", 1.2.dp, paper.faint)
            Spacer(Modifier.height(34.dp))
            Field(model.reading, model.canRead, paper)
            Field(model.drawing, model.canDraw, paper)
            Row(Modifier.fillMaxWidth().padding(vertical = 15.dp), verticalAlignment = Alignment.CenterVertically) {
                DotText("What you can change", 1.62.dp, paper.ribbon)
                Spacer(Modifier.weight(1f))
                DotText(">", 2.2.dp, paper.ribbon)
            }
        }
        Box(Modifier.fillMaxSize().padding(horizontal = 34.dp).padding(bottom = 42.dp), contentAlignment = Alignment.BottomCenter) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                DotText("Double tap the paper on the left edge.", 1.2.dp, paper.faint)
                Spacer(Modifier.height(16.dp))
                Scrap(paper, Modifier.fillMaxWidth().rotate(-0.8f), tall = 66.dp, centred = true) {
                    Text(
                        text = if (model.running) "Stop Deckard" else "Start Deckard",
                        style = handwritten(34f, 40f, paper.ink.copy(alpha = if (ready) 1f else 0.4f)),
                    )
                }
            }
        }
    }
}

/** The settings screen: boxes printed by him, crossed by hand. */
@Composable
fun PaperSettings(model: AppScreensModel) {
    val paper = stationery()
    Form(paper) {
        Column(Modifier.fillMaxSize().padding(horizontal = 36.dp).padding(top = 84.dp)) {
            DotText("What you can change", 2.9.dp, paper.ribbon, leading = 11f, dot = 1.02f)
            Spacer(Modifier.height(36.dp))
            DotText("HOW HE FINDS THE TEXT", 1.5.dp, paper.faint)
            Spacer(Modifier.height(8.dp))
            model.finding.forEachIndexed { i, choice -> Option(choice, i == model.found, paper) }
            Spacer(Modifier.height(24.dp))
            DotText("THE MOST HE CHECKS AT ONCE", 1.5.dp, paper.faint)
            Spacer(Modifier.height(8.dp))
            model.limits.forEachIndexed { i, choice -> Option(choice, i == model.limit, paper) }
        }
    }
}

/** A piece torn out of a notebook and stuck on the form. */
@Composable
private fun Scrap(paper: Stationery, modifier: Modifier = Modifier, tall: Dp = 50.dp, centred: Boolean = false, content: @Composable () -> Unit) {
    Box(
        modifier.height(tall).drawBehind {
            val u = density
            val area = Rect(Offset.Zero, size)
            val shape = notePath(area, torn = true)
            shade(shape, blur = 6f, down = 2f, alpha = 70)
            ruledNote(shape, area, paper, size.height / 2f + 12f * u, 19f * u)
            drawPath(shape, paper.edge, style = Stroke(1f * u))
        }.padding(start = if (centred) 0.dp else 24.dp, end = 0.dp),
        contentAlignment = if (centred) Alignment.Center else Alignment.CenterStart,
    ) { content() }
}

@Composable
private fun Field(need: Need, granted: Boolean, paper: Stationery) {
    Row(Modifier.fillMaxWidth().padding(vertical = 13.dp)) {
        TickBox(granted, paper)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            DotText(need.title, 1.62.dp, paper.ribbon)
            Spacer(Modifier.height(8.dp))
            DotText(need.why, 1.08.dp, paper.faint)
        }
        if (!granted) {
            Spacer(Modifier.width(12.dp))
            Box(Modifier.border(1.5.dp, paper.ribbon).background(paper.ribbon).padding(horizontal = 12.dp, vertical = 11.dp)) {
                DotText("Allow", 1.5.dp, paper.fanfold)
            }
        }
    }
}

@Composable
private fun Option(choice: Choice, chosen: Boolean, paper: Stationery) {
    Row(Modifier.fillMaxWidth().padding(vertical = 11.dp)) {
        TickBox(chosen, paper)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            DotText(choice.title, 1.5.dp, paper.ribbon)
            Spacer(Modifier.height(8.dp))
            DotText(choice.note, 1.08.dp, paper.faint)
        }
    }
}

/** A printed box, with a tick through it in ink when it is on. */
@Composable
private fun TickBox(ticked: Boolean, paper: Stationery) {
    Canvas(Modifier.size(22.dp)) {
        val u = density
        drawRect(paper.ribbon, style = Stroke(1.5f * u))
        if (!ticked) return@Canvas
        val tick = Path().apply {
            moveTo(3f * u, 10f * u)
            quadraticTo(7f * u, 13f * u, 9.5f * u, 19f * u)
            quadraticTo(14f * u, 4f * u, 27f * u, -6f * u)
        }
        drawPath(tick, paper.ink, style = Stroke(3f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}
