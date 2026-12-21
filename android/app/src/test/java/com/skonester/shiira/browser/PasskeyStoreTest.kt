package com.skonester.shiira.browser

import com.skonester.shiira.browser.data.InMemoryPasskeyStore
import com.skonester.shiira.browser.data.PasskeyEntity
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class PasskeyStoreTest {

    @Test
    fun saveFindDeleteAndMonotonicSignCount() = runTest {
        val store = InMemoryPasskeyStore()
        val id = store.save(
            PasskeyEntity(
                credentialId = "cred-1",
                rpId = "example.com",
                rpName = "Example",
                userId = "u1",
                userName = "alice@example.com",
                userDisplayName = "Alice",
                keystoreAlias = "alias-1",
                publicKeyCoseB64 = "cose",
                signCount = 0L
            )
        )
        assertTrueId(id)

        val found = store.findByRpId("EXAMPLE.COM")
        assertEquals(1, found.size)
        assertEquals("cred-1", found.first().credentialId)

        val c1 = store.advanceSignCount("cred-1", nowMs = 100L)
        val c2 = store.advanceSignCount("cred-1", nowMs = 200L)
        val c3 = store.advanceSignCount("cred-1", nowMs = 300L)
        assertEquals(1L, c1)
        assertEquals(2L, c2)
        assertEquals(3L, c3)

        val reloaded = store.findByCredentialId("cred-1")
        assertNotNull(reloaded)
        assertEquals(3L, reloaded!!.signCount)
        assertEquals(300L, reloaded.lastUsedAt)

        store.delete(id)
        assertNull(store.findByCredentialId("cred-1"))
    }

    private fun assertTrueId(id: Long) {
        if (id <= 0L) throw AssertionError("Expected positive id, got $id")
    }
}
