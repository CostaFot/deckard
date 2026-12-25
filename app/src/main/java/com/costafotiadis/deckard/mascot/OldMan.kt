package com.costafotiadis.deckard.mascot

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.costafotiadis.deckard.mascot.Visit.Companion.NEVER
import com.costafotiadis.deckard.pencil.Held
import com.costafotiadis.deckard.pencil.mix
import com.costafotiadis.deckard.pencil.ramp
import com.costafotiadis.deckard.pencil.springy
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * Him behind the post, [now] milliseconds into the [visit]: he climbs up to his [footing], reads with his eyes
 * on the point of the pencil he [held], stands up when he knows, and goes back down. He does not move any more
 * from [rests] on.
 */
internal fun DrawScope.behindThePost(visit: Visit, now: Float, footing: Footing, held: Held?, rests: Float) {
    val sinceFound = now - visit.foundAt
    if (sinceFound < CLIMBS_AFTER) return
    val sinceAnswer = now - visit.answeredAt
    val up = springy(sinceFound, CLIMBS_AFTER)
    val duck = sin(ramp(sinceAnswer, -20f, 200f) * PI.toFloat()) * 12f
    val stand = springy(sinceAnswer, 110f, damping = 8f)
    val down = when {
        visit.lostAt != NEVER -> ramp(now, visit.lostAt, 200f)
        visit.isInAHurry -> ramp(now, visit.leftAt, 200f)
        else -> ramp(now, visit.leftAt + 80f, 260f)
    }
    val eyes = Offset(footing.x, footing.ledge - 30f * density)
    val mood = Mood.Reading
        .towards(visit.moodInTheEnd, ramp(sinceAnswer, 90f, 200f))
        .let { if (held == null) it else it.copy(look = mix(it.look, towards(held.tip, eyes, far = 170f * density), held.size)) }
    val shown = mix(mix(-170f, Footing.READING, up), footing.standing, stand) - duck - down * 260f
    wizard(
        at = Offset(footing.x, footing.ledge - shown * footing.unit),
        unit = footing.unit,
        mood = mood.blinking(blink(now)),
        turn = sway(now, rests) * 1.4f - stand * 2f,
        ledge = footing.ledge,
        grip = ramp(sinceFound, CLIMBS_AFTER + 120f, 160f) * (1f - ramp(down, 0f, 0.6f)),
    )
}

/**
 * Him at the edge of the screen, half way down it: he leans in to look for the post, and stays there for the
 * whole visit when there is none or when it has gone.
 */
internal fun DrawScope.atTheEdge(visit: Visit, now: Float, middle: Float, rests: Float) {
    val from = if (visit.lostAt == NEVER) 0f else visit.lostAt + 200f
    val until = if (visit.isAtPost) visit.foundAt else visit.leftAt
    if (now < from || now > until + LEAVES_THE_EDGE_IN) return
    val t = now - from
    val inwards = springy(t, 20f, stiffness = 12f)
    val out = ramp(now, until, LEAVES_THE_EDGE_IN)
    val looking = Mood.Looking.copy(look = if (visit.how == ReadMethod.SharedText) reading(t) else searching(t))
    val mood = looking.towards(visit.moodInTheEnd, ramp(now, visit.answeredAt, 200f))
    wizard(
        at = Offset(mix(-120f, 38f, inwards - out) * density, middle + sway(now, rests) * 2f * density),
        unit = Footing.UNIT * 1.12f * density,
        mood = mood.blinking(blink(now)),
        turn = mix(-20f, 14f, inwards),
    )
}

/** Everything he can cover at the edge of the screen, half way down it. [u] is how many pixels a dp is. */
internal fun edgeReach(middle: Float, u: Float): Rect = Rect(0f, middle - 150f * u, 130f * u, middle + 124f * u)

/** Where he can be tapped there. */
internal fun edgeBody(middle: Float, u: Float): Rect = Rect(0f, middle - 118f * u, 88f * u, middle + 96f * u)

/** Where the tail of what he says there points. */
internal fun edgeMouth(middle: Float, u: Float): Offset = Offset(96f * u, middle + 24f * u)

private val Visit.moodInTheEnd: Mood
    get() = when (answer) {
        null -> Mood.Reading
        is Answer.Setback -> Mood.Sorry
        is Answer.Judged -> Mood.of(answer.verdict.label)
    }

/** How long he keeps his eyes open from [t] on: he blinks every few seconds, never twice in the same rhythm. */
internal fun eyesOpenFor(t: Float): Float {
    val at = t % BLINK_ROUND
    if (blink(t) > 0f) return 0f
    return (BLINKS.firstOrNull { it - HALF_A_BLINK >= at } ?: (BLINK_ROUND + BLINKS.first())) - HALF_A_BLINK - at
}

/** How far his eyes are shut at [t]. */
internal fun blink(t: Float): Float = BLINKS.maxOf { 1f - abs(t % BLINK_ROUND - it) / HALF_A_BLINK }.coerceIn(0f, 1f)

private const val HALF_A_BLINK = 85f
private const val BLINK_ROUND = 6_100f
private val BLINKS = listOf(1_900f, 2_870f, 5_300f)

/** Nobody stands quite still, until he [rests]. */
private fun sway(t: Float, rests: Float): Float = sin(t / 900f) * (1f - ramp(t, rests - 700f, 700f))

/** Up, down, across: the eyes of somebody who has lost his place. */
private fun searching(t: Float): Offset {
    val stops = listOf(Offset(0.9f, -0.7f), Offset(0.6f, 0.9f), Offset(1f, 0f), Offset(0.8f, -0.9f), Offset(0.9f, 0.5f))
    val at = ((t - 120f) / 260f).coerceAtLeast(0f)
    val i = at.toInt()
    return mix(stops[i % stops.size], stops[(i + 1) % stops.size], ramp(at - i, 0.55f, 0.4f))
}

/** Left to right along a line, back, and a little further down each time. */
internal fun reading(t: Float): Offset {
    val line = (t - 300f).coerceAtLeast(0f) / 430f
    val f = line - line.toInt()
    val x = if (f < 0.84f) mix(-0.4f, 0.95f, f / 0.84f) else mix(0.95f, -0.4f, (f - 0.84f) / 0.16f)
    return Offset(x, 0.35f + 0.09f * (line.toInt() % 6))
}

/** Which way to look from [eyes] to see [target]. Anything [far] off or further is as far as eyes can turn. */
internal fun towards(target: Offset, eyes: Offset, far: Float): Offset =
    Offset(((target.x - eyes.x) / far).coerceIn(-1f, 1f), ((target.y - eyes.y) / far).coerceIn(-1f, 1f))

private const val CLIMBS_AFTER = 210f
private const val LEAVES_THE_EDGE_IN = 170f
