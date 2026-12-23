package com.costafotiadis.deckard.accessibility

import com.costafotiadis.deckard.slop.MIN_WORDS_TO_DETECT
import com.costafotiadis.deckard.slop.wordCount

/** Whether there are rules for [app] ([postByRules]). */
internal fun hasRules(app: String): Boolean = app in setOf(REDDIT, LINKEDIN, GMAIL)

/**
 * Finds the post in the [middle] of the screen from what is known about [app], for the few big apps
 * worth knowing it about. Null means there are no rules for this app, or that its screen does not
 * look the way they expect, and either way it is read like the screen of any other app.
 *
 * Keep them this small. The first reader was nothing but rules, a set for each app, and was given up
 * because every change to an app broke it. Here a rule that stops matching only leaves the screen to
 * Claude, unless somebody chose to do without ([com.costafotiadis.deckard.slop.FindMode.Rules]).
 */
internal fun postByRules(app: String, pieces: List<TextPiece>, middle: Int): RulesPost? = when (app) {
    REDDIT -> redditPost(pieces, middle)
    LINKEDIN -> linkedInPost(pieces, middle)
    GMAIL -> gmailPost(pieces, middle)
    else -> null
}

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
 * Nothing but what somebody wrote runs to [CERTAIN_WORDS] there. The longest that is not theirs is a
 * community's own notice, or the title of a link, at some fifteen.
 */
private fun redditPost(pieces: List<TextPiece>, middle: Int): RulesPost? {
    val onReddit = pieces.filterNot { it.inPage }
    val unlabelled = onReddit.associateWith { withoutRedditLabels(it.text) }
    val entries = onReddit.groupBy { it.row }.values.filter { entry ->
        entry.any { unlabelled[it] != null } || entry.sumOf { it.words } >= MIN_WORDS_TO_DETECT
    }
    val row = entries.flatten().rowNearest(middle) ?: return null
    val entry = onReddit.filter { it.row === row }
    val labels = entry.filter { unlabelled[it] == "" }
    val post = entry.filterNot { piece -> labels.any { "[${piece.squashed}]" in it.squashed } }.mapNotNull { piece ->
        val text = unlabelled[piece] ?: piece.text.trim()
        text.takeIf { it.isNotEmpty() }?.let { it to (unlabelled[piece] != null || piece.isSentence) }
    }
    return RulesPost(
        pieces = post.map { it.first },
        text = post.filter { it.second }.joinToString("\n\n") { it.first },
        certain = post.map { it.first }.filter { wordCount(it) >= CERTAIN_WORDS },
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
 * button that sorts the comments, is passed over for the closest one.
 *
 * An article is a page of its own, and all the sentences on it are the article.
 */
private fun linkedInPost(pieces: List<TextPiece>, middle: Int): RulesPost? {
    val onLinkedIn = pieces.filterNot { it.inPage }
    val entries = onLinkedIn.groupBy { it.row }.values.filter { it.size > 1 || it.first().words >= MIN_WORDS_TO_DETECT }
    val row = entries.flatten().rowNearest(middle) ?: onLinkedIn.rowNearest(middle) ?: return null
    val entry = onLinkedIn.filter { it.row === row }
    if (row.isPage) return RulesPost(pieces = entry.map { it.text.trim() }, text = entry.sentences())

    val post = entry.filter { it.words >= MIN_WORDS_TO_DETECT }.minByOrNull { gap(it.top, it.bottom, middle) } ?: entry.maxBy { it.words }
    val text = post.text.trim()
    return RulesPost(pieces = listOf(text), text = text, certain = listOf(text))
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
    return RulesPost(pieces = email.map { it.text.trim() }, text = email.sentences())
}

private fun List<TextPiece>.sentences(): String = filter { it.isSentence }.joinToString("\n\n") { it.text.trim() }

/** The list entry the [middle] of the screen falls in, or else the closest one to it, and a page only when there is no list. */
private fun List<TextPiece>.rowNearest(middle: Int): ListRow? =
    mapNotNull { it.row }.distinct().asReversed().minWithOrNull(compareBy({ it.isPage }, { gap(it.top, it.bottom, middle) }))

/** How far [middle] is from what runs from [top] to [bottom], which is nothing when it is in there. */
private fun gap(top: Int, bottom: Int, middle: Int): Int = maxOf(top - middle, middle - bottom, 0)

private val TextPiece.words: Int get() = squashed.split(' ').size

private val TextPiece.isSentence: Boolean get() = words >= 5

private const val CERTAIN_WORDS = 20

private const val REDDIT = "com.reddit.frontpage"
private const val LINKEDIN = "com.linkedin.android"
private const val GMAIL = "com.google.android.gm"
private const val MAPS = "com.google.android.apps.maps"

private const val FRAME = "android.widget.FrameLayout"

private const val COUNT = """-?[\d.,]+[kKmM]?"""
private val CARD = Regex(
    """From [^,]+, (?:[^,]+, )*?(?:Posted [^,]+|Promoted post), (?:Link domain: [^,]+, )?(.*?)""" +
        """(?:, (?:Video|Image|Image gallery|Gallery|Poll|GIF))?""" +
        """, $COUNT upvotes?, $COUNT comments?(?:, Reposted $COUNT times?)?""",
    RegexOption.DOT_MATCHES_ALL,
)
private val TOPIC = Regex(""", Flair: [^,]*(?:, |$)""")
private val ADVERT = Regex("""Ad from [^,]+, Promoted, (.*)""", RegexOption.DOT_MATCHES_ALL)
private val LABEL = Regex(
    """Level \d+ comment by .*|Posted by u/.*|Profile Badge for .*|$COUNT votes?(?:, $COUNT [^,]+)*|""" +
        """\d+ of \d+, .*in image gallery|Show breakdown for poll option: .*""",
    RegexOption.DOT_MATCHES_ALL,
)
