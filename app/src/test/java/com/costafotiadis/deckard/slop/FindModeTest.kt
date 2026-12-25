package com.costafotiadis.deckard.slop

import com.costafotiadis.deckard.R
import com.costafotiadis.textresource.TextResource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

/** The key is what sits in the preferences file, so renaming a constant must not reset anyone's choice. */
class FindModeTest {

    @Test
    fun `every mode comes back from its own key`() {
        FindMode.entries.forEach { mode -> assertSame(mode, FindMode.fromKey(mode.key)) }
        assertEquals(listOf("rules", "rules_and_claude", "finder_only"), FindMode.entries.map { it.key })
    }

    @Test
    fun `an unknown or missing key falls back to the default`() {
        listOf(null, "", "magic").forEach { assertSame(FindMode.Default, FindMode.fromKey(it)) }
    }

    @Test
    fun `is called after whoever is asked`() {
        val other = Finder.Other("OpenAI", "gpt")

        assertEquals(TextResource.simple(R.string.settings_find_rules_and_finder, "Claude"), FindMode.RulesAndFinder.label(Finder.Claude))
        assertEquals(TextResource.simple(R.string.settings_find_rules_and_finder, "OpenAI"), FindMode.RulesAndFinder.label(other))
        assertEquals(TextResource.simple(R.string.settings_find_rules_detail, "OpenAI"), FindMode.Rules.detail(other))
        assertEquals(TextResource.simple(R.string.settings_find_finder, "OpenAI"), FindMode.FinderOnly.label(other))
        assertEquals(TextResource.simple(R.string.settings_find_finder_detail_other, "OpenAI"), FindMode.FinderOnly.detail(other))
    }
}
