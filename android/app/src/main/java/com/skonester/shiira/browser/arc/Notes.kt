package com.skonester.shiira.browser.arc

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/*
 * Notes and Easels, ported from the desktop's workspace. Each is a file of its own in the active
 * profile's folder. They stay on the device: the folder is left out of backups, like the rest of
 * the Arc data.
 */

const val MAX_NOTE_TITLE = 120

enum class NoteKind(val saved: String) { NOTE("note"), EASEL("easel") }

data class NoteDocument(
    val id: String,
    val kind: NoteKind,
    val title: String = "",
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    /** A note's Markdown. */
    val body: String = "",
    val easel: Easel = Easel()
) {
    val isBlank: Boolean get() = title.isBlank() && body.isBlank() && easel.items.isEmpty()
}

/** What the list shows, without the drawing. */
data class NoteSummary(
    val id: String,
    val kind: NoteKind,
    val title: String,
    val text: String,
    val updatedAt: Long,
    val done: Int = 0,
    val tasks: Int = 0,
    val itemCount: Int = 0
) {
    /** A note without a title goes by its first line. Empty if it has neither. */
    val heading: String get() = title.ifBlank { text.lineSequence().firstOrNull { it.isNotBlank() }?.trim()?.take(80).orEmpty() }

    fun matches(query: String): Boolean {
        val content = "$title\n$text".lowercase()
        return query.lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }.all { it in content }
    }
}

fun NoteDocument.summary(): NoteSummary {
    val text = when (kind) {
        NoteKind.NOTE -> plainNoteText(body)
        NoteKind.EASEL -> easel.items.filter { it.type.hasText && it.text.isNotBlank() }.joinToString("\n") { it.text.trim() }
    }
    val (done, tasks) = if (kind == NoteKind.NOTE) checklistProgress(body) else 0 to 0
    return NoteSummary(id, kind, title, text.take(20_000), updatedAt, done, tasks, easel.items.size)
}

/** A title as a file name, without the characters that some systems refuse. */
internal fun fileNameOf(title: String): String =
    title.replace(Regex("[^\\p{L}\\p{N} _-]"), "").replace(Regex(" +"), " ").trim().take(60).trim()

/** The note as a Markdown file, with its title as the heading. */
fun NoteDocument.markdown(): String = listOf(title.takeIf { it.isNotBlank() }?.let { "# $it" }, body.trim().ifEmpty { null })
    .filterNotNull().joinToString("\n\n") + "\n"

internal val NOTE_IMAGE_NAME = Regex("[A-Za-z0-9_-]{1,60}\\.(?:webp|png|jpg)")

internal object NoteJson {
    fun encode(document: NoteDocument): String = JSONObject().apply {
        put("version", 1)
        put("id", document.id)
        put("kind", document.kind.saved)
        put("title", document.title)
        put("createdAt", document.createdAt)
        put("updatedAt", document.updatedAt)
        if (document.kind == NoteKind.NOTE) put("body", document.body) else EaselJson.write(document.easel, this)
    }.toString()

    /** The file's name is the note's id, whatever the file says. */
    fun decode(id: String, text: String): NoteDocument {
        val root = JSONObject(text)
        val kind = NoteKind.entries.first { it.saved == root.getString("kind") }
        return NoteDocument(
            id = id,
            kind = kind,
            title = root.optString("title").take(MAX_NOTE_TITLE),
            createdAt = root.optLong("createdAt"),
            updatedAt = root.optLong("updatedAt"),
            body = root.optString("body").take(MAX_NOTE_TEXT),
            easel = if (kind == NoteKind.EASEL) EaselJson.read(root) else Easel()
        )
    }
}

internal class NoteStore(private val context: Context) {
    private fun folder(profileId: String) = folder(context, profileId)
    private fun file(profileId: String, id: String) = File(folder(profileId), "$id.json")
    private fun pictures(profileId: String, id: String) = File(folder(profileId), "$id.pictures")

    /** Every note that can be read. One that cannot stays where it is and is left out. */
    fun list(profileId: String): List<NoteDocument> = synchronized(LOCK) {
        folder(profileId).listFiles { file -> file.name.endsWith(".json") }.orEmpty().mapNotNull { load(profileId, it.name.removeSuffix(".json")) }
    }

    fun load(profileId: String, id: String): NoteDocument? = synchronized(LOCK) {
        val file = file(profileId, id)
        if (!NOTE_ID.matches(id) || !file.exists()) return null
        runCatching { NoteJson.decode(id, file.readText()) }
            .onFailure { Log.w(TAG, "Could not read a note", it) }
            .getOrNull()
    }

    fun save(profileId: String, document: NoteDocument) = synchronized(LOCK) {
        replaceFile(file(profileId, document.id), NoteJson.encode(document).toByteArray())
    }

    fun delete(profileId: String, id: String): Unit = synchronized(LOCK) {
        if (!NOTE_ID.matches(id)) return
        file(profileId, id).delete()
        pictures(profileId, id).deleteRecursively()
    }

    fun picture(profileId: String, id: String, name: String): File? =
        File(pictures(profileId, id), name).takeIf { NOTE_ID.matches(id) && NOTE_IMAGE_NAME.matches(name) }

