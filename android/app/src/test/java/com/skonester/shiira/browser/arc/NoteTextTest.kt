package com.skonester.shiira.browser.arc

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.skonester.shiira.browser.arc.ui.NoteTransformation
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NoteTextTest {
    /** Text with the cursor written as |, or a selection between two of them. */
    private fun note(marked: String): TextFieldValue {
        val first = marked.indexOf('|')
        val second = marked.indexOf('|', first + 1)
        return TextFieldValue(marked.replace("|", ""), if (second < 0) TextRange(first) else TextRange(first, second - 1))
    }

    private fun show(value: TextFieldValue): String {
        val range = value.selection
        val end = value.text.substring(0, range.max) + "|" + value.text.substring(range.max)
        return if (range.collapsed) end else end.substring(0, range.min) + "|" + end.substring(range.min)
    }

    private fun type(before: String, typed: String): String {
        val old = note(before)
        val text = old.text.replaceRange(old.selection.min, old.selection.max, typed)
        return show(editNote(old, TextFieldValue(text, TextRange(old.selection.min + typed.length))))
    }

    private fun backspace(before: String): String {
        val old = note(before)
        val at = old.selection.start
        return show(editNote(old, TextFieldValue(old.text.removeRange(at - 1, at), TextRange(at - 1))))
    }

    @Test
    fun linesKnowTheirKind() {
        val kinds = noteLines("# A\n## B\n### C\n#### D\n- e\n* f\n1. g\n- [ ] h\n- [x] i\nplain\n#no").map { it.kind }
        assertEquals(
            listOf(
                LineKind.HEADING1, LineKind.HEADING2, LineKind.HEADING3, LineKind.PLAIN, LineKind.BULLET, LineKind.BULLET,
                LineKind.NUMBER, LineKind.TODO, LineKind.DONE, LineKind.PLAIN, LineKind.PLAIN
            ),
            kinds
        )
    }

    @Test
    fun enter_continuesAList() {
        assertEquals("- one\n- |", type("- one|", "\n"))
        assertEquals("* one\n* |", type("* one|", "\n"))
        assertEquals("- [ ] one\n- [ ] |", type("- [ ] one|", "\n"))
        assertEquals("- [x] one\n- [ ] |two", type("- [x] one|two", "\n"))
        assertEquals("plain\n|", type("plain|", "\n"))
        assertEquals("# Title\n|", type("# Title|", "\n"))
    }

    @Test
    fun enter_countsOnThroughANumberedList() {
        assertEquals("1. a\n2. |\n3. b\n4. c\nend\n1. other", type("1. a|\n2. b\n3. c\nend\n1. other", "\n"))
        assertEquals("9. a\n10. |", type("9. a|", "\n"))
    }

    @Test
    fun enter_onAnEmptyItemEndsTheList() {
        assertEquals("- one\n|", type("- one\n- |", "\n"))
        assertEquals("- one\n|\nafter", type("- one\n- [ ] |\nafter", "\n"))
    }

    @Test
    fun enter_beforeAHeadingMovesItDown() {
        assertEquals("a\n\n# |Title", type("a\n# |Title", "\n"))
    }

    @Test
    fun enter_afterAKeyboardCorrectionStillContinuesTheList() {
        // Some keyboards replace the last word and add the line break in one step.
        val old = note("- teh|")
        assertEquals("- the\n- |", show(editNote(old, note("- the\n|"))))
    }

    @Test
    fun backspace_removesAMarkAsAWhole() {
        assertEquals("|Title", backspace("# |Title"))
        assertEquals("a\n|task", backspace("a\n- [ ] |task"))
        assertEquals("|one", backspace("12. |one"))
        assertEquals("- on|", backspace("- one|"))
        assertEquals("a|b", backspace("a\n|b"))
    }

    @Test
    fun theCursorStaysOutOfHiddenMarks() {
        val text = "a\n- [ ] b"
        fun move(from: Int, to: Int) =
            editNote(TextFieldValue(text, TextRange(from)), TextFieldValue(text, TextRange(to))).selection.start
        assertEquals(1, move(8, 7))
        assertEquals(8, move(1, 2))
        assertEquals(8, move(0, 5))
        assertEquals(9, move(8, 9))
        // A selection may cover them.
        assertEquals(TextRange(0, 9), editNote(note(text + "|"), TextFieldValue(text, TextRange(0, 9))).selection)
    }

    @Test
    fun setLineKind_changesEverySelectedLineAndBack() {
        val list = setLineKind(note("o|ne\ntw|o\nthree"), LineKind.NUMBER)
        assertEquals("1. o|ne\n2. tw|o\nthree", show(list))
        assertEquals("o|ne\ntw|o\nthree", show(setLineKind(list, LineKind.NUMBER)))
        assertEquals("- [ ] |", show(setLineKind(note("|"), LineKind.TODO)))
        assertEquals("|x", show(setLineKind(note("- [x] |x"), LineKind.TODO)))
        assertEquals("- [x] |a\n- [ ] b|", show(setLineKind(note("- [x] |a\nb|"), LineKind.TODO)))
        assertEquals("1. a\n2. b|", show(setLineKind(note("1. a\nb|"), LineKind.NUMBER)))
    }

    @Test
    fun cycleHeading_goesThroughTheSizes() {
        val shown = generateSequence(note("Hi|")) { cycleHeading(it) }.take(5).map { show(it) }.toList()
        assertEquals(listOf("Hi|", "# Hi|", "## Hi|", "### Hi|", "Hi|"), shown)
    }

    @Test
    fun boxesAreTickedAndCleared() {
        assertEquals("- [x] a|", show(toggleDone(note("- [ ] a|"), 0)))
        assertEquals("- [ ] a|", show(toggleDone(note("- [X] a|"), 6)))
        assertEquals("- a|", show(toggleDone(note("- a|"), 0)))
        assertEquals(1 to 3, checklistProgress("- [x] a\n- [ ] b\ntext\n- [ ] c"))
    }

    @Test
    fun boldAndItalic_canBeCombinedAndTakenAway() {
        assertEquals("a **|word|** b", show(toggleBold(note("a |word| b"))))
        assertEquals("a |word| b", show(toggleBold(note("a **|word|** b"))))
        assertEquals("a |word| b", show(toggleBold(note("a |**word**| b"))))
        assertEquals("***|word|***", show(toggleItalic(note("**|word|**"))))
        assertEquals("**|word|**", show(toggleItalic(note("***|word|***"))))
        assertEquals("*|word|*", show(toggleBold(note("***|word|***"))))
        // The word at the cursor, and an empty pair to type in.
        assertEquals("a **wo|rd** b", show(toggleBold(note("a wo|rd b"))))
        assertEquals("**|**", show(toggleBold(note("|"))))
        assertEquals("|", show(toggleBold(note("**|**"))))
        // Never over a line break, or into a list mark.
        assertEquals("- **|one|**\n- two", show(toggleBold(note("|- one\n- two|"))))
    }

    @Test
    fun linksUnderTheCursor() {
        val text = "See [Shiira](https://example.com/a_(b)) or https://example.org/x. End"
        assertEquals("https://example.com/a_(b)", linkInNoteAt(text, 6))
        assertEquals("https://example.org/x", linkInNoteAt(text, text.indexOf("org")))
        assertNull(linkInNoteAt(text, 1))
        assertNull(linkInNoteAt("[x](javascript:alert(1))", 2))
    }

    @Test
    fun plainText_hasNoMarks() {
        assertEquals(
            "Title\nbold and italic\ndone\nShiira",
            plainNoteText("# Title\n- **bold** and *italic*\n- [x] done\n[Shiira](https://example.com)")
        )
        assertEquals("2 * 3 * 4", plainNoteText("2 * 3 * 4"))
    }

    @Test
    fun theShownText_hidesLineMarks() {
        val shown = NoteTransformation(Color.Gray, Color.Cyan).filter(AnnotatedString("# Title\n- one\n- [ ] two\n3. three"))
        val box = NoteTransformation.CHECKBOX_ROOM
        assertEquals("Title\n\u2022\u2002one\n${box}two\n3. three", shown.text.text)
        assertEquals(0, shown.offsetMapping.originalToTransformed(2))
        assertEquals(2, shown.offsetMapping.transformedToOriginal(0))
    }

    @Test
    fun positions_alwaysMapInsideTheTextAndInOrder() {
        val pieces = listOf("# ", "## ", "- ", "- [ ] ", "- [x] ", "12. ", "\n", "\n\n", "word", " ", "**b**", "[l](https://a.b)", "é💼", "*")
        val random = Random(7)
        repeat(400) {
            val text = (0 until random.nextInt(0, 14)).joinToString("") { pieces.random(random) }
            val shown = NoteTransformation(Color.Gray, Color.Cyan).filter(AnnotatedString(text))
            var last = 0
            for (offset in 0..text.length) {
                val mapped = shown.offsetMapping.originalToTransformed(offset)
                assertTrue("$text at $offset", mapped in last..shown.text.length)
                last = mapped
            }
            assertEquals(shown.text.length, last)
            last = 0
            for (offset in 0..shown.text.length) {
                val mapped = shown.offsetMapping.transformedToOriginal(offset)
                assertTrue("$text shown at $offset", mapped in last..text.length)
                assertTrue(shown.offsetMapping.originalToTransformed(mapped) >= offset)
                last = mapped
            }
        }
    }

    @Test
    fun editing_neverFailsOnAnyText() {
        val pieces = listOf("# ", "- ", "- [ ] ", "1. ", "\n", "word", " ", "**", "*")
        val random = Random(11)
        var value = TextFieldValue("")
        repeat(3_000) {
            value = when (random.nextInt(9)) {
                0 -> setLineKind(value, LineKind.entries.random(random))
                1 -> toggleBold(value)
                2 -> toggleItalic(value)
                3 -> cycleHeading(value)
                4 -> editNote(value, value.copy(selection = TextRange(random.nextInt(value.text.length + 1), random.nextInt(value.text.length + 1))))
                5 -> value.selection.min.let { at ->
                    if (at == 0) value else editNote(value.copy(selection = TextRange(at)), TextFieldValue(value.text.removeRange(at - 1, at), TextRange(at - 1)))
                }
                6 -> toggleDone(value, random.nextInt(value.text.length + 1))
                else -> {
                    val piece = pieces.random(random)
                    val text = value.text.replaceRange(value.selection.min, value.selection.max, piece)
                    editNote(value, TextFieldValue(text, TextRange(value.selection.min + piece.length)))
                }
            }
            if (value.text.length > 400) value = TextFieldValue("")
            assertTrue(value.selection.max <= value.text.length)
        }
    }
}
