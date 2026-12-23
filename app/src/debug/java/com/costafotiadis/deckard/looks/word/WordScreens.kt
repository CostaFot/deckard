package com.costafotiadis.deckard.looks.word

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.costafotiadis.deckard.looks.AppScreensModel
import com.costafotiadis.deckard.looks.Choice
import com.costafotiadis.deckard.looks.FakePost
import com.costafotiadis.deckard.looks.FakePosts
import com.costafotiadis.deckard.looks.Need
import com.costafotiadis.deckard.looks.feed.StatusBar

/** The setup screen in the phone's own manner, led by the three things he can say. */
@Composable
fun WordSetup(model: AppScreensModel) {
    val plain = plain()
    Box(Modifier.fillMaxSize().background(plain.ground)) {
        StatusBar(plain.ink)
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            Spacer(Modifier.height(82.dp))
            Column(Modifier.padding(horizontal = 8.dp)) {
                Text("Deckard", color = plain.ink, fontSize = 44.sp, lineHeight = 48.sp, fontFamily = flex(760, 112f), letterSpacing = (-1).sp)
                Text(
                    text = "Says who wrote what you are reading, in one word.",
                    color = plain.muted,
                    fontSize = 17.sp,
                    lineHeight = 23.sp,
                    fontFamily = flex(400),
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            Spacer(Modifier.height(22.dp))
            Group {
                listOf(FakePosts.human, FakePosts.mixed, FakePosts.machine).forEachIndexed { i, post ->
                    Cell(top = i == 0, bottom = i == 2) { Example(post, plain) }
                }
            }
            Label("Allow these two first", plain)
            Group {
                Cell(top = true, bottom = false) { Permission(model.reading, model.canRead, plain) }
                Cell(top = false, bottom = true) { Permission(model.drawing, model.canDraw, plain) }
            }
            Spacer(Modifier.height(8.dp))
            Group {
                Cell(top = true, bottom = true) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("What you can change", color = plain.ink, fontSize = 16.5.sp, fontFamily = flex(550), modifier = Modifier.weight(1f))
                        Icon(Icons.Rounded.ChevronRight, null, Modifier.size(24.dp), tint = plain.muted)
                    }
                }
            }
        }
        Column(Modifier.align(Alignment.BottomCenter).padding(horizontal = 16.dp).padding(bottom = 40.dp)) {
            Text(
                text = "Double tap the pill on the left edge to ask him.",
                color = plain.muted,
                fontSize = 14.sp,
                fontFamily = flex(400),
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 12.dp),
            )
            Box(
                Modifier.fillMaxWidth().height(58.dp).clip(CircleShape).background(plain.ink),
                contentAlignment = Alignment.Center,
            ) {
                Text(if (model.running) "Stop Deckard" else "Start Deckard", color = plain.ground, fontSize = 17.sp, fontFamily = flex(650))
            }
        }
    }
}

/** The settings screen in the phone's own manner. */
@Composable
fun WordSettings(model: AppScreensModel) {
    val plain = plain()
    Box(Modifier.fillMaxSize().background(plain.ground)) {
        StatusBar(plain.ink)
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            Spacer(Modifier.height(58.dp))
            Box(Modifier.size(44.dp).clip(CircleShape).background(plain.chip), contentAlignment = Alignment.Center) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, Modifier.size(22.dp), tint = plain.ink)
            }
            Text(
                text = "What you can change",
                color = plain.ink,
                fontSize = 32.sp,
                lineHeight = 38.sp,
                fontFamily = flex(700, 108f),
                letterSpacing = (-0.6).sp,
                modifier = Modifier.padding(start = 8.dp, top = 22.dp),
            )
            Label("How he finds the text", plain)
            Choices(model.finding, model.found, plain)
            Label("The most he checks at once", plain)
            Choices(model.limits, model.limit, plain)
        }
    }
}

@Composable
private fun Choices(choices: List<Choice>, chosen: Int, plain: Plain) {
    Group {
        choices.forEachIndexed { i, choice ->
            Cell(top = i == 0, bottom = i == choices.lastIndex) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(choice.title, color = plain.ink, fontSize = 16.5.sp, lineHeight = 21.sp, fontFamily = flex(if (i == chosen) 650 else 500))
                        Text(choice.note, color = plain.muted, fontSize = 13.5.sp, lineHeight = 18.sp, fontFamily = flex(400))
                    }
                    Spacer(Modifier.width(14.dp))
                    Radio(i == chosen, plain)
                }
            }
        }
    }
}

@Composable
private fun Radio(on: Boolean, plain: Plain) {
    Box(
        modifier = Modifier
            .size(24.dp)
            .clip(CircleShape)
            .then(if (on) Modifier.background(plain.ink) else Modifier.border(2.dp, plain.muted.copy(alpha = 0.55f), CircleShape)),
        contentAlignment = Alignment.Center,
    ) {
        if (on) Icon(Icons.Rounded.Check, null, Modifier.size(17.dp), tint = plain.card)
    }
}

@Composable
private fun Label(text: String, plain: Plain) {
    Text(
        text = text,
        color = plain.muted,
        fontSize = 14.sp,
        fontFamily = flex(600),
        modifier = Modifier.padding(start = 8.dp, top = 22.dp, bottom = 8.dp),
    )
}

@Composable
private fun Group(content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp), content = content)
}

@Composable
private fun Cell(top: Boolean, bottom: Boolean, content: @Composable () -> Unit) {
    val outer = 22.dp
    val inner = 5.dp
    val shape: Shape = RoundedCornerShape(
        topStart = if (top) outer else inner,
        topEnd = if (top) outer else inner,
        bottomStart = if (bottom) outer else inner,
        bottomEnd = if (bottom) outer else inner,
    )
    Box(Modifier.fillMaxWidth().clip(shape).background(plain().card).padding(horizontal = 16.dp, vertical = 13.dp)) { content() }
}

@Composable
private fun Example(post: FakePost, plain: Plain) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(28.dp).clip(CircleShape).background(Color(post.avatar)))
        Spacer(Modifier.width(12.dp))
        Text(post.author, color = plain.ink, fontSize = 15.5.sp, fontFamily = flex(600))
        Spacer(Modifier.width(8.dp))
        Row(Modifier.height(24.dp).clip(CircleShape), verticalAlignment = Alignment.CenterVertically) {
            Box(contentAlignment = Alignment.Center) {
                Row(Modifier.matchParentSize()) {
                    if (post.human > 0) Box(Modifier.weight(post.human.toFloat()).fillMaxHeight().background(Person))
                    if (post.machine > 0) Box(Modifier.weight(post.machine.toFloat()).fillMaxHeight().background(Machine))
                }
                Text(post.word, color = Color.White, fontSize = 13.sp, fontFamily = flex(700), modifier = Modifier.padding(horizontal = 10.dp))
            }
        }
    }
}

@Composable
private fun Permission(need: Need, granted: Boolean, plain: Plain) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(need.title, color = plain.ink, fontSize = 16.5.sp, lineHeight = 21.sp, fontFamily = flex(550))
            Text(need.why, color = plain.muted, fontSize = 13.5.sp, lineHeight = 18.sp, fontFamily = flex(400))
        }
        Spacer(Modifier.width(14.dp))
        if (granted) {
            Icon(Icons.Rounded.Check, null, Modifier.size(24.dp), tint = Person)
        } else {
            Chip("Allow", plain.ink, plain.card)
        }
    }
}
