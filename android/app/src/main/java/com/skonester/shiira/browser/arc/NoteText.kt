package com.skonester.shiira.browser.arc

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue

/*
 * How a note is written and edited. A note is Markdown text with the desktop's kinds of line:
 * headings, lists and checklists. The editor hides the marks at the start of a line, so these
 * functions keep the cursor out of them and add or remove them as a whole.
 */

const val MAX_NOTE_TEXT = 200_000

enum class LineKind(val prefix: String) {
    PLAIN(""),
    HEADING1("# "),
    HEADING2("## "),
    HEADING3("### "),
    BULLET("- "),
    NUMBER("1. "),
    TODO("- [ ] "),
    DONE("- [x] ");

    val isHeading: Boolean get() = this == HEADING1 || this == HEADING2 || this == HEADING3
    val isTask: Boolean get() = this == TODO || this == DONE
}

/** One line of a note. [end] is where its line break is, and the text starts at [contentStart]. */
data class NoteLine(val start: Int, val end: Int, val kind: LineKind, val contentStart: Int)

private val PREFIX = Regex("^(?:(#{1,3}) |- \\[([ xX])] |[-*] |(\\d{1,4})\\. )")

private fun readLine(text: String, start: Int, end: Int): NoteLine {
    val match = PREFIX.find(text.substring(start, minOf(end, start + 8)))
        ?: return NoteLine(start, end, LineKind.PLAIN, start)
    val (heading, box, number) = match.destructured
    val kind = when {
        heading.isNotEmpty() -> listOf(LineKind.HEADING1, LineKind.HEADING2, LineKind.HEADING3)[heading.length - 1]
        box.isNotEmpty() -> if (box == " ") LineKind.TODO else LineKind.DONE
        number.isNotEmpty() -> LineKind.NUMBER
        else -> LineKind.BULLET
    }
    return NoteLine(start, end, kind, start + match.value.length)
}

fun noteLines(text: String): List<NoteLine> {
    val lines = ArrayList<NoteLine>()
    var start = 0
    while (true) {
        val end = text.indexOf('\n', start).let { if (it < 0) text.length else it }
        lines += readLine(text, start, end)
        if (end == text.length) return lines
        start = end + 1
    }
}

fun noteLineAt(text: String, offset: Int): NoteLine {
    val start = if (offset == 0) 0 else text.lastIndexOf('\n', offset - 1) + 1
    val end = text.indexOf('\n', offset).let { if (it < 0) text.length else it }
    return readLine(text, start, end)
}

private fun lineNumber(text: String, line: NoteLine) = text.substring(line.start, line.contentStart - 2).toInt()

/** Applies what the user typed, continuing lists and removing marks as a whole. */
fun editNote(old: TextFieldValue, new: TextFieldValue): TextFieldValue {
    if (new.text.length > MAX_NOTE_TEXT && new.text.length > old.text.length) return old
    if (new.text == old.text) {
        return new.copy(selection = keepOutOfMarks(new.text, old.selection, new.selection))
    }
    val caret = new.selection.start
    if (new.selection.collapsed && caret > 0) {
        val pressedEnter = new.text[caret - 1] == '\n' &&
            new.text.length - caret == old.text.length - old.selection.max &&
            new.text.endsWith(old.text.substring(old.selection.max)) &&
            caret > old.selection.min &&
            new.text.substring(old.selection.min.coerceAtMost(caret), caret).count { it == '\n' } == 1
        if (pressedEnter) return afterEnter(new, caret - 1)
    }
    val from = old.selection.start
    val pressedBackspace = old.selection.collapsed && from > 0 && new.text.length == old.text.length - 1 &&
        new.selection == TextRange(from - 1) && old.text.removeRange(from - 1, from) == new.text
    if (pressedBackspace) {
        val line = noteLineAt(old.text, from)
        if (line.kind != LineKind.PLAIN && line.contentStart == from) {
            return TextFieldValue(old.text.removeRange(line.start, line.contentStart), TextRange(line.start))
        }
    }
    return new.copy(selection = keepOutOfMarks(new.text, new.selection, new.selection))
}