    fun savePicture(profileId: String, id: String, name: String, content: ByteArray) = synchronized(LOCK) {
        replaceFile(requireNotNull(picture(profileId, id, name)), content)
    }

    /** Deletes pictures the easel no longer shows. Only safe while nothing can be undone. */
    fun removeUnusedPictures(profileId: String, document: NoteDocument): Unit = synchronized(LOCK) {
        val used = document.easel.items.mapNotNull { it.image }.toSet()
        pictures(profileId, document.id).listFiles()?.filterNot { it.name in used }?.forEach { it.delete() }
    }

    companion object {
        private const val TAG = "NoteStore"
        private val LOCK = Any()
        private val NOTE_ID = Regex("[A-Za-z0-9_-]{1,80}")

        internal fun folder(context: Context, profileId: String) =
            File(File(ArcStore.directory(context), "notes"), ArcStore.fileName(profileId).removeSuffix(".json"))

        fun deleteProfile(context: Context, profileId: String) = synchronized(LOCK) {
            folder(context, profileId).deleteRecursively()
        }
    }
}

/** The active profile's notes, and the one being edited. Used on the main thread. */
internal class Notes(
    private val context: Context,
    private val scope: CoroutineScope,
    private val saveDelay: Long = 600L
) {
    private val store = NoteStore(context)
    private var profile: String? = null
    private var isLoaded = false
    private var waitingSave: Job? = null
    private var unsaved = false

    // Saves are numbered, so one that was held up cannot replace a newer one or a deleted note.
    private val writing = Any()
    private var lastSave = 0L
    private var lastWritten = 0L
    private val deleted = HashSet<String>()

    private val _history = MutableStateFlow(EaselHistory())
    val history: StateFlow<EaselHistory> = _history.asStateFlow()

    private val _list = MutableStateFlow<List<NoteSummary>>(emptyList())
    val list: StateFlow<List<NoteSummary>> = _list.asStateFlow()

    private val _current = MutableStateFlow<NoteDocument?>(null)
    val current: StateFlow<NoteDocument?> = _current.asStateFlow()

    /** Switches to a profile's notes. They are only read once someone looks at them. */
    fun open(profileId: String) {
        if (profile == profileId) return
        close()
        profile = profileId
        isLoaded = false
        _list.value = emptyList()
    }

    /** The profile is being deleted, so nothing of it may be saved any more. */
    fun forget(profileId: String) {
        if (profile != profileId) return
        waitingSave?.cancel()
        unsaved = false
        _current.value?.let { deleted += it.id }
        _current.value = null
        _history.value = EaselHistory()
        _list.value = emptyList()
        profile = null
    }

    suspend fun load() {
        val owner = profile ?: return
        if (isLoaded) return
        val found = withContext(Dispatchers.IO) { store.list(owner).map { it.summary() } }
        if (profile != owner || isLoaded) return
        isLoaded = true
        val known = _list.value.associateBy { it.id }
        _list.value = (known.values + found.filterNot { it.id in known }).sortedByDescending { it.updatedAt }
    }

    fun create(kind: NoteKind, body: String = "") {
        if (profile == null) return
        close()
        val now = System.currentTimeMillis()
        _current.value = NoteDocument(newArcId("note"), kind, createdAt = now, updatedAt = now, body = body)
        if (body.isNotEmpty()) changed()
    }

    suspend fun edit(id: String): Boolean {
        val owner = profile ?: return false
        close()
        val document = withContext(Dispatchers.IO) {
            store.load(owner, id)?.also { if (it.kind == NoteKind.EASEL) store.removeUnusedPictures(owner, it) }
        }
        if (profile != owner) return false
        _current.value = document
        return document != null
    }

    fun update(transform: (NoteDocument) -> NoteDocument) {
        val before = _current.value ?: return
        val after = transform(before)
        if (after == before) return
        // Scrolling an easel is remembered but does not make it the newest.
        val isContent = after.copy(easel = after.easel.copy(view = before.easel.view)) != before
        _current.value = if (isContent) after.copy(updatedAt = System.currentTimeMillis()) else after
        changed()
    }

    private fun changed() {
        unsaved = true
        waitingSave?.cancel()
        waitingSave = scope.launch {
            delay(saveDelay)
            val owner = profile
            val document = _current.value
            if (owner == null || document == null) return@launch
            unsaved = false
            list(document)
            val number = ++lastSave
            withContext(Dispatchers.IO) { write(owner, document, number) }
        }
    }

    private fun write(owner: String, document: NoteDocument, number: Long): Unit = synchronized(writing) {
        if (number < lastWritten || document.id in deleted) return
        lastWritten = number
        runCatching { store.save(owner, document) }.onFailure { Log.w("Notes", "Could not save a note", it) }
        Unit
    }

    private fun list(document: NoteDocument) {
        _list.value = (_list.value.filterNot { it.id == document.id } + document.summary()).sortedByDescending { it.updatedAt }
    }

    /** Saves at once, for when the app is about to leave the screen. */
    fun flush() {
        val owner = profile ?: return
        val document = _current.value ?: return
        if (!unsaved) return
        waitingSave?.cancel()
        unsaved = false
        list(document)
        write(owner, document, ++lastSave)
    }

    /** Saves and lets go of the open note. One with nothing in it is not kept. */
    fun close() {
        val document = _current.value ?: return
        if (document.isBlank) delete(document.id) else flush()
        _current.value = null
        _history.value = EaselHistory()
    }

    // ---------- Easel ----------

    /** Changes what is on the canvas, so that it can be undone. */
    fun changeItems(items: List<EaselItem>) {
        val before = _current.value?.easel?.items ?: return
        if (items == before || items.size > MAX_EASEL_ITEMS) return
        _history.value = _history.value.remember(before)
        update { it.copy(easel = it.easel.copy(items = items)) }
    }

    fun undo() {
        val items = _current.value?.easel?.items ?: return
        val (undo, redo) = _history.value
        val back = undo.lastOrNull() ?: return
        _history.value = EaselHistory(undo.dropLast(1), redo + listOf(items))
        update { it.copy(easel = it.easel.copy(items = back)) }
    }

    fun redo() {
        val items = _current.value?.easel?.items ?: return
        val (undo, redo) = _history.value
        val forward = redo.lastOrNull() ?: return
        _history.value = EaselHistory(undo + listOf(items), redo.dropLast(1))
        update { it.copy(easel = it.easel.copy(items = forward)) }
    }

    fun delete(id: String) {
        val owner = profile ?: return
        if (_current.value?.id == id) {
            waitingSave?.cancel()
            unsaved = false
            _current.value = null
            _history.value = EaselHistory()
        }
        _list.value = _list.value.filterNot { it.id == id }
        scope.launch(Dispatchers.IO) {
            synchronized(writing) {
                deleted += id
                store.delete(owner, id)
            }
        }
    }

    /** A picture's file in the open easel. */
    fun picture(name: String): File? {
        val owner = profile ?: return null
        return store.picture(owner, _current.value?.id ?: return null, name)
    }

    /** Copies a picture into the open easel, no larger than a screen needs. Null if it is not a picture. */
    suspend fun addPicture(source: Uri): AddedPicture? = addPicture { decodePicture(context, source) }

    private suspend fun addPicture(decode: () -> Bitmap): AddedPicture? {
        val owner = profile ?: return null
        val document = _current.value ?: return null
        return withContext(Dispatchers.IO) {
            runCatching {
                val bitmap = decode()
                val content = ByteArrayOutputStream()
                @Suppress("DEPRECATION")
                val format = if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP
                check(bitmap.compress(format, 88, content))
                val name = newArcId("p").takeLast(50) + ".webp"
                store.savePicture(owner, document.id, name, content.toByteArray())
                AddedPicture(document.id, name, bitmap.width, bitmap.height)
            }.onFailure { Log.w("Notes", "Could not add a picture", it) }.getOrNull()
        }
    }

    data class AddedPicture(
        val noteId: String,
        val name: String,
        val width: Int,
        val height: Int,
        val sourceUrl: String? = null,
        val sourceTitle: String? = null
    )

    private val _arrival = MutableStateFlow<AddedPicture?>(null)

    /** A picture that waits for the open easel to give it a place. */
    val arrival: StateFlow<AddedPicture?> = _arrival.asStateFlow()

    fun placed(picture: AddedPicture) {
        _arrival.compareAndSet(picture, null)
    }

    /** Opens an easel, or a new one, and adds a picture of a page to it. */
    suspend fun addCapture(easelId: String?, capture: PageCapture): Boolean {
        if (easelId == null) create(NoteKind.EASEL) else if (!edit(easelId)) return false
        val added = addPicture { fitted(capture.cropped()) }
        if (added == null || added.noteId != _current.value?.id) {
            close()
            return false
        }
        _arrival.value = added.copy(sourceUrl = cleanUrl(capture.url), sourceTitle = capture.title.take(300))
        return true
    }
}

private const val MAX_PICTURE_SIDE = 1_600

private fun decodePicture(context: Context, source: Uri): Bitmap {
    if (Build.VERSION.SDK_INT >= 28) {
        return ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, source)) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val scale = MAX_PICTURE_SIDE.toFloat() / max(info.size.width, info.size.height)
            if (scale < 1f) {
                decoder.setTargetSize(
                    (info.size.width * scale).roundToInt().coerceAtLeast(1),
                    (info.size.height * scale).roundToInt().coerceAtLeast(1)
                )
            }
        }
    }
    @Suppress("DEPRECATION")
    return fitted(MediaStore.Images.Media.getBitmap(context.contentResolver, source))
}

/** The picture, made smaller if it is larger than an easel needs. */
private fun fitted(full: Bitmap): Bitmap {
    val scale = MAX_PICTURE_SIDE.toFloat() / max(full.width, full.height)
    if (scale >= 1f) return full
    return Bitmap.createScaledBitmap(
        full, (full.width * scale).roundToInt().coerceAtLeast(1), (full.height * scale).roundToInt().coerceAtLeast(1), true
    )
}
