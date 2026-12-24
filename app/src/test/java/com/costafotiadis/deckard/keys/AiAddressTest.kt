package com.costafotiadis.deckard.keys

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AiAddressTest {

    @Test
    fun `makes up for what was left out or copied along`() {
        assertEquals("https://api.openai.com/v1", read("api.openai.com"))
        assertEquals("https://api.openai.com/v1", read(" https://api.openai.com/v1/chat/completions\n"))
        assertEquals("https://openrouter.ai/api/v1", read("https://openrouter.ai/api/v1/models/"))
        assertEquals("https://generativelanguage.googleapis.com/v1beta/openai", read("https://generativelanguage.googleapis.com/v1beta/openai/"))
        assertEquals("https://example.com/v1", read("https://me:secret@example.com/v1?key=secret#top"))
    }

    @Test
    fun `takes a computer at home for one without encryption, unless told otherwise`() {
        assertEquals("http://192.168.1.20:11434/v1", read("192.168.1.20:11434"))
        assertEquals("http://localhost:1234/v1", read("localhost:1234/v1"))
        assertEquals("http://my-computer.local:11434/v1", read("my-computer.local:11434"))
        assertEquals("http://[fd12::1]:11434/v1", read("[fd12::1]:11434"))
        assertEquals("https://my-computer.local/v1", read("https://my-computer.local"))
        assertFalse(AiAddress.from("192.168.1.20")!!.isEncrypted)
        assertTrue(AiAddress.from("api.openai.com")!!.isEncrypted)
    }

    @Test
    fun `is no address without a computer in it`() {
        listOf("", "  ", "http://", "http://:11434/v1", "ftp://example.com").forEach { assertNull(it, read(it)) }
    }

    @Test
    fun `every address in the list is one, but for the gap where one's own computer goes`() {
        KnownAi.entries.forEach { known ->
            val address = if (known.host == null) known.address.replace("://", "://192.168.1.20") else known.address

            assertEquals(address, read(address))
            assertEquals(known.host == null, known.keysPage == null)
        }
    }

    @Test
    fun `goes by the name of the service, or by that of the computer`() {
        assertEquals("OpenAI", AiAddress.from("api.openai.com")!!.label)
        assertEquals("192.168.1.20", AiAddress.from("192.168.1.20:11434")!!.label)
        assertNull(AiAddress.from("192.168.1.20:11434")!!.keysPage)
    }

    @Test
    fun `a key is for one service, whichever page of it`() {
        val service = AiAddress.from("https://example.com/v1")!!

        assertTrue(service.isSameServiceAs(AiAddress.from("https://example.com/v2")!!))
        listOf("http://example.com/v1", "https://example.com:8443/v1", "https://api.example.com/v1").forEach {
            assertFalse(it, service.isSameServiceAs(AiAddress.from(it)!!))
        }
    }

    private fun read(text: String): String? = AiAddress.from(text)?.toString()
}
