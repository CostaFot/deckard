package com.costafotiadis.deckard.slop

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

/** The key is what sits in the preferences file, so renaming a constant must not reset anyone's choice. */
class FindModeTest {

    @Test
    fun `every mode comes back from its own key`() {
        FindMode.entries.forEach { mode -> assertSame(mode, FindMode.fromKey(mode.key)) }
        assertEquals(listOf("rules", "rules_and_claude"), FindMode.entries.map { it.key })
    }

    @Test
    fun `an unknown or missing key falls back to the default`() {
        listOf(null, "", "magic").forEach { assertSame(FindMode.Default, FindMode.fromKey(it)) }
    }
}
