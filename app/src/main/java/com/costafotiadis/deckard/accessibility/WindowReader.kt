package com.costafotiadis.deckard.accessibility

import android.graphics.Rect
import android.os.Build
import android.os.SystemClock
import android.text.Spanned
import android.text.style.ClickableSpan
import android.text.style.LocaleSpan
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction
import java.util.TreeMap

/**
 * Copies the nodes of a window, on a display [width] by [height] pixels, off the live tree that starts at
 * [root]. Every node asked for is a trip to the app the window is from, so it goes in two steps: what is
 * on the screen straight away, and the rest of a web page only when somebody wants it ([readOn]).
 */
internal class WindowReader(private val root: AccessibilityNodeInfo, private val width: Int, private val height: Int) {

    private val app = root.packageName?.toString().orEmpty()
    private var count = 0

    /** Where the text is that somebody means, once they have pointed at it. */
    @Volatile
    var pointedAt: ScreenPoint? = null

    /** Where the text is that is meant. That is the middle of the screen, until somebody points at another one. */
    val middle: ScreenPoint get() = pointedAt ?: ScreenPoint(width / 2, height / 2)

    private val top = copy(root, place = 0, parent = null)

    init {
        readInside(top, unseen = 0)
        readLeftOut()
    }

    /** Everything read so far. */
    val nodes: ScreenNodes get() = ScreenNodes(app, width, height, live().map { it.copy }, pointedAt)

    /** The live node that [nodes] has a copy of at this [index]. */
    fun nodeAt(index: Int): AccessibilityNodeInfo = live()[index].info

    /** Has the node at this [index] of [nodes] say this [text], which the app only says somewhere else. */
    fun fill(index: Int, text: String) {
        live()[index].run { copy = copy.copy(text = text) }
    }

    /** Whether there is a page in front with text of it on the screen, so that there may be more of that to read. */
    val hasPage: Boolean get() = middleOfPage() != null

    /** The window on the screen that this is, by its id. */
    val id: Int = root.windowId

    /** The third of the screen around the [middle], for as long as nobody knows where the text is. */
    val aroundMiddle: ScreenBox get() = ScreenBox(0, middle.y - height / 6, width, middle.y + height / 6)

    /** Everything on the screen that says something, in reading order. Nothing is added here when more is read. */
    val texts: List<LiveText> = live().filter { it.copy.readable && !it.copy.beyond }
        .mapNotNull { node -> node.copy.longerText()?.let { LiveText(node.info, it, node.bounds.toBox()) } }

    private fun live(): List<LiveNode> = buildList { top.addTo(this) }

    /**
     * Copies [node] and what is under it, parents first. A web page exposes all of itself, however
     * long, so the parts that are out of sight are not walked: everything past the end of the
     * screen, and anything more than [MAX_UNSEEN] forks into something that cannot be seen. It can't
     * stop at the first such box, because pages wrap text you can see in boxes with no height, and
     * those count as out of sight. [unseen] is how many forks it is into one. A box with one child is
     * not a fork: Bluesky puts its feed inside a run of nine, and they cost next to nothing to walk.
     */
    private fun readInside(node: LiveNode, unseen: Int) {
        val info = node.info
        val seen = info.isVisibleToUser
        val bounds = node.bounds
        if (!seen && (unseen == MAX_UNSEEN || bounds.top >= height)) return
        val children = if (seen && info.childCount >= LONG_LIST) inSight(info, bounds) else (0 until info.childCount).asSequence()
        val unseenInside = if (seen) 0 else unseen + if (info.childCount > 1) 1 else 0
        for (place in children) {
            if (count >= MAX_NODES || node.copy.depth >= MAX_DEPTH) return
            readInside(copy(info.getChild(place) ?: continue, place, node), unseenInside)
        }
    }

    /** Adds the page the app keeps out of what it exposes ([viewLeftOutBy]), unless it is there already. */
    private fun readLeftOut() {
        val view = viewLeftOutBy(app) ?: return
        if (nodes.nodes.any { it.type == WEB_PAGE && it.readable }) return
        root.findAccessibilityNodeInfosByViewId(view).filter { it.isVisibleToUser }
            .forEachIndexed { i, page -> readInside(copy(page, place = root.childCount + i, parent = top), unseen = 0) }
    }

