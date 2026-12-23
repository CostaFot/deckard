package com.costafotiadis.deckard.accessibility

import kotlin.math.abs

/**
 * A web page as far as it has been read, what is past the edges of the screen included.
 *
 * Seldom is the whole of a text on the screen, and a browser hands over the rest of the page as well,
 * with its menus, related articles and comments. Which of all that is the same text is told from how
 * the page is built: the paragraphs of a text sit side by side in one box, and what goes around it sits
 * in others. Asking Claude a second time was tried on the same pages. It took longer, and it did worse
 * wherever there were many texts.
 *
 * The article an app shows on a page of its own ([isPage]) is found the same way.
 */
class WebPage internal constructor(screen: ScreenNodes) {

    private val middle = screen.height / 2
    private val pieces: List<PagePiece>
    private val host: String?

    init {
        val boxes = boxesOf(screen.nodes)
        pieces = boxes.firstOrNull { it.node.isPage(screen.app) && it.hasSomethingOnScreen }?.let { piecesOf(it, boxes) }.orEmpty()
        host = pieces.asSequence().flatMap { it.boxes }.mapNotNull { it.address?.host() }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
        pieces.forEach(PagePiece::countItself)
    }

    /**
     * The whole of the text that the pieces [onScreen] are part of, or null when none of them are on this
     * page. [isAlone] says whether it is the only text on the screen: then the parts of it can be apart,
     * with pictures and adverts in between. Otherwise the next name or button is where it ends, and it is
     * the one in the middle of the screen if the pieces turn out to be of more than one.
     */
    fun wholeText(onScreen: List<ScreenTextItem>, isAlone: Boolean): String? {
        val picked = piecesFrom(onScreen.flatMap { it.nodes })
        val text = if (isAlone) picked else picked.ofOneText()
        return if (text.isEmpty()) null else whole(text, isAlone, MAX_LEADS).joined()
    }

    /**
     * The long text around the middle of the screen, or null when there is none. It is for when nobody
     * could name a text on the screen, which is also how it goes with a table, some code or a run of links
     * in the middle of an article.
     */
    fun textAround(): String? = pieces
        .filter { it.isOnScreen && it.isProse && !it.isHeading && it in areaAround(listOf(it)).pieces }
        .sortedBy { it.distanceTo(middle) }
        .take(NEAREST)
        .map { whole(listOf(it), isAlone = true, leads = 0) }
        .firstOrNull { text -> text.filter { it.box.role == PARAGRAPH }.words() >= LONG_TEXT_WORDS }
        ?.joined()

    /**
     * All of the [post] that the rules for an app found on the screen, or null when it is not on this page.
     * An email is everything in its box ([isEmail]): many are put together from tables, so how one is built
     * does not tell its text from the lines around it. With an article it does, and then there is no doubt
     * about any of it.
     */
    fun wholePost(post: RulesPost): RulesPost? {
        val picked = piecesFrom(post.nodes).ifEmpty { return null }
        val email = picked.firstNotNullOfOrNull { piece -> piece.box.upwards.firstOrNull { it.node.isEmail } }
        if (email != null) {
            val inEmail = pieces.filter { email in it.box.upwards }
            return RulesPost(pieces = inEmail.map { it.text }, text = inEmail.filter { it.words >= SENTENCE_WORDS }.joined())
        }
        val article = whole(picked, isAlone = true, MAX_LEADS)
        return article.map { it.text }.let { RulesPost(pieces = it, text = article.joined(), certain = it) }
    }

    private fun piecesFrom(nodes: List<Int>): List<PagePiece> = nodes.toSet().let { numbers -> pieces.filter { it.isFrom(numbers) } }

    /** Those of the text nearest the middle, as far as it is plain from what is in between where another one starts. */
    private fun List<PagePiece>.ofOneText(): List<PagePiece> {
        val texts = mutableListOf<MutableList<PagePiece>>()
        for (piece in this) {
            val last = texts.lastOrNull()
            if (last != null && (last.last().index + 1..piece.index).none { startsAnother(pieces[it]) }) last += piece else texts += mutableListOf(piece)
        }
        return texts.minByOrNull { text -> maxOf(text.first().top - middle, middle - text.maxOf { it.bottom }, 0) }.orEmpty()
    }

