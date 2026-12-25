package com.costafotiadis.deckard.mascot

import androidx.compose.runtime.Immutable
import com.costafotiadis.deckard.pencil.MarkedPart
import com.costafotiadis.deckard.pencil.PostOnScreen
import com.costafotiadis.deckard.pencil.Rubbing

/**
 * One visit of his, from the moment he may be seen until he has gone: what has happened so far, and when.
 * Every moment is in milliseconds since [startedAt], which is on the clock frames are drawn by, and [NEVER]
 * is one that has not come.
 *
 * What there is to show and what there is to know do not keep the same time. A post can be found before he
 * has leaned in and judged before he has climbed up to it, so [found] and [answered] put off a moment he
 * has not had the time for. Everything he does is drawn from these moments and nothing else.
 */
@Immutable
internal data class Visit(
    val startedAt: Long,
    val how: ReadMethod,
    val post: PostOnScreen? = null,
    val foundAt: Float = NEVER,
    val lostAt: Float = NEVER,
    val answer: Answer? = null,
    val answeredAt: Float = NEVER,
    val openedAt: Float = if (how == ReadMethod.SharedText) LEANS_IN_FOR else NEVER,
    val leftAt: Float = NEVER,
    val isInAHurry: Boolean = false,
) {
    /** Whether he is at a post, with a page to write on, and not at the edge of the screen. */
    val isAtPost: Boolean get() = post != null && lostAt == NEVER

    /** When he is out of sight again. */
    val goneAt: Float
        get() = when {
            leftAt == NEVER -> NEVER
            isAtPost && !isInAHurry -> leftAt + Rubbing.LASTS + PUTS_THE_PENCIL_AWAY_IN
            else -> leftAt + DUCKS_IN
        }

    /** He has found [post], so off the edge and up behind it. */
    fun found(post: PostOnScreen, at: Float): Visit =
        if (leftAt != NEVER) this else copy(post = post, foundAt = maxOf(at, LOOKS_FOR), openedAt = NEVER)

    /**
     * There is an [answer]. On a page it is written down and he keeps the rest to himself until he is asked.
     * With no page to write on, or nothing to write, he says it. So he does when he got to see only part of the
     * post, since what he writes looks the same then.
     */
    fun answered(answer: Answer, at: Float): Visit {
        if (leftAt != NEVER) return this
        val answeredAt = maxOf(
            at,
            when {
                lostAt != NEVER -> lostAt + LOOKS_FOR
                foundAt != NEVER -> foundAt + READS_FOR
                else -> LOOKS_FOR
            },
        )
        return copy(answer = answer, answeredAt = answeredAt).speakingUp()
    }

    /**
     * The page has moved, so whatever is on it is no longer where it belongs. When he has said what he thinks
     * of it that is the end of the visit. Until then he goes back to the edge and finishes there.
     */
    fun lost(at: Float): Visit = when {
        !isAtPost || leftAt != NEVER -> this
        answeredAt <= at -> left(at, inAHurry = true)
        answer == null -> copy(lostAt = at, openedAt = NEVER)
        else -> copy(lostAt = at, answeredAt = maxOf(answeredAt, at + LOOKS_FOR)).speakingUp()
    }

    /**
     * He, or the word he has written, was tapped: he says what there is to say, or no more about it. With nothing
     * on a page to come back to, that is the end of the visit.
     */
    fun tapped(at: Float): Visit = when {
        leftAt != NEVER -> this
        openedAt > at -> copy(openedAt = at)
        answer is Answer.Setback || answer != null && !isAtPost -> left(at)
        else -> copy(openedAt = NEVER)
    }

    /**
     * Something else on the screen was touched. On a page he says no more then, and what he could not do is said
     * once there was time to read it. Anything else he says stays, or it would be gone with the next scroll.
     */
    fun touchedElsewhere(at: Float): Visit = when {
        leftAt != NEVER || openedAt > at -> this
        answer is Answer.Setback -> if (at - openedAt < TAKES_TO_READ) this else left(at)
        isAtPost -> copy(openedAt = NEVER)
        else -> this
    }

    /** Off he goes, rubbing out what he wrote unless he is [inAHurry]. */
    fun left(at: Float, inAHurry: Boolean = false): Visit =
        if (leftAt != NEVER) this else copy(leftAt = at, isInAHurry = inAHurry)

    private fun speakingUp(): Visit {
        val isOnPart = (answer as? Answer.Judged)?.verdict?.isPart == true
        return if (answer is Answer.Setback || !isAtPost || isOnPart) copy(openedAt = minOf(openedAt, answeredAt)) else this
    }

    companion object {
        /** Later than any visit lasts, and still a number that can be reckoned with. */
        const val NEVER = 1e9f

        /** How long it takes him to come out from the edge. */
        const val LEANS_IN_FOR = 480f

        /** The least he is seen looking for a post, however soon it is found. */
        const val LOOKS_FOR = 760f

        /** The least he is seen reading it: he has to climb up, get the pencil out and follow a line or two. */
        const val READS_FOR = 1_500f

        private const val TAKES_TO_READ = 1_800f
        private const val DUCKS_IN = 240f
        private const val PUTS_THE_PENCIL_AWAY_IN = 180f
    }
}

/** What came of a visit. */
@Immutable
internal sealed interface Answer {

    /** A verdict, and where on the screen the [parts] of the text are when it is a mixture. */
    data class Judged(val verdict: UiSlopVerdict, val parts: List<MarkedPart> = emptyList()) : Answer

    /** Nothing to judge, or nobody to judge it. */
    data class Setback(val reason: NoVerdict) : Answer
}
