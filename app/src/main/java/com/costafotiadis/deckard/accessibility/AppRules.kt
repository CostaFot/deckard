package com.costafotiadis.deckard.accessibility

import com.costafotiadis.deckard.slop.MIN_WORDS_TO_DETECT
import com.costafotiadis.deckard.slop.wordCount

/** Whether there are rules for [app] ([postByRules]). */
internal fun hasRules(app: String): Boolean = app in setOf(REDDIT, LINKEDIN, GMAIL, X)

/**
 * Finds the post in the middle of this [screen] from what is known about its app, for the few big apps
 * worth knowing it about. Null means there are no rules for this app, or that its screen does not
 * look the way they expect, and either way it is read like the screen of any other app. The middle can also be a
 * place that somebody pointed at, and then they chose the text there themselves.
 *
 * Keep them this small. The first reader was nothing but rules, a set for each app, and was given up
 * because every change to an app broke it. Here a rule that stops matching only leaves the screen to
 * Claude, unless somebody chose to do without ([com.costafotiadis.deckard.slop.FindMode.Rules]).
 */
internal fun postByRules(screen: ScreenNodes, pieces: List<TextPiece>): RulesPost? {
    val middle = screen.middle.y
    val isPointedAt = screen.pointedAt != null
    return when (screen.app) {
        REDDIT -> redditPost(pieces, middle)
        LINKEDIN -> linkedInPost(pieces, middle, isPointedAt)
        GMAIL -> gmailPost(pieces, middle)
        X -> xPost(pieces, middle, isPointedAt, opened = screen.openPostOnX()?.let { it to screen.nodes[it] })
        else -> null
    }
}

/**
 * Whether this is a page of [app] with all of a text in it to read, the part out of sight included. A web
 * page is, and so is the page LinkedIn shows an article on.
 */
internal fun NodeText.isPage(app: String): Boolean = type == WEB_PAGE || app == LINKEDIN && type == SCROLL_VIEW

/**
 * Whether these entries of a [list] in [app] are really the page in front in a pager. X says of its pagers no more than that
 * they scroll, and there is a list of the same size in one, with at most a button that floats over it. On Reddit that is a long
 * post, in a list with nothing else on the screen.
 */
internal fun List<NodeText>.arePagesIn(list: NodeText, app: String): Boolean = app == X && any {
    it.scrolls && it.left == list.left && it.top == list.top && it.right == list.right && it.bottom == list.bottom
}

/** Whether this is all of one email in Gmail, which puts each email of a conversation in a box with an id of its own. */
internal val NodeText.isEmail: Boolean get() = id != null && id.startsWith("m#msg") && id.endsWith("-content")

/**
 * The view, by its id, that [app] leaves out of what it exposes and hands over when asked for it by
 * name. Gmail does that with the body of an email until somebody scrolls it.
 */
internal fun viewLeftOutBy(app: String): String? = if (app == GMAIL) "$GMAIL:id/conversation_webview" else null

/**
 * These nodes without what an app puts around a text that would be taken for a part of it, or for a text of
 * its own. Google Maps is the only one it is known for.
 */
internal fun ScreenNodes.withoutExtras(): ScreenNodes = if (app == MAPS) withoutAnswers().withoutOwners() else this

/**
 * These nodes without what the author of a review in Google Maps ticked on a form about the place, "Food: 5"
 * or "Wait time: No wait". In a list of reviews that comes in one text with the review, and can be enough
 * to make one of a few words long enough to judge, but only the review itself has its language named.
 * The box around it describes the whole of it, even in a list searched for a word, where the text inside
 * is no more than the lines around that word. So what is in the box is left out.
 *
 * On the page of a single review every answer is a text of its own ([isAnswerIn]).
 */
private fun ScreenNodes.withoutAnswers(): ScreenNodes {
    val kept = mutableListOf<NodeText>()
    var box: NodeText? = null
    for ((i, node) in nodes.withIndex()) {
        if (box != null && node.depth > box.depth) continue
        val isReview = node.isReview(app)
        val isAnswer = nodes.getOrNull(i + 1)?.isAnswerIn(node) == true
        box = node.takeIf { isReview || isAnswer }
        if (!isAnswer) kept += if (isReview) node.copy(text = node.withLanguage, description = null) else node
    }
    return copy(nodes = kept)
}

/**
 * These nodes without the name over the reply of an owner in Google Maps, "The Savoy (Owner)". Under it is
 * when they replied, and then the reply, in a box that says the same. Claude takes a long name for a text of
 * its own, and with the photos of a review in the middle of the screen it was the text nearest to there.
 */
