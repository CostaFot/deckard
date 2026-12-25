package com.costafotiadis.deckard.mascot

import androidx.compose.ui.geometry.Rect
import com.costafotiadis.deckard.mascot.Visit.Companion.LEANS_IN_FOR
import com.costafotiadis.deckard.mascot.Visit.Companion.LOOKS_FOR
import com.costafotiadis.deckard.mascot.Visit.Companion.NEVER
import com.costafotiadis.deckard.mascot.Visit.Companion.READS_FOR
import com.costafotiadis.deckard.net.ServiceFailure
import com.costafotiadis.deckard.pencil.PostOnScreen
import com.costafotiadis.deckard.pencil.Rubbing
import com.costafotiadis.deckard.slop.PartOf
import com.costafotiadis.deckard.slop.SlopLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VisitTest {

    private val visit = Visit(startedAt = 0, how = ReadMethod.Screen)
    private val atPost = visit.found(POST, at = 1_000f)
    private val judged = atPost.answered(JUDGED, at = 3_000f)

    @Test
    fun `is seen looking for a post that is found at once`() {
        assertEquals(LOOKS_FOR, visit.found(POST, at = 100f).foundAt)
        assertEquals(1_000f, atPost.foundAt)
        assertTrue(atPost.isAtPost)
    }

    @Test
    fun `is seen reading a post that is judged at once`() {
        assertEquals(1_000f + READS_FOR, atPost.answered(JUDGED, at = 1_100f).answeredAt)
        assertEquals(3_000f, judged.answeredAt)
    }

    @Test
    fun `keeps a verdict he has written down to himself until he is asked`() {
        assertEquals(NEVER, judged.openedAt)

        val asked = judged.tapped(at = 4_000f)
        assertEquals(4_000f, asked.openedAt)

        val askedAgain = asked.tapped(at = 5_000f)
        assertEquals(NEVER, askedAgain.openedAt)
        assertEquals(NEVER, askedAgain.leftAt)
    }

    @Test
    fun `says it without being asked when he judged only part of the post`() {
        val said = atPost.answered(JUDGED.copy(verdict = JUDGED.verdict.copy(partOf = PartOf.Post)), at = 3_000f)

        assertEquals(3_000f, said.openedAt)
        assertEquals(NEVER, said.touchedElsewhere(at = 4_000f).openedAt)
        assertEquals(NEVER, said.touchedElsewhere(at = 4_000f).leftAt)
    }

    @Test
    fun `can be asked before there is a verdict`() {
        assertEquals(2_000f, atPost.tapped(at = 2_000f).answered(JUDGED, at = 3_000f).openedAt)
    }

    @Test
    fun `says a verdict when there is no page to write it on`() {
        val said = visit.answered(JUDGED, at = 2_000f)

        assertEquals(2_000f, said.openedAt)
        assertEquals(3_000f, said.tapped(at = 3_000f).leftAt)
    }

    @Test
    fun `says what is wrong wherever he is`() {
        assertEquals(3_000f, atPost.answered(SETBACK, at = 3_000f).openedAt)
        assertEquals(LOOKS_FOR, visit.answered(SETBACK, at = 10f).openedAt)
        assertEquals(4_000f, atPost.answered(SETBACK, at = 3_000f).tapped(at = 4_000f).leftAt)
    }

    @Test
    fun `is asked right away when a text is shared with him`() {
        assertEquals(LEANS_IN_FOR, Visit(startedAt = 0, how = ReadMethod.SharedText).openedAt)
        assertEquals(LEANS_IN_FOR, Visit(startedAt = 0, how = ReadMethod.SharedText).answered(JUDGED, at = 2_000f).openedAt)
    }

    @Test
    fun `a touch elsewhere ends what he says about a post, and leaves what he wrote`() {
        val touched = judged.tapped(at = 4_000f).touchedElsewhere(at = 5_000f)

        assertEquals(NEVER, touched.openedAt)
        assertEquals(NEVER, touched.leftAt)
        assertEquals(judged, judged.touchedElsewhere(at = 5_000f))
    }

    @Test
    fun `what is wrong stays until there was time to read it`() {
        val setback = atPost.answered(SETBACK, at = 3_000f)

        assertEquals(setback, setback.touchedElsewhere(at = 3_500f))
        assertEquals(6_000f, setback.touchedElsewhere(at = 6_000f).leftAt)
    }

    @Test
    fun `a verdict said at the edge stays while the page is used`() {
        val said = visit.answered(JUDGED, at = 2_000f)

        assertEquals(said, said.touchedElsewhere(at = 9_000f))
    }

    @Test
    fun `goes at once when the page moves under what he wrote`() {
        val left = judged.lost(at = 5_000f)

        assertEquals(5_000f, left.leftAt)
        assertTrue(left.isInAHurry)
        assertTrue(left.goneAt < judged.left(at = 5_000f).goneAt)
    }

    @Test
    fun `goes back to the edge when the page moves while he reads, and says it there`() {
        val lost = atPost.lost(at = 1_200f)
        assertFalse(lost.isAtPost)
        assertEquals(NEVER, lost.leftAt)

        val said = lost.answered(JUDGED, at = 1_300f)
        assertEquals(1_200f + LOOKS_FOR, said.answeredAt)
        assertEquals(said.answeredAt, said.openedAt)
    }

    @Test
    fun `says a verdict he had not got round to writing at the edge as well`() {
        val said = atPost.answered(JUDGED, at = 1_100f).lost(at = 1_200f)

        assertFalse(said.isAtPost)
        assertEquals(1_000f + READS_FOR, said.answeredAt)
        assertEquals(said.answeredAt, said.openedAt)
    }

    @Test
    fun `nothing that happens once he is off brings him back`() {
        val left = atPost.left(at = 2_000f)

        assertEquals(left, left.found(POST, at = 2_100f))
        assertEquals(left, left.answered(JUDGED, at = 2_100f))
        assertEquals(left, left.lost(at = 2_100f))
        assertEquals(left, left.tapped(at = 2_100f))
        assertEquals(left, left.touchedElsewhere(at = 2_100f))
        assertEquals(left, left.left(at = 2_100f))
    }

    @Test
    fun `takes the time to rub out what he wrote`() {
        assertEquals(NEVER, judged.goneAt)
        assertTrue(judged.left(at = 5_000f).goneAt > 5_000f + Rubbing.LASTS)
        assertTrue(visit.left(at = 5_000f).goneAt < 5_000f + Rubbing.LASTS)
    }

    private fun assertEquals(expected: Float, actual: Float) = assertEquals(expected, actual, 0f)

    private companion object {
        val POST = Rect(0f, 1000f, 1080f, 1600f).let { PostOnScreen(whole = it, text = it) }
        val SETBACK = Answer.Setback(NoVerdict.DetectorFailed(ServiceFailure.NoAnswer))
        val JUDGED = Answer.Judged(
            UiSlopVerdict(
                label = SlopLabel.AI,
                summary = "",
                predictionShort = "AI",
                headline = "AI Generated",
                prediction = "",
                fractionAi = 1.0,
                fractionAiAssisted = 0.0,
                fractionHuman = 0.0,
                numAiSegments = 1,
                numAiAssistedSegments = 0,
                numHumanSegments = 0,
                dashboardLink = null,
                version = "4.0",
                wordCount = 60,
                cutFrom = null,
                analyzedText = "",
                confidence = "High",
            ),
        )
    }
}
