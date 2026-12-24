package com.costafotiadis.deckard.slop

import com.costafotiadis.common.coroutine.DispatcherProvider
import com.costafotiadis.common.result.Result
import com.costafotiadis.deckard.BuildConfig
import com.costafotiadis.deckard.accessibility.PageReader
import com.costafotiadis.deckard.accessibility.ScreenBox
import com.costafotiadis.deckard.accessibility.ScreenNodes
import com.costafotiadis.deckard.accessibility.ScreenText
import com.costafotiadis.deckard.accessibility.ScreenTextCapturer
import com.costafotiadis.deckard.accessibility.TextPlace
import com.costafotiadis.deckard.accessibility.WebPage
import com.costafotiadis.deckard.accessibility.screenText
import com.costafotiadis.deckard.di.NetworkModule
import com.costafotiadis.deckard.keys.AiProvider
import com.costafotiadis.deckard.keys.ApiKey
import com.costafotiadis.deckard.keys.ApiKeyStore
import com.costafotiadis.deckard.keys.KeyCipher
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
import okhttp3.logging.HttpLoggingInterceptor
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/** Spike for COS-456: what pointing at a text, or drawing around it, does on the saved screens. Claude's answers are kept in AIM_OUT. */
class AimTest {

    private val folder = File(System.getenv("SAVED_SCREENS") ?: "../screenshots/picker")
    private val json = Json { ignoreUnknownKeys = true }
    private val questions = PostQuestions(json, Io)
    private val out = File(System.getenv("AIM_OUT") ?: "none")
    private val answers = ConcurrentHashMap<String, String>()
    private val claude by lazy {
        ClaudePostPicker(
            NetworkModule.providesAnthropicService(NetworkModule.providesOkHttpClient(HttpLoggingInterceptor()), json),
            questions,
            ApiKeyStore(File("none"), KeyCipher { error("") }, mapOf(AiProvider.Claude to checkNotNull(ApiKey.from(BuildConfig.ANTHROPIC_API_KEY)))),
        )
    }

    private suspend fun ask(question: PostQuestion): String {
        val key = "${question.task.length}:${question.pieces.hashCode()}:${question.pieces.length}"
        return answers[key] ?: claude.ask(question).also { answers[key] = it }
    }

    private val cached = object : PostPicker {
        override val finder = Finder.Claude
        override val isReady = true
        override suspend fun pick(screen: ScreenText) = questions.pick(screen, ::ask)
        override suspend fun findExtras(pieces: List<String>) = questions.findExtras(pieces, ::ask)
    }

    /** Nobody is asked: the text is what lies under the [loop]. */
    private class UnderLoop(val loop: ScreenBox, val isAlone: Boolean) : PostPicker {
        override val finder = Finder.Claude
        override val isReady = true
        override suspend fun pick(screen: ScreenText): Result<Throwable, PickedText?> {
            val under = screen.items.filter { item ->
                val box = item.place?.text ?: return@filter false
                !item.isButton && wordCount(item.text) >= 5 && (share(box) >= 0.5f || share(box) * box.width * box.height >= loop.width * loop.height * 0.5f)
            }
            return Result.Success(PickedText(under, isAlone))
        }

        private fun share(box: ScreenBox): Float {
            val w = (minOf(box.right, loop.right) - maxOf(box.left, loop.left)).coerceAtLeast(0)
            val h = (minOf(box.bottom, loop.bottom) - maxOf(box.top, loop.top)).coerceAtLeast(0)
            return w.toFloat() * h / (box.width.toFloat() * box.height).coerceAtLeast(1f)
        }

        override suspend fun findExtras(pieces: List<String>) = Result.Success(emptySet<Int>())
    }

    private class Found(val text: String, val place: TextPlace?)

    private suspend fun read(nodes: ScreenNodes, mode: FindMode, picker: PostPicker): Found {
        val hasRest = nodes.nodes.any { it.role != null || it.beyond }
        val screen = screenText(nodes).copy(rest = PageReader { WebPage(nodes) }.takeIf { hasRest })
        val capturer = ScreenTextCapturer().apply { setHandler { screen } }
        val store = mockk<FindModeStore> { every { selected } returns MutableStateFlow(mode) }
        var place: TextPlace? = null
        return when (val result = PickedPostScreenTextReader(capturer, picker, store).read(onPostFound = { place = it }) {}) {
            is ScreenReadResult.Text -> Found(result.value, place)
            is ScreenReadResult.Unavailable -> Found("", null)
        }
    }