    /**
     * The children of a long [list] that are on the screen, by index. Every child asked for is a trip
     * to the other app, and a page of comments can have thousands side by side: walking them all took
     * eight seconds. They run down the page in order, so the first one in sight can be searched for.
     * The [bounds] of the list only say where to look as far as the end of the screen: Chrome cuts
     * them off there, and Firefox gives the whole length of the page.
     */
    private fun inSight(list: AccessibilityNodeInfo, bounds: Rect): Sequence<Int> {
        val top = bounds.top.coerceAtLeast(0)
        val bottom = bounds.bottom.coerceAtMost(height)
        fun unseenAt(index: Int, where: (Rect) -> Boolean): Boolean {
            val child = list.getChild(index) ?: return false
            return !child.isVisibleToUser && where(Rect().also(child::getBoundsInScreen))
        }

        val first = firstIndexWhere(list.childCount) { index -> !unseenAt(index) { it.bottom <= top } }
        return ((first - LIST_MARGIN).coerceAtLeast(0) until list.childCount).asSequence()
            .takeWhile { index -> !unseenAt(index) { it.top >= bottom } }
    }

    /**
     * Reads the rest of the page in front, starting from the text in the [middle]: first what
     * is in the same box, nearest first, then what is around that box, and so on. The rest of a text is
     * close to the part on the screen, and a page can take a quarter of a minute to read, so this stops when
     * there is nothing left, when [isEnough] says so, or after [READ_ON_MILLIS]. Menus, tables and the like
     * are left closed while they are out of sight, and so are the other emails of a conversation.
     */
    fun readOn(isEnough: () -> Boolean) {
        val start = SystemClock.elapsedRealtime()
        val isOver = { isEnough() || count >= MAX_NODES || SystemClock.elapsedRealtime() - start > READ_ON_MILLIS }
        var node = middleOfPage() ?: return
        val boxes = generateSequence(node) { it.parent }
        val page = boxes.firstOrNull { it.copy.isEmail } ?: boxes.last { it.copy.isPage(app) }
        readAll(node, isOver)
        while (node !== page) {
            val box = node.parent ?: return
            val count = box.info.childCount
            for (step in 1..<count) {
                listOf(node.place + step, node.place - step).filter { it in 0..<count }.forEach { place -> box.at(place)?.let { readAll(it, isOver) } }
                if (isOver()) return
            }
            node = box
        }
    }

    private fun readAll(node: LiveNode, isOver: () -> Boolean) {
        if (isBesideTheText(node.copy.role) && !node.info.isVisibleToUser && !node.isCodeInALine() || node.copy.depth >= MAX_DEPTH) return
        for (place in 0..<node.info.childCount) {
            if (isOver()) return
            node.at(place)?.let { readAll(it, isOver) }
        }
    }

    /**
     * Whether this is code with words right next to it, which makes it part of a sentence. Chrome says what it is
     * on the node itself, but Firefox has that in another one inside.
     */
    private fun LiveNode.isCodeInALine(): Boolean = copy.role == CODE && parent != null &&
        listOf(place - 1, place + 1).any { it in 0..<parent.info.childCount && parent.at(it)?.copy?.role == FIREFOX_WORDS }

    /**
     * What is at this [place] in the node, read now if it was not on the screen. It counts as out of sight whatever
     * it says about that itself.
     */
    private fun LiveNode.at(place: Int): LiveNode? = inside[place] ?: info.childWithAllInside(place)?.let { copy(it, place, parent = this, isLate = true) }

    /** The text on the screen nearest to the [middle], out of those that are part of a page. */
    private fun middleOfPage(): LiveNode? = live().zip(nodes.cutShort().nodes)
        .filter { (node, seen) -> node.inPage && !seen.beyond && seen.readable && seen.bottom > seen.top && seen.longerText() != null }
        .minByOrNull { (_, seen) -> maxOf(seen.top - middle.y, middle.y - seen.bottom, 0) }?.first

    private fun copy(info: AccessibilityNodeInfo, place: Int, parent: LiveNode?, isLate: Boolean = false): LiveNode {
        count++
        val bounds = Rect().also(info::getBoundsInScreen)
        val inPage = parent != null && (parent.inPage || parent.copy.isPage(app))
        val beyond = inPage && (isLate || !info.isVisibleToUser || info.extras.getBoolean(HIDDEN))
        val node = LiveNode(info, bounds, info.toText(bounds, depth = (parent?.copy?.depth ?: -1) + 1, beyond), inPage, place, parent)
        parent?.inside?.put(place, node)
        return node
    }

