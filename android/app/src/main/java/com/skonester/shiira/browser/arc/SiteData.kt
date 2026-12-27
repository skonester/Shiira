package com.skonester.shiira.browser.arc

import android.content.Context
import android.util.Log
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** The active profile's Boosts and link routing, each in a small file of its own. */
internal class SiteData(private val context: Context, private val scope: CoroutineScope) {
    private val _boosts = MutableStateFlow<Map<String, Boost>>(emptyMap())
    val boosts: StateFlow<Map<String, Boost>> = _boosts.asStateFlow()

    private val _routing = MutableStateFlow(LinkRouting())
    val routing: StateFlow<LinkRouting> = _routing.asStateFlow()

    private var profile: String? = null

    // Saves are numbered, so one that was held up cannot replace a newer one.
    private val writing = Mutex()
    private var lastSave = 0L
    private val written = HashMap<Pair<String, String>, Long>()

    suspend fun open(profileId: String) {
        if (profile == profileId) return
        profile = null
        _boosts.value = emptyMap()
        val (boosts, routing) = withContext(Dispatchers.IO) {
            read(context, BOOSTS, profileId, emptyMap(), BoostsJson::decode) to readRouting(context, profileId)
        }
        _boosts.value = boosts
        _routing.value = routing
        profile = profileId
    }

    /** Returns false when there is no room for another site, or nothing is loaded yet. */
    fun setBoost(origin: String, boost: Boost): Boolean {
        val owner = profile ?: return false
        val next = _boosts.value.withBoost(origin, boost) ?: return false
        _boosts.value = next
        save(BOOSTS, owner) { BoostsJson.encode(next) }
        return true
    }

    fun setRouting(routing: LinkRouting) {
        val owner = profile ?: return
        _routing.value = routing
        save(ROUTING, owner) { LinkRoutingJson.encode(routing) }
    }

    private fun save(folder: String, owner: String, content: () -> String) {
        val number = ++lastSave
        scope.launch {
            writing.withLock {
                if (number < (written[folder to owner] ?: 0L)) return@withLock
                written[folder to owner] = number
                withContext(Dispatchers.IO) {
                    runCatching { replaceFile(file(context, folder, owner), content().toByteArray()) }
                        .onFailure { Log.w(TAG, "Could not save $folder", it) }
                }
            }
        }
    }

    companion object {
        private const val TAG = "SiteData"
        private const val BOOSTS = "boosts"
        private const val ROUTING = "routing"

        private fun file(context: Context, folder: String, profileId: String) =
            File(File(ArcStore.directory(context), folder), ArcStore.fileName(profileId))

        private fun <T> read(context: Context, folder: String, profileId: String, otherwise: T, decode: (String) -> T): T {
            val file = file(context, folder, profileId)
            if (!file.exists()) return otherwise
            return runCatching { decode(file.readText()) }
                .onFailure {
                    Log.w(TAG, "Could not read $folder; keeping the file aside", it)
                    runCatching { file.copyTo(File(file.parentFile, file.name + ".damaged"), overwrite = true) }
                }
                .getOrDefault(otherwise)
        }

        /** Small enough to read at once when a link arrives, before anything else is loaded. */
        fun readRouting(context: Context, profileId: String): LinkRouting =
            read(context, ROUTING, profileId, LinkRouting(), LinkRoutingJson::decode)

        fun delete(context: Context, profileId: String) {
            for (folder in listOf(BOOSTS, ROUTING)) {
                val file = file(context, folder, profileId)
                file.delete()
                File(file.parentFile, file.name + ".damaged").delete()
            }
        }
    }
}
