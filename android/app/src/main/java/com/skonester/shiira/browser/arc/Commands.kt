package com.skonester.shiira.browser.arc

/**
 * Something the command bar can do. Matching follows the desktop's command-bar.js, except that
 * words match from the start of a word, because on a phone the list shares its room with search
 * suggestions.
 */
data class ArcCommand(
    val id: String,
    val label: String,
    val keywords: String,
    val icon: CommandIcon,
    val run: () -> Unit
)

/** The kind of icon a command shows; the UI maps it to a drawing. */
enum class CommandIcon { SIDEBAR, SPACE, PIN, STAR, LINK, PAGE, FOLDER, ARCHIVE, UNDO, PRIVATE, LIBRARY, TABS, DEVICE, SETTINGS, NOTE, BOOST, CAPTURE, SPLIT }

/** Whether every typed word starts a word of [fields]. */
fun matchesWords(query: String, vararg fields: String): Boolean {
    val typed = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (typed.isEmpty()) return false
    val words = fields.joinToString(" ").lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }
    return typed.all { part -> words.any { it.startsWith(part) } }
}

fun matchCommands(commands: List<ArcCommand>, query: String, limit: Int): List<ArcCommand> {
    if (query.trim().length < 2) return emptyList()
    return commands.filter { matchesWords(query, it.label, it.keywords) }
        // A match in the name counts for more than one in the keywords.
        .sortedByDescending { matchesWords(query, it.label) }
        .take(limit)
}
