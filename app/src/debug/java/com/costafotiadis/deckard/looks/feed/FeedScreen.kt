package com.costafotiadis.deckard.looks.feed

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toSize
import com.costafotiadis.deckard.looks.FakePost
import com.costafotiadis.deckard.looks.FakePosts
import com.costafotiadis.deckard.looks.Look
import com.costafotiadis.deckard.looks.PostBounds
import com.costafotiadis.deckard.looks.Stage
import kotlinx.coroutines.flow.first

/** How the made-up app is dressed. It belongs to the app, so it ignores what the phone is set to. */
data class FeedColors(
    val ground: Color,
    val gap: Color,
    val ink: Color,
    val muted: Color,
    val line: Color,
)

private val LightFeed = FeedColors(
    ground = Color(0xFFFFFFFF),
    gap = Color(0xFFEEF0F3),
    ink = Color(0xFF16181C),
    muted = Color(0xFF69707B),
    line = Color(0xFFE3E6EA),
)

private val DarkFeed = FeedColors(
    ground = Color(0xFF15171B),
    gap = Color(0xFF0B0C0E),
    ink = Color(0xFFE8EAED),
    muted = Color(0xFF939AA5),
    line = Color(0xFF282C32),
)

/**
 * A feed that belongs to nobody, for the looks to be drawn over. It scrolls itself so that the stage's
 * post is in the middle of the screen, reports where everything in that post is, and calls [onPlaced].
 *
 * With [byHand] on it has a row of the looks along the bottom, to change between them while trying, and
 * scrolling sends him away, because nothing he draws can follow the page. The picture between the last
 * two posts is left out then, so that there is always something to judge in the middle.
 */
@Composable
fun FeedScreen(stage: Stage, byHand: Boolean, onPlaced: () -> Unit) {
    val colors = if (stage.appDark) DarkFeed else LightFeed
    val scroll = rememberScrollState()
    val placed = remember { mutableStateMapOf<String, PostBounds>() }
    val screen = remember { mutableStateMapOf<Unit, Rect>() }

    LaunchedEffect(stage.post.id) {
        val post = stage.post
        val (bounds, height) = snapshotFlow { placed[post.id] to screen[Unit]?.height }
            .first { (bounds, height) -> bounds != null && bounds.text.height > 0f && height != null }
        val whole = bounds!!.whole
        val middle = height!! / 2f
        if (!byHand || middle !in whole.top..whole.bottom) {
            scroll.scrollTo((scroll.value + whole.center.y - middle).toInt())
        }
        repeat(3) { withFrameNanos { } }
        stage.bounds = placed.getValue(post.id)
        onPlaced()
    }
    LaunchedEffect(byHand) {
        if (!byHand) return@LaunchedEffect
        snapshotFlow { Triple(screen[Unit]?.center?.y, placed.toMap(), stage.running) }.collect { (middle, all, running) ->
            if (middle == null || running) return@collect
            val under = all.entries.firstOrNull { middle in it.value.whole.top..it.value.whole.bottom }
            if (under != null) {
                stage.post = FakePosts.of(under.key)
                stage.bounds = under.value
            }
        }
    }

    LaunchedEffect(byHand) {
        if (!byHand) return@LaunchedEffect
        snapshotFlow { scroll.isScrollInProgress }.collect { scrolling ->
            if (scrolling && stage.running && stage.look != Look.Today) stage.close()
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(colors.gap)
            .onGloballyPositioned { screen[Unit] = it.whole() },
    ) {
        Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
            Spacer(Modifier.height(104.dp))
            PicturePost(colors, "Joss Adeyemi", "Walks before work", 0xFF3B82C4)
            FakePosts.all.forEach { post ->
                PostCard(
                    post = post,
                    colors = colors,
                    onPlaced = { placed[post.id] = it },
                )
                if (post === FakePosts.machine && !byHand) PicturePost(colors, "Theo Lindqvist", "Slow boats", 0xFFB4548F)
            }
            PicturePost(colors, "Nadia Rahimi", "Mostly hills", 0xFF6B8E23)
            Spacer(Modifier.height(320.dp))
        }
        TopBar(colors)
        BottomBar(colors, Modifier.align(Alignment.BottomCenter))
        if (byHand) LookPicker(stage, Modifier.align(Alignment.BottomCenter).padding(bottom = 84.dp))
    }
}

