package com.costafotiadis.deckard.looks.oldman

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser
import com.costafotiadis.deckard.looks.mix
import com.costafotiadis.deckard.slop.SlopLabel

private fun shape(data: String): Path = PathParser().parsePathString(data).toPath()

private val hat = shape("M-42 -54 C-37 -91 -26 -125 2 -144 C18 -155 46 -154 62 -135 C50 -136 38 -131 31 -119 C36 -99 40 -77 42 -55 Z")
private val hatFold = shape("M31 -119 C36 -99 40 -77 42 -55 L18 -53 C20 -81 16 -105 2 -125 C12 -119 22 -117 31 -119 Z")
private val hatCrease = shape("M-9 -120 C-2 -115 8 -113 16 -115")
private val band = shape("M-41 -57 C-20 -51 20 -51 42 -58 L40.5 -71 C20 -64 -18 -64 -39.4 -70 Z")
private val brim = shape("M-72 -41 C-64 -57 -34 -63 0 -63 C34 -63 64 -58 72 -44 C76 -35 58 -32 40 -30 C14 -26 -14 -26 -40 -29 C-58 -31 -76 -33 -72 -41 Z")
private val brimUnder = shape("M-72 -41 C-60 -37 -34 -34 0 -34 C34 -34 60 -38 72 -44 C76 -35 58 -32 40 -30 C14 -26 -14 -26 -40 -29 C-58 -31 -76 -33 -72 -41 Z")
private val star = shape("M0 -11.5 L3.3 -4.1 L11 -3.5 L5.3 2 L7 9.7 L0 5.6 L-7 9.7 L-5.3 2 L-11 -3.5 L-3.3 -4.1 Z")
private val head = shape("M-43 -30 C-46 -6 -46 18 -40 34 C-30 52 30 52 40 34 C46 18 46 -6 43 -30 Z")
private val hairLeft = shape("M-38 -28 C-52 -30 -60 -22 -55 -13 C-66 -10 -66 3 -57 6 C-66 12 -62 26 -51 26 C-52 34 -44 40 -36 34 Z")
private val hairRight = shape("M38 -28 C52 -30 60 -22 55 -13 C66 -10 66 3 57 6 C66 12 62 26 51 26 C52 34 44 40 36 34 Z")
private val beard = shape(
    "M-46 14 C-60 38 -56 72 -44 92 C-46 100 -40 106 -33 104 C-30 116 -20 122 -13 117 C-8 130 6 134 12 122 " +
        "C20 128 32 120 33 108 C42 110 48 102 45 93 C57 72 60 38 46 14 C40 34 22 40 0 40 C-22 40 -40 34 -46 14 Z",
)
private val locks = listOf("M-28 66 C-30 80 -26 92 -18 104", "M-4 72 C-6 88 -2 102 6 114", "M24 66 C26 80 24 92 18 104").map(::shape)
private val moustache = shape(
    "M0 31 C-8 24 -26 25 -38 36 C-46 43 -56 42 -58 33 C-66 48 -52 63 -34 58 C-20 55 -8 50 0 42 " +
        "C8 50 20 55 34 58 C52 63 66 48 58 33 C56 42 46 43 38 36 C26 25 8 24 0 31 Z",
)
private val nose = shape("M-15 17 C-16 6 -8 0 0 0 C8 0 16 6 15 17 C15 27 8 32 0 32 C-8 32 -15 27 -15 17 Z")
private val brow = shape(
    "M20 3 C21 -4 13 -10 5 -9 C-3 -12 -14 -11 -22 -5 C-30 -6 -36 -1 -36 5 C-31 2 -29 4 -30 9 C-24 5 -19 5 -17 9 " +
        "C-13 6 -7 6 -4 9 C1 7 6 6 10 8 C16 9 19 7 20 3 Z",
)
private val fingers = shape(
    "M-21 -6 C-21 -13 -12 -13 -12 -6 L-12 10 C-12 17 -21 17 -21 10 Z M-10.5 -8 C-10.5 -15 -1 -15 -1 -8 L-1 12 C-1 19 -10.5 19 -10.5 12 Z " +
        "M0.5 -8 C0.5 -15 10 -15 10 -8 L10 11 C10 18 0.5 18 0.5 11 Z M11.5 -6 C11.5 -13 20 -13 20 -6 L20 8 C20 15 11.5 15 11.5 8 Z",
)
private val grin = shape("M-19 44 C-15 66 15 66 19 44 Z")
private val tongue = shape("M-11 57 C-6 65 6 65 11 57 C6 53 -6 53 -11 57 Z")

