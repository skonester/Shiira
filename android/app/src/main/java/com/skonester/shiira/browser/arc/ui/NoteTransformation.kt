package com.skonester.shiira.browser.arc.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.sp
import com.skonester.shiira.browser.arc.LineKind
import com.skonester.shiira.browser.arc.NOTE_ADDRESS
import com.skonester.shiira.browser.arc.NOTE_BOLD
import com.skonester.shiira.browser.arc.NOTE_ITALIC
import com.skonester.shiira.browser.arc.NOTE_LINK
import com.skonester.shiira.browser.arc.NoteLine
import com.skonester.shiira.browser.arc.noteLines

/** Where a checkbox is drawn: the room left for it in the shown text, and its line in the note. */
internal data class NoteCheckbox(val shownAt: Int, val line: NoteLine)

/**
 * Shows a note's Markdown the way it is meant to look. Marks at the start of a line are replaced
 * by a bullet or by room for a checkbox; marks inside a line stay, but faint.
 */
internal class NoteTransformation(private val faint: Color, private val link: Color) : VisualTransformation {
    private var lastText: String? = null
    private var lastResult: TransformedText? = null

    var checkboxes: List<NoteCheckbox> = emptyList()
        private set

    override fun filter(text: AnnotatedString): TransformedText {
        lastResult?.let { if (lastText == text.text) return it }
        return format(text.text).also {
            lastText = text.text
            lastResult = it
        }
    }

    private fun shownMark(text: String, line: NoteLine): String = when (line.kind) {
        LineKind.PLAIN, LineKind.HEADING1, LineKind.HEADING2, LineKind.HEADING3 -> ""
        LineKind.BULLET -> "\u2022\u2002"
        LineKind.NUMBER -> text.substring(line.start, line.contentStart)
        LineKind.TODO, LineKind.DONE -> CHECKBOX_ROOM
    }

    private fun format(text: String): TransformedText {
        val lines = noteLines(text)
        val shownStarts = IntArray(lines.size)
        val markLengths = IntArray(lines.size)
        val boxes = ArrayList<NoteCheckbox>()
        val builder = AnnotatedString.Builder()
        lines.forEachIndexed { index, line ->
            if (index > 0) builder.append('\n')
            val start = builder.length
            val mark = shownMark(text, line)
            shownStarts[index] = start
            markLengths[index] = mark.length
            builder.append(mark)
            if (line.kind == LineKind.BULLET || line.kind == LineKind.NUMBER) {
                builder.addStyle(SpanStyle(color = link, fontWeight = FontWeight.SemiBold), start, builder.length)
            }
            if (line.kind.isTask) boxes += NoteCheckbox(start, line)
            val contentAt = builder.length
            val content = text.substring(line.contentStart, line.end)
            builder.append(content)
            styleLine(builder, line.kind, content, contentAt)
        }
        checkboxes = boxes
        return TransformedText(builder.toAnnotatedString(), Offsets(lines, shownStarts, markLengths))
    }

    private fun styleLine(builder: AnnotatedString.Builder, kind: LineKind, content: String, at: Int) {
        if (content.isEmpty()) return
        when (kind) {
            LineKind.HEADING1 -> SpanStyle(fontSize = 26.sp, fontWeight = FontWeight.Bold)
            LineKind.HEADING2 -> SpanStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold)
            LineKind.HEADING3 -> SpanStyle(fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
            LineKind.DONE -> SpanStyle(color = faint, textDecoration = TextDecoration.LineThrough)
            else -> null
        }?.let { builder.addStyle(it, at, at + content.length) }

        val marks = SpanStyle(color = faint, fontWeight = FontWeight.Normal)
        fun style(range: IntRange, markLength: Int, style: SpanStyle) {
            builder.addStyle(style, at + range.first, at + range.last + 1)
            builder.addStyle(marks, at + range.first, at + range.first + markLength)
            builder.addStyle(marks, at + range.last + 1 - markLength, at + range.last + 1)
        }
        if ('*' in content) {
            val italic = SpanStyle(fontStyle = FontStyle.Italic)
            NOTE_BOLD.findAll(content).forEach { bold ->
                style(bold.range, 2, SpanStyle(fontWeight = FontWeight.Bold))
                val inner = bold.range.first + 2
                NOTE_ITALIC.findAll(bold.groupValues[1]).forEach { style(it.range.first + inner..it.range.last + inner, 1, italic) }
            }
            NOTE_ITALIC.findAll(content).forEach { style(it.range, 1, italic) }
        }
        if ("://" in content) {
            val named = NOTE_LINK.findAll(content).toList()
            for (match in named) {
                val name = requireNotNull(match.groups[1]).range
                builder.addStyle(marks, at + match.range.first, at + match.range.last + 1)
                builder.addStyle(SpanStyle(color = link), at + name.first, at + name.last + 1)
            }
            NOTE_ADDRESS.findAll(content).forEach { match ->
                if (named.none { match.range.first in it.range }) {
                    builder.addStyle(SpanStyle(color = link), at + match.range.first, at + match.range.last + 1)
                }
            }
        }
    }

    private class Offsets(
        private val lines: List<NoteLine>,
        private val shownStarts: IntArray,
        private val markLengths: IntArray
    ) : OffsetMapping {
        override fun originalToTransformed(offset: Int): Int {
            val index = lines.binarySearchBy(offset) { it.start }.let { if (it >= 0) it else -it - 2 }.coerceAtLeast(0)
            val line = lines[index]
            val inMark = line.contentStart - line.start
            val at = offset - line.start
            return shownStarts[index] + if (at >= inMark) markLengths[index] + at - inMark else minOf(at, markLengths[index])
        }

        override fun transformedToOriginal(offset: Int): Int {
            val index = shownStarts.binarySearch(offset).let { if (it >= 0) it else -it - 2 }.coerceAtLeast(0)
            val line = lines[index]
            val at = offset - shownStarts[index]
            // A number can be edited; a bullet or checkbox cannot.
            if (at < markLengths[index]) return if (line.kind == LineKind.NUMBER) line.start + at else line.contentStart
            return line.contentStart + at - markLengths[index]
        }
    }

    companion object {
        /** Two wide spaces: about as wide as the checkbox drawn over them. */
        const val CHECKBOX_ROOM = "\u2003\u2003"
    }
}
