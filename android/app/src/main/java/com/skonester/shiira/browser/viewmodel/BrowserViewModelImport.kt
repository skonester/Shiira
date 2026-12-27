package com.skonester.shiira.browser.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.viewModelScope
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.arc.MAX_IMPORT_BYTES
import com.skonester.shiira.browser.arc.SidebarMenu
import com.skonester.shiira.browser.arc.flat
import com.skonester.shiira.browser.arc.importBookmarks
import com.skonester.shiira.browser.arc.newArcId
import com.skonester.shiira.browser.arc.parseBookmarks
import com.skonester.shiira.browser.data.BrowserOverlay
import java.io.ByteArrayOutputStream
import java.io.InputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// --- Importing a bookmarks file, from another browser or from a Space on the desktop ---

enum class ImportTarget { NEW_SPACE, THIS_SPACE, BOOKMARKS }

/** Reads at most [limit] bytes. Null when there are more. */
private fun InputStream.readUpTo(limit: Int): ByteArray? {
    val result = ByteArrayOutputStream()
    val buffer = ByteArray(64 * 1024)
    while (true) {
        val count = read(buffer)
        if (count < 0) return result.toByteArray()
        if (result.size() + count > limit) return null
        result.write(buffer, 0, count)
    }
}

fun BrowserViewModel.readBookmarksFile(source: Uri) {
    viewModelScope.launch {
        val read = withContext(Dispatchers.IO) {
            runCatching {
                val stream = getApplication<Application>().contentResolver.openInputStream(source)
                requireNotNull(stream).use { it.readUpTo(MAX_IMPORT_BYTES) }
            }
        }
        val bytes = read.getOrNull()
        val problem = when {
            read.isFailure -> R.string.arc_import_unreadable
            bytes == null -> R.string.arc_import_too_big
            else -> {
                val file = withContext(Dispatchers.Default) { parseBookmarks(String(bytes, Charsets.UTF_8)) }
                when {
                    !file.isBookmarkFile -> R.string.arc_import_not_bookmarks
                    file.bookmarks == 0 -> R.string.arc_import_none
                    else -> {
                        _bookmarkFile.value = file
                        showArcMenu(SidebarMenu.ImportBookmarks)
                        null
                    }
                }
            }
        }
        if (problem != null) showSnackbar(getString(problem))
    }
}

fun BrowserViewModel.dropBookmarksFile() {
    _bookmarkFile.value = null
}

fun BrowserViewModel.importBookmarks(target: ImportTarget, name: String) {
    val file = _bookmarkFile.value ?: return
    dropBookmarksFile()
    fun done(count: Int) = showSnackbar(
        getApplication<Application>().resources.getQuantityString(R.plurals.arc_import_done, count, count)
    )
    if (target == ImportTarget.BOOKMARKS) {
        viewModelScope.launch {
            val accountId = accountState.value.userId
            val profileId = activeProfile.value.id
            val added = repository.importBookmarks(file.flat(name.trim().ifEmpty { getString(R.string.arc_import_default_name) }))
            if (added.isEmpty()) {
                showSnackbar(getString(R.string.arc_import_known))
            } else {
                syncEngine.clearPendingBookmarkDeletions(added.map { it.url }, accountId, profileId)
                done(added.size)
                scheduleAutoSync(debounceMs = 4_000L, minIntervalMs = 20_000L)
            }
            openOverlay(BrowserOverlay.Bookmarks)
        }
        return
    }
    val spaceId = if (target == ImportTarget.NEW_SPACE) newArcId("s-") else null
    val imported = arc.state.value.importBookmarks(file, name, spaceId)
    if (imported == null) {
        showSnackbar(getString(R.string.arc_import_full))
        return
    }
    arc.update { imported }
    if (spaceId != null) focusSpace(spaceId)
    // Shows where they went.
    openOverlay(BrowserOverlay.Sidebar)
    done(file.bookmarks)
}
