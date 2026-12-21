package com.skonester.shiira.browser.updater

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.updateDataStore by preferencesDataStore(name = "shiira_updater")

/**
 * Persists all native UpdateChecker state in Jetpack DataStore:
 * - [last_check_at]: timestamp for 6-hour rate-limiting between automatic network checks
 * - [skipped_version_code] & [skipped_version_name]: permanent skip for a specific version
 * - [remind_me_later_until]: timestamp for 24-hour reminder snooze
 * - [cached_update_info]: JSON-serialized [RemoteRelease] for offline display & rate-limited starts
 * - [first_install_recorded]: prevents showing an update dialog on a fresh first install
 * - [pending_apk], [pending_version], [pending_release_json]: recovers downloaded APK across app restarts
 */
class UpdatePreferences(private val context: Context) {

    companion object {
        const val MIN_CHECK_INTERVAL_MS = 6L * 60L * 60L * 1000L // 6 hours
        const val REMIND_LATER_DURATION_MS = 24L * 60L * 60L * 1000L // 24 hours
    }

    private object Keys {
        val AUTO_CHECK = booleanPreferencesKey("auto_check")
        val SHOW_POPUP = booleanPreferencesKey("show_popup")
        val INCLUDE_BETA_UPDATES = booleanPreferencesKey("include_beta_updates")
        val FIRST_INSTALL_RECORDED = booleanPreferencesKey("first_install_recorded")
        val LAST_CHECK_AT = longPreferencesKey("last_check_at")
        val SKIPPED_VERSION_CODE = intPreferencesKey("skipped_version_code")
        val SKIPPED_VERSION_NAME = stringPreferencesKey("skipped_version_name")
        val REMIND_ME_LATER_UNTIL = longPreferencesKey("remind_me_later_until")
        val CACHED_UPDATE_INFO = stringPreferencesKey("cached_update_info")
        val PENDING_APK = stringPreferencesKey("pending_apk")
        val PENDING_VER = stringPreferencesKey("pending_version")
        val PENDING_RELEASE_JSON = stringPreferencesKey("pending_release_json")
        val LAST_SEEN_RELEASE_TAG = stringPreferencesKey("last_seen_release_tag")
    }

    data class PersistedUpdateMeta(
        val firstInstallRecorded: Boolean = false,
        val lastCheckAt: Long = 0L,
        val skippedVersionCode: Int = 0,
        val skippedVersionName: String = "",
        val remindMeLaterUntil: Long = 0L,
        val cachedRelease: RemoteRelease? = null,
        val includeBetaUpdates: Boolean = false
    ) {
        fun isVersionSkipped(release: RemoteRelease): Boolean {
            if (skippedVersionCode > 0 && release.versionCode > 0 && release.versionCode == skippedVersionCode) {
                return true
            }
            if (skippedVersionName.isNotBlank() &&
                release.versionName.removePrefix("v").equals(skippedVersionName.removePrefix("v"), ignoreCase = true)
            ) {
                return true
            }
            return false
        }

        fun isRemindLaterActive(nowMs: Long): Boolean = remindMeLaterUntil > nowMs

        fun isRateLimited(nowMs: Long): Boolean =
            lastCheckAt > 0L && (nowMs - lastCheckAt) in 0 until MIN_CHECK_INTERVAL_MS
    }

    data class PendingApkRecord(
        val path: String,
        val versionName: String,
        val release: RemoteRelease?
    )

    val autoCheck: Flow<Boolean> = context.updateDataStore.data
        .catch { emit(emptyPreferences()) }
        .map { it[Keys.AUTO_CHECK] ?: true }

    val showPopup: Flow<Boolean> = context.updateDataStore.data
        .catch { emit(emptyPreferences()) }
        .map { it[Keys.SHOW_POPUP] ?: true }

    val includeBetaUpdates: Flow<Boolean> = context.updateDataStore.data
        .catch { emit(emptyPreferences()) }
        .map { it[Keys.INCLUDE_BETA_UPDATES] ?: false }

    val lastSeenReleaseTag: Flow<String> = context.updateDataStore.data
        .catch { emit(emptyPreferences()) }
        .map { it[Keys.LAST_SEEN_RELEASE_TAG].orEmpty() }

    suspend fun setAutoCheck(enabled: Boolean) {
        context.updateDataStore.edit { it[Keys.AUTO_CHECK] = enabled }
    }

    suspend fun setShowPopup(enabled: Boolean) {
        context.updateDataStore.edit { it[Keys.SHOW_POPUP] = enabled }
    }

    suspend fun setIncludeBetaUpdates(enabled: Boolean) {
        context.updateDataStore.edit { it[Keys.INCLUDE_BETA_UPDATES] = enabled }
    }