    private fun AccessibilityNodeInfo.toText(bounds: Rect, depth: Int, beyond: Boolean) = NodeText(
        type = className?.toString(),
        text = text?.toString(),
        description = contentDescription?.toString(),
        left = if (beyond) extras.getInt(PAGE_LEFT, bounds.left) else bounds.left,
        top = bounds.top,
        right = if (beyond) extras.getInt(PAGE_RIGHT, bounds.right) else bounds.right,
        bottom = bounds.bottom,
        depth = depth,
        readable = (beyond || isVisibleToUser) && !isPassword && !isEditable,
        scrolls = isScrollable,
        above = isScrollable && AccessibilityAction.ACTION_SCROLL_BACKWARD in actionList,
        below = isScrollable && AccessibilityAction.ACTION_SCROLL_FORWARD in actionList,
        withLanguage = text?.partWithLanguage() ?: contentDescription?.partWithLanguage(),
        role = role(),
        id = viewIdResourceName,
        link = extras.getCharSequence(LINK_ADDRESS)?.toString(),
        pageTop = extras.getInt(PAGE_TOP, bounds.top),
        pageBottom = extras.getInt(PAGE_BOTTOM, bounds.bottom),
        beyond = beyond,
        takesKeys = isFocusable,
        moreAt = text?.linkToRest()?.first,
    )

    /** The part of this text from the first word to the last that the app names the language of ([NodeText.withLanguage]). */
    private fun CharSequence.partWithLanguage(): String? {
        val text = this as? Spanned ?: return null
        val spans = text.getSpans(0, text.length, LocaleSpan::class.java).ifEmpty { return null }
        return text.substring(spans.minOf(text::getSpanStart), spans.maxOf(text::getSpanEnd))
    }

    private fun AccessibilityNodeInfo.role(): String? =
        roleOf(extras.getCharSequence(CHROME_ROLE) ?: extras.getCharSequence(FIREFOX_ROLE), extras.getCharSequence(ROLE_READ_OUT), isHeading)

    /** The child at this [index], along with as much of what is in it as Android will send in one go. */
    private fun AccessibilityNodeInfo.childWithAllInside(index: Int): AccessibilityNodeInfo? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            getChild(index, AccessibilityNodeInfo.FLAG_PREFETCH_DESCENDANTS_DEPTH_FIRST)
        } else {
            getChild(index)
        }

    /** A node of the app and what was copied of it, with what has been read of the ones inside it by their [place]. */
    private class LiveNode(
        val info: AccessibilityNodeInfo,
        val bounds: Rect,
        @Volatile var copy: NodeText,
        val inPage: Boolean,
        val place: Int,
        val parent: LiveNode?,
    ) {
        val inside = TreeMap<Int, LiveNode>()

        fun addTo(nodes: MutableList<LiveNode>) {
            nodes += this
            inside.values.forEach { it.addTo(nodes) }
        }
    }

    private companion object {
        const val MAX_NODES = 4_000
        const val MAX_DEPTH = 100
        const val MAX_UNSEEN = 3
        const val LONG_LIST = 40
        const val LIST_MARGIN = 3
        const val READ_ON_MILLIS = 2_500L
        const val CHROME_ROLE = "AccessibilityNodeInfo.chromeRole"
        const val FIREFOX_ROLE = "AccessibilityNodeInfo.geckoRole"
        const val ROLE_READ_OUT = "AccessibilityNodeInfo.roleDescription"
        const val FIREFOX_WORDS = "text leaf"
        const val LINK_ADDRESS = "AccessibilityNodeInfo.targetUrl"

        /** What Chrome says of a text that is hidden by a box it is in. Otherwise it takes that for one that can be seen. */
        const val HIDDEN = "AccessibilityNodeInfo.offscreen"
        const val PAGE_LEFT = "AccessibilityNodeInfo.unclippedLeft"
        const val PAGE_TOP = "AccessibilityNodeInfo.unclippedTop"
        const val PAGE_RIGHT = "AccessibilityNodeInfo.unclippedRight"
        const val PAGE_BOTTOM = "AccessibilityNodeInfo.unclippedBottom"
    }
}

/**
 * The link at the end of this text that opens the rest of it, after the letter it starts at. X puts one on a text that
 * it has cut short, with a space in front that is part of the link and that no line breaks at. That is what tells it from a
 * name or an address at the end of a text, in any language.
 */
internal fun CharSequence.linkToRest(): Pair<Int, ClickableSpan>? {
    val text = this as? Spanned ?: return null
    return text.getSpans(0, text.length, ClickableSpan::class.java).map { text.getSpanStart(it) to it }
        .firstOrNull { (start, link) -> start > 0 && text.getSpanEnd(link) == text.length && text[start] == '\u00A0' }
}

/**
 * What a browser takes a node for. Chrome and Firefox each have an extra that has a name for it. With a heading
 * Firefox leaves that empty, and only says "heading level 2" to be [readOut], in the language of the phone.
 */
internal fun roleOf(named: CharSequence?, readOut: CharSequence?, isHeading: Boolean): String? = when {
    !named.isNullOrEmpty() -> named.toString()
    isHeading || readOut?.any { it in '1'..'6' } == true -> "heading"
    else -> null
}
