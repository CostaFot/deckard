package com.costafotiadis.deckard.slop

import org.junit.Assert.assertEquals
import org.junit.Test

class WordCountTest {

    @Test
    fun `counts whitespace-separated words`() {
        assertEquals(2, wordCount("hello world"))
    }

    @Test
    fun `collapses runs of whitespace, including newlines and tabs`() {
        assertEquals(3, wordCount("  one\n\ntwo\tthree  "))
    }

    @Test
    fun `blank text is zero words`() {
        assertEquals(0, wordCount(""))
        assertEquals(0, wordCount("   \n  "))
    }

    @Test
    fun `the first words are the text itself up to where the last of them ends`() {
        assertEquals("  one\n\ntwo", firstWords("  one\n\ntwo\tthree  ", 2))
    }

    @Test
    fun `a text shorter than that comes back untouched`() {
        assertEquals("one two ", firstWords("one two ", 3))
        assertEquals("", firstWords("", 3))
    }

    @Test
    fun `the detection threshold is fifty words`() {
        assertEquals(50, MIN_WORDS_TO_DETECT)
    }
}
