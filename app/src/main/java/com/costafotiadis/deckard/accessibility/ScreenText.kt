package com.costafotiadis.deckard.accessibility

import kotlinx.serialization.Serializable

/**
 * One piece of text an app exposes, and how far down the screen it runs, in pixels. [isWhole] says it is
 * known to be all its author wrote and nothing else, so that no other piece belongs with it.
 */
data class ScreenTextItem(val text: String, val top: Int, val bottom: Int, val isWhole: Boolean = false)

/**
 * Everything readable in the window in front, in reading order, on a screen [height] pixels tall.
 * [hasRules] says whether it is from an app Deckard has rules for, and then [post] is what they found.
 */
data class ScreenText(
    val items: List<ScreenTextItem>,
    val height: Int,
    val hasRules: Boolean = false,
    val post: RulesPost? = null,
)

/**
 * The post in the middle of the screen, found without asking anybody ([postByRules]). [pieces] is all
 * the text that comes with it, in reading order, and [text] is the part of that the rules take for
 * its author's. [certain] are the pieces there is no doubt about, so that an answer from
 * [com.costafotiadis.deckard.slop.PostPicker.cleanUp] without one of them is a wrong answer, and there
 * is nothing to ask when that is all of them.
 */
data class RulesPost(val pieces: List<String>, val text: String, val certain: List<String> = emptyList())

/**
 * What one accessibility node says about itself, copied off the live tree [depth] levels down it.
 * [type] is the class of view it says it is, and [withLanguage] the part of what it says that the app
 * names the language of, for a screen reader to say it right.
 */
@Serializable
internal data class NodeText(
    val type: String?,
    val text: String?,
    val description: String?,
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
    val depth: Int,
    val readable: Boolean,
    val scrolls: Boolean = false,
    val withLanguage: String? = null,
)

/** The nodes of [app]'s window, parents before their children, on a display [width] by [height] pixels. */
@Serializable
internal data class ScreenNodes(val app: String, val width: Int, val height: Int, val nodes: List<NodeText>) {

    /**
     * Whether most of the screen is one empty box. That is what a web page looks like at first: a
     * browser only works out what a page says once somebody asks.
     */
    fun isWaitingForPage(): Boolean = nodes.withIndex().any { (i, node) ->
        val isEmpty = (nodes.getOrNull(i + 1)?.depth ?: 0) <= node.depth
        isEmpty && node.readable && node.type in BOXES && node.bottom - node.top > height / 2
    }
}

/**
 * Text as the node had it, spaces at its ends included. [inPage] says whether it is part of a web
 * page, [row] which entry of a list it belongs to, and [isWhole] is as in [ScreenTextItem].
 */
internal class TextPiece(
    val text: String,
    val top: Int,
    val bottom: Int,
    val inPage: Boolean = false,
    val row: ListRow? = null,
    val isPicture: Boolean = false,
    val isWhole: Boolean = false,
) {
    val height get() = bottom - top
    val squashed by lazy { text.squash() }

    operator fun plus(next: TextPiece) =
        TextPiece(text + next.text, minOf(top, next.top), maxOf(bottom, next.bottom), inPage, row)
}

/**
 * One entry of a list that runs down the screen, such as a post in a feed. A page that is not a list has
 * a single one, with all there is on it ([isPage]): an article, say.
 */
internal class ListRow(val top: Int, val bottom: Int, val isPage: Boolean = false)

/**
 * Turns the nodes of a window into [ScreenText]. Only [postByRules] and [withoutAnswers] know one app
 * from another.
 *
 * - A node can carry two texts, what it draws and what it tells a screen reader, and the longer one
 *   is kept: LinkedIn draws a collapsed post down to its "… more" and describes the whole of it. The
 *   exception is a description that is the same text in a few more words, the way a chat adds who
 *   sent a message and when.
 * - Said twice, by a node and by the ones inside it, a text is kept once ([TextReader.read]).
 * - What a picture says is somebody's description of it, or the name of an icon, and is left out. So
 *   is what a web page says of itself, which is the title Firefox gives the tab.
 * - The order is the app's own and not the height on the screen, which would shuffle a side menu in
 *   between the paragraphs of the article next to it.
 * - A browser breaks a paragraph into one node per link and per stretch between links, and those are
 *   put back together ([continues]).
 */
internal fun screenText(screen: ScreenNodes): ScreenText {
    val pieces = mutableListOf<TextPiece>()
    for (piece in TextReader(screen.withoutAnswers()).readAll().filterNot { it.isPicture }) {
        val last = pieces.lastOrNull()
        if (last != null && piece.continues(last)) pieces[pieces.lastIndex] = last + piece else pieces += piece
    }
    return ScreenText(
        items = pieces.map { ScreenTextItem(it.text.trim(), it.top, it.bottom, it.isWhole) },
        height = screen.height,
        hasRules = hasRules(screen.app),
        post = postByRules(screen.app, pieces, middle = screen.height / 2),
    )
}

