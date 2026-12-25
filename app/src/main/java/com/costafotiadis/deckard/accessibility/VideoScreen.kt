package com.costafotiadis.deckard.accessibility

/**
 * What YouTube has under a video that is playing upright. It names none of its views, so each of these is known by how
 * it is built, and only the button to the transcript by what it says. Nodes are given by their number.
 */
internal sealed interface VideoScreen {

    /** The page of the video from its top, where the [title] is. Tapping that opens the description. */
    data class Page(val title: Int) : VideoScreen

    /** Something that lies over the page, and goes away when it is [closed][close]. */
    sealed interface Panel : VideoScreen {
        val close: Int?
    }

    /** The description, in a [list]. The [button] to the transcript is near the end of it, if there is one. */
    data class Description(val list: Int, val goesOnAbove: Boolean, val goesOnBelow: Boolean, val button: Int?, override val close: Int?) : Panel

    /**
     * What is said in the video, in [lines] of a few seconds each. The [list] of those keeps to the video by itself
     * until somebody scrolls it, and then it has a button to [follow] it again. [back] leads to the description.
     */
    class Transcript(
        val list: Int,
        val lines: List<TextPiece>,
        val goesOnAbove: Boolean,
        val goesOnBelow: Boolean,
        val follow: Int?,
        val back: Int?,
        override val close: Int?,
    ) : Panel

    /** The comments, the chapters, or a transcript that is not there yet. */
    data class OtherPanel(override val close: Int?) : Panel
}

/** Whether [ScreenNodes.app] is the one that has videos with a transcript to read. */
internal val ScreenNodes.isOnYouTube: Boolean get() = app == YOUTUBE

/** What there is under the video on this screen, or null when there is none, or the video fills the screen, or its page is scrolled. */
internal fun ScreenNodes.videoScreen(): VideoScreen? {
    if (!isOnYouTube) return null
    val handle = nodes.indexOfFirst { it.isHandle(width) }
    if (handle < 0) return page()
    val corners = (handle + 1..nodes.lastIndex).filter { isInCorner(nodes[it], top = nodes[handle].top) }
    val close = corners.lastOrNull { nodes[it].left > width / 2 }
    val header = nodes.take(handle).lastOrNull { it.role == HEADING }
    val list = nodes.withIndex().indexOfFirst { (i, node) -> i > handle && node.isMainList() }
    if (header == null || list < 0) return VideoScreen.OtherPanel(close)
    val inside = inside(list)
    val lines = inside.filter { nodes[it].readable && nodes[it].takesKeys }
    return when {
        lines.isNotEmpty() && lines.all { nodes[it].isLine } -> VideoScreen.Transcript(
            list = list,
            lines = lines.map { TextPiece(nodes[it].description.orEmpty(), nodes[it].top, nodes[it].bottom, listOf(it)) },
            goesOnAbove = nodes[list].above,
            goesOnBelow = nodes[list].below,
            follow = nodes.withIndex().indexOfFirst { (i, node) -> i > list && node.type == BUTTON && node.readable }.takeIf { it >= 0 },
            back = corners.firstOrNull { nodes[it].left < width / 2 },
            close = close,
        )

        header.bottom == nodes[handle].bottom -> VideoScreen.Description(
            list = list,
            goesOnAbove = nodes[list].above,
            goesOnBelow = nodes[list].below,
            button = inside.lastOrNull { nodes[it].isTranscriptButton },
            close = close,
        )

        else -> VideoScreen.OtherPanel(close)
    }
}

/** Where the title of the video is that this is the page of, under the bar that says how far it has got. */
internal fun ScreenNodes.placeOf(page: VideoScreen.Page): TextPlace {
    val title = nodes[page.title]
    val words = inside(page.title).map { nodes[it] }.filter { it.readable }
    val left = words.map { it.left }.filter { it > title.left }.minOrNull() ?: title.left
    val top = nodes.first { it.type == SEEK_BAR }.bottom
    return TextPlace(
        text = ScreenBox(left, top, title.right - left, words.maxOfOrNull { it.bottom } ?: title.bottom),
        whole = ScreenBox(title.left, title.top, title.right, title.bottom),
    )
}

