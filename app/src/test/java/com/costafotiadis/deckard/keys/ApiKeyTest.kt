package com.costafotiadis.deckard.keys

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class ApiKeyTest {

    @Test
    fun `drops what comes along with a paste`() {
        assertEquals("sk-ant-api03_abc", ApiKey.from("  sk-ant-\napi03_abc\u200B\u00A0\t\r\n")?.value)
    }

    @Test
    fun `there is no key in nothing but blanks`() {
        assertNull(ApiKey.from(""))
        assertNull(ApiKey.from(" \n\u200B"))
    }

    @Test
    fun `never says what it is, whatever holds it`() {
        val key = ApiKey.from("sk-ant-secret")!!

        assertFalse("$key ${listOf(key)} ${mapOf(AiProvider.Claude to key)}".contains("secret"))
    }
}
