package com.costafotiadis.deckard.mascot

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp

/** His hat, sticking in from the left edge on its side. [away] says how much of the way out of sight it is ([HatMotion]), and is only read while drawing. */
@Composable
internal fun HatTab(away: () -> Float, modifier: Modifier = Modifier) {
    Canvas(modifier.size(HAT_TAB_WIDTH, HAT_TAB_HEIGHT)) {
        val away = away()
        if (away >= 1f) return@Canvas
        val unit = HAT_UNIT * density
        hatAlone(at = Offset((-108f - away * 60f) * unit, size.height / 2f), unit = unit, turn = 90f, color = HatColor.Blue)
    }
}

/** Where on the [page] it is. [u] is how many pixels a dp is. */
internal fun hatArea(page: Rect, u: Float): Rect =
    Rect(Offset(page.left, page.center.y - HAT_TAB_HEIGHT.value * u / 2f), Size(HAT_TAB_WIDTH.value * u, HAT_TAB_HEIGHT.value * u))

private val HAT_TAB_WIDTH = 40.dp
private val HAT_TAB_HEIGHT = 148.dp
private const val HAT_UNIT = 0.62f