    suspend fun markReleaseTagSeen(tag: String) {
        val clean = tag.removePrefix("v").trim()
        if (clean.isBlank()) return
        context.updateDataStore.edit { it[Keys.LAST_SEEN_RELEASE_TAG] = clean }
    }

    suspend fun readMeta(): PersistedUpdateMeta {
        val p = runCatching { context.updateDataStore.data.first() }.getOrDefault(emptyPreferences())
        return PersistedUpdateMeta(
            firstInstallRecorded = p[Keys.FIRST_INSTALL_RECORDED] ?: false,
            lastCheckAt = p[Keys.LAST_CHECK_AT] ?: 0L,
            skippedVersionCode = p[Keys.SKIPPED_VERSION_CODE] ?: 0,
            skippedVersionName = p[Keys.SKIPPED_VERSION_NAME].orEmpty(),
            remindMeLaterUntil = p[Keys.REMIND_ME_LATER_UNTIL] ?: 0L,
            cachedRelease = RemoteRelease.fromJsonString(p[Keys.CACHED_UPDATE_INFO]),
            includeBetaUpdates = p[Keys.INCLUDE_BETA_UPDATES] ?: false
        )
    }

    suspend fun recordFirstInstallIfNeeded(nowMs: Long = System.currentTimeMillis()): Boolean {
        var wasFirstInstall = false
        context.updateDataStore.edit { p ->
            val recorded = p[Keys.FIRST_INSTALL_RECORDED] ?: false
            if (!recorded) {
                wasFirstInstall = true
                p[Keys.FIRST_INSTALL_RECORDED] = true
                p[Keys.LAST_CHECK_AT] = nowMs
            }
        }
        return wasFirstInstall
    }

    suspend fun recordCheckResult(release: RemoteRelease?, nowMs: Long = System.currentTimeMillis()) {
        context.updateDataStore.edit { p ->
            p[Keys.FIRST_INSTALL_RECORDED] = true
            p[Keys.LAST_CHECK_AT] = nowMs
            if (release != null) {
                p[Keys.CACHED_UPDATE_INFO] = release.toJsonString()
            } else {
                p.remove(Keys.CACHED_UPDATE_INFO)
            }
        }
    }

    suspend fun clearCachedUpdateInfo() {
        context.updateDataStore.edit { p ->
            p.remove(Keys.CACHED_UPDATE_INFO)
        }
    }

    suspend fun skipVersion(versionCode: Int, versionName: String) {
        context.updateDataStore.edit { p ->
            if (versionCode > 0) {
                p[Keys.SKIPPED_VERSION_CODE] = versionCode
            }
            p[Keys.SKIPPED_VERSION_NAME] = versionName.removePrefix("v").trim()
            p.remove(Keys.REMIND_ME_LATER_UNTIL)
        }
    }

    suspend fun clearSkippedVersion() {
        context.updateDataStore.edit { p ->
            p.remove(Keys.SKIPPED_VERSION_CODE)
            p.remove(Keys.SKIPPED_VERSION_NAME)
        }
    }

    suspend fun remindMeLater(nowMs: Long = System.currentTimeMillis()) {
        context.updateDataStore.edit { p ->
            p[Keys.REMIND_ME_LATER_UNTIL] = nowMs + REMIND_LATER_DURATION_MS
        }
    }

    suspend fun clearRemindMeLater() {
        context.updateDataStore.edit { p ->
            p.remove(Keys.REMIND_ME_LATER_UNTIL)
        }
    }

    suspend fun rememberPendingApk(path: String, version: String, release: RemoteRelease? = null) {
        context.updateDataStore.edit {
            it[Keys.PENDING_APK] = path
            it[Keys.PENDING_VER] = version
            if (release != null) {
                it[Keys.PENDING_RELEASE_JSON] = release.toJsonString()
            }
        }
    }

    suspend fun pendingApkRecord(): PendingApkRecord? {
        val p = runCatching { context.updateDataStore.data.first() }.getOrDefault(emptyPreferences())
        val path = p[Keys.PENDING_APK] ?: return null
        val ver = p[Keys.PENDING_VER] ?: return null
        val release = RemoteRelease.fromJsonString(p[Keys.PENDING_RELEASE_JSON])
            ?: RemoteRelease.fromJsonString(p[Keys.CACHED_UPDATE_INFO])
        return PendingApkRecord(path = path, versionName = ver, release = release)
    }

    suspend fun pendingApk(): Pair<String, String>? {
        val rec = pendingApkRecord() ?: return null
        return rec.path to rec.versionName
    }

    suspend fun clearPendingApk() {
        context.updateDataStore.edit {
            it.remove(Keys.PENDING_APK)
            it.remove(Keys.PENDING_VER)
            it.remove(Keys.PENDING_RELEASE_JSON)
        }
    }
}
