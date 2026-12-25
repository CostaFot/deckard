package com.costafotiadis.deckard.slop

import com.costafotiadis.common.coroutine.DispatcherProvider
import com.costafotiadis.deckard.BuildConfig
import com.costafotiadis.deckard.accessibility.PageReader
import com.costafotiadis.deckard.accessibility.SCROLL_VIEW
import com.costafotiadis.deckard.accessibility.ScreenNodes
import com.costafotiadis.deckard.accessibility.ScreenPoint
import com.costafotiadis.deckard.accessibility.ScreenText
import com.costafotiadis.deckard.accessibility.ScreenTextCapturer
import com.costafotiadis.deckard.accessibility.TextPlace
import com.costafotiadis.deckard.accessibility.WebPage
import com.costafotiadis.deckard.accessibility.isPage
import com.costafotiadis.deckard.accessibility.screenText
import com.costafotiadis.deckard.di.NetworkModule
import com.costafotiadis.deckard.keys.AiAddress
import com.costafotiadis.deckard.keys.AiProvider
import com.costafotiadis.deckard.keys.ApiKey
import com.costafotiadis.deckard.keys.ApiKeyStore
import com.costafotiadis.deckard.keys.KeyCipher
import com.costafotiadis.deckard.keys.OtherAi
import com.costafotiadis.deckard.keys.OtherAiStore
import com.costafotiadis.deckard.keys.SavedAi
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okhttp3.logging.HttpLoggingInterceptor
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.time.Duration
import kotlin.time.measureTimedValue

/**
 * Runs the reader over real screens, saved with `scripts/deckard read` and labelled by hand with the
 * text that is in the middle of each.
 *
 * They are other people's posts, so they are kept out of git and this is skipped wherever they are
 * missing. The rules are checked on every run, since that costs nothing. An AI is only asked when
 * `ASK_TIMES` says how many times to ask about each screen. That is Claude, or the `ASK_MODEL` at `ASK_ADDRESS`.
 * `ASK_CLAUDE` is what check.py, which is kept with the screens, calls the same thing. With `ASK_AIMS=1` Claude is asked
 * once about each screen, to see whether a text is found wherever in it somebody points. `ASK_MODE` is the
 * [FindMode] to do that in, by its key, and without one it is the default.
 */
class SavedScreensTest {

    private val folder = File(System.getenv("SAVED_SCREENS") ?: "../screenshots/picker")
    private val json = Json { ignoreUnknownKeys = true }
    private val mode = FindMode.fromKey(System.getenv("ASK_MODE"))
    private val client = NetworkModule.providesOkHttpClient(HttpLoggingInterceptor())

    @Test
    fun `the rules find the post on the screens of every app they know`() = runBlocking {
        val screens = screens()
        assertEquals(screens.filter { it.label.hasRules }.map { it.name }, screens.filter { it.text.post != null }.map { it.name })

        val wrong = screens.filter { it.label.hasRules }.mapNotNull { screen ->
            val found = read(screen, FindMode.Rules, mockk())
            if (screen.label.fits(found)) null else "${screen.name}: ${found.preview()}"
        }

        assertEquals(emptyList<String>(), wrong)
    }

    @Test
    fun `none of the screens is taken for a page that has yet to load`() {
        assertEquals(emptyList<String>(), screens().filter { it.nodes.isWaitingForPage() }.map { it.name })
    }

    @Test
    fun `whoever is asked gets at least nine screens in ten right of every kind`() = runBlocking {
        val runs = (System.getenv("ASK_TIMES") ?: System.getenv("ASK_CLAUDE"))?.toIntOrNull() ?: 0
        val screens = screens()
        assumeTrue("ASK_TIMES is not set", runs > 0)
        val address = AiAddress.from(System.getenv("ASK_ADDRESS").orEmpty())
        val picker = if (address == null) claude() else other(address, System.getenv("ASK_MODEL").orEmpty(), ApiKey.from(System.getenv("ASK_KEY").orEmpty()))
        val atOnce = Semaphore(System.getenv("ASK_AT_ONCE")?.toIntOrNull() ?: PARALLEL_CALLS)

        val answers = screens.flatMap { screen -> List(runs) { screen } }.map { screen ->
            async(Dispatchers.IO) {
                atOnce.withPermit { measureTimedValue { read(screen, mode, picker) } }.let { Triple(screen, it.value, it.duration) }
            }
        }.awaitAll()

        val wrong = answers.filterNot { (screen, found) -> screen.label.fits(found) }
        wrong.groupBy { it.first.name }.forEach { (name, misses) -> println("$name ${misses.size}/$runs wrong: ${misses.first().second.preview()}") }
        val alwaysRight = screens.groupBy { it.label.kind }.mapValues { (_, ofKind) -> ofKind.count { screen -> wrong.none { it.first == screen } } to ofKind.size }
        alwaysRight.forEach { (kind, score) -> println("$kind: ${score.first} of ${score.second} right every time") }
        val times = answers.map { it.third }.sorted()
        println("half of the answers took under ${times.at(0.5)}, nine in ten under ${times.at(0.9)}")
        assertEquals(emptyMap<String, Pair<Int, Int>>(), alwaysRight.filterValues { (right, all) -> right * 10 < all * 9 })
    }

