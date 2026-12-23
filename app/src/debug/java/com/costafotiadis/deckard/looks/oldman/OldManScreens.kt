package com.costafotiadis.deckard.looks.oldman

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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.costafotiadis.deckard.looks.AppScreensModel
import com.costafotiadis.deckard.looks.Choice
import com.costafotiadis.deckard.looks.Need
import com.costafotiadis.deckard.looks.feed.StatusBar
import com.costafotiadis.deckard.slop.SlopLabel

/** An afternoon sky by day and a starry one by night, with a card he can look over the top of. */
private class Sky(val top: Color, val bottom: Color, val card: Color, val ink: Color, val muted: Color, val line: Color, val stars: Float)

@Composable
private fun sky(): Sky = if (isSystemInDarkTheme()) {
    Sky(Color(0xFF0D1124), Color(0xFF171D3C), Color(0xFF2A3259), Color(0xFFF1F2F8), Color(0xFFB2B9D2), Color(0xFF3D4674), 1f)
} else {
    Sky(Color(0xFFC3D2F5), Color(0xFFE7ECFB), Color(0xFFFFFFFF), Color(0xFF1C2036), Color(0xFF5D6581), Color(0xFFE4E8F4), 0f)
}

private val HatBlue = Mood().hat

@Composable
private fun SkyPage(content: @Composable (Sky) -> Unit) {
    val sky = sky()
    Box(
        Modifier.fillMaxSize().drawBehind {
            drawRect(Brush.verticalGradient(listOf(sky.top, sky.bottom)))
            if (sky.stars > 0f) night()
        },
    ) {
        content(sky)
        StatusBar(sky.ink)
    }
}

private fun DrawScope.night() {
    val u = density
    listOf(
        Triple(0.07f, 0.115f, 1.6f), Triple(0.62f, 0.075f, 1.1f), Triple(0.72f, 0.135f, 1.9f), Triple(0.93f, 0.105f, 1.3f),
        Triple(0.54f, 0.20f, 1.2f), Triple(0.88f, 0.20f, 1.5f), Triple(0.05f, 0.25f, 1.2f), Triple(0.96f, 0.30f, 1.8f),
        Triple(0.44f, 0.265f, 1f),
    ).forEach { (x, y, r) -> drawCircle(Color.White.copy(alpha = 0.75f), r * u, Offset(size.width * x, size.height * y)) }
}

/** The setup screen, which he runs: he looks over the card and says what is missing. */
@Composable
fun OldManSetup(model: AppScreensModel) = SkyPage { sky ->
    val ledge = 338.dp
    val ready = model.canRead && model.canDraw
    Column(Modifier.padding(start = 24.dp, top = 66.dp)) {
        Text("Deckard", color = sky.ink, fontSize = 48.sp, lineHeight = 50.sp, fontFamily = bricolage(800), letterSpacing = (-1.4).sp)
        Text("AI-slop detector", color = sky.muted, fontSize = 17.sp, fontFamily = bricolage(500))
    }
    Card(ledge, sky) {
        PermissionRow(model.reading, model.canRead, sky)
        Line(sky)
        PermissionRow(model.drawing, model.canDraw, sky)
        Line(sky)
        Row(Modifier.fillMaxWidth().padding(vertical = 17.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("What you can change", color = sky.ink, fontSize = 17.5.sp, fontFamily = bricolage(650), modifier = Modifier.weight(1f))
            Icon(Icons.Rounded.ChevronRight, null, Modifier.size(24.dp), tint = sky.muted)
        }
    }
    Peeking(ledge, 104.dp, if (ready) Mood.of(SlopLabel.HUMAN).copy(hat = HatBlue, hatShade = Mood().hatShade) else Mood.Looking.copy(lookX = 0.7f, lookY = 0.8f))
    Said(
        text = if (ready) "Ready when you are." else "One more thing and I can start.",
        x = 176.dp,
        y = ledge - 104.dp,
    )
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "Double tap my hat on the left edge.\nI read the post in the middle of the screen.",
                color = sky.muted,
                fontSize = 15.5.sp,
                lineHeight = 21.sp,
                fontFamily = bricolage(500),
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(bottom = 16.dp),
            )
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(60.dp)
                    .clip(CircleShape)
                    .background(if (ready) HatBlue else HatBlue.copy(alpha = 0.40f)),
                contentAlignment = Alignment.Center,
            ) {
                Text(if (model.running) "Stop Deckard" else "Start Deckard", color = Color.White, fontSize = 18.5.sp, fontFamily = bricolage(700))
            }
        }
    }
}

