package com.costafotiadis.deckard.accessibility

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WindowReaderTest {

    @Test
    fun `a heading is one in both browsers`() {
        assertEquals("heading", roleOf(named = "heading", readOut = "heading", isHeading = true))
        assertEquals("heading", roleOf(named = "", readOut = "heading level 2", isHeading = false))
        assertEquals("heading", roleOf(named = "", readOut = "επικεφαλίδα επιπέδου 2", isHeading = false))
        assertEquals("heading", roleOf(named = null, readOut = null, isHeading = true))
    }

    @Test
    fun `goes by the name a browser has for a node, and does without one`() {
        assertEquals("paragraph", roleOf(named = "paragraph", readOut = "1 of 6", isHeading = false))
        assertNull(roleOf(named = "", readOut = "navigation", isHeading = false))
        assertNull(roleOf(named = null, readOut = null, isHeading = false))
    }
}
