package com.costafotiadis.deckard.mascot

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import com.costafotiadis.deckard.pencil.mix

/*
 * The drawing of the old man. It has units of its own: the point between his eyes is at 0, 0, his hat goes
 * up to -155 and his beard down to 134, and he is 144 wide at the brim.
 */

private fun shape(data: String): Path = PathParser().parsePathString(data).toPath()

private val hat = shape("M-42 -54 C-37 -91 -26 -125 2 -144 C18 -155 46 -154 62 -135 C50 -136 38 -131 31 -119 C36 -99 40 -77 42 -55 Z")
private val hatFold = shape("M31 -119 C36 -99 40 -77 42 -55 L18 -53 C20 -81 16 -105 2 -125 C12 -119 22 -117 31 -119 Z")
private val hatCrease = shape("M-9 -120 C-2 -115 8 -113 16 -115")
private val hatBand = shape("M-41 -57 C-20 -51 20 -51 42 -58 L40.5 -71 C20 -64 -18 -64 -39.4 -70 Z")
private val brim = shape(
    "M-72 -41 C-64 -57 -34 -63 0 -63 C34 -63 64 -58 72 -44 C76 -35 58 -32 40 -30 C14 -26 -14 -26 -40 -29 C-58 -31 -76 -33 -72 -41 Z",
)
private val brimUnder = shape(
    "M-72 -41 C-60 -37 -34 -34 0 -34 C34 -34 60 -38 72 -44 C76 -35 58 -32 40 -30 C14 -26 -14 -26 -40 -29 C-58 -31 -76 -33 -72 -41 Z",
)
private val star = shape("M0 -11.5 L3.3 -4.1 L11 -3.5 L5.3 2 L7 9.7 L0 5.6 L-7 9.7 L-5.3 2 L-11 -3.5 L-3.3 -4.1 Z")
private val head = shape("M-43 -30 C-46 -6 -46 18 -40 34 C-30 52 30 52 40 34 C46 18 46 -6 43 -30 Z")
private val hairLeft = shape("M-38 -28 C-52 -30 -60 -22 -55 -13 C-66 -10 -66 3 -57 6 C-66 12 -62 26 -51 26 C-52 34 -44 40 -36 34 Z")
private val hairRight = shape("M38 -28 C52 -30 60 -22 55 -13 C66 -10 66 3 57 6 C66 12 62 26 51 26 C52 34 44 40 36 34 Z")
private val beard = shape(
    "M-46 14 C-60 38 -56 72 -44 92 C-46 100 -40 106 -33 104 C-30 116 -20 122 -13 117 C-8 130 6 134 12 122 " +
        "C20 128 32 120 33 108 C42 110 48 102 45 93 C57 72 60 38 46 14 C40 34 22 40 0 40 C-22 40 -40 34 -46 14 Z",
)
private val beardLocks = listOf("M-28 66 C-30 80 -26 92 -18 104", "M-4 72 C-6 88 -2 102 6 114", "M24 66 C26 80 24 92 18 104").map(::shape)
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

private val outline = listOf(hat, brim, hairLeft, hairRight, head, beard, moustache)

private val Skin = Color(0xFFF2C29B)
private val SkinDark = Color(0xFFE0A67D)
private val SkinLine = Color(0xFFD99B72)
private val Nose = Color(0xFFE99C78)
private val Blush = Color(0x80E98F73)
private val Hair = Color(0xFFE4E0D4)
private val HairLine = Color(0xFFCFCABB)
private val Beard = Color(0xFFEFECE3)
private val BeardLine = Color(0xFFD3CEBF)
private val Rim = Color(0xFFB98427)
private val RimLight = Color(0xFFF0C766)
private val Pupil = Color(0xFF2B2733)
private val Mouth = Color(0xFF7A2A2A)
private val Tongue = Color(0xFFE9756B)
private val StarYellow = Color(0xFFFFE08A)

/** How far his hat reaches above the point between his eyes, in his own units. */
internal const val HAT_TOP = 155f

/** How far he reaches to either side at his widest, in his own units. */
internal const val HALF_WIDTH = 74f

/**
 * The old man, with the point between his eyes at [at] and one unit of his drawing [unit] pixels. When
 * [ledge] is given he is behind something whose top edge is there, in pixels down the screen: he is cut
 * off by it, his nose hangs over it, and he holds on to it with both hands, as firmly as [grip] says.
 */