private fun ScreenNodes.withoutOwners(): ScreenNodes {
    val owners = nodes.windowed(4).withIndex().filter { (_, lines) ->
        val (name, sent, box, reply) = lines
        name.depth == box.depth && sent.depth == box.depth && box.type == FRAME &&
            reply.depth > box.depth && reply.text != null && reply.text == box.description
    }.map { it.index }
    return copy(nodes = nodes.filterIndexed { i, _ -> i !in owners })
}

/** Whether this is a review in Google Maps, which [ScreenNodes.withoutExtras] leaves with nothing else in it. */
internal fun NodeText.isReview(app: String): Boolean = app == MAPS && withLanguage != null

/** Whether this is an answer to a form, "Food: 5", in a [box] that says it with other punctuation: "Food, 5". */
private fun NodeText.isAnswerIn(box: NodeText): Boolean {
    val said = box.description ?: return false
    return depth > box.depth && text != null && text != said && text.filter(Char::isLetterOrDigit) == said.filter(Char::isLetterOrDigit)
}

/**
 * On Reddit every post, comment and advert is an entry of a list, with at least one label in it
 * ([withoutRedditLabels]). A long one that is scrolled to its middle has them all off the screen, and
 * is known by how much it says. Any other entry without a label is passed over for the nearest post:
 * "2 more replies", or the title of a strip of communities to join. In a post or a comment, what has
 * no label and is short is a topic, "Locked" or "Edited". What somebody has next to their name can be
 * as long as a sentence, and is told from what they wrote by the label, which has it in brackets.
 *
 * Nothing but what somebody wrote runs to [CERTAIN_WORDS] there, and neither does anything else stand
 * between two such paragraphs. The longest that is not theirs is a community's own notice, or the title of a
 * link, at some fifteen. A comment comes with neither, so in there every sentence is certain.
 */
private fun redditPost(pieces: List<TextPiece>, middle: Int): RulesPost? {
    val entry = redditEntry(pieces, middle) ?: return null
    val isCard = entry.any { !withoutRedditLabels(it.text).isNullOrEmpty() }
    val isCutOff = !isCard && !(entry.startsOnScreen && entry.endsOnScreen)
    return redditPostIn(entry).copy(list = entry.first().row?.list?.takeIf { isCutOff })
}

/** The pieces of the entry on Reddit that is in the [middle] of the screen. */
internal fun redditEntry(pieces: List<TextPiece>, middle: Int): List<TextPiece>? {
    val onReddit = pieces.filterNot { it.inPage }
    val unlabelled = onReddit.associateWith { withoutRedditLabels(it.text) }
    val entries = onReddit.groupBy { it.row }.values.filter { entry ->
        entry.any { unlabelled[it] != null } || entry.sumOf { it.words } >= MIN_WORDS_TO_DETECT
    }
    val row = entries.flatten().rowNearest(middle) ?: return null
    return onReddit.filter { it.row === row }
}

/**
 * Whether the start of this entry is on the screen, and whether its end is. A post or a comment on Reddit has
 * a label over what it says, and another one under it.
 */
internal val List<TextPiece>.startsOnScreen: Boolean get() = first().row?.goesOnAbove != true || first().isRedditLabel && !isJustLabels
private val List<TextPiece>.endsOnScreen: Boolean get() = last().row?.goesOnBelow != true || last().isRedditLabel && !isJustLabels

/** Whether its end is on the screen of a list that is in sight down to [bottom]. What is further down can be missing. */
internal fun List<TextPiece>.endsAbove(bottom: Int): Boolean = endsOnScreen && (last().isRedditLabel && !isJustLabels || (last().row?.bottom ?: 0) <= bottom)

private val List<TextPiece>.isJustLabels: Boolean get() = all { it.isRedditLabel }
private val TextPiece.isRedditLabel: Boolean get() = withoutRedditLabels(text) == ""

