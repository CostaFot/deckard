package com.costafotiadis.deckard.slop

import com.costafotiadis.deckard.keys.AiAddress
import com.costafotiadis.deckard.keys.AiProvider
import com.costafotiadis.deckard.keys.KeyState
import com.costafotiadis.deckard.keys.Manner
import com.costafotiadis.deckard.keys.SavedAi
import org.junit.Assert.assertEquals
import org.junit.Test

class FindersTest {

    @Test
    fun `it is Claude for everybody who has not set up another`() {
        listOf(true, false).forEach { wantsOther ->
            assertEquals(Finders(listOf(Finder.Claude), Finder.Claude), findersFrom(WITH_CLAUDE, other = null, wantsOther))
            assertEquals(Finders(emptyList(), Finder.Claude), findersFrom(WITHOUT_CLAUDE, other = null, wantsOther))
        }
    }

    @Test
    fun `with both it goes by what was picked`() {
        assertEquals(Finders(listOf(Finder.Claude, OTHER), OTHER), findersFrom(WITH_CLAUDE, SAVED, wantsOther = true))
        assertEquals(Finders(listOf(Finder.Claude, OTHER), Finder.Claude), findersFrom(WITH_CLAUDE, SAVED, wantsOther = false))
    }

    @Test
    fun `without a key for Claude it is the other one`() {
        listOf(true, false).forEach { assertEquals(Finders(listOf(OTHER), OTHER), findersFrom(WITHOUT_CLAUDE, SAVED, wantsOther = it)) }
    }

    private companion object {
        val WITH_CLAUDE = mapOf(AiProvider.Claude to KeyState.Saved("1234"))
        val WITHOUT_CLAUDE = mapOf(AiProvider.Claude to KeyState.Missing)
        val SAVED = SavedAi(AiAddress.from("api.openai.com")!!, "gpt", keyEnding = null, Manner.ALL.first())
        val OTHER = Finder.Other("OpenAI", "gpt")
    }
}
