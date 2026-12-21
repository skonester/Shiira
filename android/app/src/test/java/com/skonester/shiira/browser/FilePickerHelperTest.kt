package com.skonester.shiira.browser

import android.net.Uri
import com.skonester.shiira.browser.browser.gecko.FilePickerHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FilePickerHelperTest {

    @Test
    fun normalizeAcceptTypes_imageOnlyShowsCameraPhotoAndPhotosAndHidesFilesAndVideo() {
        val spec = FilePickerHelper.normalizeAcceptTypes(arrayOf("image/*"))
        assertFalse(spec.acceptsAny)
        assertEquals(listOf("image/*"), spec.mimeTypes)
        assertTrue(spec.showCameraPhoto)
        assertFalse(spec.showCameraVideo)
        assertTrue(spec.showPhotosVideos)
        assertFalse(spec.showFiles)
        assertEquals(FilePickerHelper.VisualMediaMode.IMAGE_ONLY, spec.visualMediaMode)
    }

    @Test
    fun normalizeAcceptTypes_pdfOnlyHidesCameraAndPhotosAndKeepsSpecificMime() {
        val spec = FilePickerHelper.normalizeAcceptTypes(arrayOf(".pdf"))
        assertFalse(spec.acceptsAny)
        assertEquals(listOf("application/pdf"), spec.mimeTypes)
        assertEquals(listOf(".pdf"), spec.extensions)
        assertFalse(spec.showCameraPhoto)
        assertFalse(spec.showCameraVideo)
        assertFalse(spec.showPhotosVideos)
        assertTrue(spec.showFiles)
        assertFalse(spec.documentMimeTypes.contains("*/*"))
        assertEquals(FilePickerHelper.VisualMediaMode.NONE, spec.visualMediaMode)
    }

    @Test
    fun normalizeAcceptTypes_commaSeparatedImagesNeverCollapsesToWildcard() {
        val spec = FilePickerHelper.normalizeAcceptTypes(arrayOf("image/png, .jpg"))
        assertFalse(spec.acceptsAny)
        assertEquals(listOf("image/png", "image/jpeg"), spec.mimeTypes)
        assertEquals(listOf(".jpg"), spec.extensions)
        assertTrue(spec.showCameraPhoto)
        assertTrue(spec.showPhotosVideos)
        assertFalse(spec.showFiles)
        assertFalse(spec.documentMimeTypes.contains("*/*"))
    }

    @Test
    fun normalizeAcceptTypes_emptyAndUnknownExtensionBehavior() {
        val any = FilePickerHelper.normalizeAcceptTypes(null)
        assertTrue(any.acceptsAny)
        assertTrue(any.showCameraPhoto)
        assertTrue(any.showCameraVideo)
        assertTrue(any.showPhotosVideos)
        assertTrue(any.showFiles)

        val unknownExt = FilePickerHelper.normalizeAcceptTypes(arrayOf(".xyz"))
        assertFalse(unknownExt.acceptsAny)
        assertEquals(listOf(".xyz"), unknownExt.extensions)
        assertTrue(unknownExt.showFiles)
        assertFalse(unknownExt.showCameraPhoto)
        assertFalse(unknownExt.showPhotosVideos)
    }

    @Test
    fun resolveSelection_respectsSingleAndMultipleWithDeduplication() {
        val u1 = Uri.parse("content://example/1")
        val u2 = Uri.parse("content://example/2")
        val u3 = Uri.parse("content://example/1")

        assertEquals(listOf(u1), FilePickerHelper.resolveSelection(listOf(u1, u2, u3), allowMultiple = false))
        assertEquals(listOf(u1, u2), FilePickerHelper.resolveSelection(listOf(u1, u2, u3), allowMultiple = true))
        assertTrue(FilePickerHelper.resolveSelection(emptyList(), allowMultiple = true).isEmpty())
    }

    @Test
    fun singleShotPromptGuard_preventsDuplicateLaunchAndDoubleCompletion() {
        val guard = FilePickerHelper.SingleShotPromptGuard()
        val id = 42L

        assertTrue(guard.tryMarkLaunched(id))
        assertFalse(guard.tryMarkLaunched(id))
        assertTrue(guard.isLaunched(id))

        assertTrue(guard.tryMarkCompleted(id))
        assertFalse(guard.tryMarkCompleted(id))
        assertTrue(guard.isCompleted(id))
        assertFalse(guard.tryMarkLaunched(id))

        guard.reset(id)
        assertFalse(guard.isCompleted(id))
        assertTrue(guard.tryMarkLaunched(id))
    }

    @Test
    fun matchesAcceptSpec_filtersRecentUploadsByMimeAndExtension() {
        val imageSpec = FilePickerHelper.normalizeAcceptTypes(arrayOf("image/*"))
        assertTrue(FilePickerHelper.matchesAcceptSpec("image/jpeg", "photo.jpg", imageSpec))
        assertFalse(FilePickerHelper.matchesAcceptSpec("application/pdf", "doc.pdf", imageSpec))

        val pdfSpec = FilePickerHelper.normalizeAcceptTypes(arrayOf(".pdf"))
        assertTrue(FilePickerHelper.matchesAcceptSpec("application/octet-stream", "invoice.pdf", pdfSpec))
        assertFalse(FilePickerHelper.matchesAcceptSpec("image/png", "pic.png", pdfSpec))
    }

    @Test
    fun stageUriForGeckoUpload_returnsReadableFileUriWithCleanName() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val sourceFile = java.io.File(context.cacheDir, "sample_invoice.pdf").apply {
            writeText("%PDF-1.4 sample payload")
        }
        try {
            val staged = FilePickerHelper.stageUriForGeckoUpload(context, Uri.fromFile(sourceFile))
            assertTrue(staged != null)
            val result = staged!!
            // GeckoView 133 FilePrompt.getFile() requires file:// URIs (FileProvider omits _data).
            assertEquals("file", result.uri.scheme)
            assertEquals("sample_invoice.pdf", result.displayName)
            assertEquals("application/pdf", result.mimeType)
            assertTrue(java.io.File(result.localPath).exists())
            assertTrue(result.sizeBytes > 0L)
            assertEquals(listOf(result.uri), FilePickerHelper.filterReadableUploadUris(listOf(result.uri)))

            // Reusing an already-staged file:// URI keeps the exact file without failing.
            val reused = FilePickerHelper.stageUriForGeckoUpload(context, result.uri)
            assertEquals(result.localPath, reused?.localPath)
        } finally {
            sourceFile.delete()
        }
    }

    @Test
    fun filterReadableUploadUris_rejectsMissingAndEmptyFileUris() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val emptyFile = java.io.File(context.cacheDir, "empty_upload.jpg").apply { writeBytes(ByteArray(0)) }
        val validFile = java.io.File(context.cacheDir, "valid_upload.jpg").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val missingFile = java.io.File(context.cacheDir, "does_not_exist.jpg")
        try {
            val filtered = FilePickerHelper.filterReadableUploadUris(
                listOf(Uri.fromFile(emptyFile), Uri.fromFile(missingFile), Uri.fromFile(validFile))
            )
            assertEquals(listOf(Uri.fromFile(validFile)), filtered)
        } finally {
            emptyFile.delete()
            validFile.delete()
        }
    }

    @Test
    fun filenameAndBadgeHelpers_preserveExtensionsAndInferMissingOnes() {
        assertEquals("photo.jpg", FilePickerHelper.sanitizeFileName("photo.jpg", "image/jpeg"))
        assertEquals("1000123.jpg", FilePickerHelper.sanitizeFileName("1000123", "image/jpeg"))
        assertEquals("PDF", FilePickerHelper.fileBadgeLabel("application/pdf", "report"))
        assertEquals("PNG", FilePickerHelper.fileBadgeLabel("application/octet-stream", "avatar.png"))
        assertEquals("image/png", FilePickerHelper.guessMimeType("avatar.png", "application/octet-stream"))
    }

    @Test
    fun recentUploads_persistRememberedReadableItemsAndClearCleanly() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        FilePickerHelper.clearRecentUploads(context)
        val file = java.io.File(context.cacheDir, "recent_test.pdf").apply {
            writeText("%PDF-1.4 recent")
        }
        try {
            val item = FilePickerHelper.RecentUploadItem(
                uriString = Uri.fromFile(file).toString(),
                displayName = "recent_test.pdf",
                mimeType = "application/pdf",
                sizeBytes = file.length(),
                timestamp = 1_750_000_000_000L,
                localPath = file.absolutePath
            )
            FilePickerHelper.recordRecentUpload(context, item, persist = true)
            val loaded = FilePickerHelper.getRecentUploads(FilePickerHelper.normalizeAcceptTypes(arrayOf(".pdf")), context)
            assertEquals(1, loaded.size)
            assertEquals("recent_test.pdf", loaded.first().displayName)

            FilePickerHelper.clearRecentUploads(context)
            assertTrue(FilePickerHelper.getRecentUploads(FilePickerHelper.normalizeAcceptTypes(null), context).isEmpty())
        } finally {
            file.delete()
            FilePickerHelper.clearRecentUploads(context)
        }
    }
}
