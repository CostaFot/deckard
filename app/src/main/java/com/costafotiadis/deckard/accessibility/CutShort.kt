package com.costafotiadis.deckard.accessibility

/**
 * This screen with the texts of a web page ending where the page cuts them short. That is how a site keeps most of a
 * long review behind "Show more": the text is in a box that is too small for it, and the box hides what sticks out.
 *
 * What is hidden altogether is [NodeText.beyond] the screen already. But when only the end of a text is, a browser says
 * that it runs on, over the next review and the one after that. Here its [NodeText.top] and [NodeText.bottom] are put
 * around the part that can be seen, and it has no height when that is nothing. Nothing else changes about any node, and
 * none goes missing.
 */
internal fun ScreenNodes.cutShort(): ScreenNodes {
    val page = nodes.indexOfFirst { it.type == WEB_PAGE && it.readable && !it.beyond }
    return if (page < 0) this else copy(nodes = PageInSight(this, page).nodesCutShort())
}

/** What the [screen] shows of a [page]. That is a node by number, and so is every box, text and button in here. */
private class PageInSight(private val screen: ScreenNodes, private val page: Int) {

    private val nodes = screen.nodes
    private val sight = maxOf(nodes[page].top, 0)..minOf(nodes[page].bottom, screen.height)

    /** What sticks out of a box by less than this is not cut short. It is half a line of text. */
    private val least = screen.width / HALF_LINES_ACROSS

    /** The box each node is in, and the first node after it that is not in it itself. */
    private val around = IntArray(nodes.size) { page }
    private val ends = IntArray(nodes.size) { nodes.size }

    /** The part of each node that can be seen, as far as that is known by now. */
    private val tops = IntArray(nodes.size) { nodes[it].pageTop }
    private val bottoms = IntArray(nodes.size) { nodes[it].pageBottom }

    /** The texts in sight, and those that would be if they were not hidden. */
    private val seen: List<Int>
    private val hidden: List<Int>

    init {
        val path = ArrayDeque<Int>()
        for (i in nodes.indices) {
            while (path.isNotEmpty() && nodes[path.last()].depth >= nodes[i].depth) ends[path.removeLast()] = i
            path.lastOrNull()?.let { around[i] = it }
            path += i
        }
        val texts = (page + 1..<ends[page]).filter { nodes[it].saysSomething && nodes[it].isInSight }
        seen = texts.filter { nodes[it].readable && !nodes[it].beyond }
        hidden = texts.filter { nodes[it].beyond }
    }

    /** Goes from the smallest boxes to the ones around them, since what one of them hides does not stick out of the next. */
    fun nodesCutShort(): List<NodeText> {
        for (box in ends[page] - 1 downTo page + 1) {
            val inside = seen.inside(box).filter { tops[it] < bottoms[it] }
            if (inside.isEmpty() || !nodes[box].hasSize) continue
            val button = (inside.filter { it.sticksOutOf(box) } + hidden.inside(box).filter { it.isPast(box) }).maxOrNull()?.let { buttonOver(box, after = it) }
            if (!cutsOff(box, inside, button)) continue
            for (text in inside.filter { tops[it] < nodes[box].pageBottom && bottoms[it] > nodes[box].pageTop }) {
                val end = if (button != null && text < button) tops[button] else nodes[box].pageBottom
                if (tops[text] <= nodes[box].pageTop - least) tops[text] = nodes[box].pageTop
                if (bottoms[text] >= end + least) bottoms[text] = end.coerceAtLeast(tops[text])
            }
        }
        for (text in seen) buttonOver(text, after = text)?.takeIf { it.hidesALineOf(text) }?.let { bottoms[text] = tops[it] }
        val texts = seen.toSet()
        return nodes.mapIndexed { i, node ->
            val top = maxOf(node.top, tops[i])
            if (i in texts) node.copy(top = top, bottom = minOf(node.bottom, bottoms[i]).coerceAtLeast(top)) else node
        }
    }

    /**
     * Whether a [box] hides what it has no room for of the texts [inside] it. One that scrolls does, and Firefox says of any
     * box that hides something that it scrolls. Chrome does not, and most boxes that are too small just let a text stick out.
     * So there it takes a text that sticks out with nothing to be seen in the box past the end of it, and then a [button]
     * to see more, something that is hidden there, or the next thing on the page right where the text would go on.
     */
    private fun cutsOff(box: Int, inside: List<Int>, button: Int?): Boolean {
        if (nodes[box].scrolls) return true
        val sticksOut = inside.filter { it.sticksOutOf(box) }
        if (sticksOut.isEmpty() || inside.any { it.isPast(box) }) return false
        return button != null || hidden.inside(box).any { boxThatHides(it) == box } || sticksOut.any { text -> seen.any { it >= ends[box] && it.takesThePlaceOf(text, box) } }
    }

    private fun boxThatHides(text: Int): Int? = text.boxesAround().firstOrNull { nodes[it].hasSize && text.isPast(it) }

    /**
     * The button to see more of what is in a [box], if there is one [after] a text in there and it lies over the end of the
     * box. It is in there as well, or next to it in one that ends in the same place.
     */
    private fun buttonOver(box: Int, after: Int): Int? {
        val (top, bottom) = nodes[box].pageTop to nodes[box].pageBottom
        val around = box.boxesAround().takeWhile { nodes[it].pageBottom in bottom - least..bottom + least }.lastOrNull() ?: box
        return seen.firstOrNull {
            it >= ends[after] && it < ends[around] && it.isAcross(after) && tops[it] in (top + bottom) / 2..<bottom && bottoms[it] in bottom - least..bottom + least
        }
    }

    /**
     * Whether this button lies over the last line or more of a [text] that its box has all the room for. A page can say all
     * of a review in the very box that cuts it short. What only comes after a text on its last line starts further in.
     */
    private fun Int.hidesALineOf(text: Int): Boolean = nodes[this].left <= nodes[text].left && tops[this] <= bottoms[text] - 2 * least

    private fun Int.boxesAround(): Sequence<Int> = generateSequence(around[this]) { around[it] }.takeWhile { it > page }

    private fun Int.sticksOutOf(box: Int): Boolean = tops[this] < nodes[box].pageBottom && bottoms[this] >= nodes[box].pageBottom + least

    private fun Int.isPast(box: Int): Boolean = tops[this] >= nodes[box].pageBottom - CLOSE

    /** Whether this starts about where the [box] ends, and so lies over the rest of a [text] that sticks out of it. */
    private fun Int.takesThePlaceOf(text: Int, box: Int): Boolean =
        isAcross(text) && tops[this] in nodes[box].pageBottom - least..bottoms[text] - least

    private fun Int.isAcross(other: Int): Boolean = nodes[this].left < nodes[other].right && nodes[other].left < nodes[this].right

    private fun List<Int>.inside(box: Int): List<Int> =
        subList(firstIndexWhere(size) { this[it] > box }, firstIndexWhere(size) { this[it] >= ends[box] })

    private val NodeText.saysSomething get() = !text.isNullOrBlank() || !description.isNullOrBlank()

    private val NodeText.hasSize get() = pageBottom > pageTop && right > left

    private val NodeText.isInSight get() = hasSize && pageTop < sight.last && pageBottom > sight.first && left < screen.width && right > 0

    private companion object {
        const val HALF_LINES_ACROSS = 36
        const val CLOSE = 2
    }
}
