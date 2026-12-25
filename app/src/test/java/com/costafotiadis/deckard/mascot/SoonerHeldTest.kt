package com.costafotiadis.deckard.mascot

import androidx.compose.ui.platform.ViewConfiguration
import org.junit.Assert.assertEquals
import org.junit.Test

class SoonerHeldTest {

    private var lateBy = 0L
    private val held = SoonerHeld(Usual, lateBy = { lateBy })

    @Test
    fun `the time a touch was held back for counts as part of the hold`() {
        assertEquals(400, held.longPressTimeoutMillis)
        lateBy = 205
        assertEquals(195, held.longPressTimeoutMillis)
    }

    @Test
    fun `there is always some time left, however late it was`() {
        lateBy = 3_000
        assertEquals(1, held.longPressTimeoutMillis)
    }

    @Test
    fun `nothing changes for a double tap`() {
        lateBy = 205
        assertEquals(Usual.doubleTapTimeoutMillis, held.doubleTapTimeoutMillis)
    }

    private object Usual : ViewConfiguration {
        override val longPressTimeoutMillis = 400L
        override val doubleTapTimeoutMillis = 300L
        override val doubleTapMinTimeMillis = 40L
        override val touchSlop = 8f
    }
}
