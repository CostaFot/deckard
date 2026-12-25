package com.costafotiadis.deckard.mascot

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** No screen asks for frames here, which is how it is on a Samsung right after a visit. */
@OptIn(ExperimentalCoroutinesApi::class)
class HatMotionTest {

    private fun TestScope.motion() = HatMotion(SteadyClock { currentTime * 1_000_000 })

    @Test
    fun `it comes back to the edge without anybody asking for frames`() = runTest {
        val motion = motion()
        motion.go(isOut = true, isAnimated = true)
        assertEquals(1f, motion.away, 0f)
        motion.go(isOut = false, isAnimated = true)
        assertEquals(0f, motion.away, 0f)
    }

    @Test
    fun `it turns round when he comes back before it is out of sight`() = runTest {
        val motion = motion()
        val leaving = launch { motion.go(isOut = true, isAnimated = true) }
        advanceTimeBy(80)
        assertTrue(motion.away in 0.01f..0.99f)
        motion.go(isOut = false, isAnimated = true)
        assertTrue(leaving.isCancelled)
        assertEquals(0f, motion.away, 0f)
    }

    @Test
    fun `without animations it is simply there`() = runTest {
        val motion = motion()
        motion.go(isOut = true, isAnimated = false)
        assertEquals(1f, motion.away, 0f)
        assertEquals(0, currentTime)
    }
}
