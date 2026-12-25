package com.costafotiadis.deckard.mascot

import com.costafotiadis.deckard.net.ServiceFailure
import com.costafotiadis.deckard.slop.SlopLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DeckardVoiceTest {

    @Test
    fun `has three lines for a person and for a mixture, and says all of them sooner or later`() {
        fun linesFor(label: SlopLabel) = (0L until 100L).map { DeckardVoice.remark(label, visitAt(it)) }.toSet()

        assertEquals(3, linesFor(SlopLabel.HUMAN).size)
        assertEquals(3, linesFor(SlopLabel.ASSISTED).size)
        assertEquals(setOf(DeckardVoice.CATCHPHRASE), linesFor(SlopLabel.AI))
    }

    @Test
    fun `has three lines for while he reads the screen`() {
        val lines = (0L until 100L).map { DeckardVoice.thinking(visitAt(it)) }

        assertEquals(3, lines.toSet().size)
    }

    @Test
    fun `has three lines for an empty account, and each names the account`() {
        val empty = NoVerdict.DetectorFailed(ServiceFailure.OutOfCredit)
        val lines = (0L until 100L).map { DeckardVoice.setback(empty, visitAt(it)) }.toSet()

        assertEquals(3, lines.size)
        assertTrue(lines.all { "Pangram" in it.toString() })
    }

    @Test
    fun `sticks to his line for as long as the visit lasts`() {
        val visit = visitAt(123_456L)

        assertEquals(DeckardVoice.remark(SlopLabel.HUMAN, visit), DeckardVoice.remark(SlopLabel.HUMAN, visit.tapped(at = 9_000f)))
    }

    private fun visitAt(startedAt: Long) = Visit(startedAt = startedAt, how = ReadMethod.Screen)
}