    /**
     * The pieces of the whole text that [picked] is part of: everything in the same boxes, up to where
     * another text starts on either side ([ends]).
     */
    private fun whole(picked: List<PagePiece>, isAlone: Boolean, leads: Int): List<PagePiece> {
        val area = areaAround(picked)
        val certain = picked.filter { it.isText && it in area.pieces }.ifEmpty { picked.filter { it.isProse } }.ifEmpty { picked }
        val places = placesOf(certain, area, isAlone, picked)
        val between = ends(places, certain, picked, area, isAlone)
        val sameText = area.pieces.filter { it.index in between && it.place in places && !it.isLinks }
        val kept = (sameText + certain).distinct().sortedBy { it.index }.withoutStrays(certain)
        val text = if (kept.any { it.isProse && it !in certain }) kept else picked

        if (text.filter { it.isText && it in area.pieces }.words() >= SHORT_TEXT_WORDS) return text.trimmed()
        val next = if (leads > 0) textNextTo(picked, places, area, isAlone) else null
        val rest = next?.let { whole(listOf(it), isAlone, leads - 1) }.orEmpty()
        return (picked + if (rest.words() >= SHORT_TEXT_WORDS) rest else text).distinct().sortedBy { it.index }
    }

    /** The smallest box around [picked] that has the text in it, and the pieces there that can be part of it. */
    private fun areaAround(picked: List<PagePiece>): Area {
        val inner = picked.map { it.place }.innermost()
        val outer = inner.upwards.firstOrNull { it.role == ARTICLE } ?: inner.upwards.firstOrNull { it.role == MAIN } ?: inner.upwards.last()
        var box = inner
        for (next in inner.upwards.takeWhile { it !== outer } + outer) {
            if (next.proseWords > box.proseWords * MUCH_MORE + FEW_WORDS) box = next
        }
        return Area(box, pieces.filter { it.isIn(box) && !it.isCode && it.linked < ALL_LINKS })
    }

    /**
     * The boxes the text sits in. They start as those of the [certain] pieces. A text that is alone on the
     * screen can be spread over several, one for each part of it, and then the ones of the same kind that
     * follow on closely are its too.
     */
    private fun placesOf(certain: List<PagePiece>, area: Area, isAlone: Boolean, picked: List<PagePiece>): Set<Box> {
        val places = certain.mapTo(mutableSetOf()) { it.place }
        if (!isAlone) return places
        val kinds = certain.map { it.kindIn(area.box) }.filter { kind -> kind.none { it in SEPARATE } }.toSet()
        val alike = area.pieces.filter { it.isProse && it.kindIn(area.box) in kinds }
        while (true) {
            val between = ends(places, certain, picked, area, isAlone = true)
            val own = area.pieces.filter { it.isProse && it.place in places && it.index in between }
            val next = alike.firstOrNull { piece ->
                piece.place !in places && piece.index in between && own.minByOrNull { abs(it.index - piece.index) }?.let { goesOn(it, piece) } == true
            } ?: return places
            places += next.place
        }
    }

    /**
     * How far the text can run: up to the nearest piece on either side of the [certain] ones that starts
     * another text, or ends one. Those count when they sit in one of its [places] or around them, and not
     * in a box of their own next to it.
     */
    private fun ends(places: Set<Box>, certain: List<PagePiece>, picked: List<PagePiece>, area: Area, isAlone: Boolean): IntRange {
        val around = places.flatMapTo(mutableSetOf()) { it.upwards }
        val ends = pieces.filter { piece ->
            piece.place in around && piece !in picked && area.box in piece.box.upwards &&
                (startsAnother(piece) || !isAlone && !piece.isCode && !piece.isSetIn && (piece.isLoose || startsEntry(piece)))
        }.map { it.index }
        val first = certain.minOf { it.index }
        val last = certain.maxOf { it.index }
        return (ends.lastOrNull { it < first } ?: -1) + 1..<(ends.firstOrNull { it > last } ?: pieces.size)
    }

