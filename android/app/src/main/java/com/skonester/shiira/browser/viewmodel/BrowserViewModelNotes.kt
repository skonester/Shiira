package com.skonester.shiira.browser.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.viewModelScope
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.arc.NoteDocument
import com.skonester.shiira.browser.arc.NoteKind
import com.skonester.shiira.browser.arc.fileNameOf
import com.skonester.shiira.browser.arc.isWebUrl
import com.skonester.shiira.browser.arc.markdownLink
import com.skonester.shiira.browser.arc.cleanUrl
import com.skonester.shiira.browser.arc.summary
import com.skonester.shiira.browser.data.BrowserOverlay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// --- Notes and Easels ---

fun BrowserViewModel.openNotes() {
    _overlay.value = BrowserOverlay.Notes
}

fun BrowserViewModel.loadNotes() {
    viewModelScope.launch { notes.load() }
}

fun BrowserViewModel.newNote(kind: NoteKind, body: String = "") {
    notes.create(kind, body)
    _overlay.value = BrowserOverlay.Notes
}

fun BrowserViewModel.openNote(id: String) {
    viewModelScope.launch {
        if (!notes.edit(id)) showSnackbar(getString(R.string.arc_note_cannot_open))
    }
}

fun BrowserViewModel.closeNotes() {
    notes.close()
    _overlay.value = BrowserOverlay.None
}

/** A link to the page on screen, for putting in a note. Never one from a private tab. */
fun BrowserViewModel.pageLinkForNote(): String? {
    val tab = activeTab.value
    return if (tab.isIncognito || !isWebUrl(tab.url)) null else markdownLink(tab.title, cleanUrl(tab.url))
}

/** Opens a link from a note in a new tab, over the note. */
fun BrowserViewModel.openLinkFromNote(url: String) {
    if (!isWebUrl(url)) return
    notes.flush()
    createNewTab(url = url)
}

/** Writes a note or a picture of an easel to the file the user chose. */
fun BrowserViewModel.saveNoteFile(target: Uri, content: suspend () -> ByteArray) {
    viewModelScope.launch {
        val saved = withContext(Dispatchers.IO) {
            runCatching {
                val bytes = content()
                requireNotNull(getApplication<Application>().contentResolver.openOutputStream(target, "wt")).use { it.write(bytes) }
            }.isSuccess
        }
        showSnackbar(getString(if (saved) R.string.arc_note_saved_file else R.string.arc_note_save_failed))
    }
}

internal val NoteDocument.fileName: String
    get() = fileNameOf(summary().heading).ifBlank { if (kind == NoteKind.NOTE) "Note" else "Easel" }
