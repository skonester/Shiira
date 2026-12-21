package com.skonester.shiira.browser.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skonester.shiira.browser.feedback.ShiiraFeedback
import com.skonester.shiira.browser.ui.theme.LocalIsDarkBrowserTheme
import com.skonester.shiira.browser.ui.theme.LocalIsSimpleTheme

enum class ChangelogCategory {
    ADDED,
    CHANGED,
    FIXED,
    SECURITY,
    REMOVED,
    HIGHLIGHTS,
    GENERAL
}

sealed interface ChangelogBlock {
    data class Heading(val title: String, val category: ChangelogCategory) : ChangelogBlock
    data class Bullet(val text: String, val indentLevel: Int = 0) : ChangelogBlock
    data class Paragraph(val text: String) : ChangelogBlock
    data class Callout(val text: String) : ChangelogBlock
    data class CompareLink(val label: String, val url: String) : ChangelogBlock
}

internal fun classifyChangelogHeading(rawHeading: String): ChangelogCategory {
    val norm = rawHeading.trim().lowercase()
    return when {
        norm.contains("add") || norm.contains("new") || norm.contains("feature") -> ChangelogCategory.ADDED
        norm.contains("fix") || norm.contains("bug") || norm.contains("patch") || norm.contains("hotfix") -> ChangelogCategory.FIXED
        norm.contains("secur") || norm.contains("privac") -> ChangelogCategory.SECURITY
        norm.contains("remov") || norm.contains("deprecat") || norm.contains("drop") -> ChangelogCategory.REMOVED
        norm.contains("chang") || norm.contains("improv") || norm.contains("updat") || norm.contains("enhanc") || norm.contains("polish") -> ChangelogCategory.CHANGED
        norm.contains("highlight") || norm.contains("summary") || norm.contains("what") -> ChangelogCategory.HIGHLIGHTS
        else -> ChangelogCategory.GENERAL
    }
}

/**
 * Parses GitHub Release / Keep-a-Changelog Markdown into structured semantic catalog blocks:
 * - Categorized section headings (`#`, `##`, `###`)
 * - Top-level & nested bullets (`-`, `*`, `•`, `1.`) with wrapped continuation line joining
 * - Clean prose paragraphs and extracted compare-changelog footer links
 */
fun parseChangelogBlocks(raw: String): List<ChangelogBlock> {
    if (raw.isBlank()) return emptyList()

    val blocks = mutableListOf<ChangelogBlock>()
    val paragraphBuffer = mutableListOf<String>()

    fun flushParagraph() {
        if (paragraphBuffer.isNotEmpty()) {
            blocks.add(ChangelogBlock.Paragraph(paragraphBuffer.joinToString(" ")))
            paragraphBuffer.clear()
        }
    }

    val rawLines = raw.replace("\r\n", "\n").lines()
    for (line in rawLines) {
        val trimmedEnd = line.trimEnd()
        val trimmed = trimmedEnd.trim()

        if (trimmed.isEmpty()) {
            flushParagraph()
            continue
        }

        // Ignore markdown horizontal rules
        if (trimmed.matches(Regex("^[-*_]{3,}$"))) {
            flushParagraph()
            continue
        }

        // Ignore top-level top title like "## [1.0.401] - 2026-12-18" when it mirrors the card badge
        val headingMatch = Regex("^(#{1,6})\\s+(.+)$").matchEntire(trimmed)
        if (headingMatch != null) {
            flushParagraph()
            val headingText = headingMatch.groupValues[2]
                .replace(Regex("""\[([^\]\n]+)\]\([^)]+\)"""), "$1")
                .trim()
            if (headingText.isNotBlank()) {
                blocks.add(
                    ChangelogBlock.Heading(
                        title = headingText,
                        category = classifyChangelogHeading(headingText)
                    )
                )
            }
            continue
        }

        // Extract "Full Changelog: https://..." or "**Full Changelog**: https://..."
        val compareMatch = Regex(
            """^(?:\*\*)?(?:Full Changelog|Compare)(?:\*\*)?:\s*(https?://\S+)$""",
            RegexOption.IGNORE_CASE
        ).matchEntire(trimmed)
        if (compareMatch != null) {
            flushParagraph()
            blocks.add(
                ChangelogBlock.CompareLink(
                    label = "Full Changelog",
                    url = compareMatch.groupValues[1].trim()
                )
            )
            continue
        }

        // Match bullet or numbered list item with optional leading indentation
        val leadingSpaces = trimmedEnd.indexOfFirst { !it.isWhitespace() }.coerceAtLeast(0)
        val bulletMatch = Regex("^(?:[-*+•]|\\d+[.)])\\s+(.+)$").matchEntire(trimmed)
        if (bulletMatch != null) {
            flushParagraph()
            val indentLevel = if (leadingSpaces >= 2) 1 else 0
            blocks.add(
                ChangelogBlock.Bullet(
                    text = bulletMatch.groupValues[1].trim(),
                    indentLevel = indentLevel
                )
            )
            continue
        }

        // Ignore HTML comments and raw Markdown table separator lines
        if (trimmed.startsWith("<!--") && trimmed.endsWith("-->")) {
            continue
        }
        if (trimmed.matches(Regex("^\\|?\\s*:?-+:?\\s*(\\|\\s*:?-+:?\\s*)+\\|?$"))) {
            flushParagraph()
            continue
        }

        // Styled blockquote callout banner (e.g. "> **Pre-release `v1.0.221`** — ...")
        if (trimmed.startsWith(">")) {
            flushParagraph()
            val calloutText = trimmed.removePrefix(">").trim()
            if (calloutText.isNotEmpty()) {
                val last = blocks.lastOrNull()
                if (last is ChangelogBlock.Callout) {
                    blocks[blocks.lastIndex] = last.copy(text = "${last.text} $calloutText")
                } else {
                    blocks.add(ChangelogBlock.Callout(calloutText))
                }
            }
            continue
        }

        // Wrapped continuation line belonging to the preceding bullet
        val lastBlock = blocks.lastOrNull()
        if (leadingSpaces >= 2 && lastBlock is ChangelogBlock.Bullet) {
            blocks[blocks.lastIndex] = lastBlock.copy(text = "${lastBlock.text} $trimmed")
        } else {
            paragraphBuffer.add(trimmed)
        }
    }

    flushParagraph()
    return blocks
}