/** What somebody wrote in this [entry] on Reddit. */
internal fun redditPostIn(entry: List<TextPiece>): RulesPost {
    val unlabelled = entry.associateWith { withoutRedditLabels(it.text) }
    val labels = entry.filter { unlabelled[it] == "" }
    val pieces = entry.filterNot { piece -> unlabelled[piece] == "" || labels.any { "[${piece.squashed}]" in it.squashed } }
    val post = pieces.map { unlabelled[it] ?: it.text.trim() }
    val isComment = labels.any { COMMENT.matchesAt(it.text.trim(), 0) }
    val long = post.indices.filter { wordCount(post[it]) >= if (isComment) SENTENCE_WORDS else CERTAIN_WORDS }
    val certain = if (long.isEmpty()) IntRange.EMPTY else long.first()..long.last()
    val text = pieces.indices.filter { unlabelled[pieces[it]] != null || pieces[it].isSentence || it in certain }
    return RulesPost(
        pieces = post,
        text = text.joinToString("\n\n") { post[it] },
        certain = post.slice(certain),
        place = text.map { i -> pieces[i].place?.copy(isCard = unlabelled[pieces[i]] != null) }.together(),
    )
}

/**
 * What a text on Reddit says once the labels are off it: the title and the post for a card, nothing
 * for a label that stands alone, and null when it has none. Reddit runs a card in the feed together
 * into one line, "From travel, Posted 3 hours ago, Lost in Rome, Flair: Story, We landed at noon,
 * 12 upvotes, 4 comments", so there the words of the post are not to be had any other way.
 */
internal fun withoutRedditLabels(text: String): String? {
    val said = text.trim()
    CARD.matchEntire(said)?.let { card ->
        val post = card.groupValues[1]
        val topic = TOPIC.find(post) ?: return post.trim()
        val body = post.substring(topic.range.last + 1).trim()
        return listOf(post.substring(0, topic.range.first).trim(), body).filter { it.isNotEmpty() }.joinToString("\n\n")
    }
    ADVERT.matchEntire(said)?.let { return it.groupValues[1].trim() }
    return if (LABEL.matches(said)) "" else null
}

/**
 * On LinkedIn every post and comment is an entry of a list, and what its author wrote is one piece, the
 * only long one in there. With two of those, a post and the one it passes on, the one closest to the
 * middle is meant, and with none there is nothing to judge. An entry of one short line, such as the
 * button that sorts the comments, is passed over for the closest one. Whoever [isPointedAt] a text means that
 * one, even when it is too short to judge ([textAt]).
 *
 * An article is a page of its own, with comments at the end of it. All the sentences on the screen are what
 * there is to go by when the rest cannot be read, and the paragraph closest to the middle says which text
 * is meant when it can. The author is a button over the first one, with a job that can run to a few lines.
 */
private fun linkedInPost(pieces: List<TextPiece>, middle: Int, isPointedAt: Boolean): RulesPost? {
    val onLinkedIn = pieces.filterNot { it.inPage }
    val entries = onLinkedIn.groupBy { it.row }.values.filter { it.size > 1 || it.first().words >= MIN_WORDS_TO_DETECT }
    val row = entries.flatten().rowNearest(middle) ?: onLinkedIn.rowNearest(middle) ?: return null
    val entry = onLinkedIn.filter { it.row === row }
    if (row.isPage) {
        val article = entry.filterNot { it.onButton }.ifEmpty { entry }
        val paragraph = article.filter { it.words >= PARAGRAPH_WORDS }.minByOrNull { gap(it.top, it.bottom, middle) }
        val onScreen = article.onPage()
        return onScreen.copy(certain = onScreen.pieces, nodes = (paragraph ?: article.maxBy { it.words }).nodes)
    }

    val post = if (isPointedAt) entry.textAt(middle) else entry.longNearest(middle) ?: entry.maxBy { it.words }
    val text = post.text.trim()
    return RulesPost(pieces = listOf(text), text = text, certain = listOf(text), place = post.place)
}

/**
 * The text in this entry on LinkedIn that somebody means who points [middle] pixels down. In the feed a post can
 * come with a comment under its buttons, and then it is the one of the two that they point at.
 *
 * What the author wrote is the first of the widest pieces in there, unless that is the job of whoever comments, which
 * comes right over it. Pointed at, it counts however short it is. A name or a picture stands for the text it belongs
 * to, and with a post that passes on another one that is the closest one long enough to judge.
 */
private fun List<TextPiece>.textAt(middle: Int): TextPiece {
    val comment = drop(sizeOfPost())
    val part = if (comment.isEmpty() || middle < comment.minOf { it.top }) dropLast(comment.size) else comment
    val widest = part.maxOf { it.width }
    val first = part.indexOfFirst { it.width == widest }
    val written = part.getOrNull(first + 1)?.takeIf { it.width == widest } ?: part[first]
    return written.takeIf { middle in it.top..it.bottom } ?: part.longNearest(middle) ?: written
}

