package com.skonester.shiira.browser.data

import android.content.Context
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

data class BrowserProfile(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val badgeLabel: String = "",
    val avatarColorHex: Long = 0xFF4B46C8L,
    val isDefault: Boolean = false
) {
    val initial: String
        get() = name.trim().take(1).uppercase().ifBlank { "P" }
}

class BrowserProfileStore(context: Context) {

    private val prefs = context.getSharedPreferences("shiira_profiles_store", Context.MODE_PRIVATE)

    private val _profiles = MutableStateFlow(loadProfiles())
    val profiles: StateFlow<List<BrowserProfile>> = _profiles.asStateFlow()

    private val _activeProfile = MutableStateFlow(resolveActiveProfile(_profiles.value))
    val activeProfile: StateFlow<BrowserProfile> = _activeProfile.asStateFlow()

    /**
     * Emits the previous tab ids when the active profile changes, so the ViewModel can
     * destroy that profile's GeckoSessions instead of leaking them in the registry.
     */
    private val _switchedAwayTabIds = MutableStateFlow<List<String>>(emptyList())
    val switchedAwayTabIds: StateFlow<List<String>> = _switchedAwayTabIds.asStateFlow()

    fun consumeSwitchedAwayTabIds(): List<String> {
        val ids = _switchedAwayTabIds.value
        if (ids.isNotEmpty()) _switchedAwayTabIds.value = emptyList()
        return ids
    }

    private fun defaultSeededProfiles(): List<BrowserProfile> = listOf(
        BrowserProfile(
            id = DEFAULT_PROFILE_ID,
            name = "Profile 1",
            badgeLabel = "",
            avatarColorHex = 0xFF4B46C8L,
            isDefault = true
        )
    )