private val inlineTokenRegex = Regex(
    """\*\*([^*\n]+)\*\*|__([^_\n]+)__|`([^`\n]+)`|\[([^\]\n]+)\]\((https?://[^)\s]+)\)"""
)

/**
 * Formats inline Markdown tokens (`**bold**`, `__bold__`, `` `code` ``, `[label](url)`)
 * into a clean Material 3 [AnnotatedString] with zero raw syntax clutter.
 */
fun formatInlineChangelogMarkdown(
    raw: String,
    codeBgColor: Color,
    codeTextColor: Color,
    accentColor: Color
): AnnotatedString {
    val cleanInput = raw.trim()
    return buildAnnotatedString {
        var cursor = 0
        for (match in inlineTokenRegex.findAll(cleanInput)) {
            if (match.range.first > cursor) {
                append(cleanInput.substring(cursor, match.range.first))
            }
            val boldStar = match.groupValues[1]
            val boldUnder = match.groupValues[2]
            val codeSpan = match.groupValues[3]
            val linkLabel = match.groupValues[4]

            when {
                boldStar.isNotEmpty() || boldUnder.isNotEmpty() -> {
                    val content = boldStar.ifEmpty { boldUnder }
                    pushStyle(SpanStyle(fontWeight = FontWeight.SemiBold))
                    append(content)
                    pop()
                }
                codeSpan.isNotEmpty() -> {
                    pushStyle(
                        SpanStyle(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = codeTextColor,
                            background = codeBgColor
                        )
                    )
                    append(" $codeSpan ")
                    pop()
                }
                linkLabel.isNotEmpty() -> {
                    pushStyle(
                        SpanStyle(
                            color = accentColor,
                            fontWeight = FontWeight.Medium,
                            textDecoration = TextDecoration.Underline
                        )
                    )
                    append(linkLabel)
                    pop()
                }
            }
            cursor = match.range.last + 1
        }
        if (cursor < cleanInput.length) {
            append(cleanInput.substring(cursor))
        }
    }
}

private data class CategoryBadgeVisual(
    val container: Color,
    val content: Color,
    val icon: ImageVector
)