    /** Whether the text can go on from one of two pieces to the other, with next to nothing in between. */
    private fun goesOn(one: PagePiece, other: PagePiece): Boolean {
        val gap = gapBetween(one, other)
        return gap.none { startsAnother(it) || it.isName || it.isButton || it.box.role == TIME } && gap.isSmall()
    }

    private fun gapBetween(one: PagePiece, other: PagePiece): List<PagePiece> =
        pieces.subList(minOf(one.index, other.index) + 1, maxOf(one.index, other.index))

    /** Whether this is little enough to be part of a text, such as a caption. Code and tables can be any size. */
    private fun List<PagePiece>.isSmall(): Boolean {
        val counted = asSequence().filterNot { it.isCode || it.isSetIn }.take(SMALL_GAP_PIECES + 1).toList()
        return counted.size <= SMALL_GAP_PIECES && counted.words() <= SMALL_GAP_WORDS
    }

    /**
     * Without the stretches that are too short to be more of the text and too far from the rest: the line
     * about a newsletter, say, at the end of the same box.
     */
    private fun List<PagePiece>.withoutStrays(certain: List<PagePiece>): List<PagePiece> {
        val stretches = mutableListOf<MutableList<PagePiece>>()
        for (piece in this) {
            val last = stretches.lastOrNull()
            if (last != null && gapBetween(last.last(), piece).filterNot { it.isInButton }.isSmall()) last += piece else stretches += mutableListOf(piece)
        }
        return stretches.filter { stretch -> stretch.any { it in certain } || stretch.filter { it.isProse }.words() >= STRAY_WORDS }.flatten()
    }

    private fun List<PagePiece>.trimmed(): List<PagePiece> = dropWhile { !it.isWorthEnding }.dropLastWhile { !it.isWorthEnding }

    /**
     * The first paragraph below [picked], or else above it, that is in none of its [places]. It is where
     * the text is when there is only a title on the screen, or the line that says when it was posted.
     */
    private fun textNextTo(picked: List<PagePiece>, places: Set<Box>, area: Area, isAlone: Boolean): PagePiece? {
        val isTheText = { piece: PagePiece ->
            piece.isText && piece in area.pieces && piece.place !in places && piece.kindIn(area.box).none { it in SEPARATE }
        }
        val below = pieces.drop(picked.maxOf { it.index } + 1).takeWhile { !startsAnother(it) }
        val above = pieces.take(picked.minOf { it.index }).takeLastWhile { !startsAnother(it) }.asReversed()
        return when {
            isAlone -> below.firstOrNull(isTheText) ?: above.firstOrNull(isTheText)
            picked.all { it.isHeading } -> below.firstOrNull(isTheText)
            else -> null
        }
    }

    /**
     * Whether a piece belongs to another text on the same site: its title, or a date to find it by. Both
     * lead to that text, and a date that is a link is all there is between two comments.
     */
    private fun startsAnother(piece: PagePiece): Boolean = piece.startsAnother ?: (isTitleOfAnother(piece) || isDateOfAnother(piece)).also { piece.startsAnother = it }

    /** Whether a piece goes before the paragraphs in an entry of a list, which is where a comment says who it is from. */
    private fun startsEntry(piece: PagePiece): Boolean {
        val entry = piece.box.upwards.firstOrNull { it.role in LIST_ENTRIES } ?: return false
        if (piece.isHeading || piece.box.role == PARAGRAPH || piece.boxes.all { it.role in BULLETS }) return false
        return pieces.getOrNull(piece.index - 1)?.box?.upwards.orEmpty().none { it === entry } &&
            pieces.asSequence().drop(piece.index + 1).take(ENTRY_PIECES).any { it.box.role == PARAGRAPH && entry in it.box.upwards }
    }

    private fun isTitleOfAnother(piece: PagePiece): Boolean {
        if (piece.linked < ALL_LINKS || piece.box.role !in TITLES) return false
        val address = piece.boxes.first().address ?: return false
        return '#' !in address && address.host() == host
    }

