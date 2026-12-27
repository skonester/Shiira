package com.skonester.shiira.browser.arc

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Holds the active profile's [ArcState] and saves it shortly after each change. Used from the
 * main thread by the view model.
 */
internal class ArcController(context: Context, private val scope: CoroutineScope) {
    private val store = ArcStore(context)
    private val _state = MutableStateFlow(ArcState())
    val state: StateFlow<ArcState> = _state.asStateFlow()

    /** The profile whose data is loaded, or null while it is being read. */
    private var loadedProfile: String? = null
    private var unsaved = false
    private var saveJob: Job? = null

    /** Numbers each write, so a slow earlier one can never replace a later one. */
    private val writeLock = Any()
    private var nextWrite = 0L
    private var lastWritten = 0L

    /** What a just-closed tab was linked to, so undoing the close can put it back. */
    private val closedLinks = object : LinkedHashMap<String, ClosedLink>() {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ClosedLink>?) = size > 40
    }

    private data class ClosedLink(val pinId: String?, val spaceId: String?)

    suspend fun open(profileId: String) {
        if (loadedProfile == profileId) return
        flush()
        loadedProfile = null
        closedLinks.clear()
        val loaded = withContext(Dispatchers.IO) { store.load(profileId) }
        _state.value = loaded
        loadedProfile = profileId
    }

    fun isLoaded(profileId: String): Boolean = loadedProfile == profileId

    fun update(transform: (ArcState) -> ArcState) {
        if (loadedProfile == null) return
        val before = _state.value
        val after = transform(before)
        if (after == before) return
        _state.value = after
        scheduleSave()
    }

    fun reconcile(profileId: String, open: List<OpenTab>, activeTabId: String?) {
        if (loadedProfile != profileId) return
        val before = _state.value
        val openIds = open.map { it.id }.toSet()
        before.pins.forEach { pin ->
            if (pin.tabId != null && pin.tabId !in openIds) closedLinks[pin.tabId] = ClosedLink(pin.id, pin.spaceId)
        }
        before.tabSpaces.forEach { (tabId, spaceId) ->
            if (tabId !in openIds) closedLinks[tabId] = ClosedLink(null, spaceId)
        }
        update { it.reconcile(open, activeTabId) }
    }

    /** Undo gives a reopened tab a new id; give it back its pin or Space. */
    fun relinkReopenedTab(closedTabId: String, newTabId: String) {
        val current = _state.value
        val link = closedLinks.remove(closedTabId)
            ?: current.pinForTab(closedTabId)?.let { ClosedLink(it.id, it.spaceId) }
            ?: current.tabSpaces[closedTabId]?.let { ClosedLink(null, it) }
            ?: return
        update { state ->
            when {
                link.pinId != null && state.pins.any { it.id == link.pinId } -> state.linkPin(link.pinId, newTabId)
                link.spaceId != null && state.spaces.any { it.id == link.spaceId } ->
                    state.copy(tabSpaces = state.tabSpaces + (newTabId to link.spaceId))
                else -> state
            }
        }
    }

    fun deleteProfile(profileId: String) {
        if (loadedProfile == profileId) {
            saveJob?.cancel()
            unsaved = false
            loadedProfile = null
            _state.value = ArcState()
        }
        scope.launch(Dispatchers.IO) { store.delete(profileId) }
    }

    private fun scheduleSave() {
        unsaved = true
        saveJob?.cancel()
        saveJob = scope.launch {
            delay(SAVE_DELAY_MS)
            val profile = loadedProfile ?: return@launch
            val snapshot = _state.value
            val number = ++nextWrite
            withContext(Dispatchers.IO) { write(profile, snapshot, number) }
            if (_state.value === snapshot) unsaved = false
        }
    }

    /** Writes any waiting change now. Called when the app leaves the screen. */
    fun flush() {
        val profile = loadedProfile ?: return
        if (!unsaved) return
        saveJob?.cancel()
        unsaved = false
        write(profile, _state.value, ++nextWrite)
    }

    private fun write(profileId: String, state: ArcState, number: Long) = synchronized(writeLock) {
        if (number < lastWritten) return@synchronized
        lastWritten = number
        runCatching { store.save(profileId, state) }
            .onFailure { Log.w("ArcController", "Could not save Spaces", it) }
        Unit
    }

    private companion object {
        const val SAVE_DELAY_MS = 300L
    }
}