internal fun DrawScope.wizard(at: Offset, unit: Float, mood: Mood, turn: Float = 0f, ledge: Float? = null, grip: Float = 1f) {
    fun placed(top: Float?, bottom: Float?, draw: DrawScope.() -> Unit) = withTransform({
        if (top != null || bottom != null) clipRect(-FAR, top ?: -FAR, FAR, bottom ?: FAR)
        translate(at.x, at.y)
        rotate(turn, Offset.Zero)
        scale(unit, unit, Offset.Zero)
    }, draw)

    placed(top = null, bottom = ledge) {
        cutOut(mood)
        face(mood)
        hatOn(mood)
    }
    if (ledge == null) return
    if ((ledge - at.y) / unit in 4f..31f) {
        placed(top = ledge, bottom = null) { drawPath(nose, Color.White, style = Stroke(9f, join = StrokeJoin.Round)) }
        placed(top = null, bottom = null) { nose() }
    }
    if (grip > 0.05f) listOf(-1f, 1f).forEach { side -> hand(Offset(at.x + side * 64f * unit, ledge), unit, side * 4f, grip) }
}

private fun DrawScope.hand(at: Offset, unit: Float, turn: Float, grip: Float) = withTransform({
    translate(at.x, at.y + (1f - grip) * 26f * unit)
    rotate(turn, Offset.Zero)
    scale(unit, unit * (0.3f + 0.7f * grip), Offset.Zero)
}) {
    drawPath(fingers, Color(0x33000000), style = Stroke(13f, join = StrokeJoin.Round))
    drawPath(fingers, Color.White, style = Stroke(9.5f, join = StrokeJoin.Round))
    drawPath(fingers, Skin)
    drawPath(fingers, SkinLine, style = Stroke(1.4f))
}

/** His hat on its own, for the edge of the screen: [at] is where his eyes would be. */
internal fun DrawScope.hatAlone(at: Offset, unit: Float, turn: Float, color: HatColor = HatColor.Blue) = withTransform({
    translate(at.x, at.y)
    rotate(turn, Offset.Zero)
    scale(unit, unit, Offset.Zero)
}) {
    listOf(hat, brim).forEach { drawPath(it, Color(0x38000000), style = Stroke(16f, join = StrokeJoin.Round)) }
    listOf(hat, brim).forEach { drawPath(it, Color.White, style = Stroke(11f, join = StrokeJoin.Round)) }
    hatOn(Mood(hat = color))
}

/** The white edge he was cut out with, which is what keeps him readable over any app. */
private fun DrawScope.cutOut(mood: Mood) {
    fun edge(color: Color, width: Float) {
        val round = Stroke(width, join = StrokeJoin.Round)
        outline.forEach {
            drawPath(it, color)
            drawPath(it, color, style = round)
        }
        brows(mood) { drawPath(brow, color, style = round) }
    }
    drawIntoCanvas { it.saveLayer(Rect(-120f, -180f, 120f, 160f), Paint().apply { alpha = 0.20f }) }
    edge(Color.Black, 15f)
    drawIntoCanvas { it.restore() }
    edge(Color.White, 10.5f)
}

private fun DrawScope.brows(mood: Mood, draw: DrawScope.() -> Unit) {
    withTransform({
        translate(-23f, mood.leftBrow.x)
        rotate(mood.leftBrow.y, Offset.Zero)
    }, draw)
    withTransform({
        translate(23f, mood.rightBrow.x)
        rotate(mood.rightBrow.y, Offset.Zero)
        scale(-1f, 1f, Offset.Zero)
    }, draw)
}

private fun DrawScope.face(mood: Mood) {
    drawPath(beard, Beard)
    beardLocks.forEach { drawPath(it, BeardLine, style = Stroke(3f, cap = StrokeCap.Round)) }
    drawPath(hairLeft, Hair)
    drawPath(hairRight, Hair)
    drawPath(head, Skin)
    listOf(-31f, 31f).forEach { drawOval(Blush, Offset(it - 11f, 14f), Size(22f, 16f)) }
    eye(-EYE, mood, mood.leftLid)
    eye(EYE, mood, mood.rightLid)
    mouth(mood)
    glass(-EYE)
    glass(EYE)
    drawPath(moustache, Color.White)
    drawPath(moustache, BeardLine, style = Stroke(1.6f))
    nose()
}

