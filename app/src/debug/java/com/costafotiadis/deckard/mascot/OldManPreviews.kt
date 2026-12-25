package com.costafotiadis.deckard.mascot

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import com.costafotiadis.deckard.slop.ScreenReadFailure
import com.costafotiadis.deckard.slop.SlopLabel
import com.costafotiadis.design.theme.AppTheme
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private const val SCREEN = "spec:width=${SCREEN_WIDTH}dp,height=${SCREEN_HEIGHT}dp,dpi=420"

/** What Pangram could have said about a post. */
internal fun fakeVerdict(label: SlopLabel, human: Double, assisted: Double, ai: Double, cutFrom: Int? = null) = UiSlopVerdict(
    label = label,
    summary = "",
    predictionShort = "",
    headline = "",
    prediction = "",
    fractionAi = ai,
    fractionAiAssisted = assisted,
    fractionHuman = human,
    numAiSegments = 1,
    numAiAssistedSegments = 1,
    numHumanSegments = 1,
    dashboardLink = "https://www.pangram.com/",
    version = "4.0",
    wordCount = if (cutFrom == null) 166 else 5_000,
    cutFrom = cutFrom,
    analyzedText = "",
    confidence = "High",
)

private object NoActions : SpeechActions {
    override fun openAnalysis(link: String) = Unit
    override fun copyLink(link: String) = Unit
    override fun sendAway() = Unit
}

/** One moment of a visit over a made-up app, [at] milliseconds into it. */
@Composable
private fun Scene(
    paragraphs: List<Paragraph>,
    at: Float,
    top: Float = 210f,
    dark: Boolean = false,
    bars: Float = 92f,
    visit: (FakePage) -> Visit,
) = AppTheme(dark) {
    OverFakePage(paragraphs, top, dark, bars) { page, screen ->
        val now = visit(page)
        val u = LocalDensity.current.density
        Box(Modifier.align(Alignment.CenterStart)) { HatTab(away = { if (at < now.goneAt) 1f else 0f }) }
        Stage(now, screen, clock = { remember { mutableFloatStateOf(at) } })
        if (now.openedAt <= at && at < now.leftAt) {
            val place = speechPlace(now, screen, u)
            Layout(content = { Speech(now, isOpen = true, place.mouth, screen, NoActions, onClosed = {}) }) { measurables, constraints ->
                val bubble = measurables.first().measure(Constraints(maxWidth = constraints.maxWidth, maxHeight = constraints.maxHeight))
                layout(constraints.maxWidth, constraints.maxHeight) {
                    bubble.place(
                        x = place.left.roundToInt().coerceAtMost(constraints.maxWidth - bubble.width),
                        y = (place.bottom - bubble.height).roundToInt().coerceIn(0, constraints.maxHeight - bubble.height),
                    )
                }
            }
        }
    }
}

private fun start(page: FakePage) = Visit(startedAt = 0, how = ReadMethod.Screen).found(page.post, at = 0f)

private fun judged(page: FakePage, label: SlopLabel): Visit = start(page).answered(
    Answer.Judged(
        verdict = when (label) {
            SlopLabel.AI -> fakeVerdict(label, human = 0.0, assisted = 0.0, ai = 1.0)
            SlopLabel.ASSISTED -> fakeVerdict(label, human = 0.42, assisted = 0.23, ai = 0.35)
            SlopLabel.HUMAN -> fakeVerdict(label, human = 1.0, assisted = 0.0, ai = 0.0)
        },
        parts = page.parts,
    ),
    at = 0f,
)

@Preview(device = SCREEN)
@Composable
private fun Waiting() = Scene(FakePosts.machine, at = 9_000f) { Visit(0, ReadMethod.Screen).left(0f) }

@Preview(device = SCREEN)
@Composable
private fun Looking() = Scene(FakePosts.machine, at = 620f) { start(it) }

@Preview(device = SCREEN)
@Composable
private fun Reading() = Scene(FakePosts.machine, at = 1_900f) { start(it) }

@Preview(device = SCREEN)
@Composable
private fun AskedWhileReading() = Scene(FakePosts.machine, at = 4_000f) { start(it).tapped(3_000f) }

@Preview(device = SCREEN)
@Composable
private fun Slop() = Scene(FakePosts.machine, at = 9_000f) { judged(it, SlopLabel.AI) }

@Preview(device = SCREEN)
@Composable
private fun SlopAtNight() = Scene(FakePosts.machine, at = 9_000f, dark = true) { judged(it, SlopLabel.AI) }

@Preview(device = SCREEN)
@Composable
private fun Mixed() = Scene(FakePosts.mixture, at = 9_000f) { judged(it, SlopLabel.ASSISTED) }

