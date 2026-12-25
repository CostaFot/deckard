package com.costafotiadis.deckard.mascot

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class DutyStoreTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun `nobody has called him at first`() {
        assertFalse(store().isOnDuty)
    }

    @Test
    fun `he is still on duty after a restart, until he is stopped`() {
        store().isOnDuty = true
        store().isOnDuty = true
        assertTrue(store().isOnDuty)

        store().isOnDuty = false
        assertFalse(store().isOnDuty)
    }

    @Test
    fun `a phone that will not note it down is no reason to crash`() {
        val store = DutyStore(File(temporaryFolder.root, "not/there"))

        store.isOnDuty = true

        assertFalse(store.isOnDuty)
    }

    private fun store() = DutyStore(temporaryFolder.root)
}