private fun DrawScope.glass(x: Float) {
    drawCircle(Rim, 18.6f, Offset(x, 0f), style = Stroke(4f))
    drawCircle(RimLight, 18.6f, Offset(x, 0f), style = Stroke(1.6f))
    val glint = Path().apply {
        moveTo(x - 11f, -8f)
        quadraticTo(x - 8f, -13f, x - 2f, -14f)
    }
    drawPath(glint, Color.White.copy(alpha = 0.85f), style = Stroke(3f, cap = StrokeCap.Round))
}

private fun DrawScope.nose() {
    drawPath(nose, Nose)
    drawOval(Color.White.copy(alpha = 0.55f), Offset(-8.9f, 5.8f), Size(8.8f, 6.4f))
}

private fun DrawScope.eye(x: Float, mood: Mood, lid: Float) {
    val lens = Path().apply { addOval(Rect(Offset(x, 0f), 18f)) }
    val lidEdge = -18f + 36f * mix(lid, 1.1f, (mood.happy * 2f).coerceAtMost(1f))
    fun lidDownTo(y: Float) = Path().apply {
        moveTo(x - 22f, -24f)
        lineTo(x + 22f, -24f)
        lineTo(x + 22f, y - 3f)
        quadraticTo(x, y + 3f, x - 22f, y - 3f)
        close()
    }
    clipPath(lens) {
        drawRect(Color.White, Offset(x - 20f, -20f), Size(40f, 40f))
        val pupil = Offset(x + mood.look.x * 8.5f, mood.look.y * 7.5f)
        drawCircle(Pupil, 7.6f, pupil)
        drawCircle(Color.White, 2.4f, pupil + Offset(2.4f, -2.6f))
        drawPath(lidDownTo(lidEdge), SkinDark)
        drawPath(lidDownTo(lidEdge - 2.4f), Skin)
    }
    if (mood.happy > 0.5f) {
        val smiling = Path().apply {
            moveTo(x - 10f, 4f)
            cubicTo(x - 7f, -8f, x + 7f, -8f, x + 10f, 4f)
        }
        drawPath(smiling, Pupil.copy(alpha = (mood.happy * 2f - 1f).coerceIn(0f, 1f)), style = Stroke(4.4f, cap = StrokeCap.Round))
    }
}

private fun DrawScope.mouth(mood: Mood) {
    if (mood.happy > 0.02f) {
        withTransform({ scale(1f, mood.happy, Offset(0f, 44f)) }) {
            drawPath(grin, Mouth)
            drawPath(tongue, Tongue)
        }
    }
    val shown = maxOf(mood.frown, mood.skew)
    if (shown > 0.02f) {
        val line = Path().apply {
            moveTo(-12f, 57f)
            quadraticTo(0f, 57f - 7f * mood.frown - 5f * mood.skew, 12f + mood.skew, 57f - 8f * mood.skew)
        }
        drawPath(line, Mouth.copy(alpha = shown.coerceIn(0f, 1f)), style = Stroke(4f, cap = StrokeCap.Round))
    }
}

private fun DrawScope.hatOn(mood: Mood) {
    drawPath(hat, mood.hat.cloth)
    drawPath(hatFold, mood.hat.shade)
    drawPath(hatBand, mood.hat.shade)
    drawPath(hatCrease, mood.hat.shade, style = Stroke(3.4f, cap = StrokeCap.Round))
    withTransform({
        translate(-10f, -89f)
        rotate(-14f, Offset.Zero)
    }) {
        drawPath(star, StarYellow)
        drawPath(star, StarYellow, style = Stroke(2.4f, join = StrokeJoin.Round))
    }
    drawPath(brim, mood.hat.cloth)
    drawPath(brimUnder, mood.hat.shade)
    brows(mood) {
        drawPath(brow, Color.White)
        drawPath(brow, HairLine, style = Stroke(1.6f))
    }
}

/** How far his eyes are from the middle of his face. */
private const val EYE = 21.5f

/** Further than any screen goes, in pixels. */
private const val FAR = 100_000f