/** The first index below [count] that [matches], given that every one after it does too, or [count]. */
internal fun firstIndexWhere(count: Int, matches: (Int) -> Boolean): Int {
    var from = 0
    var to = count
    while (from < to) {
        val middle = (from + to) / 2
        if (matches(middle)) to = middle else from = middle + 1
    }
    return from
}

/** Walks the list of [ScreenNodes.nodes] as the tree it was copied from. */
private class TextReader(private val screen: ScreenNodes) {

    private var next = 0

    fun readAll(): List<TextPiece> = buildList { while (next < screen.nodes.size) addAll(read(inPage = false, row = null)) }

    /**
     * The text of the next node and everything inside it. Where a node repeats what is inside it, a
     * card that reads itself out whole, the pieces are kept and the card is not: they come without
     * the labels a card runs together with the post. Where it says a good deal more than that, a
     * post drawn short and described in full, the node is kept and the pieces it covers are not.
     *
     * A list inside an entry of another list does not split that entry up: Reddit scrolls the
     * paragraphs of an open post on their own. It does split up a page, which is what a feed sits in
     * along with bars that make way when it scrolls. One that runs across, a strip of cards, has entries
     * with no width in common, and what those say is not part of the entry the strip is in.
     */
    private fun read(inPage: Boolean, row: ListRow?): List<TextPiece> {
        val index = next++
        val node = screen.nodes[index]
        val page = inPage || node.type == WEB_PAGE
        val rowHere = row ?: ListRow(node.top, node.bottom, isPage = true).takeIf { node.type == SCROLL_VIEW }
        val entries = if (page) emptyList() else entriesOf(index)
        val runsAcross = entries.isNotEmpty() && entries.maxOf { it.left } >= entries.minOf { it.right }
        val inside = buildList {
            while (next < screen.nodes.size && screen.nodes[next].depth > node.depth) {
                val child = screen.nodes[next]
                val childRow = when {
                    child !in entries -> rowHere
                    runsAcross -> null
                    rowHere == null || rowHere.isPage -> ListRow(child.top, child.bottom)
                    else -> rowHere
                }
                addAll(read(page, childRow))
            }
        }
        val own = node.piece(page, row) ?: return inside
        val (repeated, other) = inside.partition { it.squashed in own.squashed }
        return if (repeated.sumOf { it.squashed.length } * 2 >= own.squashed.length) inside else listOf(own) + other
    }

    /**
     * The entries on the screen of the node at [index], if it is a list. A pager is not one, or the
     * whole page would be a single entry, and neither is what scrolls a page.
     */
    private fun entriesOf(index: Int): List<NodeText> {
        val list = screen.nodes[index]
        if (!list.scrolls || list.type == PAGER || list.type == SCROLL_VIEW) return emptyList()
        return screen.nodes.subList(index + 1, screen.nodes.size).takeWhile { it.depth > list.depth }
            .filter { it.depth == list.depth + 1 && it.isOnScreen() }
    }

    private fun NodeText.piece(inPage: Boolean, row: ListRow?): TextPiece? {
        if (!isOnScreen() || type == WEB_PAGE) return null
        val drawn = text.orEmpty()
        val described = description.orEmpty()
        val isLabelled = drawn.squash().let { it in described.squash() && it.length * 2 >= described.squash().length }
        val longer = if (isLabelled || drawn.trim().length >= described.trim().length) drawn else described
        if (longer.isBlank()) return null
        return TextPiece(
            text = longer,
            top = top.coerceAtLeast(0),
            bottom = bottom.coerceAtMost(screen.height),
            inPage = inPage,
            row = row,
            isPicture = type in PICTURES,
            isWhole = isReview(screen.app),
        )
    }

    private fun NodeText.isOnScreen(): Boolean = readable && bottom > top && bottom > 0 && top < screen.height &&
        right > left && right > 0 && left < screen.width
}

/**
 * Whether this is the same paragraph of a web page going on from [before]: on a line that one
 * reaches, or on the one right under it, and with a space or punctuation where the two meet. Links
 * in a row share a line as well, but not that.
 */
private fun TextPiece.continues(before: TextPiece): Boolean {
    if (!inPage || !before.inPage || bottom <= before.top) return false
    val meetAtSpace = before.text.last().isWhitespace() || text.first().isWhitespace()
    val meetAtMark = before.text.last() in OPENING || text.first() in CLOSING
    return when {
        top < before.bottom -> meetAtSpace || meetAtMark
        else -> meetAtSpace && top < before.bottom + minOf(height, before.height)
    }
}

private fun String.squash(): String = split(SPACES).filter { it.isNotEmpty() }.joinToString(" ")

internal const val WEB_PAGE = "android.webkit.WebView"
internal const val PAGER = "androidx.viewpager.widget.ViewPager"
internal const val SCROLL_VIEW = "android.widget.ScrollView"
private val BOXES = setOf("android.widget.FrameLayout", WEB_PAGE)
private val PICTURES = setOf("android.widget.Image", "android.widget.ImageView", "android.widget.ImageButton")
private const val OPENING = "([{\u201C\u2018\u00AB"
private const val CLOSING = ".,;:!?)]}[\u201D\u2019\u00BB\u2026"
private val SPACES = Regex("[\\s\\u00A0\\u202F]+")