@Preview(device = SCREEN)
@Composable
private fun AskedAboutMixed() = Scene(FakePosts.mixture, at = 9_000f) { judged(it, SlopLabel.ASSISTED).tapped(8_000f) }

@Preview(device = SCREEN)
@Composable
private fun AskedAtNight() = Scene(FakePosts.mixture, at = 9_000f, dark = true) { judged(it, SlopLabel.ASSISTED).tapped(8_000f) }

@Preview(device = SCREEN)
@Composable
private fun Polished() = Scene(FakePosts.polished, at = 9_000f) { judged(it, SlopLabel.ASSISTED) }

@Preview(device = SCREEN)
@Composable
private fun Human() = Scene(FakePosts.person, at = 9_000f) { judged(it, SlopLabel.HUMAN) }

@Preview(device = SCREEN)
@Composable
private fun LongSlop() = Scene(FakePosts.longMachine, top = -300f, at = 9_000f) { judged(it, SlopLabel.AI) }

@Preview(device = SCREEN)
@Composable
private fun LongMixed() = Scene(FakePosts.long, top = -300f, at = 9_000f) { judged(it, SlopLabel.ASSISTED) }

@Preview(device = SCREEN)
@Composable
private fun NearTheTop() = Scene(FakePosts.long, top = 94f, at = 9_000f) { judged(it, SlopLabel.ASSISTED) }

@Preview(device = SCREEN)
@Composable
private fun NothingAbove() = Scene(FakePosts.longMachine, top = -300f, bars = 0f, at = 9_000f) { judged(it, SlopLabel.AI) }

@Preview(device = SCREEN)
@Composable
private fun NothingAboveAsked() =
    Scene(FakePosts.longMachine, top = -300f, bars = 0f, at = 9_000f) { judged(it, SlopLabel.AI).tapped(8_000f) }

@Preview(device = SCREEN)
@Composable
private fun RubbingOut() = Scene(FakePosts.machine, at = 9_200f) { judged(it, SlopLabel.AI).left(9_000f) }

@Preview(device = SCREEN)
@Composable
private fun TooShort() = Scene(FakePosts.machine, at = 9_000f) {
    start(it).answered(Answer.Setback(NoVerdict.NotEnoughText), at = 0f)
}

@Preview(device = SCREEN)
@Composable
private fun NoPost() = Scene(FakePosts.machine, at = 9_000f) {
    Visit(startedAt = 0, how = ReadMethod.Screen)
        .answered(Answer.Setback(NoVerdict.CouldNotRead(ScreenReadFailure.NoPostFound)), at = 0f)
}

@Preview(device = SCREEN)
@Composable
private fun SharedText() = Scene(FakePosts.person, at = 9_000f) {
    Visit(startedAt = 0, how = ReadMethod.SharedText)
        .answered(Answer.Judged(fakeVerdict(SlopLabel.HUMAN, human = 0.97, assisted = 0.0, ai = 0.03, cutFrom = 12_840)), at = 0f)
}

@Preview(device = SCREEN)
@Composable
private fun SharedTextWaiting() = Scene(FakePosts.person, at = 1_500f, dark = true) { Visit(startedAt = 0, how = ReadMethod.SharedText) }

/** The page he hands over when his hat is held, with this line drawn on it by a finger that is still there. */
@Composable
private fun Circling(dark: Boolean = false, line: List<Offset>) = AppTheme(dark) {
    OverFakePage(FakePosts.machine, 210f, dark, 92f) { _, screen ->
        val u = LocalDensity.current.density
        val drawn = remember {
            DrawnLine(u).apply {
                begin(line.first() * u, isFromHat = true)
                line.forEach { goOnTo(it * u) }
            }
        }
        Box(Modifier.align(Alignment.CenterStart)) { HatTab(away = { 0f }) }
        CirclePage(drawn, screen, barAtTop = 34f * u, isOver = false, onEnd = {}, onGone = {})
    }
}

@Preview(device = SCREEN)
@Composable
private fun HoldingHisHat() = Circling(line = listOf(Offset(20f, SCREEN_HEIGHT / 2f)))

@Preview(device = SCREEN)
@Composable
private fun DrawingACircle() = Circling(line = circleFromHisHat)

@Preview(device = SCREEN)
@Composable
private fun DrawingACircleAtNight() = Circling(dark = true, line = circleFromHisHat)

private val circleFromHisHat = listOf(Offset(20f, SCREEN_HEIGHT / 2f)) + List(40) { i ->
    val angle = PI.toFloat() + i / 39f * 2.05f * PI.toFloat()
    Offset(SCREEN_WIDTH / 2f + cos(angle) * SCREEN_WIDTH * 0.44f, 370f + sin(angle) * (110f + i * 0.4f))
}
