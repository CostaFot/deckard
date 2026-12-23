package com.costafotiadis.deckard.looks.both

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import com.costafotiadis.deckard.looks.AppScreensModel
import com.costafotiadis.deckard.looks.LookUi
import com.costafotiadis.deckard.looks.Stage
import com.costafotiadis.deckard.looks.hit
import com.costafotiadis.deckard.looks.oldman.OldManLook
import com.costafotiadis.deckard.looks.oldman.Remark
import com.costafotiadis.deckard.looks.oldman.STANDS_AT
import com.costafotiadis.deckard.looks.oldman.play
import com.costafotiadis.deckard.looks.pencil.Grain
import com.costafotiadis.deckard.looks.pencil.Marks
import com.costafotiadis.deckard.looks.pencil.PencilRed
import com.costafotiadis.deckard.looks.pencil.barrelStamp
import com.costafotiadis.deckard.looks.pencil.pencil

/**
 * [OldManLook] with the pencil of the first look. He climbs up behind the post and reads it over the top
 * edge while the pencil goes along the lines by itself, and what he makes of it is written on the page. His
 * hat and his face say the same from further away. He only speaks when he or the word is tapped.
 */
object BothLook : LookUi {

    @Composable
    override fun Tab(stage: Stage) = OldManLook.Tab(stage)

    @Composable
    override fun Overlay(stage: Stage) {
        val density = LocalDensity.current.density
        val stamp = barrelStamp()
        val grain = remember { Grain(seed = 11, miss = 0.36f) }
        val marks = remember(stage.bounds, stage.post) { Marks(stage.bounds, stage.post, density) }
        val judged by remember { derivedStateOf { stage.sinceJudged >= 0f } }
        val opened by remember { derivedStateOf { stage.sinceOpened >= 0f } }
        val ledge = stage.bounds.whole.top

        Box(Modifier.fillMaxSize()) {
            Canvas(Modifier.fillMaxSize()) {
                val sinceMarking = stage.sinceFound - STARTS_MARKING
                val held = marks.pencil(stage, sinceMarking, hand = Offset((STANDS_AT + 24f) * density, ledge))
                play(stage, watched = held?.tip)
                grain.grained(this, Rect(Offset.Zero, size)) {
                    marks.reading.draw(this, sinceMarking, PencilRed)
                    marks.verdict.draw(this, stage.sinceJudged, PencilRed)
                    marks.rubbing.draw(this, stage.sinceClosed, Color.Black, BlendMode.Clear)
                }
                if (held != null) {
                    scale(held.size, held.tip) { pencil(held.tip, held.degrees, held.lift, stamp) }
                }
            }
            if (judged) {
                Tappable(stage, "word", marks.word)
                Tappable(stage, "him", Rect(0f, ledge - 110f * density, (STANDS_AT + 40f) * density, ledge))
            }
            if (opened) Remark(stage) { stage.sinceOpened }
        }
    }

    @Composable
    override fun Setup(model: AppScreensModel) = OldManLook.Setup(model)

    @Composable
    override fun Settings(model: AppScreensModel) = OldManLook.Settings(model)

    private const val STARTS_MARKING = 520f
}

@Composable
private fun Tappable(stage: Stage, key: String, area: Rect) = with(LocalDensity.current) {
    Box(
        Modifier
            .offset { IntOffset(area.left.toInt(), area.top.toInt()) }
            .size(area.width.toDp(), area.height.toDp())
            .hit(stage, key) { stage.toggleDetails() },
    )
}
