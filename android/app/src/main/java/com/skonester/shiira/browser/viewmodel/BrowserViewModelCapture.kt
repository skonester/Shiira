package com.skonester.shiira.browser.viewmodel

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import androidx.lifecycle.viewModelScope
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.arc.PageCapture
import com.skonester.shiira.browser.arc.fileNameOf
import com.skonester.shiira.browser.arc.isWebUrl
import com.skonester.shiira.browser.browser.gecko.GeckoSessionRegistry
import com.skonester.shiira.browser.data.BrowserOverlay
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// --- Page capture ---

/** Takes a picture of the page on screen and opens it for cropping. Not offered for private tabs. */
fun BrowserViewModel.capturePage() {
    val tab = activeTab.value
    if (tab.isIncognito) {
        showSnackbar(getString(R.string.arc_capture_private))
        return
    }
    if (tab.isNewTab || !isWebUrl(tab.url)) {
        showSnackbar(getString(R.string.arc_capture_no_page))
        return
    }
    closeOverlay()
    GeckoSessionRegistry.capturePage(tab.id) { image ->
        when {
            image == null -> showSnackbar(getString(R.string.arc_capture_failed))
            activeTab.value.id == tab.id -> _capture.value = PageCapture(image, tab.title, tab.url)
        }
    }
}

fun BrowserViewModel.closeCapture() {
    _capture.value = null
}

fun BrowserViewModel.copyCapture(capture: PageCapture) {
    viewModelScope.launch {
        val context = getApplication<Application>()
        val copied = pictureFile(context, "copied", capture) ?: return@launch showSnackbar(getString(R.string.arc_capture_failed))
        runCatching {
            context.getSystemService(ClipboardManager::class.java)
                .setPrimaryClip(ClipData.newUri(context.contentResolver, capture.title, copied))
        }.onFailure { return@launch showSnackbar(getString(R.string.arc_capture_failed)) }
        closeCapture()
        // Newer versions of Android say so themselves.
        if (Build.VERSION.SDK_INT < 33) showSnackbar(getString(R.string.arc_capture_copied))
    }
}

/** Offers the picture to other apps. The capture stays open in case the user changes their mind. */
fun BrowserViewModel.shareCapture(context: Context, capture: PageCapture) {
    viewModelScope.launch {
        val shared = pictureFile(context.applicationContext, "shared", capture)
            ?: return@launch showSnackbar(getString(R.string.arc_capture_failed))
        val send = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, shared)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = ClipData.newRawUri(null, shared)
        runCatching { context.startActivity(Intent.createChooser(send, null)) }
    }
}

fun BrowserViewModel.saveCapture(capture: PageCapture, target: Uri) {
    saveNoteFile(target) { capture.png() }
    closeCapture()
}

/** Puts the picture on an easel, or on a new one, and opens it. */
fun BrowserViewModel.addCaptureToEasel(capture: PageCapture, easelId: String?) {
    viewModelScope.launch {
        if (notes.addCapture(easelId, capture)) {
            closeCapture()
            _overlay.value = BrowserOverlay.Notes
        } else {
            showSnackbar(getString(R.string.arc_easel_picture_failed))
        }
    }
}

internal val PageCapture.fileName: String get() = fileNameOf(title).ifBlank { "Page" }

private fun PageCapture.png(): ByteArray =
    ByteArrayOutputStream().also { check(cropped().compress(Bitmap.CompressFormat.PNG, 100, it)) }.toByteArray()

/** Writes the picture where another app may read it. Each [folder] only keeps its latest one. */
private suspend fun pictureFile(context: Context, folder: String, capture: PageCapture): Uri? = withContext(Dispatchers.IO) {
    runCatching {
        val directory = File(File(context.cacheDir, "page_captures"), folder).apply { deleteRecursively(); mkdirs() }
        val file = File(directory, "${capture.fileName}.png")
        file.writeBytes(capture.png())
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }.getOrNull()
}