    @Test
    fun `whatever part of a post somebody points at, the rules find that post`() = runBlocking {
        val screens = screens().filter { it.label.hasRules }

        assertEquals(emptyList<String>(), screens.mapNotNull { missesAt(it, FindMode.Rules, mockk()) }.flatten())
    }

    /** Where in the text is pointed at makes no difference to what is asked, so that only costs one question for each screen. */
    @Test
    fun `whatever part of a text somebody points at, nine in ten times whoever is asked finds that text`() = runBlocking {
        val screens = screens().filter { mode == FindMode.FinderOnly || !it.label.hasRules }
        assumeTrue("ASK_AIMS is not set", System.getenv("ASK_AIMS") == "1")
        val remembering = client.newBuilder().addInterceptor(Remembering()).build()
        val picker = ClaudePostPicker(NetworkModule.providesAnthropicService(remembering, json), PostQuestions(json, IoDispatchers), keyOfTheBuild())
        val atOnce = Semaphore(PARALLEL_CALLS)

        val misses = screens.map { screen ->
            async(Dispatchers.IO) { atOnce.withPermit { missesAt(screen, mode, picker) } }
        }.awaitAll().filterNotNull()

        misses.flatten().forEach(::println)
        println("pointed at ${misses.size} texts in ${AIMS.size} places each, and missed ${misses.flatten().size} times")
        assertTrue(misses.flatten().size * 10 <= misses.size * AIMS.size)
    }

    /** What goes wrong when somebody points at the top, the middle or the end of the text on this [screen], or null when it has none to find. */
    private suspend fun missesAt(screen: SavedScreen, mode: FindMode, picker: PostPicker): List<String>? {
        val found = read(screen, mode, picker)
        val box = found.place?.text ?: return null
        if (screen.label.tooShort || wordCount(found.text) < MIN_WORDS_TO_DETECT || !screen.label.fits(found)) return null
        return AIMS.mapNotNull { share ->
            val pointed = read(screen, mode, picker, at = ScreenPoint((box.left + box.right) / 2, (box.top + box.height * share).toInt()))
            if (screen.label.fits(pointed)) null else "${screen.name} at $share: ${pointed.preview()}"
        }
    }

    private fun claude(): PostPicker =
        ClaudePostPicker(NetworkModule.providesAnthropicService(client, json), PostQuestions(json, IoDispatchers), keyOfTheBuild())

    /** Another AI, tried out the way the app does before it keeps one. */
    private suspend fun other(address: AiAddress, model: String, key: ApiKey?): PostPicker {
        var tried: OtherAi? = null
        val store = mockk<OtherAiStore> { every { load() } answers { tried } }
        every { store.saved } answers { MutableStateFlow(tried?.let { SavedAi(it.address, it.model, keyEnding = null, it.manner) }) }
        val service = NetworkModule.providesChatService(client, json)
        val picker = OtherPostPicker(service, PostQuestions(json, IoDispatchers), store)
        val check = OtherAiChecker(picker, service, IoDispatchers).check(address, model, key)
        println("$model at $address: $check")
        tried = (check as? OtherAiCheck.Works)?.ai ?: error("$model did not find the post on the test screen: $check")
        return picker
    }

    /** What he would judge on this [screen], or what he would when somebody points [at] a place on it while it is being read. */
    private suspend fun read(screen: SavedScreen, mode: FindMode, picker: PostPicker, at: ScreenPoint? = null): Found {
        val text = if (at == null) screen.text else screen.text.copy(aimed = { textOf(screen.nodes.copy(pointedAt = at)) })
        val capturer = ScreenTextCapturer().apply { setHandler { text } }
        val store = mockk<FindModeStore> { every { selected } returns MutableStateFlow(mode) }
        val limits = mockk<CheckLimitStore> { every { selected } returns MutableStateFlow(CheckLimit.Unlimited) }
        var place: TextPlace? = null
        return when (val result = PickedPostScreenTextReader(capturer, picker, store, limits).read(onPostFound = { place = it }) {}) {
            is ScreenReadResult.Text -> Found(result.value, place)
            is ScreenReadResult.Unavailable -> Found("", place = null)
        }
    }

