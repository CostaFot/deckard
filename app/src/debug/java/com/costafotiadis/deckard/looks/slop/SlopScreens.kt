package com.costafotiadis.deckard.looks.slop

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.costafotiadis.deckard.looks.AppScreensModel
import com.costafotiadis.deckard.looks.Choice
import com.costafotiadis.deckard.looks.Need
import com.costafotiadis.deckard.looks.feed.StatusBar
import com.costafotiadis.deckard.looks.word.flex

/** The clean part of the app, which is everything the goo has not reached. */
private class Clean(val ground: Color, val ink: Color, val muted: Color, val line: Color)

@Composable
private fun clean(): Clean = if (isSystemInDarkTheme()) {
    Clean(Color(0xFF1A1218), Color(0xFFFBEFF5), Color(0xFFBFA5B3), Color(0xFF38262F))
} else {
    Clean(Color(0xFFFFFFFF), Color(0xFF2A0E1C), Color(0xFF7D6370), Color(0xFFF3E3EA))
}

private val hanging = listOf(
    Triple(0.04f, 30f, 8f), Triple(0.13f, 74f, 10.5f), Triple(0.24f, 18f, 8f), Triple(0.35f, 46f, 9f), Triple(0.47f, 12f, 7f),
    Triple(0.58f, 34f, 8.5f), Triple(0.70f, 92f, 11.5f), Triple(0.81f, 26f, 8f), Triple(0.93f, 58f, 10f),
)

@Composable
private fun SlopPage(depth: Dp, title: String, size: Float, content: @Composable (Clean) -> Unit) {
    val clean = clean()
    val goo = remember { Goo() }
    Box(Modifier.fillMaxSize().background(clean.ground)) {
        Canvas(Modifier.fillMaxSize()) {
            val u = density
            val bottom = depth.toPx()
            goo.draw(
                this,
                Rect(-40f * u, -60f * u, this.size.width + 40f * u, bottom),
                hanging.map { (at, far, thick) -> Drip(this.size.width * at, bottom - 8f * u, far * u, thick * u) },
                seconds = 1.3f,
                round = 20f,
            )
        }
        Text(
            text = title,
            color = Wine,
            fontSize = size.sp,
            lineHeight = (size * 0.96f).sp,
            fontFamily = flex(900, 112f),
            letterSpacing = (size * -0.035f).sp,
            modifier = Modifier.padding(start = 22.dp, top = 76.dp),
        )
        content(clean)
        StatusBar(Wine)
    }
}

/** The setup screen: whatever he is about to find, coming down from the top. */
@Composable
fun SlopSetup(model: AppScreensModel) = SlopPage(depth = 166.dp, title = "Deckard", size = 72f) { clean ->
    val ready = model.canRead && model.canDraw
    Column(Modifier.padding(horizontal = 24.dp).padding(top = 288.dp)) {
        Permission(model.reading, model.canRead, clean)
        Rule(clean)
        Permission(model.drawing, model.canDraw, clean)
        Rule(clean)
        Row(Modifier.fillMaxWidth().padding(vertical = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("What you can change", color = clean.ink, fontSize = 18.sp, fontFamily = flex(700), modifier = Modifier.weight(1f))
            Icon(Icons.Rounded.ChevronRight, null, Modifier.size(24.dp), tint = clean.muted)
        }
    }
    Box(Modifier.fillMaxSize().padding(horizontal = 20.dp).padding(bottom = 40.dp), contentAlignment = Alignment.BottomCenter) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Double tap the goo on the left edge.", color = clean.muted, fontSize = 15.sp, fontFamily = flex(450))
            Spacer(Modifier.height(16.dp))
            Box(
                Modifier.fillMaxWidth().height(62.dp).clip(CircleShape).background(if (ready) Pink else Pink.copy(alpha = 0.35f)),
                contentAlignment = Alignment.Center,
            ) {
                Text(if (model.running) "Stop Deckard" else "Start Deckard", color = if (ready) Wine else clean.ink.copy(alpha = 0.6f), fontSize = 20.sp, fontFamily = flex(850, 108f))
            }
        }
    }
}

/** The settings screen. */
@Composable
fun SlopSettings(model: AppScreensModel) = SlopPage(depth = 172.dp, title = "What you\ncan change", size = 45f) { clean ->
    Column(Modifier.padding(horizontal = 24.dp).padding(top = 288.dp)) {
        Text("How he finds the text", color = clean.ink, fontSize = 20.sp, fontFamily = flex(850, 106f), modifier = Modifier.padding(bottom = 6.dp))
        model.finding.forEachIndexed { i, choice -> Pick(choice, i == model.found, clean) }
        Spacer(Modifier.height(24.dp))
        Text("The most he checks at once", color = clean.ink, fontSize = 20.sp, fontFamily = flex(850, 106f), modifier = Modifier.padding(bottom = 6.dp))
        model.limits.forEachIndexed { i, choice -> Pick(choice, i == model.limit, clean) }
    }
}

@Composable
private fun Rule(clean: Clean) = Box(Modifier.fillMaxWidth().height(1.5.dp).background(clean.line))

@Composable
private fun Permission(need: Need, granted: Boolean, clean: Clean) {
    Row(Modifier.padding(vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(need.title, color = clean.ink, fontSize = 18.sp, lineHeight = 23.sp, fontFamily = flex(700))
            Text(need.why, color = clean.muted, fontSize = 14.5.sp, lineHeight = 19.5.sp, fontFamily = flex(420))
        }
        Spacer(Modifier.width(14.dp))
        if (granted) {
            Icon(Icons.Rounded.Check, null, Modifier.size(28.dp), tint = Pink)
        } else {
            Blob("Allow", Wine, Pink)
        }
    }
}

@Composable
private fun Pick(choice: Choice, chosen: Boolean, clean: Clean) {
    Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(26.dp).border(2.5.dp, if (chosen) Pink else clean.muted.copy(alpha = 0.45f), CircleShape), contentAlignment = Alignment.Center) {
            if (chosen) {
                Canvas(Modifier.size(15.dp)) {
                    drawCircle(Pink)
                    drawCircle(Color.White.copy(alpha = 0.9f), size.width * 0.13f, Offset(size.width * 0.33f, size.height * 0.30f))
                }
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(choice.title, color = clean.ink, fontSize = 17.sp, lineHeight = 22.sp, fontFamily = flex(if (chosen) 750 else 550))
            Text(choice.note, color = clean.muted, fontSize = 13.5.sp, lineHeight = 17.5.sp, fontFamily = flex(420))
        }
    }
}