/** The settings screen, where he has an eye on whatever is chosen. */
@Composable
fun OldManSettings(model: AppScreensModel) = SkyPage { sky ->
    val ledge = 244.dp
    Text(
        text = "What you\ncan change",
        color = sky.ink,
        fontSize = 38.sp,
        lineHeight = 40.sp,
        fontFamily = bricolage(800),
        letterSpacing = (-1).sp,
        modifier = Modifier.padding(start = 24.dp, top = 84.dp),
    )
    Column(Modifier.padding(top = ledge)) {
        Card(0.dp, sky) { Choices("How I find the text", model.finding, model.found, sky) }
        Spacer(Modifier.height(14.dp))
        Card(0.dp, sky) { Choices("The most I check at once", model.limits, model.limit, sky) }
    }
    Peeking(ledge, 312.dp, Mood.Reading.copy(lookX = -0.6f, lookY = 0.9f), shown = 22f)
}

@Composable
private fun Peeking(ledge: Dp, x: Dp, mood: Mood, shown: Float = 62f) {
    Canvas(Modifier.fillMaxSize()) {
        val unit = 0.80f * density
        wizard(Offset(x.toPx(), ledge.toPx() - shown * unit), unit, mood, turn = -2f, ledge = ledge.toPx())
    }
}

@Composable
private fun Said(text: String, x: Dp, y: Dp) {
    val speech = speech()
    Box(
        Modifier
            .offset(x, y)
            .drawBehind { bubble(speech, tailUp = 22f) }
            .padding(start = 13.dp)
            .widthIn(max = 200.dp)
            .padding(horizontal = 16.dp, vertical = 13.dp),
    ) {
        Text(text, color = speech.ink, fontSize = 18.sp, lineHeight = 22.sp, fontFamily = bricolage(650))
    }
}

@Composable
private fun Card(top: Dp, sky: Sky, content: @Composable () -> Unit) {
    Column(
        Modifier
            .padding(top = top)
            .padding(horizontal = 14.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .background(sky.card)
            .padding(horizontal = 20.dp, vertical = 8.dp),
    ) { content() }
}

@Composable
private fun Line(sky: Sky) = Box(Modifier.fillMaxWidth().height(1.dp).background(sky.line))

@Composable
private fun PermissionRow(need: Need, granted: Boolean, sky: Sky) {
    Row(Modifier.padding(vertical = 15.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(need.title, color = sky.ink, fontSize = 17.5.sp, lineHeight = 22.sp, fontFamily = bricolage(650))
            Text(need.why.replace("him", "me"), color = sky.muted, fontSize = 14.5.sp, lineHeight = 19.sp, fontFamily = bricolage(420))
        }
        Spacer(Modifier.width(14.dp))
        if (granted) {
            Box(Modifier.size(30.dp).clip(CircleShape).background(Mood.of(SlopLabel.HUMAN).hat), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Check, null, Modifier.size(20.dp), tint = Color.White)
            }
        } else {
            Box(Modifier.clip(CircleShape).background(HatBlue).padding(horizontal = 16.dp, vertical = 9.dp)) {
                Text("Allow", color = Color.White, fontSize = 15.sp, fontFamily = bricolage(700))
            }
        }
    }
}

@Composable
private fun Choices(title: String, choices: List<Choice>, chosen: Int, sky: Sky) {
    Text(title, color = sky.ink, fontSize = 19.sp, fontFamily = bricolage(750), modifier = Modifier.padding(top = 14.dp, bottom = 6.dp))
    choices.forEachIndexed { i, choice ->
        Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(24.dp).clip(CircleShape).then(
                    if (i == chosen) Modifier.background(HatBlue) else Modifier.border(2.dp, sky.muted.copy(alpha = 0.5f), CircleShape),
                ),
                contentAlignment = Alignment.Center,
            ) { if (i == chosen) Icon(Icons.Rounded.Check, null, Modifier.size(17.dp), tint = Color.White) }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(choice.title, color = sky.ink, fontSize = 16.5.sp, lineHeight = 21.sp, fontFamily = bricolage(if (i == chosen) 700 else 550))
                Text(choice.note, color = sky.muted, fontSize = 13.5.sp, lineHeight = 17.sp, fontFamily = bricolage(420))
            }
        }
    }
}
