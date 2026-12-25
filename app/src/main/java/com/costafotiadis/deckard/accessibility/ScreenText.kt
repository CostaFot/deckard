package com.costafotiadis.deckard.accessibility

import kotlinx.serialization.Serializable

/**
 * One piece of text an app exposes, and how far down the screen it runs, in pixels. [isWhole] says it is
 * known to be all its author wrote and nothing else, so that no other piece belongs with it.
 *
 * [nodes] are the ones on the screen that it was put together from, by number, and [inPage] says whether
 * they are part of a web page. That is how the rest of a text is found when it goes on out of sight
 * ([WebPage]). The [place] is for putting something on the screen where the piece is. One that [isButton] is
 * the few words on a button of a page, which are never a text.
 */
data class ScreenTextItem(
    val text: String,
    val top: Int,
    val bottom: Int,
    val isWhole: Boolean = false,
    val nodes: List<Int> = emptyList(),
    val inPage: Boolean = false,
    val place: TextPlace? = null,
    val isButton: Boolean = false,
)

/**
 * Everything readable in the window in front, in reading order, on a screen [height] pixels tall.
 * [hasRules] says whether it is from an app Deckard has rules for, and then [post] is what they found.
 * With a page in front that has all of itself to read, [rest] is for what is past the edges of the screen, and
 * with a post that has to be scrolled to be read, [long] is, which can be seen to go on if it [isLongInSight].
 * With a [video] in front there may be no text at all, and what is said in it is what counts. An app that is there
 * [for videos][isForVideos] has little else to judge. Anything else about it is asked of the [screen]. When the post that is
 * meant [isHidden] the app draws it and won't say what is in it. With a post on it that was [opened][hasOpened] that can be so,
 * and it takes until then to find out what is in there.
 *
 * The text that is meant is the one [middle] pixels down. That is halfway, unless somebody is still pointing at another one.
 * Then this is [aimed] at what they pointed at once they have, and everything but [items] comes from there.
 */
data class ScreenText(
    val items: List<ScreenTextItem>,
    val height: Int,
    val hasRules: Boolean = false,
    val post: RulesPost? = null,
    val rest: PageReader? = null,
    val long: PostReader? = null,
    val isLongInSight: Boolean = false,
    val video: VideoInFront? = null,
    val isForVideos: Boolean = false,
    val screen: ReadScreen? = null,
    val middle: Int = height / 2,
    val aimed: AimedReader? = null,
    val isHidden: Boolean = false,
    val hasOpened: Boolean = false,
)

/**
 * Reads on from what is on the screen into the rest of a [WebPage]. That can take a second or two, so it is
 * done while somebody works out which text is meant, and stops early once [read] is told it has enough.
 */
fun interface PageReader {
    suspend fun read(isEnough: () -> Boolean): WebPage
}

/** Waits for somebody to point at a text, and says what the same screen is like with that one in the middle. */
fun interface AimedReader {
    suspend fun read(): ScreenText
}

/** Reads all of [ScreenText.post] by scrolling through it, or says null when that did not work out. */
fun interface PostReader {
    suspend fun read(): RulesPost?
}

/**
 * A video that is playing, with its title at this [place] unless something lies over that. Going through the [script] can
 * be seen if it [isInSight].
 */
data class VideoInFront(val place: TextPlace?, val isInSight: Boolean, val script: VideoScriptReader)

/** Reads what is said in a video, until there is no more of it or a bit more than [enough][read] words. */
fun interface VideoScriptReader {
    suspend fun read(enough: Int): VideoScript
}

/**
 * The post in the middle of the screen, found without asking anybody ([postByRules]). [pieces] is all
 * the text that comes with it, in reading order, and [text] is the part of that the rules take for
 * its author's. [certain] are the pieces there is no doubt about, which stay whatever
 * [com.costafotiadis.deckard.slop.PostPicker.findExtras] says of them.
 *
 * An email or an article can go on past the edges of the screen. Then [nodes] are the ones on the screen
 * that this was put together from, by number, for finding the rest of it ([WebPage.wholePost]). One that goes
 * on in a [list], which is a number of a node as well, has to be scrolled there ([LongPost]). The [place] is
 * where the [text] was on the screen.
 *
 * With only the start of the post there, [more] is the node, by number, that ends in a link to the rest. The text [isPart]
 * of a post for as long as that is so, and when there is no way to the rest at all. A post that is [hidden] is there to be
 * seen in that node, but the app did not say what is in it.
 */