/** The box round each passage of [post], as laid out in [lines] with its corner at [origin]. */
private fun passagesOf(post: FakePost, lines: TextLayoutResult, origin: Offset): List<Rect> {
    var from = 0
    return post.passages.map { passage ->
        val first = lines.getLineForOffset(from)
        val last = lines.getLineForOffset(from + passage.text.length - 1)
        from += passage.text.length + 2
        Rect(
            left = origin.x,
            top = origin.y + lines.getLineTop(first),
            right = origin.x + lines.size.width,
            bottom = origin.y + lines.getLineBottom(last),
        )
    }
}

/** Where this is on the screen, scrolled off it or not. */
private fun LayoutCoordinates.whole(): Rect = Rect(positionInRoot(), size.toSize())

@Composable
private fun PostCard(post: FakePost, colors: FeedColors, onPlaced: (PostBounds) -> Unit) {
    val parts = remember { mutableStateMapOf<String, Rect>() }
    val lines = remember { mutableStateOf<TextLayoutResult?>(null) }
    fun place(part: String, at: LayoutCoordinates) {
        parts[part] = at.whole()
        onPlaced(
            PostBounds(
                whole = parts["whole"] ?: return,
                name = parts["name"] ?: return,
                text = parts["text"] ?: return,
                passages = passagesOf(post, lines.value ?: return, parts.getValue("text").topLeft),
            ),
        )
    }
    Column(
        Modifier
            .fillMaxWidth()
            .background(colors.ground)
            .onGloballyPositioned { place("whole", it) }
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Header(
            name = post.author,
            about = post.about,
            ago = post.ago,
            avatar = post.avatar,
            colors = colors,
            nameModifier = Modifier.onGloballyPositioned { place("name", it) },
        )
        Text(
            text = post.text,
            color = colors.ink,
            fontSize = 15.5.sp,
            lineHeight = 21.5.sp,
            onTextLayout = { lines.value = it },
            modifier = Modifier
                .padding(top = 12.dp)
                .onGloballyPositioned { place("text", it) },
        )
        Actions(likes = post.likes, replies = post.replies, colors = colors)
    }
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun Header(
    name: String,
    about: String,
    ago: String,
    avatar: Long,
    colors: FeedColors,
    nameModifier: Modifier = Modifier,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Avatar(Color(avatar), Modifier.size(42.dp))
        Spacer(Modifier.width(11.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = name,
                color = colors.ink,
                fontSize = 15.5.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = nameModifier,
            )
            Text(text = "$about · $ago", color = colors.muted, fontSize = 13.sp, lineHeight = 17.sp)
        }
        Icon(Icons.Outlined.MoreHoriz, null, Modifier.size(22.dp), tint = colors.muted)
    }
}

@Composable
private fun Actions(likes: Int, replies: Int, colors: FeedColors) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(26.dp),
    ) {
        Count(Icons.Outlined.FavoriteBorder, "%,d".format(likes), colors)
        Count(Icons.Outlined.ChatBubbleOutline, "$replies", colors)
        Icon(Icons.Outlined.Share, null, Modifier.size(20.dp), tint = colors.muted)
    }
}

@Composable
private fun Count(icon: ImageVector, count: String, colors: FeedColors) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        Icon(icon, null, Modifier.size(20.dp), tint = colors.muted)
        Text(count, color = colors.muted, fontSize = 13.5.sp)
    }
}

/** A head and shoulders in a circle: somebody, but nobody. */
@Composable
private fun Avatar(color: Color, modifier: Modifier) {
    Canvas(modifier.clip(CircleShape)) {
        val r = size.minDimension
        drawRect(Brush.verticalGradient(listOf(color.copy(alpha = 0.55f), color)))
        drawCircle(Color.White.copy(alpha = 0.92f), r * 0.19f, Offset(r * 0.5f, r * 0.39f))
        drawCircle(Color.White.copy(alpha = 0.92f), r * 0.36f, Offset(r * 0.5f, r * 0.99f))
    }
}

@Composable
private fun PicturePost(colors: FeedColors, name: String, about: String, avatar: Long) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(colors.ground)
            .padding(vertical = 14.dp),
    ) {
        Box(Modifier.padding(horizontal = 16.dp)) { Header(name, about, "3h", avatar, colors) }
        Hills(Color(avatar), Modifier.padding(top = 12.dp).fillMaxWidth().height(230.dp))
        Box(Modifier.padding(horizontal = 16.dp)) { Actions(likes = 312, replies = 14, colors = colors) }
    }
    Spacer(Modifier.height(8.dp))
}