private fun afterEnter(value: TextFieldValue, lineBreak: Int): TextFieldValue {
    val text = value.text
    val line = noteLineAt(text, lineBreak)
    if (line.kind == LineKind.PLAIN || lineBreak < line.contentStart) return value
    val next = noteLineAt(text, lineBreak + 1)
    if (text.substring(line.contentStart, lineBreak).isBlank()) {
        if (text.substring(next.start, next.end).isBlank()) {
            // Enter on an empty list item ends the list.
            return TextFieldValue(text.removeRange(line.start, lineBreak + 1), TextRange(line.start))
        }
        if (line.kind.isHeading) {
            // Enter in front of a heading moves the heading down.
            val mark = text.substring(line.start, line.contentStart)
            return TextFieldValue(
                text.substring(0, line.start) + "\n" + mark + text.substring(next.start),
                TextRange(line.start + 1 + mark.length)
            )
        }
    }
    val mark = when (line.kind) {
        LineKind.BULLET -> text.substring(line.start, line.contentStart)
        LineKind.TODO, LineKind.DONE -> LineKind.TODO.prefix
        LineKind.NUMBER -> "${(lineNumber(text, line) + 1).coerceAtMost(9_999)}. "
        else -> return value
    }
    val continued = text.substring(0, lineBreak + 1) + mark + text.substring(lineBreak + 1)
    val caret = lineBreak + 1 + mark.length
    val result = if (line.kind == LineKind.NUMBER) renumber(continued, lineBreak + 1) else continued
    return TextFieldValue(result, TextRange(caret))
}

/** Counts on from the numbered line at [from] through the rest of its list. */
private fun renumber(text: String, from: Int): String {
    val first = noteLineAt(text, from)
    if (first.kind != LineKind.NUMBER) return text
    var number = lineNumber(text, first)
    val result = StringBuilder(text.substring(0, first.end))
    var at = first.end
    while (at < text.length) {
        val line = noteLineAt(text, at + 1)
        if (line.kind != LineKind.NUMBER) break
        number = (number + 1).coerceAtMost(9_999)
        result.append('\n').append(number).append(". ").append(text, line.contentStart, line.end)
        at = line.end
    }
    return result.append(text, at, text.length).toString()
}

/** A cursor inside hidden marks would type into them, so it moves to the nearest visible place. */
private fun keepOutOfMarks(text: String, before: TextRange, now: TextRange): TextRange {
    if (!now.collapsed) return now
    val line = noteLineAt(text, now.start)
    if (line.kind == LineKind.PLAIN || line.kind == LineKind.NUMBER || now.start >= line.contentStart) return now
    val isMovingBack = before.collapsed && before.start == line.contentStart && line.start > 0
    return TextRange(if (isMovingBack) line.start - 1 else line.contentStart)
}

/** Makes the selected lines [kind], or plain text again if they all are already. */
fun setLineKind(value: TextFieldValue, kind: LineKind): TextFieldValue {
    val text = value.text
    val selected = noteLines(text).filter { it.start <= value.selection.max && it.end >= value.selection.min }
    val isAlready = selected.all { it.kind == kind || (kind == LineKind.TODO && it.kind.isTask) }
    val target = if (isAlready) LineKind.PLAIN else kind
    var number = 0
    if (target == LineKind.NUMBER && selected.first().start > 0) {
        val above = noteLineAt(text, selected.first().start - 1)
        if (above.kind == LineKind.NUMBER) number = lineNumber(text, above)
    }
    val result = StringBuilder(text.substring(0, selected.first().start))
    var start = value.selection.min
    var end = value.selection.max
    selected.forEachIndexed { index, line ->
        val mark = when {
            target == LineKind.NUMBER -> "${++number}. "
            // A ticked box stays ticked when the selection also holds other lines.
            target == LineKind.TODO && line.kind == LineKind.DONE -> LineKind.DONE.prefix
            else -> target.prefix
        }
        if (index > 0) result.append('\n')
        val newStart = result.length
        result.append(mark).append(text, line.contentStart, line.end)
        fun moved(offset: Int) = newStart + mark.length + (offset - line.contentStart).coerceAtLeast(0)
        if (value.selection.min in line.start..line.end) start = moved(value.selection.min)
        if (value.selection.max in line.start..line.end) end = moved(value.selection.max)
    }
    result.append(text, selected.last().end, text.length)
    return TextFieldValue(result.toString(), TextRange(start, end))
}

/** Plain text, then a large, medium and small heading, then plain text again. */
fun cycleHeading(value: TextFieldValue): TextFieldValue = setLineKind(
    value,
    when (noteLineAt(value.text, value.selection.min).kind) {
        LineKind.HEADING1 -> LineKind.HEADING2
        LineKind.HEADING2 -> LineKind.HEADING3
        LineKind.HEADING3 -> LineKind.HEADING3
        else -> LineKind.HEADING1
    }
)

