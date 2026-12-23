package com.costafotiadis.deckard.slop

import com.costafotiadis.deckard.R
import com.costafotiadis.textresource.TextResource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

/** The key is what sits in the preferences file, so renaming a constant must not reset anyone's choice. */
class CheckLimitTest {

    @Test
    fun `every limit comes back from its own key`() {
        CheckLimit.entries.forEach { limit -> assertSame(limit, CheckLimit.fromKey(limit.key)) }
        assertEquals(listOf("1000", "5000", "10000", "none"), CheckLimit.entries.map { it.key })
    }

    @Test
    fun `an unknown or missing key falls back to the default`() {
        listOf(null, "", "magic").forEach { assertSame(CheckLimit.Default, CheckLimit.fromKey(it)) }
    }

    @Test
    fun `the default is five thousand words, two and a half dollars at most`() {
        assertEquals(5_000, CheckLimit.Default.words)
        assertEquals(TextResource.simple(R.string.settings_limit_words_detail, 2.5), CheckLimit.Default.detail)
    }
}
