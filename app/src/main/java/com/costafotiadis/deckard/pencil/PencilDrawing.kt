package com.costafotiadis.deckard.pencil

import android.graphics.BlurMaskFilter
import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.costafotiadis.deckard.R

/** The one red he marks everything in. It reads on white and on black, so it never has to know which. */
internal val PencilRed = Color(0xFFE23B2C)

/** How long the pencil is. */
internal val PENCIL_LENGTH = 168.dp

private val BarrelLight = Color(0xFFF26B58)
private val Barrel = Color(0xFFD63A2C)
private val BarrelDark = Color(0xFFA5241A)
private val Gold = Color(0xFFF7DDA6)
private val Wood = Color(0xFFEBCB9E)
private val WoodDark = Color(0xFFCFA673)
private val Lead = Color(0xFFC22B1E)
private val Metal = listOf(Color(0xFF8D939B), Color(0xFFF2F4F6), Color(0xFFB4BAC1), Color(0xFF6E747C))
private val Rubber = Color(0xFFEFA7A0)
private val RubberDark = Color(0xFFD5837B)

/**
 * How the pencil is held: its [tip] in pixels, which way it points away from there, how far off the page it
 * is from 0 to 1, and how much of its [size] there is while it comes out of his hand or goes back into it.
 */
internal data class Held(val tip: Offset, val degrees: Float, val lift: Float, val size: Float = 1f)

/** The gold lettering down the side of the pencil. */
@Composable
internal fun rememberPencilStamp(): TextLayoutResult = rememberTextMeasurer(cacheSize = 1).measure(
    text = stringResource(R.string.pencil_stamp),
    style = TextStyle(
        color = Gold,
        fontSize = 6.6.sp,
        letterSpacing = 1.2.sp,
        fontWeight = FontWeight.SemiBold,
        fontFamily = FontFamily.SansSerif,
    ),
)

/** The red pencil the way it is [held], with [stamp] down its side. */
internal fun DrawScope.pencil(held: Held, stamp: TextLayoutResult) {
    val u = density
    val raised = held.tip + Offset(held.lift * 5f, held.lift * -9f) * u
    withTransform({
        translate(raised.x + (3f + held.lift * 8f) * u, raised.y + (5f + held.lift * 14f) * u)
        rotate(held.degrees, Offset.Zero)
        scale(held.size, held.size, Offset.Zero)
    }) { shadow(held.lift) }
    withTransform({
        translate(raised.x, raised.y)
        rotate(held.degrees, Offset.Zero)
        scale(held.size, held.size, Offset.Zero)
    }) { body(stamp) }
}

private fun DrawScope.shadow(lift: Float) = drawIntoCanvas { canvas ->
    val u = density
    val length = PENCIL_LENGTH.toPx()
    val paint = android.graphics.Paint().apply {
        isAntiAlias = true
        color = android.graphics.Color.argb((70 - lift * 25).toInt(), 0, 0, 0)
        maskFilter = BlurMaskFilter((3f + lift * 5f) * u, BlurMaskFilter.Blur.NORMAL)
    }
    val shape = android.graphics.Path().apply {
        moveTo(4f * u, 0f)
        lineTo(26f * u, -HALF * u)
        lineTo(length, -HALF * u)
        lineTo(length, HALF * u)
        lineTo(26f * u, HALF * u)
        close()
    }
    canvas.nativeCanvas.drawPath(shape, paint)
}

private fun DrawScope.body(stamp: TextLayoutResult) {
    val u = density
    val half = HALF * u
    val cone = 27f * u
    val end = PENCIL_LENGTH.toPx() - 21f * u
    point(cone, half)
    listOf(
        Triple(-half, -half * 0.42f, BarrelLight),
        Triple(-half * 0.42f, half * 0.48f, Barrel),
        Triple(half * 0.48f, half, BarrelDark),
    ).forEach { (top, bottom, color) ->
        val side = Path().apply {
            moveTo(end, top)
            lineTo(cone + 2.5f * u, top)
            quadraticTo(cone - 3.4f * u, (top + bottom) / 2f, cone + 2.5f * u, bottom)
            lineTo(end, bottom)
            close()
        }
        drawPath(side, color)
    }
    drawLine(Color.White.copy(alpha = 0.35f), Offset(cone + 6f * u, -half * 0.72f), Offset(end, -half * 0.72f), u)
    withTransform({ translate(end - stamp.size.width - 8f * u, -stamp.size.height / 2f + 0.4f * u) }) { drawText(stamp) }
    drawRect(Brush.verticalGradient(Metal, -half * 1.04f, half * 1.04f), Offset(end, -half * 1.04f), Size(12f * u, half * 2.08f))
    listOf(2.6f, 5.2f, 9.2f).forEach { x ->
        drawLine(Color.Black.copy(alpha = 0.28f), Offset(end + x * u, -half), Offset(end + x * u, half), 0.9f * u)
    }
    drawRoundRect(
        brush = Brush.verticalGradient(listOf(Rubber, Rubber, RubberDark), -half, half),
        topLeft = Offset(end + 11.5f * u, -half * 0.94f),
        size = Size(9.5f * u, half * 1.88f),
        cornerRadius = CornerRadius(3.4f * u),
    )
}

private fun DrawScope.point(cone: Float, half: Float) {
    val u = density
    val wood = Path().apply {
        moveTo(0f, 0f)
        lineTo(cone, -half)
        lineTo(cone + 5f * u, -half)
        lineTo(cone + 5f * u, half)
        lineTo(cone, half)
        close()
    }
    drawPath(wood, Brush.verticalGradient(listOf(Wood, Wood, WoodDark), -half, half))
    val sharpened = 8.5f * u
    val thick = half * sharpened / cone
    val lead = Path().apply {
        moveTo(0.4f * u, -0.5f * u)
        lineTo(sharpened, -thick)
        quadraticTo(sharpened + 1.6f * u, 0f, sharpened, thick)
        lineTo(0.4f * u, 0.5f * u)
        close()
    }
    drawPath(lead, Lead)
}

/** Half of how thick it is, in dp. */
private const val HALF = 6.6f