data class RulesPost(
    val pieces: List<String>,
    val text: String,
    val certain: List<String> = emptyList(),
    val nodes: List<Int> = emptyList(),
    val list: Int? = null,
    val place: TextPlace? = null,
    val more: Int? = null,
    val isPart: Boolean = false,
    val hidden: Int? = null,
)

/**
 * What one accessibility node says about itself, copied off the live tree [depth] levels down it.
 * [type] is the class of view it says it is, and [withLanguage] the part of what it says that the app
 * names the language of, for a screen reader to say it right.
 *
 * A node of a web page also has the [role] the browser gives it, such as a paragraph, a link or a menu,
 * the [id] it has on the page, and the address a [link] leads to. [pageTop] and [pageBottom] are where it
 * is on the page: a browser may cut the other two off at the edge of the screen. The ones [beyond] the
 * screen, or hidden by a box they are in, only matter when the rest of a text is wanted ([WebPage]). A list that
 * [scrolls] has more of itself [above] or [below] what is on the screen. What [takesKeys] can be typed or tabbed
 * into, which a page always can. A text that was cut short can end in a link to the rest, which starts at the letter
 * [moreAt].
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
    val role: String? = null,
    val id: String? = null,
    val link: String? = null,
    val pageTop: Int = top,
    val pageBottom: Int = bottom,
    val beyond: Boolean = false,
    val above: Boolean = false,
    val below: Boolean = false,
    val takesKeys: Boolean = false,
    val moreAt: Int? = null,
)

/**
 * The nodes of [app]'s window, parents before their children, on a display [width] by [height] pixels. The text
 * that is meant is the one in the [middle], which is that of the screen unless somebody [pointedAt] another one.
 */
@Serializable
internal data class ScreenNodes(
    val app: String,
    val width: Int,
    val height: Int,
    val nodes: List<NodeText>,
    val pointedAt: ScreenPoint? = null,
) {

    val middle: ScreenPoint get() = pointedAt ?: ScreenPoint(width / 2, height / 2)

    /** Without the ones that cannot be seen there. */
    val onScreen: List<NodeText> by lazy { nodes.filterNot { it.beyond } }

    /** Where on the screen the [list], a node by number, stops being in sight: at its end, or at a bar over it. */
    fun bottomInSightOf(list: Int): Int {
        val box = nodes[list]
        val after = nodes.drop(list + 1).dropWhile { it.depth > box.depth }
        val over = after.filter { it.readable && it.top in box.top + 1..<box.bottom && it.right - it.left > (box.right - box.left) / 2 }
        return over.minOfOrNull { it.top } ?: box.bottom
    }

    /**
     * Whether most of the screen is one empty box. That is what a web page looks like at first: a
     * browser only works out what a page says once somebody asks. In Chrome that box says it is a plain frame,
     * and so do the ones an app leaves lying over its screen with nothing in them, as Google Maps does once it has
     * asked somebody to sign in. Those never take keys.
     */
    fun isWaitingForPage(): Boolean = nodes.withIndex().any { (i, node) ->
        val isEmpty = (nodes.getOrNull(i + 1)?.depth ?: 0) <= node.depth
        isEmpty && node.readable && node.canHoldPage() && node.bottom - node.top > height / 2
    }

    private fun NodeText.canHoldPage(): Boolean = type == WEB_PAGE || type == FRAME && takesKeys
}

/**
 * Text as the [nodes] had it, spaces at its ends included. [inPage] says whether it is part of a web
 * page, [onButton] whether it is on a button, [row] which entry of a list it belongs to, and [isWhole] and
 * [place] are as in [ScreenTextItem]. One that [goesOn] was cut short and ends in a link to the rest ([NodeText.moreAt]).
 */