    private fun loadProfiles(): List<BrowserProfile> {
        val raw = prefs.getString(KEY_PROFILES_JSON, null)
        if (raw.isNullOrBlank()) {
            val defaults = defaultSeededProfiles()
            persistProfiles(defaults)
            prefs.edit().putBoolean(KEY_PROFILES_V2_MIGRATED, true).apply()
            return defaults
        }
        val parsed = runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    add(
                        BrowserProfile(
                            id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                            name = obj.optString("name", "Profile ${i + 1}"),
                            badgeLabel = obj.optString("badgeLabel", ""),
                            avatarColorHex = obj.optLong("avatarColorHex", 0xFF4B46C8L),
                            isDefault = obj.optBoolean("isDefault", i == 0)
                        )
                    )
                }
            }.ifEmpty { defaultSeededProfiles() }
        }.getOrElse { defaultSeededProfiles() }

        if (!prefs.getBoolean(KEY_PROFILES_V2_MIGRATED, false)) {
            val activeId = prefs.getString(KEY_ACTIVE_PROFILE_ID, DEFAULT_PROFILE_ID)
            val legacyFactoryBadges = setOf("Default", "Workspace", "Focus", "Personal", "Custom")
            val migrated = parsed
                .filterNot { profile ->
                    val isUnusedFactoryPreset = (profile.id == "profile_work" || profile.id == "profile_study") &&
                        profile.id != activeId &&
                        prefs.getString("profile_tabs_${profile.id}", null).isNullOrBlank() &&
                        prefs.getString("profile_cookies_cipher_${profile.id}", null).isNullOrBlank()
                    isUnusedFactoryPreset
                }
                .map { profile ->
                    val cleanName = if (
                        profile.id == DEFAULT_PROFILE_ID &&
                        profile.name.equals("Personal", ignoreCase = true) &&
                        profile.badgeLabel.equals("Default", ignoreCase = true)
                    ) {
                        "Profile 1"
                    } else {
                        profile.name
                    }
                    val cleanBadge = if (profile.badgeLabel in legacyFactoryBadges) "" else profile.badgeLabel
                    profile.copy(name = cleanName, badgeLabel = cleanBadge)
                }
                .ifEmpty { defaultSeededProfiles() }

            persistProfiles(migrated)
            prefs.edit().putBoolean(KEY_PROFILES_V2_MIGRATED, true).apply()
            return migrated
        }

        return parsed
    }

    private fun persistProfiles(list: List<BrowserProfile>) {
        runCatching {
            val arr = JSONArray()
            list.forEach { profile ->
                arr.put(
                    JSONObject().apply {
                        put("id", profile.id)
                        put("name", profile.name)
                        put("badgeLabel", profile.badgeLabel)
                        put("avatarColorHex", profile.avatarColorHex)
                        put("isDefault", profile.isDefault)
                    }
                )
            }
            prefs.edit().putString(KEY_PROFILES_JSON, arr.toString()).apply()
        }
    }

    private fun resolveActiveProfile(list: List<BrowserProfile>): BrowserProfile {
        val savedId = prefs.getString(KEY_ACTIVE_PROFILE_ID, DEFAULT_PROFILE_ID)
        return list.firstOrNull { it.id == savedId } ?: list.first()
    }

    fun selectProfile(profileId: String): BrowserProfile {
        val target = _profiles.value.firstOrNull { it.id == profileId } ?: return _activeProfile.value
        prefs.edit().putString(KEY_ACTIVE_PROFILE_ID, target.id).apply()
        _activeProfile.value = target
        return target
    }

    fun addProfile(name: String, badgeLabel: String = "", avatarColorHex: Long): BrowserProfile {
        val cleanName = name.trim().ifBlank { "Profile ${_profiles.value.size + 1}" }.take(28)
        val cleanBadge = badgeLabel.trim().take(16)
        val created = BrowserProfile(
            name = cleanName,
            badgeLabel = cleanBadge,
            avatarColorHex = avatarColorHex,
            isDefault = false
        )
        val updated = _profiles.value + created
        _profiles.value = updated
        persistProfiles(updated)
        return created
    }

    fun renameProfile(profileId: String, name: String) {
        val cleanName = name.trim().take(28)
        if (cleanName.isBlank()) return
        val current = _profiles.value
        val existing = current.firstOrNull { it.id == profileId } ?: return
        if (existing.name == cleanName) return
        val updated = current.map { p ->
            if (p.id == profileId) p.copy(name = cleanName) else p
        }
        _profiles.value = updated
        persistProfiles(updated)
        if (_activeProfile.value.id == profileId) {
            _activeProfile.value = updated.first { it.id == profileId }
        }
    }

    fun syncAccountNameToProfile(profileId: String, accountDisplayName: String) {
        val cleanName = accountDisplayName.trim().take(28)
        if (cleanName.isBlank()) return
        renameProfile(profileId, cleanName)
    }

    fun updateProfile(profileId: String, name: String, badgeLabel: String = "", avatarColorHex: Long) {
        val cleanName = name.trim().ifBlank { "Profile" }.take(28)
        val cleanBadge = badgeLabel.trim().take(16)
        val updated = _profiles.value.map { p ->
            if (p.id == profileId) {
                p.copy(name = cleanName, badgeLabel = cleanBadge, avatarColorHex = avatarColorHex)
            } else {
                p
            }
        }
        _profiles.value = updated
        persistProfiles(updated)
        if (_activeProfile.value.id == profileId) {
            _activeProfile.value = updated.first { it.id == profileId }
        }
    }

    fun deleteProfile(profileId: String): BrowserProfile {
        val current = _profiles.value
        val target = current.firstOrNull { it.id == profileId } ?: return _activeProfile.value
        if (target.isDefault || current.size <= 1) return _activeProfile.value

        val updated = current.filterNot { it.id == profileId }
        _profiles.value = updated
        persistProfiles(updated)
        prefs.edit()
            .remove("profile_tabs_$profileId")
            .remove("profile_cookies_cipher_$profileId")
            .remove("profile_cookies_iv_$profileId")
            .apply()

        if (_activeProfile.value.id == profileId) {
            val fallback = updated.first()
            prefs.edit().putString(KEY_ACTIVE_PROFILE_ID, fallback.id).apply()
            _activeProfile.value = fallback
        }
        return _activeProfile.value
    }

    /**
     * Retains signature compatibility; Mozilla GeckoView manages active cookies natively via
     * [com.skonester.shiira.browser.browser.gecko.GeckoRuntimeProvider] and [GeckoSession] context IDs.
     */
    @Suppress("UNUSED_PARAMETER")
    fun saveCookiesForProfile(profileId: String, urls: Collection<String>) {
        // Native GeckoView cookies are persisted per profile context.
    }

    /**
     * Prepares native GeckoView contextual storage for [targetProfileId] without clearing
     * cookies/logins belonging to other profiles (isolation is enforced natively per
     * `GeckoSessionSettings.contextId`).
     */
    suspend fun swapCookieJarToProfile(
        outgoingProfileId: String?,
        targetProfileId: String,
        knownUrls: Collection<String>
    ) {
        if (!outgoingProfileId.isNullOrBlank()) {
            saveCookiesForProfile(outgoingProfileId, knownUrls)
        }
        com.skonester.shiira.browser.browser.gecko.GeckoSessionRegistry.activeProfileId =
            targetProfileId.trim().ifBlank { DEFAULT_PROFILE_ID }
        restoreCookiesForProfile(targetProfileId)
    }

    @Suppress("UNUSED_PARAMETER")
    fun restoreCookiesForProfile(profileId: String) {
        // Native GeckoView cookie restore handled per session context.
    }

    fun saveTabsForProfile(profileId: String, tabs: List<BrowserTab>) {
        runCatching {
            val normalTabs = tabs.filter { !it.isIncognito }
            val arr = JSONArray()
            normalTabs.forEach { t ->
                arr.put(
                    JSONObject().apply {
                        put("id", t.id)
                        put("url", t.url)
                        put("title", t.title)
                        put("isDesktopSite", t.isDesktopSite)
                        put("lastAccessedAt", t.lastAccessedAt)
                        put("groupName", t.groupName ?: "")
                        if (t.groupColor != null) put("groupColor", t.groupColor)
                    }
                )
            }
            prefs.edit().putString("profile_tabs_$profileId", arr.toString()).apply()
        }
    }

    fun loadTabsForProfile(profileId: String): List<BrowserTab> {
        val raw = prefs.getString("profile_tabs_$profileId", null) ?: return listOf(BrowserTab())
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val url = obj.optString("url", BrowserTab.NEW_TAB_URL)
                    val groupName = obj.optString("groupName", "").takeIf { it.isNotBlank() }
                    val groupColor = if (obj.has("groupColor")) obj.optLong("groupColor") else null
                    add(
                        BrowserTab(
                            id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                            url = url,
                            title = obj.optString("title", "New tab"),
                            isDesktopSite = obj.optBoolean("isDesktopSite", false),
                            isSecure = url.startsWith("https://", ignoreCase = true),
                            groupName = groupName,
                            groupColor = groupColor,
                            lastAccessedAt = obj.optLong("lastAccessedAt", System.currentTimeMillis())
                        )
                    )
                }
            }.ifEmpty { listOf(BrowserTab()) }
        }.getOrElse { listOf(BrowserTab()) }
    }

    companion object {
        const val DEFAULT_PROFILE_ID = "profile_personal"
        private const val PREFS_NAME = "shiira_profiles_store"
        private const val KEY_PROFILES_JSON = "profiles_json"
        private const val KEY_ACTIVE_PROFILE_ID = "active_profile_id"
        private const val KEY_PROFILES_V2_MIGRATED = "profiles_v2_migrated"

        /**
         * Synchronously removes saved tab snapshots for every browser profile so "Clear Data on
         * Exit -> Open tabs" is never resurrected from SharedPreferences on the next launch.
         */
        fun clearAllSavedTabsSync(context: Context) {
            runCatching {
                val p = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                val tabKeys = p.all.keys.filter { it.startsWith("profile_tabs_") }
                if (tabKeys.isNotEmpty()) {
                    val editor = p.edit()
                    tabKeys.forEach { editor.remove(it) }
                    editor.commit()
                }
            }
        }

        /**
         * Synchronously removes encrypted per-profile cookie snapshots for every browser profile
         * when "Clear Data on Exit -> Cookies & site data" runs.
         */
        fun clearAllSavedCookiesSync(context: Context) {
            runCatching {
                val p = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                val cookieKeys = p.all.keys.filter {
                    it.startsWith("profile_cookies_cipher_") || it.startsWith("profile_cookies_iv_")
                }
                if (cookieKeys.isNotEmpty()) {
                    val editor = p.edit()
                    cookieKeys.forEach { editor.remove(it) }
                    editor.commit()
                }
            }
        }

        val AVATAR_COLOR_OPTIONS = listOf(
            0xFF4B46C8L, // Shiira Indigo
            0xFF1A73E8L, // Chrome Blue
            0xFFE65100L, // Saffron Flame
            0xFF115C2DL, // Emerald Mint
            0xFF0C5166L, // Ocean Teal
            0xFF9C2760L, // Rose Crimson
            0xFF6B3FA0L  // Royal Amethyst
        )
    }
}
