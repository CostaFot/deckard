package com.costafotiadis.deckard.slop

import com.costafotiadis.common.result.fold
import com.costafotiadis.deckard.accessibility.PageText
import com.costafotiadis.deckard.accessibility.PostReader
import com.costafotiadis.deckard.accessibility.ReadScreen
import com.costafotiadis.deckard.accessibility.RulesPost
import com.costafotiadis.deckard.accessibility.ScreenPoint
import com.costafotiadis.deckard.accessibility.ScreenText
import com.costafotiadis.deckard.accessibility.ScreenTextCapturer
import com.costafotiadis.deckard.accessibility.TextPlace
import com.costafotiadis.deckard.accessibility.VideoInFront
import com.costafotiadis.deckard.accessibility.VideoScript
import com.costafotiadis.deckard.accessibility.WebPage
import com.costafotiadis.deckard.net.ServiceFailure
import com.costafotiadis.deckard.net.toServiceFailure
import com.costafotiadis.logging.logDebug
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.measureTimedValue

/**
 * [ScreenTextReader] that takes the text straight from the app in front. It gets a post the feed has
 * collapsed whole, which no picture of the screen can.
 *
 * In an app Deckard has rules for the post comes with the text ([RulesPost]), and [FindMode] says
 * whether a [PostPicker] goes over it as well. Any other app is the picker's from the start. With
 * [FindMode.Rules] nothing from an app that has rules is ever shown to the picker, not even a screen
 * the rules can make nothing of: that is what the setting promises, and one of those apps is email. With
 * [FindMode.FinderOnly] it is the other way round, and those apps are read like any other.
 *
 * With a video in front it is what is said in there that counts ([VideoInFront]), and nobody has to be asked about that.
 */
