package com.skonester.shiira.browser.arc

import android.content.Context
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NotesTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val store = NoteStore(context)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private val notes = Notes(context, scope, saveDelay = 1L)

    @Before
    fun clean() {
        File(context.noBackupFilesDir, "arc").deleteRecursively()
        notes.open("one")
    }

    @After
    fun stop() = scope.cancel()

    private fun until(condition: () -> Boolean) = runBlocking { withTimeout(5_000) { while (!condition()) delay(5) } }
    private fun write(text: String) = notes.update { it.copy(body = text) }
    private fun saved(id: String, profile: String = "one") = store.load(profile, id)
    private val item = EaselItem("a", EaselType.RECT, 0f, 0f, 10f, 10f)

    @Test
    fun aNoteIsSavedAWhileAfterTyping() {
        notes.create(NoteKind.NOTE)
        val id = notes.current.value!!.id
        write("# Shopping\n- [x] Milk\n- [ ] Eggs")
        until { saved(id) != null }
        assertEquals("# Shopping\n- [x] Milk\n- [ ] Eggs", saved(id)!!.body)
        val shown = notes.list.value.single()
        assertEquals("Shopping", shown.heading)
        assertEquals(1, shown.done)
        assertEquals(2, shown.tasks)
        assertTrue(shown.matches("eggs shop"))
        assertFalse(shown.matches("eggs bread"))
    }

    @Test
    fun aNoteWithNothingInItIsNotKept() {
        notes.create(NoteKind.NOTE)
        val id = notes.current.value!!.id
        write("x")
        write("  \n")
        notes.close()
        until { saved(id) == null }
        assertTrue(notes.list.value.isEmpty())
        assertNull(notes.current.value)
    }

    @Test
    fun aDeletedNoteStaysDeleted() {
        notes.create(NoteKind.NOTE)
        val id = notes.current.value!!.id
        write("Something")
        notes.flush()
        assertNotNull(saved(id))
        write("Something else")
        notes.delete(id)
        until { saved(id) == null }
        runBlocking { delay(50) }
        assertNull(saved(id))
        assertNull(notes.current.value)
    }

    @Test
    fun profilesHaveTheirOwnNotes() {
        notes.create(NoteKind.NOTE)
        val id = notes.current.value!!.id
        write("Mine")
        notes.open("two")
        // Switching saves what was being written, in the profile it belongs to.
        assertEquals("Mine", saved(id)!!.body)
        assertNull(saved(id, "two"))
        assertTrue(notes.list.value.isEmpty())
        notes.open("one")
        runBlocking { notes.load() }
        assertEquals(listOf(id), notes.list.value.map { it.id })
    }

    @Test
    fun aDeletedProfileLeavesNothingBehind() {
        notes.create(NoteKind.NOTE)
        val id = notes.current.value!!.id
        write("Mine")
        notes.forget("one")
        NoteStore.deleteProfile(context, "one")
        notes.open("two")
        runBlocking { delay(50) }
        assertNull(saved(id))
        assertFalse(NoteStore.folder(context, "one").exists())
    }

    @Test
    fun easelStepsCanBeUndoneAndRedone() {
        notes.create(NoteKind.EASEL)
        notes.changeItems(listOf(item))
        notes.changeItems(listOf(item, item.copy(id = "b")))
        notes.undo()
        assertEquals(listOf("a"), notes.current.value!!.easel.items.map { it.id })
        notes.undo()
        notes.undo()
        assertTrue(notes.current.value!!.easel.items.isEmpty())
        notes.redo()
        notes.redo()
        assertEquals(listOf("a", "b"), notes.current.value!!.easel.items.map { it.id })
        notes.undo()
        notes.changeItems(listOf(item, item.copy(id = "c")))
        assertTrue(notes.history.value.redo.isEmpty())
    }

    @Test
    fun scrollingAnEaselDoesNotMakeItTheNewest() {
        store.save("one", NoteDocument("easel", NoteKind.EASEL, updatedAt = 5L, easel = Easel(listOf(item))))
        runBlocking { notes.edit("easel") }
        notes.update { it.copy(easel = it.easel.copy(view = EaselView(50f, 50f, 2f))) }
        notes.close()
        assertEquals(5L, saved("easel")!!.updatedAt)
        assertEquals(EaselView(50f, 50f, 2f), saved("easel")!!.easel.view)
    }

    @Test
    fun aCaptureGoesToANewEaselWithItsPage() {
        val picture = Bitmap.createBitmap(400, 200, Bitmap.Config.ARGB_8888)
        val capture = PageCapture(picture, "A page", "https://a.example/?utm_source=x&id=1")
        capture.frame = CropFrame(0f, 0f, 0.5f, 1f)
        assertTrue(runBlocking { notes.addCapture(null, capture) })
        val arrival = notes.arrival.value!!
        assertEquals(notes.current.value!!.id, arrival.noteId)
        assertEquals(200, arrival.width)
        assertEquals("https://a.example/?id=1", arrival.sourceUrl)
        assertTrue(notes.picture(arrival.name)!!.exists())
        notes.placed(arrival)
        assertNull(notes.arrival.value)
        assertFalse(runBlocking { notes.addCapture("missing", capture) })
        assertNull(notes.arrival.value)
    }

    @Test
    fun picturesNobodyUsesAreRemovedWhenAnEaselIsOpened() {
        val used = item.copy(id = "i", type = EaselType.IMAGE, image = "used.webp")
        store.save("one", NoteDocument("easel", NoteKind.EASEL, easel = Easel(listOf(used))))
        store.savePicture("one", "easel", "used.webp", byteArrayOf(1))
        store.savePicture("one", "easel", "old.webp", byteArrayOf(1))
        runBlocking { notes.edit("easel") }
        assertTrue(store.picture("one", "easel", "used.webp")!!.exists())
        assertFalse(store.picture("one", "easel", "old.webp")!!.exists())
    }

    @Test
    fun namesCannotLeadOutOfTheFolder() {
        assertNull(store.picture("one", "easel", "../easel.json"))
        assertNull(store.picture("one", "../two", "a.webp"))
        assertNull(store.load("one", "../../default"))
    }

    @Test
    fun aDamagedNoteIsLeftOutAndNotDeleted() {
        store.save("one", NoteDocument("good", NoteKind.NOTE, body = "Fine"))
        val damaged = File(NoteStore.folder(context, "one"), "bad.json").apply { writeText("{ not json") }
        assertEquals(listOf("good"), store.list("one").map { it.id })
        assertTrue(damaged.exists())
    }

    @Test
    fun markdownAndFileNames() {
        val note = NoteDocument("n", NoteKind.NOTE, title = "Trip: Rome / Paris?", body = "Pack\n")
        assertEquals("# Trip: Rome / Paris?\n\nPack\n", note.markdown())
        assertEquals("Trip Rome Paris", fileNameOf(note.title))
        assertEquals("", fileNameOf("???"))
        assertEquals("Weekend plan", NoteDocument("n", NoteKind.NOTE, body = "# Weekend plan\n- [ ] Rest").summary().heading)
    }
}