@Composable
private fun categoryBadgeVisual(category: ChangelogCategory): CategoryBadgeVisual {
    val isSimple = LocalIsSimpleTheme.current
    val isDark = LocalIsDarkBrowserTheme.current

    if (isSimple) {
        val icon = when (category) {
            ChangelogCategory.ADDED -> Icons.Outlined.AutoAwesome
            ChangelogCategory.CHANGED -> Icons.Outlined.Tune
            ChangelogCategory.FIXED -> Icons.Outlined.Build
            ChangelogCategory.SECURITY -> Icons.Outlined.Shield
            ChangelogCategory.REMOVED -> Icons.Outlined.RemoveCircleOutline
            ChangelogCategory.HIGHLIGHTS -> Icons.Outlined.NewReleases
            ChangelogCategory.GENERAL -> Icons.Outlined.NewReleases
        }
        return when (category) {
            ChangelogCategory.REMOVED -> CategoryBadgeVisual(
                container = MaterialTheme.colorScheme.errorContainer,
                content = MaterialTheme.colorScheme.onErrorContainer,
                icon = icon
            )
            ChangelogCategory.ADDED, ChangelogCategory.HIGHLIGHTS -> CategoryBadgeVisual(
                container = MaterialTheme.colorScheme.primaryContainer,
                content = MaterialTheme.colorScheme.onPrimaryContainer,
                icon = icon
            )
            else -> CategoryBadgeVisual(
                container = MaterialTheme.colorScheme.secondaryContainer,
                content = MaterialTheme.colorScheme.onSecondaryContainer,
                icon = icon
            )
        }
    }

    val (pastel, icon) = when (category) {
        ChangelogCategory.ADDED -> ShiiraPastelPalette.Mint to Icons.Outlined.AutoAwesome
        ChangelogCategory.CHANGED -> ShiiraPastelPalette.Blue to Icons.Outlined.Tune
        ChangelogCategory.FIXED -> ShiiraPastelPalette.Peach to Icons.Outlined.Build
        ChangelogCategory.SECURITY -> ShiiraPastelPalette.Purple to Icons.Outlined.Shield
        ChangelogCategory.REMOVED -> ShiiraPastelPalette.Rose to Icons.Outlined.RemoveCircleOutline
        ChangelogCategory.HIGHLIGHTS -> ShiiraPastelPalette.Cyan to Icons.Outlined.NewReleases
        ChangelogCategory.GENERAL -> ShiiraPastelPalette.Blue to Icons.Outlined.NewReleases
    }
    return CategoryBadgeVisual(
        container = if (isDark) pastel.container.copy(alpha = 0.24f) else pastel.container,
        content = if (isDark) pastel.container else pastel.onContainer,
        icon = icon
    )
}

@Composable
fun FormattedChangelogCatalog(
    markdown: String,
    modifier: Modifier = Modifier,
    onOpenCompareUrl: ((String) -> Unit)? = null
) {
    val blocks = remember(markdown) { parseChangelogBlocks(markdown) }
    val codeBg = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.85f)
    val codeFg = MaterialTheme.colorScheme.primary
    val accentColor = MaterialTheme.colorScheme.primary
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onVariant = MaterialTheme.colorScheme.onSurfaceVariant

    if (blocks.isEmpty()) {
        Text(
            text = "Stability refinements, security updates, and browsing performance improvements.",
            style = MaterialTheme.typography.bodySmall,
            color = onVariant,
            lineHeight = 19.sp,
            modifier = modifier
        )
        return
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        blocks.forEachIndexed { idx, block ->
            when (block) {
                is ChangelogBlock.Heading -> {
                    if (idx > 0) {
                        Spacer(modifier = Modifier.height(2.dp))
                    }
                    val visual = categoryBadgeVisual(block.category)
                    Surface(
                        shape = CircleShape,
                        color = visual.container
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = visual.icon,
                                contentDescription = null,
                                tint = visual.content,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = block.title,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = visual.content
                            )
                        }
                    }
                }

                is ChangelogBlock.Bullet -> {
                    val isSubBullet = block.indentLevel > 0
                    val dotSize = if (isSubBullet) 5.dp else 6.dp
                    val startIndent = if (isSubBullet) 16.dp else 2.dp
                    val dotColor = if (isSubBullet) {
                        onVariant.copy(alpha = 0.55f)
                    } else {
                        accentColor
                    }
                    val styled = remember(block.text, codeBg, codeFg, accentColor) {
                        formatInlineChangelogMarkdown(
                            raw = block.text,
                            codeBgColor = codeBg,
                            codeTextColor = codeFg,
                            accentColor = accentColor
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = startIndent),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .padding(top = 7.dp)
                                .size(dotSize)
                                .clip(CircleShape)
                                .background(dotColor)
                        )
                        Text(
                            text = styled,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isSubBullet) onVariant else onSurface.copy(alpha = 0.92f),
                            lineHeight = 19.sp,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                is ChangelogBlock.Callout -> {
                    val styled = remember(block.text, codeBg, codeFg, accentColor) {
                        formatInlineChangelogMarkdown(
                            raw = block.text,
                            codeBgColor = codeBg,
                            codeTextColor = codeFg,
                            accentColor = accentColor
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f),
                        border = BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .size(15.dp)
                            )
                            Text(
                                text = styled,
                                style = MaterialTheme.typography.bodySmall,
                                color = onSurface.copy(alpha = 0.90f),
                                lineHeight = 18.sp,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                is ChangelogBlock.Paragraph -> {
                    val styled = remember(block.text, codeBg, codeFg, accentColor) {
                        formatInlineChangelogMarkdown(
                            raw = block.text,
                            codeBgColor = codeBg,
                            codeTextColor = codeFg,
                            accentColor = accentColor
                        )
                    }
                    Text(
                        text = styled,
                        style = MaterialTheme.typography.bodySmall,
                        color = onVariant,
                        lineHeight = 19.sp
                    )
                }

                is ChangelogBlock.CompareLink -> {
                    if (onOpenCompareUrl != null) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                            ),
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable {
                                    ShiiraFeedback.click()
                                    onOpenCompareUrl(block.url)
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(
                                    text = block.label,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