    private fun screens(): List<SavedScreen> {
        val labels = File(folder, "labels.json")
        assumeTrue("no saved screens in $folder", labels.exists())
        return json.decodeFromString<Map<String, Label>>(labels.readText()).map { (name, label) ->
            val nodes = json.decodeFromString<ScreenNodes>(File(folder, "screens/$name.json").readText())
            SavedScreen(name, label, nodes, textOf(nodes))
        }
    }

    private fun textOf(nodes: ScreenNodes): ScreenText {
        val hasRest = nodes.nodes.any { it.role != null || it.beyond || it.type == SCROLL_VIEW && it.isPage(nodes.app) }
        return screenText(nodes).copy(rest = PageReader { WebPage(nodes) }.takeIf { hasRest })
    }

    /** The key `scripts/check-picker` hands to the build, which is where a debug build has its keys from. */
    private fun keyOfTheBuild() = ApiKeyStore(
        folder = File("there are none here"),
        cipher = KeyCipher { error("nothing to unlock") },
        builtIn = mapOf(AiProvider.Claude to checkNotNull(ApiKey.from(BuildConfig.ANTHROPIC_API_KEY))),
    )

    private fun List<Duration>.at(share: Double) = this[(size * share).toInt().coerceAtMost(lastIndex)]

    private class SavedScreen(val name: String, val label: Label, val nodes: ScreenNodes, val text: ScreenText)

    /** Has the answer to a question that was asked before given again. */
    private class Remembering : Interceptor {
        private val answers = ConcurrentHashMap<String, String>()

        override fun intercept(chain: Interceptor.Chain): Response {
            val question = Buffer().also { chain.request().body?.writeTo(it) }.readUtf8()
            val known = answers[question]
            if (known == null) return chain.proceed(chain.request()).also { if (it.isSuccessful) answers[question] = it.peekBody(Long.MAX_VALUE).string() }
            return Response.Builder().request(chain.request()).protocol(Protocol.HTTP_2).code(200).message("OK")
                .body(known.toResponseBody("application/json".toMediaType())).build()
        }
    }

    /** The [text] that would be judged, and the [place] that would be marked. */
    private class Found(val text: String, val place: TextPlace?) {
        fun preview() = "${wordCount(text)} words, ${text.squashed().take(60)} … ${text.squashed().takeLast(40)}, from ${place?.text?.top} to ${place?.text?.bottom}"
    }

    /**
     * What the text of a screen has to be like, and whether the rules for its app should find it.
     * [tooShort] is a screen with nothing on it that is long enough to judge, and [mayBeTooShort] one
     * where that is an acceptable answer. [seen] is where the part of the text that shows starts and ends, in
     * pixels from the top, give or take a line.
     */
    @Serializable
    private data class Label(
        val kind: String,
        val hasRules: Boolean = false,
        val tooShort: Boolean = false,
        val mayBeTooShort: Boolean = false,
        val starts: List<String> = emptyList(),
        val ends: List<String> = emptyList(),
        val has: List<String> = emptyList(),
        val hasNot: List<String> = emptyList(),
        val seen: List<Int> = emptyList(),
    ) {
        fun fits(found: Found): Boolean {
            val isShort = wordCount(found.text) < MIN_WORDS_TO_DETECT
            if (tooShort || (mayBeTooShort && isShort)) return isShort
            val text = found.text.squashed()
            val marked = found.place?.text?.let { listOf(it.top, it.bottom) }.orEmpty()
            return (starts.isEmpty() || starts.any { text.startsWith(it.squashed()) }) &&
                (ends.isEmpty() || ends.any { text.endsWith(it.squashed()) }) &&
                has.all { it.squashed() in text } && hasNot.none { it.squashed() in text } &&
                (seen.isEmpty() || marked.isNotEmpty() && seen.zip(marked).all { (label, mark) -> abs(label - mark) <= LINE })
        }
    }

    private object IoDispatchers : DispatcherProvider {
        override val io = Dispatchers.IO
        override val ui = Dispatchers.IO
        override val default = Dispatchers.IO
        override val unconfined = Dispatchers.IO
    }

    private companion object {
        const val PARALLEL_CALLS = 5
        const val LINE = 60

        /** How far down a text somebody points at it, as a part of its height. */
        val AIMS = listOf(0.1f, 0.5f, 0.9f)

        fun String.squashed(): String = replace('\u2019', '\'').replace('\u2018', '\'').split(Regex("[\\s\\u00A0]+"))
            .filter { it.isNotEmpty() }.joinToString(" ").trimStart('"', '\u201C', ' ')
    }
}