/** Where the video ends that this screen has at its top, and what is under it begins. */
internal fun ScreenNodes.bottomOfVideo(): Int = nodes.firstOrNull { it.isMainList() || it.isHandle(width) }?.top ?: 0

/** Whether this goes back to the first minute, where only seconds are given for a line, and so is close to the start. */
internal val VideoScreen.Transcript.isInFirstMinute: Boolean
    get() = NUMBER.findAll(WHEN.matchAt(lines.first().text, 0)?.value.orEmpty()).count() == 1

/** What is said in these [VideoScreen.Transcript.lines], without when. What is only heard is in brackets, and ">>" is somebody else talking. */
internal fun List<TextPiece>.script(): String =
    joinToString(" ") { piece -> piece.text.replaceFirst(WHEN, "") }.replace(NOT_SAID, " ").squash()

/**
 * The page of the video, known by a list that starts behind the bar of the video and has the title at its top. All that
 * can be tapped, and so can what is written small at the end of it. Whether it says what the title is depends:
 * YouTube has more to say to a service that listens to what happens in it, which this one does now and then.
 */
private fun ScreenNodes.page(): VideoScreen.Page? {
    val bar = nodes.firstOrNull { it.type == SEEK_BAR && it.right - it.left == width } ?: return null
    val list = nodes.indexOfFirst { it.isMainList() && !it.above && it.top in bar.top..bar.bottom }
    val title = nodes.getOrNull(list + 1)?.takeIf { list >= 0 } ?: return null
    val isTitle = title.top == nodes[list].top && title.bottom - title.top < height / 5 && title.takesKeys && title.longerText() == null
    return VideoScreen.Page(list + 1).takeIf { isTitle && inside(list + 1).any { nodes[it].takesKeys } }
}

/** The numbers of the nodes in the one at this [index]. */
private fun ScreenNodes.inside(index: Int): IntRange {
    val end = (index + 1..nodes.lastIndex).firstOrNull { nodes[it].depth <= nodes[index].depth } ?: nodes.size
    return index + 1..<end
}

/** Whether this runs down most of what is under the video. */
private fun NodeText.isMainList(): Boolean = type == LIST && readable && left == 0 && bottom - top > (right - left) / 2

/** Whether this is what a panel over the page can be dragged by: a short line in the middle of its top edge. */
private fun NodeText.isHandle(width: Int): Boolean =
    type == PICTURE && readable && description != null && left + right in width - 2..width + 2 && bottom - top < width / 20 && right - left < width / 4

/** Whether [node] is one of the round buttons at the ends of the top of a panel that starts [top] pixels down. */
private fun ScreenNodes.isInCorner(node: NodeText, top: Int): Boolean =
    node.readable && node.takesKeys && node.right - node.left - (node.bottom - node.top) in -2..2 && node.bottom in top..top + height / 10 &&
        (node.left < width / 20 || node.right > width - width / 20)

private val NodeText.isTranscriptButton: Boolean
    get() = readable && takesKeys && description?.let { it.length < LONGEST_BUTTON && it.contains(TRANSCRIPT) } == true

/** Whether this is a line of a transcript, which starts with when it is said. Nothing else in there can be tapped. */
private val NodeText.isLine: Boolean get() = description?.let { WHEN.matchesAt(it, 0) } == true

private const val YOUTUBE = "com.google.android.youtube"
private const val HEADING = "heading"
private const val SEEK_BAR = "android.widget.SeekBar"
private const val LIST = "android.support.v7.widget.RecyclerView"
private const val PICTURE = "android.widget.ImageView"
private const val BUTTON = "android.widget.Button"

private const val LONGEST_BUTTON = 40

/** "Show transcript", "Transkript anzeigen", "Mostrar transcripción", "Mostra trascrizione". */
private val TRANSCRIPT = Regex("tran?s[ck]ri", RegexOption.IGNORE_CASE)

/** When a line of a transcript is said, "1 minute, 7 seconds", in the language of the phone. */
private val WHEN = Regex("""\d+ \p{L}+(?:(?:,|、| [eyi]| et| und) \d+ \p{L}+){0,2} """)

private val NUMBER = Regex("""\d+""")

/** "[Music]" and the like. */
private val NOT_SAID = Regex("""\[[^\]]*]|>>+""")
