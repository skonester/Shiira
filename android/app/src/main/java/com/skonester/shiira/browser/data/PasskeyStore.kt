package com.skonester.shiira.browser.data

import kotlinx.coroutines.flow.Flow

/**
 * Abstract passkey repository ensuring monotonic `signCount` enforcement on every assertion
 * (Part B). Testable cleanly on the JVM via [InMemoryPasskeyStore] and backed by Room in prod.
 */
interface PasskeyStore {
    suspend fun save(passkey: PasskeyEntity): Long
    suspend fun findByRpId(rpId: String, profileId: String = BrowserProfileStore.DEFAULT_PROFILE_ID): List<PasskeyEntity>
    suspend fun findByCredentialId(credentialId: String): PasskeyEntity?
    suspend fun advanceSignCount(credentialId: String, nowMs: Long = System.currentTimeMillis()): Long?
    suspend fun delete(id: Long)
}

class RoomPasskeyStore(
    private val dao: BrowserDao
) : PasskeyStore {

    fun observeAll(profileId: String = BrowserProfileStore.DEFAULT_PROFILE_ID): Flow<List<PasskeyEntity>> =
        dao.getAllPasskeys(profileId)

    override suspend fun save(passkey: PasskeyEntity): Long = dao.insertPasskey(passkey)

    override suspend fun findByRpId(rpId: String, profileId: String): List<PasskeyEntity> =
        dao.getPasskeysForRpId(rpId.trim().lowercase(), profileId)

    override suspend fun findByCredentialId(credentialId: String): PasskeyEntity? =
        dao.getPasskeyByCredentialId(credentialId)

    override suspend fun advanceSignCount(credentialId: String, nowMs: Long): Long? {
        val current = dao.getPasskeyByCredentialId(credentialId) ?: return null
        val next = current.signCount + 1L
        val updated = dao.updatePasskeySignCountMonotonic(credentialId, next, nowMs)
        return if (updated > 0) next else dao.getPasskeyByCredentialId(credentialId)?.signCount
    }

    override suspend fun delete(id: Long) {
        dao.deletePasskeyById(id)
    }
}

class InMemoryPasskeyStore : PasskeyStore {
    private val items = linkedMapOf<String, PasskeyEntity>()
    private var nextId = 1L

    override suspend fun save(passkey: PasskeyEntity): Long {
        val assigned = if (passkey.id == 0L) passkey.copy(id = nextId++) else passkey
        items[assigned.credentialId] = assigned
        return assigned.id
    }

    override suspend fun findByRpId(rpId: String, profileId: String): List<PasskeyEntity> {
        val norm = rpId.trim().lowercase()
        return items.values
            .filter { it.profileId == profileId && it.rpId.lowercase() == norm }
            .sortedByDescending { it.lastUsedAt }
    }

    override suspend fun findByCredentialId(credentialId: String): PasskeyEntity? =
        items[credentialId]

    override suspend fun advanceSignCount(credentialId: String, nowMs: Long): Long? {
        val current = items[credentialId] ?: return null
        val next = current.signCount + 1L
        items[credentialId] = current.copy(signCount = next, lastUsedAt = nowMs)
        return next
    }

    override suspend fun delete(id: Long) {
        val key = items.entries.firstOrNull { it.value.id == id }?.key ?: return
        items.remove(key)
    }
}
