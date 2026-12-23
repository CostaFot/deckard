package com.costafotiadis.deckard.pencil

import android.graphics.Bitmap
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import kotlin.random.Random

/**
 * The tooth of the paper, which is what a pencil misses. [bite] takes it out of whatever is on the layer
 * so far, so that has to be a layer of its own.
 */
internal class Grain {

    private val brush = ShaderBrush(ImageShader(tile(), TileMode.Repeated, TileMode.Repeated))

    /** Leaves out of everything drawn on this layer what the pencil would have missed. */
    fun bite(scope: DrawScope) = scope.drawRect(brush, blendMode = BlendMode.DstIn)

    private fun tile() = Random(SEED).let { random ->
        val cells = SIDE / 2
        val coarse = FloatArray(cells * cells) { random.nextFloat() }
        fun at(x: Int, y: Int) = coarse[(y + cells) % cells * cells + (x + cells) % cells]
        val pixels = IntArray(SIDE * SIDE) { i ->
            val x = i % SIDE / 2
            val y = i / SIDE / 2
            val near = (at(x, y) * 2f + at(x + 1, y) + at(x, y + 1)) / 4f
            val fine = random.nextFloat() * 0.25f
            val left = 1f - ((MISSES - near + fine) * 2.4f).coerceIn(0f, 0.82f)
            (left * 255f).toInt() shl 24
        }
        Bitmap.createBitmap(pixels, SIDE, SIDE, Bitmap.Config.ARGB_8888).asImageBitmap()
    }

    private companion object {
        const val SEED = 11
        const val SIDE = 192
        const val MISSES = 0.36f
    }
}