/** A landscape made of three curves, tinted by [color]. */
@Composable
private fun Hills(color: Color, modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        drawRect(Brush.verticalGradient(listOf(color.copy(alpha = 0.32f), Color(0xFFFCE4C8))))
        drawCircle(Color(0xFFFFF4DC), h * 0.13f, Offset(w * 0.72f, h * 0.34f))
        listOf(0.52f to 0.35f, 0.66f to 0.62f, 0.82f to 0.95f).forEachIndexed { index, (top, alpha) ->
            val hill = Path().apply {
                moveTo(0f, h * (top + 0.10f * (index % 2)))
                cubicTo(w * 0.25f, h * (top - 0.16f), w * 0.45f, h * (top + 0.16f), w * 0.62f, h * top)
                cubicTo(w * 0.78f, h * (top - 0.13f), w * 0.9f, h * (top + 0.02f), w, h * (top - 0.05f))
                lineTo(w, h)
                lineTo(0f, h)
                close()
            }
            drawPath(hill, color.copy(alpha = alpha))
        }
    }
}

@Composable
private fun TopBar(colors: FeedColors) {
    Column(Modifier.fillMaxWidth().background(colors.ground)) {
        StatusBar(colors.ink)
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(52.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("plaza", color = colors.ink, fontSize = 23.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.8).sp)
            Spacer(Modifier.weight(1f))
            Icon(Icons.Outlined.Search, null, Modifier.size(24.dp), tint = colors.ink)
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(colors.line))
    }
}

/** The clock, signal and battery a phone would have there; the simulator has no system bars of its own. */
@Composable
fun StatusBar(ink: Color, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth().height(44.dp).padding(start = 26.dp, end = 22.dp, top = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("19:28", color = ink, fontSize = 14.5.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.weight(1f))
        Canvas(Modifier.size(width = 58.dp, height = 13.dp)) {
            val u = size.height / 13f
            repeat(4) { bar ->
                val tall = (4f + bar * 2.6f) * u
                drawRoundRect(
                    color = ink,
                    topLeft = Offset(bar * 4.4f * u, size.height - tall),
                    size = Size(3f * u, tall),
                    cornerRadius = CornerRadius(1f * u),
                )
            }
            val left = 30f * u
            drawRoundRect(
                color = ink.copy(alpha = 0.5f),
                topLeft = Offset(left, 1f * u),
                size = Size(24f * u, 11.4f * u),
                cornerRadius = CornerRadius(3.4f * u),
                style = Stroke(1.1f * u),
            )
            drawRoundRect(
                color = ink,
                topLeft = Offset(left + 2f * u, 3f * u),
                size = Size(15f * u, 7.4f * u),
                cornerRadius = CornerRadius(1.8f * u),
            )
        }
    }
}

@Composable
private fun BottomBar(colors: FeedColors, modifier: Modifier) {
    Column(modifier.fillMaxWidth().background(colors.ground)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(colors.line))
        Row(
            modifier = Modifier.fillMaxWidth().height(54.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.Home, null, Modifier.size(26.dp), tint = colors.ink)
            Icon(Icons.Outlined.Notifications, null, Modifier.size(26.dp), tint = colors.muted)
            Icon(Icons.Outlined.PersonOutline, null, Modifier.size(26.dp), tint = colors.muted)
        }
        Box(Modifier.fillMaxWidth().height(24.dp), contentAlignment = Alignment.Center) {
            Box(
                Modifier
                    .size(width = 124.dp, height = 4.5.dp)
                    .background(colors.ink.copy(alpha = 0.75f), RoundedCornerShape(3.dp)),
            )
        }
    }
}

@Composable
private fun LookPicker(stage: Stage, modifier: Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(Color(0xE6202329))
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Look.entries.forEach { look ->
            val chosen = stage.look == look
            Text(
                text = look.title,
                color = if (chosen) Color(0xFF15171B) else Color.White,
                fontSize = 13.sp,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (chosen) Color.White else Color.White.copy(alpha = 0.14f))
                    .clickable { stage.look = look }
                    .padding(horizontal = 12.dp, vertical = 7.dp),
            )
        }
        Text(
            text = if (stage.appDark) "Light app" else "Dark app",
            color = Color.White,
            fontSize = 13.sp,
            modifier = Modifier
                .clip(CircleShape)
                .clickable { stage.appDark = !stage.appDark }
                .padding(horizontal = 12.dp, vertical = 7.dp),
        )
    }
}