@Singleton
class PickedPostScreenTextReader @Inject constructor(
    private val screenTextCapturer: ScreenTextCapturer,
    private val postPicker: PostPicker,
    private val findModeStore: FindModeStore,
    private val checkLimitStore: CheckLimitStore,
) : ScreenTextReader {

    override suspend fun read(aim: Deferred<ScreenPoint>?, onPostFound: (TextPlace) -> Unit, onScreenCaptured: (ReadScreen?) -> Unit): ScreenReadResult {
        if (!screenTextCapturer.isAvailable) {
            return ScreenReadResult.Unavailable(ScreenReadFailure.NoAccessibilityService)
        }
        val captured = screenTextCapturer.capture(aim)?.let { if (isFinderOnly) it.copy(post = null) else it }
        onScreenCaptured(captured?.screen)
        val isAimedFirst = captured?.video != null || captured?.hasRules == true && !isFinderOnly
        val screen = if (isAimedFirst) captured.aimed?.read() ?: captured else captured
        screen?.video?.let { return scriptOf(it, onPostFound) }
        val result = readPost(screen, onPostFound)
        return if (screen?.isForVideos == true && result.isNothing) ScreenReadResult.Unavailable(ScreenReadFailure.NoVideoFound) else result
    }

    /** Whether this comes down to there being nothing to judge. The title of another video is as good as nothing. */
    private val ScreenReadResult.isNothing: Boolean
        get() = when (this) {
            is ScreenReadResult.Text -> wordCount(value) < MIN_WORDS_TO_DETECT
            is ScreenReadResult.Unavailable -> reason == ScreenReadFailure.NoTextFound || reason == ScreenReadFailure.NoPostFound
        }

    /** What is said in the [video]. No more of it is read than will be judged, since that takes longer than anything else here. */
    private suspend fun scriptOf(video: VideoInFront, onPostFound: (TextPlace) -> Unit): ScreenReadResult {
        video.place?.takeUnless { video.isInSight }?.let(onPostFound)
        return when (val script = video.script.read(enough = checkLimitStore.selected.value.words ?: Int.MAX_VALUE)) {
            is VideoScript.Found -> ScreenReadResult.Text(script.text, PartOf.Video.takeUnless { script.isWhole })
            VideoScript.Missing -> ScreenReadResult.Unavailable(ScreenReadFailure.NoTranscript)
            VideoScript.OutOfReach -> ScreenReadResult.Unavailable(ScreenReadFailure.TranscriptOutOfReach)
        }
    }

    private suspend fun readPost(screen: ScreenText?, onPostFound: (TextPlace) -> Unit): ScreenReadResult {
        val post = screen?.post
        post?.place?.takeUnless { screen.isLongInSight && screen.long != null }?.let(onPostFound)
        return when {
            screen == null || screen.items.isEmpty() -> ScreenReadResult.Unavailable(ScreenReadFailure.NoTextFound)
            screen.isHidden && screen.aimed == null -> ScreenReadResult.Unavailable(ScreenReadFailure.PostHidden)
            post != null -> screen.long?.let { longPost(post, it) }?.let(::found) ?: found(cleanedUp(wholeOf(post, screen)), partOf = PartOf.Post.takeIf { screen.long != null || post.isPart })
            screen.hasRules && isRulesOnly -> ScreenReadResult.Unavailable(ScreenReadFailure.NoPostFound)
            postPicker.isReady -> picked(screen, onPostFound)
            else -> ScreenReadResult.Unavailable(ScreenReadFailure.PickerFailed(postPicker.finder, ServiceFailure.NoKey))
        }
    }

    private val isRulesOnly: Boolean get() = findModeStore.selected.value == FindMode.Rules
    private val isFinderOnly: Boolean get() = findModeStore.selected.value == FindMode.FinderOnly

    /**
     * The text the picker names, and on a web page the rest of it ([WebPage]). The page is read while the
     * picker thinks. Only for a text that is alone on the screen is the end of that worth waiting for, since
     * a comment or a review is short enough to have been read by then. On a page with many texts the picker can
     * name several, and only one of them is judged, so where that is waits for the page as well. When somebody is
     * still pointing at the text the picker is asked all the same, but where to read the page from has to wait for them.
     *
     * Only the rules know how to scroll through a long post ([longPost]), so without them there is no more of it than
     * the part on the screen. The apps they are for are also the hardest to make out, with many short texts and labels in
     * between, so when the picker is alone with one of those it gets the time to think.
     */
    private suspend fun picked(screen: ScreenText, onPostFound: (TextPlace) -> Unit): ScreenReadResult = coroutineScope {
        val hasEnough = AtomicBoolean()
        val finder = postPicker.finder
        val page = async { screen.pointedAt().rest?.read(isEnough = hasEnough::get) }
        val (picked, took) = measureTimedValue { postPicker.pick(screen, isHard = screen.hasRules && isFinderOnly) }
        picked.fold(
            ifError = {
                page.cancel()
                logDebug { "picker failed after $took: $it" }
                ScreenReadResult.Unavailable(ScreenReadFailure.PickerFailed(finder, it.toServiceFailure()))
            },
            ifSuccess = { text ->
                if (screen.pointedAt().isHidden) {
                    page.cancel()
                    return@fold ScreenReadResult.Unavailable(ScreenReadFailure.PostHidden)
                }
                hasEnough.set(text == null || text.pieces.isNotEmpty() && !text.isAlone)
                val whole = text?.let { page.await()?.wholeOf(it) }
                (if (whole == null) text?.place else whole.place)?.let(onPostFound)
                val said = whole?.text ?: text?.text.orEmpty()
                logDebug { "picked ${wordCount(text?.text.orEmpty())} words in $took, ${wordCount(said)} with the rest" }
                found(said, partOf = PartOf.Post.takeIf { screen.pointedAt().long != null })
            },
        )
    }

    /** This screen with the text in the middle that somebody points at, once they have if they still are. */
    private suspend fun ScreenText.pointedAt(): ScreenText = aimed?.read() ?: this

    private fun WebPage.wholeOf(picked: PickedText): PageText? =
        if (picked.pieces.isEmpty()) textAround(picked.notice) else wholeText(picked.pieces, picked.isAlone, picked.notice)

    /**
     * The text of a post that has to be scrolled to be read. The picker goes over the part on the screen in the
     * meantime, and only gets a say in what comes before the first paragraph: the title and what goes with that.
     * From there on it is the rules that know, wherever in the post the screen was. Null when it could not be read
     * to both its ends, as with one that is too long, and then the part on the screen is all there is.
     */
    private suspend fun longPost(post: RulesPost, reader: PostReader): String? = coroutineScope {
        val whole = async { reader.read() }
        val extras = async { extrasIn(post).map(post.pieces::get).toSet() }
        val read = whole.await() ?: return@coroutineScope null.also { extras.cancel() }
        val start = read.pieces.takeWhile { it !in read.certain }.size
        val kept = read.pieces.filterIndexed { i, piece -> if (i < start && piece in post.pieces) piece !in extras.await() else piece in read.text }
        extras.cancel()
        logDebug { "scrolled through ${wordCount(read.text)} words, ${wordCount(kept.joinToString(" "))} without the extras" }
        kept.joinToString("\n\n")
    }

    /** A post the rules found, with the part of it that is out of sight if it is one that can be longer than the screen. */
    private suspend fun wholeOf(post: RulesPost, screen: ScreenText): RulesPost =
        if (post.nodes.isEmpty()) post else screen.rest?.read(isEnough = { false })?.wholePost(post) ?: post

    /**
     * The text of a post the rules found, without the extras the picker finds in it if that is what was
     * asked for. It is not asked when the rules are certain of all of it, and never gets to take out a
     * piece they are certain of. When it has no answer, or would leave nothing at all of the post, what the
     * rules made of it stands.
     *
     * With a long email it now and then takes out whole paragraphs from the middle. A long piece can be
     * the small print at the end, but between two others that are text it is text as well.
     */
    private suspend fun cleanedUp(post: RulesPost): String {
        if (!isAskedAbout(post)) {
            logDebug { "rules found ${wordCount(post.text)} words" }
            return post.text
        }
        val (answer, took) = measureTimedValue { postPicker.findExtras(post.pieces) }
        return answer.fold(
            ifError = {
                logDebug { "rules found ${wordCount(post.text)} words, and the picker failed after $took: $it" }
                post.text
            },
            ifSuccess = { extras ->
                val long = post.pieces.indices.filter { wordCount(post.pieces[it]) >= LONG_PIECE_WORDS }
                val sure = (long - extras).let { if (it.isEmpty()) emptyList() else long.filter { i -> i in it.first()..it.last() } }
                val text = post.pieces.filterIndexed { i, piece -> i !in extras || i in sure || piece in post.certain }.joinToString("\n\n")
                logDebug { "rules found ${wordCount(post.text)} words, ${wordCount(text)} without the extras found in $took" }
                text.ifEmpty { post.text }
            },
        )
    }

    private fun isAskedAbout(post: RulesPost) = !isRulesOnly && postPicker.isReady && !post.certain.containsAll(post.pieces)

    /** The pieces of [post], by number, that are not its author's: what the picker says, or the rules when it is not asked. */
    private suspend fun extrasIn(post: RulesPost): Set<Int> {
        val byRules = post.pieces.indices.filter { post.pieces[it] !in post.text }.toSet()
        return if (isAskedAbout(post)) postPicker.findExtras(post.pieces).fold(ifError = { byRules }, ifSuccess = { it.toSet() }) else byRules
    }

    private fun found(text: String, partOf: PartOf? = null): ScreenReadResult =
        if (text.isBlank()) ScreenReadResult.Unavailable(ScreenReadFailure.NoPostFound) else ScreenReadResult.Text(text, partOf)

    private companion object {
        const val LONG_PIECE_WORDS = 20
    }
}