private val Skin = Color(0xFFF2C29B)
private val SkinDark = Color(0xFFE0A67D)
private val Nose = Color(0xFFE99C78)
private val Blush = Color(0x80E98F73)
private val Hair = Color(0xFFE4E0D4)
private val Beard = Color(0xFFEFECE3)
private val BeardLine = Color(0xFFD3CEBF)
private val Gold = Color(0xFFB98427)
private val GoldLight = Color(0xFFF0C766)
private val Pupil = Color(0xFF2B2733)
private val Mouth = Color(0xFF7A2A2A)
private val Star = Color(0xFFFFE08A)

/**
 * Everything on his face that can move, so that any two moods have every mood between them. Lids go from
 * 0, wide open, to 1, shut; brows are how high they sit and how far they are turned.
 */
data class Mood(
    val lookX: Float = 0f,
    val lookY: Float = 0f,
    val leftLid: Float = 0.12f,
    val rightLid: Float = 0.12f,
    val leftBrow: Offset = Offset(-28f, -2f),
    val rightBrow: Offset = Offset(-28f, 2f),
    val happy: Float = 0f,
    val frown: Float = 0f,
    val skew: Float = 0f,
    val hat: Color = Color(0xFF3D4796),
    val hatShade: Color = Color(0xFF2C3474),
) {
    /** This mood on its way to [other]. */
    fun towards(other: Mood, f: Float): Mood = Mood(
        lookX = mix(lookX, other.lookX, f),
        lookY = mix(lookY, other.lookY, f),
        leftLid = mix(leftLid, other.leftLid, f),
        rightLid = mix(rightLid, other.rightLid, f),
        leftBrow = Offset(mix(leftBrow.x, other.leftBrow.x, f), mix(leftBrow.y, other.leftBrow.y, f)),
        rightBrow = Offset(mix(rightBrow.x, other.rightBrow.x, f), mix(rightBrow.y, other.rightBrow.y, f)),
        happy = mix(happy, other.happy, f),
        frown = mix(frown, other.frown, f),
        skew = mix(skew, other.skew, f),
        hat = lerp(hat, other.hat, f.coerceIn(0f, 1f)),
        hatShade = lerp(hatShade, other.hatShade, f.coerceIn(0f, 1f)),
    )

    /** The same mood in the middle of a blink. */
    fun blinking(f: Float): Mood = copy(leftLid = mix(leftLid, 1f, f), rightLid = mix(rightLid, 1f, f))

    companion object {
        val Looking = Mood(leftBrow = Offset(-31f, -4f), rightBrow = Offset(-31f, 4f), leftLid = 0.05f, rightLid = 0.05f)
        val Reading = Mood(lookY = 0.75f, leftLid = 0.33f, rightLid = 0.33f, leftBrow = Offset(-24f, 5f), rightBrow = Offset(-24f, -5f))

        /** What he makes of it. The hat goes with it, so it can be read from across the room. */
        fun of(label: SlopLabel): Mood = when (label) {
            SlopLabel.AI -> Mood(
                lookY = 0.1f,
                leftLid = 0.5f,
                rightLid = 0.5f,
                leftBrow = Offset(-20f, 12f),
                rightBrow = Offset(-20f, -12f),
                frown = 1f,
                hat = Color(0xFFD8402F),
                hatShade = Color(0xFFA92B1E),
            )

            SlopLabel.ASSISTED -> Mood(
                lookX = 0.8f,
                lookY = 0.1f,
                leftLid = 0.46f,
                rightLid = 0.04f,
                leftBrow = Offset(-20f, 8f),
                rightBrow = Offset(-36f, 9f),
                skew = 1f,
                hat = Color(0xFFE5A02B),
                hatShade = Color(0xFFB87914),
            )

            SlopLabel.HUMAN -> Mood(
                leftBrow = Offset(-34f, -8f),
                rightBrow = Offset(-34f, 8f),
                happy = 1f,
                hat = Color(0xFF1F8F63),
                hatShade = Color(0xFF136B48),
            )
        }
    }
}