/**
 * How many pieces of this entry on LinkedIn are the post, the buttons under it included. Those are the only ones side
 * by side with a comment after them, which is as wide as a text is. The name of a document and how many pages it has
 * are next to each other as well, with a dot in between.
 */
private fun List<TextPiece>.sizeOfPost(): Int {
    val ends = (BUTTONS_OF_A_POST..size).filter { end ->
        val buttons = subList(end - BUTTONS_OF_A_POST, end)
        buttons.zipWithNext().all { (one, next) -> next.isRightOf(one) } && buttons.all { it.text.any(Char::isLetterOrDigit) }
    }
    return ends.lastOrNull { end -> drop(end).any { it.width > (it.row?.width ?: 0) / 2 } } ?: size
}

private fun TextPiece.isRightOf(other: TextPiece): Boolean {
    val box = place?.text ?: return false
    val before = other.place?.text ?: return false
    return box.left >= before.right && box.top == before.top && box.bottom == before.bottom
}

/**
 * An email open in Gmail is a web page inside the app, and so is a whole conversation. Who each email in
 * it is from is not on that page: the app draws that over it, and that is where one email ends and the
 * next begins. The short pieces are buttons and the names of links.
 *
 * A list of emails has nothing to judge: of each it shows who it is from, what about and how it starts.
 */
private fun gmailPost(pieces: List<TextPiece>, middle: Int): RulesPost? {
    val page = pieces.filter { it.inPage }
    if (page.isEmpty()) return RulesPost(emptyList(), "").takeIf { pieces.any { it.row?.isPage == false } }

    val drawnOver = pieces.filter { !it.inPage && it.row?.isPage == true }
    val emails = page.groupBy { piece -> drawnOver.count { it.top <= piece.top } }.values
    val email = emails.minBy { email -> gap(email.minOf { it.top }, email.maxOf { it.bottom }, middle) }
    return email.onPage()
}

/**
 * On X every post, reply and advert is an entry of a list, which says who wrote it and when before anything else.
 * What they wrote is the first of the widest pieces in there. Under it can be a post it passes on, and that
 * one is meant when it is long enough to judge and the other is not, or when somebody [isPointedAt] it. X never has more
 * of that one than the start.
 *
 * A post of more than 280 letters ends in a link to the rest ([RulesPost.more]), and with so few of them on the screen it
 * is no use going by how many words there are.
 *
 * One that was [opened], which is a node and its number, is all in one text. X only says what is in there to a screen reader
 * that has somebody feel their way over the screen, so it can be hidden ([RulesPost.hidden]).
 */
private fun xPost(pieces: List<TextPiece>, middle: Int, isPointedAt: Boolean, opened: Pair<Int, NodeText>?): RulesPost? {
    val entries = pieces.filter { it.row?.isPage == false && opened?.first !in it.nodes }.groupBy { it.row }.values
        .filter { it.size >= PIECES_OF_A_POST || it.any { piece -> piece.words >= MIN_WORDS_TO_DETECT } }
    val isFeed = opened != null || entries.any { entry -> entry.any { X_BYLINE.matches(it.text) || it.words >= MIN_WORDS_TO_DETECT } }
    if (!isFeed) return null

    val row = entries.flatten().rowNearest(middle)
    if (opened != null && (row == null || gap(opened.second.top, opened.second.bottom, middle) <= gap(row.top, row.bottom, middle))) {
        val said = pieces.firstOrNull { opened.first in it.nodes } ?: return RulesPost(emptyList(), "", hidden = opened.first)
        return said.text.trim().let { RulesPost(listOf(it), it, certain = listOf(it), place = said.place) }
    }
    val entry = entries.first { it.first().row === row }
    val widest = entry.maxOf { it.width }
    val written = entry.first { it.width == widest }
    val passedOn = entry.drop(entry.indexOf(written) + 1)
    val pointedAt = passedOn.firstOrNull { isPointedAt && it.isSentence && middle in it.top..it.bottom }
    val post = pointedAt ?: written.takeIf { it.goesOn || it.words >= MIN_WORDS_TO_DETECT } ?: passedOn.longNearest(middle) ?: written
    val text = post.text.trim()
    return RulesPost(
        pieces = listOf(text),
        text = text,
        certain = listOf(text),
        place = post.place,
        more = post.nodes.first().takeIf { post.goesOn },
        isPart = post.goesOn || post !== written && post.words >= MIN_WORDS_TO_DETECT,
    )
}

/**
 * The box, a node by number, with what a post says that was opened on X. It is an entry of the list with the replies, not
 * quite as wide as those are, and there is nothing else in it.
 */
