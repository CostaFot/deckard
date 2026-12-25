package com.costafotiadis.deckard.mascot

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class GreetingTest {

    @Test
    fun `all of them come up before any does again, and none twice in a row`() {
        repeat(50) { seed ->
            val greetings = Greetings(Random(seed)).let { deck -> List(5 * Greeting.entries.size) { deck.next() } }

            greetings.chunked(Greeting.entries.size).forEach { assertEquals(Greeting.entries.toSet(), it.toSet()) }
            greetings.zipWithNext { before, after -> assertNotEquals(before, after) }
        }
    }

    @Test
    fun `each has a line of its own`() {
        assertEquals(Greeting.entries.size, Greeting.entries.map { DeckardVoice.greeting(it) }.toSet().size)
    }

    @Test
    fun `his hat gives no verdict in any of them`() {
        Greeting.entries.forEach { greeting ->
            moments(greeting).forEach { assertEquals("$greeting", HatColor.Blue, it.mood.hat) }
        }
    }

    @Test
    fun `he ends up where he can be seen, holding on, and stays there`() {
        Greeting.entries.forEach { greeting ->
            val end = greeting.at(greeting.lasts)
            assertTrue("$greeting ends at ${end.rise}", end.rise in -8f..8f)
            assertEquals("$greeting", 1f, end.grip, 0.01f)
            assertEquals("$greeting", end, greeting.at(greeting.lasts + 60_000f))
        }
    }

    @Test
    fun `he does not jump from one frame to the next`() {
        Greeting.entries.forEach { greeting ->
            moments(greeting).zipWithNext { before, after ->
                assertEquals("$greeting", before.rise, after.rise, 25f)
                assertEquals("$greeting", before.turn, after.turn, 4f)
            }
        }
    }

    private fun moments(greeting: Greeting): List<Pose> =
        generateSequence(0f) { it + FRAME }.takeWhile { it <= greeting.lasts + FRAME }.map(greeting::at).toList()

    private companion object {
        const val FRAME = 16f
    }
}