    private fun isDateOfAnother(piece: PagePiece): Boolean = piece.isLinks && piece.words <= FEW_WORDS_WITH_DATE && piece.boxes.any { box ->
        val link = box.upwards.firstOrNull { it.role == LINK } ?: return@any false
        val said = (link.node.longerText() ?: box.node.longerText()).orEmpty().squash()
        val address = link.address
        (address == null || host == null || address.host() == host) && said.split(' ').size <= DATE_WORDS && said.isDate()
    }

    private class Area(val box: Box, inside: List<PagePiece>) {
        val pieces = inside.toSet()
    }
}

/** A node of a page along with what it is in and what is in it. [number] counts the ones on the screen. */
private class Box(val node: NodeText, val number: Int?, val parent: Box?) {
    val inside = mutableListOf<Box>()
    val role = node.role ?: node.type.orEmpty().substringAfterLast('.')
    val upwards get() = generateSequence(this) { it.parent }

    /** A page itself can be off the screen: what is on it runs on past the end of it on some sites. */
    val hasSomethingOnScreen: Boolean get() = number != null && node.readable || inside.any { it.hasSomethingOnScreen }

    /** Where it leads, or what it is in does. */
    val address: String? get() = upwards.firstNotNullOfOrNull { it.node.link }

    /** The words of all the paragraphs in it that are not in something that goes around a text. */
    var proseWords = 0

    /** How many pieces there are in it. */
    var pieces = 0
}

/** A paragraph, a heading, or any other stretch of text on a page, made up of the text of [boxes]. */
private class PagePiece(val index: Int, val text: String, val boxes: List<Box>, val top: Int, val bottom: Int) {

    /** The box around all of it. That of a few words on a line is the one around the line. */
    val box: Box = boxes.innermost().upwards.let { up -> up.firstOrNull { it.role !in PARTS_OF_A_LINE } ?: up.last() }

    /**
     * The box it shares with the rest of its text, past the ones that only say what it looks like. That is
     * the one around its own, unless there are other pieces next to it in there already. It is only known
     * once all of them have been counted.
     */
    val place: Box by lazy {
        val shared = if (box.pieces > 1) box else box.parent ?: box
        shared.upwards.let { up -> up.firstOrNull { it.role !in LOOKS } ?: up.last() }
    }

    val words = text.countWords()

    /** How much of it is links. */
    val linked: Float = boxes.map { it to it.node.longerText().orEmpty().countWords() }.let { said ->
        said.filter { it.first.isLink }.sumOf { it.second }.toFloat() / said.sumOf { it.second }.coerceAtLeast(1)
    }
    val isLinks get() = linked >= MOSTLY_LINKS
    val isCode = boxes.all { it.isInCode } || text.looksLikeCode(words)
    val isProse = words >= PROSE_WORDS && !isLinks && !isCode
    val isHeading = box.role == HEADING
    val isText = isProse && !isHeading
    val isSetIn = box.upwards.any { it.role in SET_IN }
    val isButton = box.role in BUTTONS
    val isInButton = box.upwards.any { it.role in BUTTONS }
    val isName = linked >= ALL_LINKS && words <= NAME_WORDS
    val isOnScreen = boxes.any { it.number != null && it.node.readable }

    /** Something that goes between two texts and has no place in the middle of one. */
    val isLoose = linked >= ALL_LINKS && !isHeading || isButton || words < SENTENCE_WORDS && box.role !in BLOCKS
    val isWorthEnding = isProse || words >= SENTENCE_WORDS && box.role in PARAGRAPHS
    var startsAnother: Boolean? = null

    private val Box.isLink get() = upwards.any { it.role == LINK } || inside.isNotEmpty() && inside.all { it.role == LINK }
    private val Box.isInCode get() = upwards.any { it.role == CODE && it !== this@PagePiece.box }

    fun isIn(other: Box): Boolean = box.upwards.takeWhile { it !== other }.none { it.role in AROUND || it.role in SET_IN } && other in box.upwards

    /** Whether any of its text is that of the nodes with these [numbers], or of what is in them or around them. */
    fun isFrom(numbers: Set<Int>): Boolean = boxes.any { box ->
        box.upwards.any { it.number in numbers } || box.inside.any { it.hasOneOf(numbers) }
    }

