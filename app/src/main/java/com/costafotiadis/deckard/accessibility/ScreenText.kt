package com.costafotiadis.deckard.accessibility

/** One piece of text an app exposes, and how far down the screen it runs, in pixels. */
data class ScreenTextItem(val text: String, val top: Int, val bottom: Int)

/** Everything readable in the window in front, top to bottom, on a screen [height] pixels tall. */
data class ScreenText(val items: List<ScreenTextItem>, val height: Int)

/** What one accessibility node says about itself, copied off the live tree. */
internal data class NodeText(
    val text: String?,
    val description: String?,
    val top: Int,
    val bottom: Int,
    val readable: Boolean,
)

/**
 * Turns the nodes of a window into [ScreenText], with nothing in it that knows one app from another.
 *
 * A node can carry two texts, what it draws and what it tells a screen reader, and the longer one is
 * kept: LinkedIn draws a collapsed post down to its "… more" and describes the whole of it.
 */
internal fun screenText(nodes: List<NodeText>, height: Int): ScreenText = ScreenText(
    items = nodes
        .filter { it.readable && it.bottom > it.top && it.bottom > 0 && it.top < height }
        .mapNotNull { node ->
            listOfNotNull(node.text, node.description)
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .maxByOrNull { it.length }
                ?.let { ScreenTextItem(it, node.top.coerceAtLeast(0), node.bottom.coerceAtMost(height)) }
        }
        .distinctBy { it.text }
        .sortedBy { it.top },
    height = height,
)
