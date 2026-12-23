package com.costafotiadis.deckard.looks.pencil

import android.graphics.BlurMaskFilter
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
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText

private val BarrelLight = Color(0xFFF26B58)
private val Barrel = Color(0xFFD63A2C)
private val BarrelDark = Color(0xFFA5241A)
private val Wood = Color(0xFFEBCB9E)
private val WoodDark = Color(0xFFCFA673)
private val Lead = Color(0xFFC22B1E)
private val Metal = listOf(Color(0xFF8D939B), Color(0xFFF2F4F6), Color(0xFFB4BAC1), Color(0xFF6E747C))
private val Rubber = Color(0xFFEFA7A0)
private val RubberDark = Color(0xFFD5837B)

/** How long the drawn pencil is, in dp. */
const val PENCIL_LENGTH = 168f

/**
 * A red pencil with its tip on [tip], pointing away at [degrees]. [lift] is how far off the page it is,
 * which only its shadow shows. [stamp] is the lettering down its side; [long] and [thick] are its length
 * and half its thickness in dp.
 */
fun DrawScope.pencil(
    tip: Offset,
    degrees: Float,
    lift: Float = 0f,
    stamp: TextLayoutResult? = null,
    long: Float = PENCIL_LENGTH,
    thick: Float = 6.6f,
) {
    val u = density * thick / 6.6f
    val half = 6.6f * u
    val length = long * density
    val raised = Offset(tip.x + lift * 5f * u, tip.y - lift * 9f * u)

    withTransform({
        translate(raised.x + (3f + lift * 8f) * u, raised.y + (5f + lift * 14f) * u)
        rotate(degrees, Offset.Zero)
    }) {
        drawIntoCanvas { canvas ->
            val paint = android.graphics.Paint().apply {
                isAntiAlias = true
                color = android.graphics.Color.argb((70 - lift * 25).toInt(), 0, 0, 0)
                maskFilter = BlurMaskFilter((3f + lift * 5f) * u, BlurMaskFilter.Blur.NORMAL)
            }
            val shape = android.graphics.Path().apply {
                moveTo(4f * u, 0f)
                lineTo(26f * u, -half)
                lineTo(length, -half)
                lineTo(length, half)
                lineTo(26f * u, half)
                close()
            }
            canvas.nativeCanvas.drawPath(shape, paint)
        }
    }

    withTransform({
        translate(raised.x, raised.y)
        rotate(degrees, Offset.Zero)
    }) {
        val coneEnd = 27f * u
        val leadEnd = 8.5f * u
        val leadHalf = half * leadEnd / coneEnd
        val bodyEnd = length - 21f * u

        val cone = Path().apply {
            moveTo(0f, 0f)
            lineTo(coneEnd, -half)
            lineTo(coneEnd + 5f * u, -half)
            lineTo(coneEnd + 5f * u, half)
            lineTo(coneEnd, half)
            close()
        }
        drawPath(cone, Brush.verticalGradient(listOf(Wood, Wood, WoodDark), -half, half))

        val lead = Path().apply {
            moveTo(0.4f * u, -0.5f * u)
            lineTo(leadEnd, -leadHalf)
            quadraticTo(leadEnd + 1.6f * u, 0f, leadEnd, leadHalf)
            lineTo(0.4f * u, 0.5f * u)
            close()
        }
        drawPath(lead, Lead)

        val faces = listOf(
            Triple(-half, -half * 0.42f, BarrelLight),
            Triple(-half * 0.42f, half * 0.48f, Barrel),
            Triple(half * 0.48f, half, BarrelDark),
        )
        faces.forEach { (top, bottom, color) ->
            val face = Path().apply {
                moveTo(bodyEnd, top)
                lineTo(coneEnd + 2.5f * u, top)
                quadraticTo(coneEnd - 3.4f * u, (top + bottom) / 2f, coneEnd + 2.5f * u, bottom)
                lineTo(bodyEnd, bottom)
                close()
            }
            drawPath(face, color)
        }
        drawLine(
            Color.White.copy(alpha = 0.35f),
            Offset(coneEnd + 6f * u, -half * 0.72f),
            Offset(bodyEnd, -half * 0.72f),
            1f * u,
        )

        stamp?.let {
            withTransform({ translate(bodyEnd - it.size.width - 8f * u, -it.size.height / 2f + 0.4f * u) }) {
                drawText(it)
            }
        }

        val ring = Brush.verticalGradient(Metal, -half * 1.04f, half * 1.04f)
        drawRect(ring, Offset(bodyEnd, -half * 1.04f), Size(12f * u, half * 2.08f))
        listOf(2.6f, 5.2f, 9.2f).forEach { x ->
            drawLine(
                Color.Black.copy(alpha = 0.28f),
                Offset(bodyEnd + x * u, -half),
                Offset(bodyEnd + x * u, half),
                0.9f * u,
            )
        }
        drawRoundRect(
            brush = Brush.verticalGradient(listOf(Rubber, Rubber, RubberDark), -half, half),
            topLeft = Offset(bodyEnd + 11.5f * u, -half * 0.94f),
            size = Size(9.5f * u, half * 1.88f),
            cornerRadius = CornerRadius(3.4f * u),
        )
    }
}