    @Test
    fun `what aiming does`() = runBlocking {
        assumeTrue("AIM_OUT is not set", System.getenv("AIM_OUT") != null)
        out.mkdirs()
        val cache = File(out, "answers.json")
        if (cache.exists()) answers.putAll(json.decodeFromString<Map<String, String>>(cache.readText()))
        val had = answers.size
        val labels = json.decodeFromString<Map<String, Label>>(File(folder, "labels.json").readText())
        val screens = labels.map { (name, label) -> Triple(name, label, json.decodeFromString<ScreenNodes>(File(folder, "screens/$name.json").readText())) }
        val gate = Semaphore(5)

        val rows = screens.map { (name, label, nodes) ->
            async(Dispatchers.IO) {
                gate.withPermit {
                    val base = read(nodes, FindMode.RulesAndFinder, cached)
                    val fits = label.fits(base.text)
                    val mode = if (label.hasRules) FindMode.Rules else FindMode.RulesAndFinder
                    val sweep = (4..96 step 2).map { nodes.height * it / 100 }.map { y -> y to read(nodes.copy(aimY = y), mode, cached) }
                        .filter { (y, found) -> wordCount(found.text) >= MIN_WORDS_TO_DETECT && found.place?.text?.let { y in it.top..it.bottom } == true }
                    val texts = sweep.groupBy { it.second.text.squashed().take(80) }.map { (start, at) -> "${at.first().first}-${at.last().first}:${wordCount(at.first().second.text)}:$start" }
                    val box = base.place?.text
                    val judged = !label.tooShort && fits && box != null && wordCount(base.text) >= MIN_WORDS_TO_DETECT
                    val aims = if (!judged) {
                        emptyMap()
                    } else {
                        mapOf("top" to 0.1f, "mid" to 0.5f, "low" to 0.9f).mapValues { (_, share) ->
                            label.fits(read(nodes.copy(aimY = (box!!.top + box.height * share).toInt()), FindMode.RulesAndFinder, cached).text)
                        }
                    }
                    val loops = if (!judged || label.hasRules) {
                        emptyMap()
                    } else {
                        buildMap {
                            val b = box!!
                            val shapes = mapOf(
                                "neat" to ScreenBox(b.left - 20, b.top - 20, b.right + 20, b.bottom + 20),
                                "inside" to ScreenBox(b.left + b.width / 5, b.top + b.height / 4, b.right - b.width / 5, b.bottom - b.height / 4),
                                "loose" to ScreenBox(0, b.top - nodes.height / 15, nodes.width, b.bottom + nodes.height / 15),
                                "half" to ScreenBox(b.left, b.top, b.right, b.top + b.height / 2),
                            )
                            for ((shape, loop) in shapes) for (alone in listOf(false, true)) {
                                val aimed = nodes.copy(aimX = (loop.left + loop.right) / 2, aimY = (loop.top + loop.bottom) / 2)
                                put("$shape${if (alone) "+alone" else ""}", label.fits(read(aimed, FindMode.RulesAndFinder, UnderLoop(loop, alone)).text))
                            }
                        }
                    }
                    Row(name, label.kind, label.hasRules, label.tooShort, fits, judged, wordCount(base.text), box?.let { listOf(it.left, it.top, it.right, it.bottom) }, nodes.height, texts, aims, loops)
                }
            }
        }.awaitAll()
        cache.writeText(json.encodeToString(answers.toMap()))
        File(out, "rows.json").writeText(json.encodeToString(rows))
        println("asked Claude ${answers.size - had} times")
    }

    @Serializable
    private data class Row(
        val name: String,
        val kind: String,
        val rules: Boolean,
        val tooShort: Boolean,
        val fits: Boolean,
        val judged: Boolean,
        val words: Int,
        val box: List<Int>?,
        val height: Int,
        val texts: List<String>,
        val aims: Map<String, Boolean>,
        val loops: Map<String, Boolean>,
    )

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
    ) {
        fun fits(found: String): Boolean {
            val isShort = wordCount(found) < MIN_WORDS_TO_DETECT
            if (tooShort || (mayBeTooShort && isShort)) return isShort
            val text = found.squashed()
            return (starts.isEmpty() || starts.any { text.startsWith(it.squashed()) }) &&
                (ends.isEmpty() || ends.any { text.endsWith(it.squashed()) }) &&
                has.all { it.squashed() in text } && hasNot.none { it.squashed() in text }
        }
    }

    private object Io : DispatcherProvider {
        override val io = Dispatchers.IO
        override val ui = Dispatchers.IO
        override val default = Dispatchers.IO
        override val unconfined = Dispatchers.IO
    }

    private companion object {
        fun String.squashed(): String = replace('\u2019', '\'').replace('\u2018', '\'').split(Regex("[\\s\\u00A0]+"))
            .filter { it.isNotEmpty() }.joinToString(" ").trimStart('"', '\u201C', ' ')
    }
}