/**
 * The old man, with the point between his eyes at [at] and one unit of his drawing [unit] pixels. When
 * [ledge] is given he is behind something whose top edge is there, in pixels down the screen: he is cut
 * off by it, his nose hangs over it, and he holds on to it with both hands.
 */
fun DrawScope.wizard(at: Offset, unit: Float, mood: Mood, turn: Float = 0f, ledge: Float? = null, grip: Float = 1f) {
    fun body(clipTo: Float?) = withTransform({
        clipTo?.let { clipRect(-size.width, -size.height, size.width * 2f, it) }
        translate(at.x, at.y)
        rotate(turn, Offset.Zero)
        scale(unit, unit, Offset.Zero)
    }) {
        cutOut(mood)
        face(mood)
        hatOn(mood)
    }
    body(ledge)
    if (ledge == null) return
    val drop = (ledge - at.y) / unit
    if (drop in 4f..31f) {
        withTransform({
            clipRect(-size.width, ledge, size.width * 2f, size.height * 2f)
            translate(at.x, at.y)
            rotate(turn, Offset.Zero)
            scale(unit, unit, Offset.Zero)
        }) { drawPath(nose, Color.White, style = Stroke(9f, join = StrokeJoin.Round)) }
        withTransform({
            translate(at.x, at.y)
            rotate(turn, Offset.Zero)
            scale(unit, unit, Offset.Zero)
        }) { nose() }
    }
    listOf(-64f, 64f).forEach { side ->
        withTransform({
            translate(at.x + side * unit, ledge + (1f - grip) * 26f * unit)
            rotate(side / 64f * 4f, Offset.Zero)
            scale(unit, unit * (0.3f + 0.7f * grip), Offset.Zero)
        }) {
            if (grip > 0.05f) {
                drawPath(fingers, Color(0x33000000), style = Stroke(13f, join = StrokeJoin.Round))
                drawPath(fingers, Color.White, style = Stroke(9.5f, join = StrokeJoin.Round))
                drawPath(fingers, Skin)
                drawPath(fingers, Color(0xFFD99B72), style = Stroke(1.4f))
            }
        }
    }
}

/** The hat on its own, tip first, for the edge of the screen. */
fun DrawScope.hatAlone(at: Offset, unit: Float, turn: Float, mood: Mood = Mood()) = withTransform({
    translate(at.x, at.y)
    rotate(turn, Offset.Zero)
    scale(unit, unit, Offset.Zero)
}) {
    listOf(hat, brim).forEach { drawPath(it, Color(0x38000000), style = Stroke(16f, join = StrokeJoin.Round)) }
    listOf(hat, brim).forEach { drawPath(it, Color.White, style = Stroke(11f, join = StrokeJoin.Round)) }
    hatOn(mood)
}

/** The white edge he was cut out with, which is what keeps him readable over any app. */
private fun DrawScope.cutOut(mood: Mood) {
    val outline = listOf(hat, brim, hairLeft, hairRight, head, beard, moustache)
    listOf(15f to Color(0xFF000000), 10.5f to Color.White).forEach { (width, color) ->
        val soft = color != Color.White
        if (soft) drawIntoCanvas { it.saveLayer(Rect(-120f, -180f, 120f, 160f), Paint().apply { alpha = 0.20f }) }
        outline.forEach {
            drawPath(it, color)
            drawPath(it, color, style = Stroke(width, join = StrokeJoin.Round))
        }
        brows(mood) { drawPath(brow, color, style = Stroke(width, join = StrokeJoin.Round)) }
        if (soft) drawIntoCanvas { it.restore() }
    }
}

private fun DrawScope.brows(mood: Mood, draw: DrawScope.() -> Unit) {
    withTransform({
        translate(-23f, mood.leftBrow.x)
        rotate(mood.leftBrow.y, Offset.Zero)
    }) { draw() }
    withTransform({
        translate(23f, mood.rightBrow.x)
        rotate(mood.rightBrow.y, Offset.Zero)
        scale(-1f, 1f, Offset.Zero)
    }) { draw() }
}

