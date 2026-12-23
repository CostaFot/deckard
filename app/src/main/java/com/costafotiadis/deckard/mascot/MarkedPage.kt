package com.costafotiadis.deckard.mascot

import androidx.annotation.StringRes
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.costafotiadis.deckard.R
import com.costafotiadis.deckard.mascot.Visit.Companion.NEVER
import com.costafotiadis.deckard.pencil.Grain
import com.costafotiadis.deckard.pencil.Held
import com.costafotiadis.deckard.pencil.PencilRed
import com.costafotiadis.deckard.pencil.PostOnScreen
import com.costafotiadis.deckard.pencil.ReadingMarks
import com.costafotiadis.deckard.pencil.Rubbing
import com.costafotiadis.deckard.pencil.VerdictMarks
import com.costafotiadis.deckard.pencil.WRITING_DEGREES
import com.costafotiadis.deckard.pencil.and
import com.costafotiadis.deckard.pencil.mix
import com.costafotiadis.deckard.pencil.ramp
import com.costafotiadis.deckard.slop.SlopLabel

/**
 * What he does to one post with his pencil, from the moment it comes out of his hand until it is put away:
 * the marks are drawn on their own and [held] is where the pencil is meanwhile. [judged] is null until there
 * is a verdict, and [word] is that verdict the way it is written on the page. [u] is how many pixels a dp is.
 */
internal class MarkedPage(post: PostOnScreen, page: Rect, judged: Answer.Judged?, word: String, u: Float) {

    /** Where he stands meanwhile. */
    val footing: Footing = footing(post, page, u)

    private val reading = ReadingMarks(post, u)
    private val verdict = judged?.let { VerdictMarks(post, page, it.verdict.label, it.parts, word, u) }
    private val rubbing = Rubbing(
        area = (verdict?.word?.and(post.text) ?: post.text).inflate(20f * u),
        u = u,
    )
    private val grain = Grain()

    /** From when on nothing on the page moves any more. */
    fun restsAt(visit: Visit): Float = when {
        visit.answer == null -> NEVER
        else -> visit.answeredAt + (verdict?.writing?.end ?: 0f) + LOOKS_AT_IT_FOR + PUTS_IT_AWAY_IN
    }

    /** How much of the marks is left on the page: they go at once when the page has moved under them. */
    fun shown(visit: Visit, now: Float): Float = 1f - ramp(now, visit.stopsAt, GOES_IN)

    /** Draws the marks, on a layer that has nothing else on it. */
    fun draw(scope: DrawScope, visit: Visit, now: Float) {
        val t = now.coerceAtMost(visit.stopsAt)
        reading.writing.draw(scope, t - visit.foundAt - STARTS_AFTER, PencilRed)
        verdict?.writing?.draw(scope, t - visit.answeredAt, PencilRed)
        rubbing.draw(scope, t - visit.leftAt)
        grain.bite(scope)
    }

    /** How the pencil is held, or null while it is put away. */
    fun held(visit: Visit, now: Float): Held? {
        if (now >= visit.stopsAt + GOES_IN) return null
        val t = now.coerceAtMost(visit.stopsAt)
        val left = 1f - ramp(now, visit.stopsAt, GOES_IN)
        val held = if (t >= visit.leftAt && !visit.isInAHurry) rubbingOut(t - visit.leftAt) else writing(visit, t)
        return held?.copy(size = held.size * left)
    }

    private fun writing(visit: Visit, now: Float): Held? {
        val t = now - visit.foundAt - STARTS_AFTER
        val sinceAnswer = now - visit.answeredAt
        val doneAt = verdict?.let { it.writing.end + LOOKS_AT_IT_FOR } ?: 0f
        val out = ramp(t, -COMES_OUT_IN, COMES_OUT_IN) * (1f - ramp(sinceAnswer, doneAt, PUTS_IT_AWAY_IN))
        if (out <= 0f) return null
        val on = verdict?.writing?.tip(sinceAnswer)?.let { Held(it.at, WRITING_DEGREES, it.lift) } ?: reading.held(t.coerceAtLeast(0f))
        return Held(mix(footing.hand, on.tip, out), on.degrees, mix(1f, on.lift, out), size = out)
    }

    private fun rubbingOut(t: Float): Held =
        rubbing.held(t).copy(size = ramp(t, 0f, 90f) * (1f - ramp(t, Rubbing.LASTS - 60f, 160f)))

    /** When everything on the page stops where it is, because the page has moved. */
    private val Visit.stopsAt: Float get() = if (isInAHurry) minOf(leftAt, lostAt) else lostAt

    private companion object {
        /** How long after he found the post the pencil is on the page: he has to climb up first. */
        const val STARTS_AFTER = 520f
        const val COMES_OUT_IN = 260f
        const val LOOKS_AT_IT_FOR = 220f
        const val PUTS_IT_AWAY_IN = 380f
        const val GOES_IN = 140f
    }
}

/** The verdict in a word, the way he writes it on the page. Its letters have to be in his alphabet. */
@get:StringRes
internal val SlopLabel.word: Int
    get() = when (this) {
        SlopLabel.AI -> R.string.mark_ai
        SlopLabel.ASSISTED -> R.string.mark_assisted
        SlopLabel.HUMAN -> R.string.mark_human
    }