internal class TextPiece(
    val text: String,
    val top: Int,
    val bottom: Int,
    val nodes: List<Int>,
    val inPage: Boolean = false,
    val onButton: Boolean = false,
    val row: ListRow? = null,
    val isPicture: Boolean = false,
    val isWhole: Boolean = false,
    val place: TextPlace? = null,
    val goesOn: Boolean = false,
) {
    val height get() = bottom - top
    val squashed by lazy { text.squash() }
    val isButton get() = inPage && onButton && squashed.count { it == ' ' } < WORDS_ON_A_BUTTON

    fun joinedTo(next: TextPiece, between: String = "") = TextPiece(
        text = text + between + next.text,
        top = minOf(top, next.top),
        bottom = maxOf(bottom, next.bottom),
        nodes = nodes + next.nodes,
        inPage = inPage,
        onButton = onButton,
        row = row,
        place = listOf(place, next.place).together(),
    )
}

/**
 * One entry of a list that runs down the screen, such as a post in a feed. A page that is not a list has
 * a single one, with all there is on it ([isPage]): an article, say. The [list] is a node, by number, and the
 * entry is cut off where it [goesOnAbove] or [goesOnBelow] the part of the list on the screen.
 */
internal class ListRow(
    val top: Int,
    val bottom: Int,
    val isPage: Boolean = false,
    val list: Int = 0,
    val goesOnAbove: Boolean = false,
    val goesOnBelow: Boolean = false,
    val left: Int = 0,
    val right: Int = 0,
)

/**
 * Turns the nodes of a window into [ScreenText]. Only [postByRules] and [withoutExtras] know one app
 * from another.
 *
 * - A node can carry two texts, what it draws and what it tells a screen reader, and the longer one
 *   is kept: LinkedIn draws a collapsed post down to its "… more" and describes the whole of it. The
 *   exception is a description that is the same text in a few more words, the way a chat adds who
 *   sent a message and when.
 * - Said twice, by a node and by the ones inside it, a text is kept once ([orWhatIsInside]).
 * - What a picture says is somebody's description of it, or the name of an icon, and is left out. So
 *   is what a web page says of itself, which is the title Firefox gives the tab.
 * - The order is the app's own and not the height on the screen, which would shuffle a side menu in
 *   between the paragraphs of the article next to it.
 * - A browser breaks a paragraph into one node per link and per stretch between links, and those are
 *   put back together ([continues]).
 */
internal fun screenText(screen: ScreenNodes): ScreenText {
    val pieces = textPieces(screen)
    val post = postByRules(screen, pieces)
    return ScreenText(
        items = pieces.map { ScreenTextItem(it.text.trim(), it.top, it.bottom, it.isWhole, it.nodes, it.inPage, it.place, it.isButton) },
        height = screen.height,
        hasRules = hasRules(screen.app),
        post = post,
        isForVideos = screen.isOnYouTube,
        middle = screen.middle.y,
        isHidden = post?.hidden != null,
        hasOpened = screen.openPostOnX() != null,
    )
}

