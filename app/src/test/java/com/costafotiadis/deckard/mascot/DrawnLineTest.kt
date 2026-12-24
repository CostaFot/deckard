package com.costafotiadis.deckard.mascot

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class DrawnLineTest {

    private val line = DrawnLine(U)

    @Test
    fun `a circle means what is in the middle of it, also when it is not quite closed or goes on past its beginning`() {
        for (round in listOf(0.85f, 1f, 1.15f)) {
            assertNear(TEXT, whatIsMeant(circle(round), fromHat = false, U))
            assertNear(TEXT, whatIsMeant(way(HAT, circle(round).first()) + circle(round), fromHat = true, U))
        }
    }

    @Test
    fun `the way there from his hat does not count, however long it is next to the circle`() {
        val small = circle(1.05f, across = 90f, down = 60f)

        assertNear(TEXT, whatIsMeant(way(HAT, small.first()) + small, fromHat = true, U))
    }

    @Test
    fun `going round twice means the same`() {
        assertNear(TEXT, whatIsMeant(way(HAT, circle(2f).first()) + circle(2f), fromHat = true, U))
    }

    @Test
    fun `dragging from his hat onto a text means where that ends, also with a finger that lingers there`() {
        val drag = way(HAT, TEXT)
        val lingering = List(30) { TEXT + Offset(it % 3f, it % 2f) }

        assertEquals(TEXT, whatIsMeant(drag, fromHat = true, U))
        assertNear(TEXT, whatIsMeant(drag + lingering, fromHat = true, U), within = 3f)
    }

    @Test
    fun `a tap means where it was, and a line under a text or through it the middle of that`() {
        assertEquals(TEXT, whatIsMeant(listOf(TEXT), fromHat = false, U))
        assertNear(TEXT, whatIsMeant(way(TEXT - Offset(400f, 0f), TEXT + Offset(400f, 0f)), fromHat = false, U))
    }

    @Test
    fun `holding his hat and letting go is not a line yet, and the next one counts`() {
        line.begin(HAT, isFromHat = true)
        line.goOnTo(HAT + Offset(20f, 10f))
        assertFalse(line.hasBegun)
        assertNull(line.end())
        assertEquals(emptyList<Offset>(), line.points)

        line.begin(TEXT, isFromHat = false)
        assertEquals(TEXT, line.end())
    }

    @Test
    fun `a line that is cut short leaves nothing behind`() {
        line.begin(HAT, isFromHat = true)
        way(HAT, TEXT).forEach(line::goOnTo)
        assertTrue(line.hasBegun)

        line.startOver()
        line.goOnTo(TEXT)

        assertNull(line.end())
        assertEquals(emptyList<Offset>(), line.points)
    }

    private fun assertNear(expected: Offset, found: Offset, within: Float = 45f) =
        assertTrue("$found is not at $expected", (found - expected).getDistance() <= within)

    private fun way(from: Offset, to: Offset) = List(25) { from + (to - from) * (it / 24f) }

    private fun circle(round: Float, across: Float = 450f, down: Float = 200f) = List(60) {
        val angle = PI.toFloat() + it / 59f * round * 2f * PI.toFloat()
        TEXT + Offset(cos(angle) * across, sin(angle) * down)
    }

    private companion object {
        const val U = 2.625f
        val HAT = Offset(30f, 1_200f)
        val TEXT = Offset(560f, 700f)
    }
}