internal fun ScreenNodes.openPostOnX(): Int? {
    if (app != X) return null
    val list = nodes.indexOfFirst { it.id == X_OPEN_POST }.takeIf { it >= 0 }
        ?.let { page -> (page + 1..nodes.lastIndex).firstOrNull { nodes[it].scrolls } } ?: return null
    val box = nodes[list]
    return (list + 1..nodes.lastIndex).asSequence().takeWhile { nodes[it].depth > box.depth }
        .filter { nodes[it].depth == box.depth + 1 && (nodes.getOrNull(it + 1)?.depth ?: 0) <= nodes[it].depth }
        .firstOrNull { i -> nodes[i].run { readable && type in X_TEXTS && left > box.left && right - left > (box.right - box.left) * 9 / 10 } }
}

/** These pieces of a page as a post that can go on out of sight. */
private fun List<TextPiece>.onPage() = RulesPost(
    pieces = map { it.text.trim() },
    text = filter { it.isSentence }.joinToString("\n\n") { it.text.trim() },
    nodes = flatMap { it.nodes },
    place = filter { it.isSentence }.map { it.place }.together(),
)

/** The list entry the [middle] of the screen falls in, or else the closest one to it, and a page only when there is no list. */
private fun List<TextPiece>.rowNearest(middle: Int): ListRow? =
    mapNotNull { it.row }.distinct().asReversed().minWithOrNull(compareBy({ it.isPage }, { gap(it.top, it.bottom, middle) }))

/** How far [middle] is from what runs from [top] to [bottom], which is nothing when it is in there. */
private fun gap(top: Int, bottom: Int, middle: Int): Int = maxOf(top - middle, middle - bottom, 0)

/** The one closest to the [middle] of those that are long enough to judge. */
private fun List<TextPiece>.longNearest(middle: Int): TextPiece? =
    filter { it.words >= MIN_WORDS_TO_DETECT }.minByOrNull { gap(it.top, it.bottom, middle) }

private val TextPiece.width: Int get() = place?.text?.width ?: 0
private val ListRow.width: Int get() = right - left

private val TextPiece.words: Int get() = squashed.split(' ').size

private val TextPiece.isSentence: Boolean get() = words >= SENTENCE_WORDS

internal const val SENTENCE_WORDS = 5
private const val PARAGRAPH_WORDS = 12
private const val CERTAIN_WORDS = 20
private const val BUTTONS_OF_A_POST = 3

/** A name, when it was, and a text or how many liked it. */
private const val PIECES_OF_A_POST = 3

private const val REDDIT = "com.reddit.frontpage"
private const val LINKEDIN = "com.linkedin.android"
private const val GMAIL = "com.google.android.gm"
private const val MAPS = "com.google.android.apps.maps"
private const val X = "com.twitter.android"

private const val FRAME = "android.widget.FrameLayout"
private const val VIEW = "android.view.View"
private const val TEXT = "android.widget.TextView"

/** What X calls the page of a post that was opened, and the text on it before and after it says what is in there. */
private const val X_OPEN_POST = "PostDetail"
private val X_TEXTS = setOf(VIEW, TEXT)

/** What comes with the name over a post on X: what the author is called there, or how long ago it was. */
private val X_BYLINE = Regex("""@\w+|· .+""")

private const val COUNT = """-?[\d.,]+[kKmM]?"""
private val CARD = Regex(
    """From [^,]+, (?:[^,]+, )*?(?:Posted [^,]+|Promoted post), (?:Link domain: [^,]+, )?(.*?)""" +
        """(?:, (?:Video|Image|Image gallery|Gallery|Poll|GIF))?""" +
        """, $COUNT upvotes?, $COUNT comments?(?:, Reposted $COUNT times?)?""",
    RegexOption.DOT_MATCHES_ALL,
)
private val TOPIC = Regex(""", Flair: [^,]*(?:, |$)""")
private val ADVERT = Regex("""Ad from [^,]+, Promoted, (.*)""", RegexOption.DOT_MATCHES_ALL)
private val COMMENT = Regex("""Level \d+ comment by """)
private val LABEL = Regex(
    """Level \d+ comment by .*|Posted by u/.*|Profile Badge for .*|$COUNT votes?(?:, $COUNT [^,]+)*|""" +
        """\d+ of \d+, .*in image gallery|Show breakdown for poll option: .*""",
    RegexOption.DOT_MATCHES_ALL,
)