    private fun Box.hasOneOf(numbers: Set<Int>): Boolean = number in numbers || inside.any { it.hasOneOf(numbers) }

    /** What it is in, from itself up to [other], without the boxes that say nothing about it. */
    fun kindIn(other: Box): List<String> = box.upwards.takeWhile { it !== other }.map { it.role }.filter { it !in PLAIN }.toList()

    fun distanceTo(middle: Int): Int = maxOf(top - middle, middle - bottom, 0)

    /** Adds it to what the boxes around it know about what is in them. */
    fun countItself() {
        box.upwards.forEach { it.pieces++ }
        if (!isProse) return
        for (box in box.upwards) {
            box.proseWords += words
            if (box.role in AROUND || box.role in SET_IN) return
        }
    }
}

private fun boxesOf(nodes: List<NodeText>): List<Box> {
    val path = ArrayDeque<Box>()
    var onScreen = 0
    return nodes.map { node ->
        while (path.isNotEmpty() && path.last().node.depth >= node.depth) path.removeLast()
        val box = Box(node, number = if (node.beyond) null else onScreen++, parent = path.lastOrNull())
        path.lastOrNull()?.inside?.add(box)
        path += box
        box
    }
}

/**
 * The text of a [page], put back together into paragraphs the way [screenText] does it, but by its boxes.
 * What has no size on a web page is hidden there. An app says that of anything that is out of sight. A line
 * break, or a space between two links, can be a node of its own that says nothing, and keeps two words apart.
 */
private fun piecesOf(page: Box, boxes: List<Box>): List<PagePiece> {
    val isWeb = page.node.type == WEB_PAGE
    val numbers = boxes.withIndex().associate { (i, box) -> box to i }
    fun read(box: Box): List<TextPiece> {
        val node = box.node
        val hasSize = node.pageBottom > node.pageTop && node.right > node.left
        val own = node.longerText()?.takeIf { node.readable && (hasSize || !isWeb && node.beyond) }?.let {
            TextPiece(it, node.pageTop, node.pageBottom, listOf(numbers.getValue(box)), inPage = isWeb, isPicture = node.isPicture)
        }
        return own.orWhatIsInside(box.inside.flatMap(::read))
    }

    fun paragraphOf(node: Int) = boxes[node].upwards.firstOrNull { it.role in BLOCKS }
    fun spaceBetween(last: TextPiece, next: TextPiece): String {
        val meet = !last.text.last().isWhitespace() && !next.text.first().isWhitespace()
        val isBlankBetween = (last.nodes.last() + 1..<next.nodes.first()).any { i -> boxes[i].node.text.let { !it.isNullOrEmpty() && it.isBlank() } }
        return if (meet && isBlankBetween) " " else ""
    }
    val pieces = mutableListOf<TextPiece>()
    for (piece in read(page).filterNot { it.isPicture }) {
        val last = pieces.lastOrNull()
        val paragraph = paragraphOf(piece.nodes.first())
        val isSame = last != null && paragraph === paragraphOf(last.nodes.last()) && (paragraph?.role == PARAGRAPH || piece.continues(last))
        if (last != null && isSame) pieces[pieces.lastIndex] = last.joinedTo(piece, spaceBetween(last, piece)) else pieces += piece
    }
    return pieces.mapIndexed { i, piece -> PagePiece(i, piece.text.trim(), piece.nodes.map(boxes::get), piece.top, piece.bottom) }
}

/** The smallest box that all of these are in. */
private fun List<Box>.innermost(): Box = drop(1).fold(first()) { box, other ->
    val around = other.upwards.toSet()
    box.upwards.firstOrNull { it in around } ?: box.upwards.last()
}

private fun Collection<PagePiece>.words(): Int = sumOf { it.words }

private fun List<PagePiece>.joined(): String = joinToString("\n\n") { it.text }

private fun String.countWords(): Int = squash().let { if (it.isEmpty()) 0 else it.split(' ').size }

private fun String.host(): String? = HOST.find(this)?.groupValues?.get(1)

