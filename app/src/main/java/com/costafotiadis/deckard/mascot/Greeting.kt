package com.costafotiadis.deckard.mascot

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.lifecycle.compose.LifecycleStartEffect
import com.costafotiadis.deckard.pencil.mix
import com.costafotiadis.deckard.pencil.ramp
import com.costafotiadis.deckard.pencil.springy
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/**
 * What whoever opens the app finds him at while he is on duty. Each is a short [Act] that goes with a line of its
 * own ([DeckardVoice.greeting]). His hat stays blue in all of them, because any other colour is a verdict.
 */
internal enum class Greeting(override val lasts: Float, private val pose: (Float) -> Pose) : Act {

    /** Peeks over the edge, sees who it is, and is up in one leap. */
    Glad(2_650f, { t ->
        val up = springy(t, 1_500f, stiffness = 14f, damping = 7f)
        val look = Offset(mix(mix(0f, -0.9f, ramp(t, 700f, 160f)), 0.9f, ramp(t, 1_050f, 200f)), 0f)
        Pose(
            mood = Mood.Looking.copy(look = look).towards(GLAD, ramp(t, 1_480f, 160f)),
            rise = mix(mix(OUT_OF_SIGHT, PEEKING, ramp(t, 180f, 440f)), 0f, up),
            turn = mix(-2f, 5f, bump(t, 1_500f, 600f)),
            grip = ramp(t, 40f, 160f),
        )
    }),

    /** Two lines into something, he looks up to see who is there, and goes on reading. */
    Reading(4_900f, { t ->
        val up = ramp(t, 2_050f, 180f) - ramp(t, 3_050f, 220f)
        val line = reading(if (t < 2_600f) t else t - 1_000f)
        val end = ramp(t, 4_500f, 300f)
        Pose(
            mood = Mood.Reading.copy(look = mix(line, Offset(-0.2f, 0.8f), end)).towards(INTERRUPTED, up),
            rise = -5f + 7f * up,
            turn = mix(-2f + line.x * 2f * (1f - end), 1f, up),
        )
    }),

    /** Looks to one side, looks to the other, and then takes a good look at you. */
    Suspicious(3_300f, { t ->
        val x = mix(mix(mix(0f, -1f, ramp(t, 200f, 260f)), 1f, ramp(t, 1_050f, 520f)), 0f, ramp(t, 2_250f, 260f))
        val closer = ramp(t, 2_350f, 420f)
        Pose(
            mood = SQUINTING.copy(look = Offset(x, 0.05f)).towards(NOT_CONVINCED, closer),
            rise = mix(-6f, 3f, closer),
            turn = mix(-2f + x * 3f, 6f, closer),
        )
    }),

    /** Draws a deep breath, and lets it all out again. */
    Weary(3_100f, { t ->
        val breath = ramp(t, 250f, 900f) - ramp(t, 1_300f, 1_000f)
        Pose(
            mood = WORN_OUT.towards(BREATHING_IN, breath),
            rise = -1f + 11f * breath,
            turn = mix(-2f, -8f, ramp(t, 1_300f, 1_100f)),
        )
    }),

    /** Sound asleep, until something wakes him. Then he was never asleep at all. */
    Dozing(3_900f, { t ->
        val awake = springy(t, 1_750f, stiffness = 20f, damping = 9f)
        val x = mix(mix(0f, -0.9f, ramp(t, 2_150f, 130f)), 0.9f, ramp(t, 2_500f, 170f))
        val nods = 3f * sin(t / 1_000f * PI.toFloat())
        Pose(
            mood = ASLEEP
                .towards(STARTLED.copy(look = Offset(x, 0f)), ramp(t, 1_750f, 90f))
                .towards(INNOCENT, ramp(t, 3_100f, 350f)),
            rise = mix(-17f + nods, 2f, awake),
            turn = mix(10f + nods * 0.5f, -2f, awake),
        )
    }),

    /** Shakes his head at it, once for each time he says it. */
    Grumpy(2_300f, { t ->
        val shake = sin(ramp(t, 300f, 1_500f) { it } * 6f * PI.toFloat()) * (1f - 0.5f * ramp(t, 300f, 1_500f) { it })
        Pose(
            mood = FED_UP.copy(look = FED_UP.look + Offset(shake * 0.7f, 0f)),
            rise = 2f,
            turn = -2f + shake * 7f,
        )
    }),