/** Ticks or clears the checkbox of the line at [offset]. */
fun toggleDone(value: TextFieldValue, offset: Int): TextFieldValue {
    val line = noteLineAt(value.text, offset)
    if (!line.kind.isTask) return value
    val mark = if (line.kind == LineKind.DONE) LineKind.TODO.prefix else LineKind.DONE.prefix
    return TextFieldValue(value.text.replaceRange(line.start, line.contentStart, mark), value.selection)
}

/** Makes the selection, or the word at the cursor, bold; or takes the bold marks away again. */
fun toggleBold(value: TextFieldValue): TextFieldValue = toggleStars(value, 2)

fun toggleItalic(value: TextFieldValue): TextFieldValue = toggleStars(value, 1)

/** One star is italic, two are bold, and three are both. */
private fun toggleStars(value: TextFieldValue, size: Int): TextFieldValue {
    val text = value.text
    val line = noteLineAt(text, value.selection.min)
    // Marks do not reach over a line break, and do nothing next to a space.
    var start = value.selection.min.coerceIn(line.contentStart, line.end)
    var end = value.selection.max.coerceIn(start, line.end)
    if (start == end) {
        while (start > line.contentStart && text[start - 1].isLetterOrDigit()) start--
        while (end < line.end && text[end].isLetterOrDigit()) end++
    } else {
        while (start < end && text[start].let { it.isWhitespace() || it == '*' }) start++
        while (end > start && text[end - 1].let { it.isWhitespace() || it == '*' }) end--
    }
    var before = 0
    while (start - before > line.contentStart && text[start - before - 1] == '*') before++
    var after = 0
    while (end + after < line.end && text[end + after] == '*') after++
    val stars = minOf(before, after)
    val isOn = if (size == 2) stars >= 2 else stars == 1 || stars >= 3
    val moved = if (isOn) -size else size
    val result = if (isOn) {
        text.removeRange(end, end + size).removeRange(start - size, start)
    } else {
        val mark = "*".repeat(size)
        text.substring(0, start) + mark + text.substring(start, end) + mark + text.substring(end)
    }
    val selection = if (value.selection.collapsed) TextRange(value.selection.start.coerceIn(start, end) + moved)
    else TextRange(start + moved, end + moved)
    return TextFieldValue(result, selection)
}

/** Puts [inserted] where the cursor is, in place of any selected text. */
fun insertInNote(value: TextFieldValue, inserted: String): TextFieldValue = TextFieldValue(
    value.text.replaceRange(value.selection.min, value.selection.max, inserted),
    TextRange(value.selection.min + inserted.length)
)

internal val NOTE_BOLD = Regex("\\*\\*(?=\\S)([^\\n]+?)(?<=\\S)\\*\\*(?!\\*)")
internal val NOTE_ITALIC = Regex("(?<![*\\w])\\*(?![*\\s])([^*\\n]+?)(?<![*\\s])\\*(?![*\\w])")
internal val NOTE_LINK = Regex("\\[([^\\[\\]\\n]+)]\\((https?://[^\\s()]+(?:\\([^\\s()]*\\)[^\\s()]*)*)\\)")
internal val NOTE_ADDRESS = Regex("https?://[^\\s<>\"\\])]+", RegexOption.IGNORE_CASE)

/** The web address under the cursor, if there is one. */
fun linkInNoteAt(text: String, offset: Int): String? {
    val line = noteLineAt(text, offset.coerceIn(0, text.length))
    val content = text.substring(line.start, line.end)
    val at = offset - line.start
    NOTE_LINK.findAll(content).firstOrNull { at >= it.range.first && at <= it.range.last + 1 }?.let { return it.groupValues[2] }
    return NOTE_ADDRESS.findAll(content).firstOrNull { at >= it.range.first && at <= it.range.last + 1 }
        ?.value?.trimEnd('.', ',', ';', ':', '!', '?', '\'')?.takeIf { isWebUrl(it) }
}

/** The note without its marks, for the list and for search. */
fun plainNoteText(text: String): String = noteLines(text).joinToString("\n") { line ->
    text.substring(line.contentStart, line.end)
        .replace(NOTE_LINK, "$1")
        .replace(NOTE_BOLD, "$1")
        .replace(NOTE_ITALIC, "$1")
}.trim()

/** How many boxes are ticked, and how many there are. */
fun checklistProgress(text: String): Pair<Int, Int> {
    val tasks = noteLines(text).filter { it.kind.isTask }
    return tasks.count { it.kind == LineKind.DONE } to tasks.size
}