/** The pieces of text in these nodes, put together as [screenText] says. */
internal fun textPieces(screen: ScreenNodes): List<TextPiece> {
    val pieces = mutableListOf<TextPiece>()
    for (piece in TextReader(screen.cutShort().withoutExtras()).readAll().filterNot { it.isPicture }) {
        val last = pieces.lastOrNull()
        if (last != null && piece.continues(last)) pieces[pieces.lastIndex] = last.joinedTo(piece) else pieces += piece
    }
    return pieces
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

/** Walks the list of [ScreenNodes.onScreen] as the tree it was copied from. */
private class TextReader(private val screen: ScreenNodes) {

    private val nodes = screen.onScreen
    private var next = 0

    fun readAll(): List<TextPiece> =
        buildList { while (next < nodes.size) addAll(read(inPage = false, onButton = false, row = null, scrolledIn = null)) }

    /**
     * The text of the next node and everything inside it ([orWhatIsInside]).
     *
     * A list inside an entry of another list does not split that entry up: Reddit scrolls the
     * paragraphs of an open post on their own. It does split up a page, which is what a feed sits in
     * along with bars that make way when it scrolls. One that runs across, a strip of cards, has entries
     * side by side, and what those say is not part of the entry the strip is in.
     *
     * What the node is [scrolledIn] is the closest thing around it that can cut it off.
     */
    private fun read(inPage: Boolean, onButton: Boolean, row: ListRow?, scrolledIn: NodeText?): List<TextPiece> {
        val index = next++
        val node = nodes[index]
        val page = inPage || node.type == WEB_PAGE
        val button = onButton || node.type == BUTTON
        val rowHere = row ?: ListRow(node.top, node.bottom, isPage = true).takeIf { node.type == SCROLL_VIEW }
        val entries = if (page) emptyList() else entriesOf(index)
        val runsAcross = entries.isNotEmpty() && entries.maxOf { it.left } >= entries.minOf { it.right } && entries.maxOf { it.top } < entries.minOf { it.bottom }
        val inside = buildList {
            while (next < nodes.size && nodes[next].depth > node.depth) {
                val child = nodes[next]
                val childRow = when {
                    child !in entries -> rowHere
                    runsAcross -> null
                    rowHere == null || rowHere.isPage -> child.rowOf(node, index)
                    else -> rowHere
                }
                addAll(read(page, button, childRow, scrolledIn = if (node.scrolls) node else scrolledIn))
            }
        }
        return node.piece(index, page, button, row, scrolledIn).orWhatIsInside(inside)
    }

    /**
     * The entries on the screen of the node at [index], if it is a list. A pager is not one, or the
     * whole page would be a single entry, and neither is what scrolls a page. Some pagers don't say
     * what they are ([arePagesIn]).
     */
    private fun entriesOf(index: Int): List<NodeText> {
        val list = nodes[index]
        if (!list.scrolls || list.type == PAGER || list.type == SCROLL_VIEW) return emptyList()
        val entries = (index + 1..nodes.lastIndex).asSequence().takeWhile { nodes[it].depth > list.depth }
            .filter { nodes[it].depth == list.depth + 1 && isEntryOnScreen(it) }.map(nodes::get).toList()
        return if (entries.arePagesIn(list, screen.app)) emptyList() else entries
    }

    /** Whether the node at [index] can be seen, or what is in it can: X says only the latter of an advert that is not its own. */
    private fun isEntryOnScreen(index: Int): Boolean {
        val node = nodes[index]
        val first = nodes.getOrNull(index + 1)?.takeIf { it.depth > node.depth }
        return node.isOnScreen() || node.isInSight() && first?.isOnScreen() == true
    }

    /** This child of a [list], the node at [index], as an entry of it. */
    private fun NodeText.rowOf(list: NodeText, index: Int) = ListRow(
        top = top,
        bottom = bottom,
        list = index,
        goesOnAbove = list.above && top <= list.top,
        goesOnBelow = list.below && bottom >= list.bottom,
        left = left,
        right = right,
    )

    private fun NodeText.piece(index: Int, inPage: Boolean, onButton: Boolean, row: ListRow?, scrolledIn: NodeText?): TextPiece? {
        if (!isOnScreen()) return null
        return TextPiece(
            text = longerText() ?: return null,
            top = top.coerceAtLeast(0),
            bottom = bottom.coerceAtMost(screen.height),
            nodes = listOf(index),
            inPage = inPage,
            onButton = onButton,
            row = row,
            isPicture = isPicture,
            isWhole = isReview(screen.app),
            place = place(screen, row, scrolledIn),
            goesOn = moreAt != null,
        )
    }

    private fun NodeText.isOnScreen(): Boolean = readable && isInSight()

    private fun NodeText.isInSight(): Boolean = bottom > top && bottom > 0 && top < screen.height &&
        right > left && right > 0 && left < screen.width
}

/**
 * Where this is on the [screen], in the entry [row] of a list if it is in one. An app only says where the part of
 * a text is that is not cut off, so that is told from the edges of what it is [scrolledIn], or by a node that
 * describes more than it draws. A browser says where all of it would be.
 */
internal fun NodeText.place(screen: ScreenNodes, row: ListRow? = null, scrolledIn: NodeText? = null): TextPlace {
    fun ScreenBox.onScreen() =
        ScreenBox(left.coerceIn(0, screen.width), top.coerceIn(0, screen.height), right.coerceIn(0, screen.width), bottom.coerceIn(0, screen.height))
    val box = ScreenBox(left, top, right, bottom).onScreen()
    return TextPlace(
        text = box,
        whole = row?.takeUnless { it.isPage }?.let { ScreenBox(it.left, it.top, it.right, it.bottom).onScreen() } ?: box,
        startsAbove = pageTop < box.top || scrolledIn != null && scrolledIn.above && top <= scrolledIn.top,
        goesOnBelow = pageBottom > box.bottom || scrolledIn != null && scrolledIn.below && bottom >= scrolledIn.bottom ||
            !text.isNullOrBlank() && longerText() == description,
    )
}

/**
 * Either this, the text of a node, or that of the ones [inside] it, so that what is said twice is kept
 * once. Where a node repeats what is inside it, a card that reads itself out whole, the pieces are kept
 * and the card is not: they come without the labels a card runs together with the post. Where it says a
 * good deal more than that, a post drawn short and described in full, the node is kept and the pieces it
 * covers are not. On a web page any piece it repeats will do: a cell of a table there says everything in it,
 * and on Hacker News that is a whole thread, with only a part of it on the screen.
 */
internal fun TextPiece?.orWhatIsInside(inside: List<TextPiece>): List<TextPiece> {
    if (this == null) return inside
    val (repeated, other) = inside.partition { it.squashed in squashed }
    val isRepeated = repeated.sumOf { it.squashed.length } * 2 >= squashed.length || inPage && repeated.isNotEmpty()
    return if (isRepeated) inside else listOf(this) + other
}

/**
 * The longer of the two texts a node can carry, or null when it has none. A description that is the
 * drawn text in a few more words is passed over, and so is what a web page says of itself. A link to the
 * rest of a text is no part of it.
 */
internal fun NodeText.longerText(): String? {
    val drawn = text.orEmpty().let { it.take(moreAt ?: it.length) }
    val described = description.orEmpty()
    val isLabelled = drawn.squash().let { it in described.squash() && it.length * 2 >= described.squash().length }
    val longer = if (isLabelled || drawn.trim().length >= described.trim().length) drawn else described
    return longer.takeIf { it.isNotBlank() && type != WEB_PAGE }
}

internal val NodeText.isPicture: Boolean get() = type in PICTURES

/**
 * Whether this is the same paragraph of a web page going on from [before]: on a line that one
 * reaches, or on the one right under it, and with a space or punctuation where the two meet. Links
 * in a row share a line as well, but not that. A button to see more of a text is no part of it.
 */
internal fun TextPiece.continues(before: TextPiece): Boolean {
    if (!inPage || !before.inPage || onButton != before.onButton || bottom <= before.top) return false
    val meetAtSpace = before.text.last().isWhitespace() || text.first().isWhitespace()
    val meetAtMark = before.text.last() in OPENING || text.first() in CLOSING
    return when {
        top < before.bottom -> meetAtSpace || meetAtMark
        else -> meetAtSpace && top < before.bottom + minOf(height, before.height)
    }
}

internal fun String.squash(): String = split(SPACES).filter { it.isNotEmpty() }.joinToString(" ")

internal const val WEB_PAGE = "android.webkit.WebView"
internal const val PAGER = "androidx.viewpager.widget.ViewPager"
internal const val SCROLL_VIEW = "android.widget.ScrollView"
private const val BUTTON = "android.widget.Button"
private const val FRAME = "android.widget.FrameLayout"

/** A button that says more than this can have all of a review on it. */
private const val WORDS_ON_A_BUTTON = 12
private val PICTURES = setOf("android.widget.Image", "android.widget.ImageView", "android.widget.ImageButton")
private const val OPENING = "([{\u201C\u2018\u00AB"
private const val CLOSING = ".,;:!?)]}[\u201D\u2019\u00BB\u2026"
private val SPACES = Regex("[\\s\\u00A0\\u202F]+")