    /** A wink from one who knows to another, and a grin. */
    Winking(2_200f, { t ->
        val wink = ramp(t, 700f, 110f) - ramp(t, 1_120f, 160f)
        Pose(
            mood = KNOWING
                .towards(KNOWING.copy(rightLid = 0.92f, rightBrow = Offset(-21f, 3f)), wink)
                .towards(GLAD, ramp(t, 1_550f, 220f)),
            rise = 2f + 4f * wink,
            turn = mix(-2f, 7f, ramp(t, 500f, 260f)) - 3f * ramp(t, 1_250f, 300f),
        )
    }),
    ;

    override fun at(t: Float): Pose = pose(t.coerceIn(0f, lasts))
}

/** His greetings in no order, dealt like cards: all of them come up before any does again, and none twice in a row. */
internal class Greetings(private val random: Random = Random) {
    private var left = emptyList<Greeting>()
    private var last: Greeting? = null

    /** The next one. */
    fun next(): Greeting {
        if (left.isEmpty()) left = Greeting.entries.shuffled(random).sortedBy { it == last }
        return left.first().also {
            left = left.drop(1)
            last = it
        }
    }
}

/** Another greeting for each time the screen this is on comes into view. */
@Composable
internal fun rememberGreeting(): Greeting {
    var greeting by remember { mutableStateOf(greetings.next()) }
    var wasAway by remember { mutableStateOf(false) }
    LifecycleStartEffect(Unit) {
        if (wasAway) greeting = greetings.next()
        onStopOrDispose { wasAway = true }
    }
    return greeting
}

private val greetings = Greetings()

/** There and back again, starting at [from] and taking [length]. */
private fun bump(t: Float, from: Float, length: Float): Float = sin(ramp(t, from, length) { it } * PI.toFloat())

private val GLAD = Mood(leftBrow = Offset(-34f, -8f), rightBrow = Offset(-34f, 8f), happy = 1f)

private val INTERRUPTED = Mood(leftLid = 0.02f, rightLid = 0.02f, leftBrow = Offset(-36f, -4f), rightBrow = Offset(-36f, 4f))

private val SQUINTING = Mood(leftLid = 0.5f, rightLid = 0.5f, leftBrow = Offset(-20f, 8f), rightBrow = Offset(-20f, -8f))

private val NOT_CONVINCED = Mood(
    leftLid = 0.56f,
    rightLid = 0.14f,
    leftBrow = Offset(-19f, 10f),
    rightBrow = Offset(-37f, 10f),
    frown = 0.9f,
)

private val BREATHING_IN = Mood(
    look = Offset(0f, -0.8f),
    leftLid = 0.1f,
    rightLid = 0.1f,
    leftBrow = Offset(-33f, -14f),
    rightBrow = Offset(-33f, 14f),
)

private val WORN_OUT = Mood(
    look = Offset(0.35f, 0.65f),
    leftLid = 0.42f,
    rightLid = 0.42f,
    leftBrow = Offset(-27f, -17f),
    rightBrow = Offset(-27f, 17f),
    frown = 1f,
)

private val ASLEEP = Mood(look = Offset(0f, 0.8f), leftLid = 0.86f, rightLid = 0.86f, leftBrow = Offset(-25f, -7f), rightBrow = Offset(-25f, 7f))

private val STARTLED = Mood(leftLid = 0f, rightLid = 0f, leftBrow = Offset(-39f, -6f), rightBrow = Offset(-39f, 6f))

private val INNOCENT = Mood(
    look = Offset(0.75f, -0.75f),
    leftLid = 0.1f,
    rightLid = 0.1f,
    leftBrow = Offset(-34f, -9f),
    rightBrow = Offset(-34f, 9f),
    skew = 0.9f,
)

private val FED_UP = Mood(
    look = Offset(0f, 0.1f),
    leftLid = 0.46f,
    rightLid = 0.46f,
    leftBrow = Offset(-19f, 13f),
    rightBrow = Offset(-19f, -13f),
    frown = 1f,
)

private val KNOWING = Mood(
    look = Offset(0.35f, 0f),
    leftLid = 0.14f,
    rightLid = 0.14f,
    leftBrow = Offset(-33f, -4f),
    rightBrow = Offset(-31f, 5f),
    skew = 1f,
)

/** So far down that not even the tip of his hat can be seen, whatever he looks over. */
private const val OUT_OF_SIGHT = -240f

/** Far enough up for his eyes and no further. */
private const val PEEKING = -40f