private fun String.looksLikeCode(words: Int): Boolean {
    val marks = count { it in CODE_MARKS }
    return '\n' in this && marks >= FEWEST_CODE_MARKS && marks > words * CODE_MARKS_PER_WORD
}

/** Whether this is a time, or a year along with the day of a month. */
private fun String.isDate(): Boolean = CLOCK.containsMatchIn(this) || YEAR.containsMatchIn(this) && DAY.containsMatchIn(replace(YEAR, ""))

private const val LINK = "link"
private const val HEADING = "heading"
private const val PARAGRAPH = "paragraph"
private const val ARTICLE = "article"
private const val MAIN = "main"
private const val CODE = "code"
private const val TIME = "time"
private val BUTTONS = setOf("button", "pushbutton")
private val TITLES = setOf(HEADING, "term")
private val LIST_ENTRIES = setOf("listItem", "listitem")
private val BULLETS = setOf("listMarker", "list item marker")
private val PARAGRAPHS = setOf(PARAGRAPH, "blockquote") + LIST_ENTRIES

/** The roles of a stretch of text within a line. The names are Chrome's, and where they differ Firefox's as well. */
private val PARTS_OF_A_LINE = BULLETS + setOf(
    "staticText", "text leaf", "statictext", LINK, "strong", "emphasis", TIME, "superscript", "subscript", "mark", "insertion",
    "deletion", "abbr", "inlineTextBox", CODE,
)

/** The roles that hold one stretch of text, so that what is in two of them is never put together. */
private val BLOCKS = PARAGRAPHS + setOf(HEADING, "cell", "columnHeader", "rowHeader", "term", "definition", "figcaption")

/** The roles that say how a text looks and not where it starts or ends. */
private val LOOKS = LIST_ENTRIES + setOf("list", "blockquote", "sectionWithoutName", "region", "section")
private val PLAIN = LOOKS - LIST_ENTRIES + "genericContainer"

/** The roles of what goes around a text: menus, forms, footers. */
private val AROUND = BUTTONS + setOf(
    "navigation", "footer", "contentInfo", "complementary", "form", "popUpButton", "dialog", "alertDialog", "application", "status",
    "search", "menu", "tab", "tabList", "toolbar", "banner", "sectionFooter", "section footer", "disclosureTriangle", "summary",
    "toggleButton", "switch", "textField", "comboBoxSelect",
)

/** The roles of what is set into a text without being part of it. */
private val SET_IN = setOf("figure", "figcaption", "video", "audio", "table", CODE, "image", "graphicsSymbol")

/** The roles of things that come in numbers, each of them complete. */
private val SEPARATE = LIST_ENTRIES + BUTTONS + setOf("definition", "term", ARTICLE, LINK, "layoutTableCell", "gridCell")

/** Whether a node of this [role] is left closed when it is out of sight, since nothing in it can be part of a text. */
internal fun isBesideTheText(role: String?): Boolean = role in AROUND || role in SET_IN

private const val PROSE_WORDS = 12
private const val NAME_WORDS = 6
private const val DATE_WORDS = 7
private const val FEW_WORDS_WITH_DATE = 25
private const val SHORT_TEXT_WORDS = 50
private const val LONG_TEXT_WORDS = 200
private const val STRAY_WORDS = 60
private const val SMALL_GAP_PIECES = 4
private const val SMALL_GAP_WORDS = 30
private const val ENTRY_PIECES = 5
private const val MAX_LEADS = 3
private const val NEAREST = 3
private const val MUCH_MORE = 1.02f
private const val FEW_WORDS = 10
private const val ALL_LINKS = 0.8f
private const val MOSTLY_LINKS = 0.5f
private const val CODE_MARKS = "{};=()<>[]"
private const val FEWEST_CODE_MARKS = 3
private const val CODE_MARKS_PER_WORD = 0.15f

private val HOST = Regex("^https?://([^/?#]+)")
private val CLOCK = Regex("""\b\d{1,2}:\d{2}\b""")
private val YEAR = Regex("""\b(19|20)\d\d\b""")
private val DAY = Regex("""(?<!\d)[0-3]?\d(?!\d)""")