private fun DrawScope.face(mood: Mood) {
    drawPath(beard, Beard)
    locks.forEach { drawPath(it, BeardLine, style = Stroke(3f, cap = StrokeCap.Round)) }
    drawPath(hairLeft, Hair)
    drawPath(hairRight, Hair)
    drawPath(head, Skin)
    listOf(-31f, 31f).forEach { drawOval(Blush, Offset(it - 11f, 14f), Size(22f, 16f)) }
    eye(-21.5f, mood, mood.leftLid)
    eye(21.5f, mood, mood.rightLid)
    mouth(mood)
    listOf(-21.5f, 21.5f).forEach { x ->
        drawCircle(Gold, 18.6f, Offset(x, 0f), style = Stroke(4f))
        drawCircle(GoldLight, 18.6f, Offset(x, 0f), style = Stroke(1.6f))
        val glint = Path().apply {
            moveTo(x - 11f, -8f)
            quadraticTo(x - 8f, -13f, x - 2f, -14f)
        }
        drawPath(glint, Color.White.copy(alpha = 0.85f), style = Stroke(3f, cap = StrokeCap.Round))
    }
    drawPath(moustache, Color.White)
    drawPath(moustache, Color(0xFFDAD5C8), style = Stroke(1.6f))
    nose()
}

private fun DrawScope.nose() {
    drawPath(nose, Nose)
    drawOval(Color.White.copy(alpha = 0.55f), Offset(-8.9f, 5.8f), Size(8.8f, 6.4f))
}

private fun DrawScope.eye(x: Float, mood: Mood, lid: Float) {
    val lens = Path().apply { addOval(Rect(Offset(x, 0f), 18f)) }
    val shut = mix(lid, 1.1f, (mood.happy * 2f).coerceAtMost(1f))
    clipPath(lens) {
        drawRect(Color.White, Offset(x - 20f, -20f), Size(40f, 40f))
        val pupil = Offset(x + mood.lookX * 8.5f, mood.lookY * 7.5f)
        drawCircle(Pupil, 7.6f, pupil)
        drawCircle(Color.White, 2.4f, pupil + Offset(2.4f, -2.6f))
        fun cover(to: Float) = Path().apply {
            moveTo(x - 22f, -24f)
            lineTo(x + 22f, -24f)
            lineTo(x + 22f, to - 3f)
            quadraticTo(x, to + 3f, x - 22f, to - 3f)
            close()
        }
        val edge = -18f + 36f * shut
        drawPath(cover(edge), SkinDark)
        drawPath(cover(edge - 2.4f), Skin)
    }
    if (mood.happy > 0.5f) {
        val curve = Path().apply {
            moveTo(x - 10f, 4f)
            cubicTo(x - 7f, -8f, x + 7f, -8f, x + 10f, 4f)
        }
        drawPath(curve, Pupil.copy(alpha = (mood.happy * 2f - 1f).coerceIn(0f, 1f)), style = Stroke(4.4f, cap = StrokeCap.Round))
    }
}

private fun DrawScope.mouth(mood: Mood) {
    if (mood.happy > 0.02f) {
        withTransform({ scale(1f, mood.happy, Offset(0f, 44f)) }) {
            drawPath(grin, Mouth)
            drawPath(tongue, Color(0xFFE9756B))
        }
    }
    val line = maxOf(mood.frown, mood.skew)
    if (line > 0.02f) {
        val curve = Path().apply {
            moveTo(-12f, 57f)
            quadraticTo(0f, 57f - 7f * mood.frown - 5f * mood.skew, 12f + mood.skew, 57f - 8f * mood.skew)
        }
        drawPath(curve, Mouth.copy(alpha = line.coerceIn(0f, 1f)), style = Stroke(4f, cap = StrokeCap.Round))
    }
}

private fun DrawScope.hatOn(mood: Mood) {
    drawPath(hat, mood.hat)
    drawPath(hatFold, mood.hatShade)
    drawPath(band, mood.hatShade)
    drawPath(hatCrease, mood.hatShade, style = Stroke(3.4f, cap = StrokeCap.Round))
    withTransform({
        translate(-10f, -89f)
        rotate(-14f, Offset.Zero)
    }) {
        drawPath(star, Star)
        drawPath(star, Star, style = Stroke(2.4f, join = StrokeJoin.Round), blendMode = BlendMode.SrcOver)
    }
    drawPath(brim, mood.hat)
    drawPath(brimUnder, mood.hatShade)
    brows(mood) {
        drawPath(brow, Color.White)
        drawPath(brow, Color(0xFFCFCABB), style = Stroke(1.6f))
    }
}
