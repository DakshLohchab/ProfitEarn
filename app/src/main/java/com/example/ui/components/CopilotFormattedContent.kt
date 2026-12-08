package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.ProfitEarnThemeExtras

private sealed interface CopilotBlockItem {
    data class Bullet(val label: String?, val body: String) : CopilotBlockItem
    data class KeyValue(val key: String, val value: String) : CopilotBlockItem
    data class Paragraph(val text: String) : CopilotBlockItem
}

private data class CopilotVisualSection(
    val heading: String?,
    val items: List<CopilotBlockItem>
)

/**
 * Renders ProfitEarn Copilot replies as clean visual cards with bold headings,
 * crisp bullet rows, and inline numeric highlights — completely removing raw
 * markdown dashes, hashes, pipes, code fences, and awkward slash clutter.
 */
@Composable
fun CopilotFormattedContent(
    rawText: String,
    isStreaming: Boolean,
    modifier: Modifier = Modifier
) {
    val extended = ProfitEarnThemeExtras.colors
    val onSurface = MaterialTheme.colorScheme.onSurface
    val sections = remember(rawText) { parseCopilotSections(rawText) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (sections.isEmpty()) {
            Text(
                text = if (isStreaming) "${cleanInlineText(rawText)} ▍" else cleanInlineText(rawText),
                style = MaterialTheme.typography.bodySmall.copy(lineHeight = 19.sp),
                color = onSurface
            )
            return@Column
        }

        sections.forEachIndexed { secIdx, section ->
            val isLastSection = secIdx == sections.lastIndex
            if (section.heading != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                    border = BorderStroke(1.dp, extended.cardBorder.copy(alpha = 0.8f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .height(14.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(extended.intelligence)
                            )
                            Text(
                                text = section.heading,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = onSurface
                            )
                        }
                        section.items.forEachIndexed { itemIdx, item ->
                            val showCursor = isStreaming && isLastSection && itemIdx == section.items.lastIndex
                            RenderBlockItem(
                                item = item,
                                showCursor = showCursor,
                                bulletColor = extended.bullish,
                                highlightColor = extended.intelligence,
                                textColor = onSurface,
                                mutedColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    section.items.forEachIndexed { itemIdx, item ->
                        val showCursor = isStreaming && isLastSection && itemIdx == section.items.lastIndex
                        RenderBlockItem(
                            item = item,
                            showCursor = showCursor,
                            bulletColor = extended.bullish,
                            highlightColor = extended.intelligence,
                            textColor = onSurface,
                            mutedColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RenderBlockItem(
    item: CopilotBlockItem,
    showCursor: Boolean,
    bulletColor: Color,
    highlightColor: Color,
    textColor: Color,
    mutedColor: Color
) {
    val cursorSuffix = if (showCursor) " ▍" else ""
    when (item) {
        is CopilotBlockItem.Bullet -> {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {
                Box(
                    modifier = Modifier
                        .padding(top = 6.dp)
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(bulletColor)
                )
                Spacer(Modifier.width(8.dp))
                val formatted = buildRichAnnotatedText(
                    label = item.label,
                    body = item.body + cursorSuffix,
                    labelColor = textColor,
                    bodyColor = textColor,
                    accentColor = highlightColor
                )
                Text(
                    text = formatted,
                    style = MaterialTheme.typography.bodySmall.copy(lineHeight = 19.sp),
                    color = textColor,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        is CopilotBlockItem.KeyValue -> {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 1.dp),
                verticalAlignment = Alignment.Top
            ) {
                Text(
                    text = item.key,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = mutedColor,
                    modifier = Modifier.width(108.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = buildRichAnnotatedText(
                        label = null,
                        body = item.value + cursorSuffix,
                        labelColor = textColor,
                        bodyColor = textColor,
                        accentColor = highlightColor
                    ),
                    style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
                    color = textColor,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        is CopilotBlockItem.Paragraph -> {
            Text(
                text = buildRichAnnotatedText(
                    label = null,
                    body = item.text + cursorSuffix,
                    labelColor = textColor,
                    bodyColor = textColor,
                    accentColor = highlightColor
                ),
                style = MaterialTheme.typography.bodySmall.copy(lineHeight = 19.sp),
                color = textColor
            )
        }
    }
}

private fun buildRichAnnotatedText(
    label: String?,
    body: String,
    labelColor: Color,
    bodyColor: Color,
    accentColor: Color
): AnnotatedString = buildAnnotatedString {
    if (!label.isNullOrBlank()) {
        withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = labelColor)) {
            append(label)
            append(": ")
        }
    }

    // Parse remaining inline **bold** segments safely and strip stray markdown markers
    val boldRegex = Regex("""\*\*(.+?)\*\*""")
    var cursor = 0
    for (match in boldRegex.findAll(body)) {
        if (match.range.first > cursor) {
            withStyle(SpanStyle(color = bodyColor)) {
                append(sanitizeDisplayFragment(body.substring(cursor, match.range.first)))
            }
        }
        withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = accentColor)) {
            append(sanitizeDisplayFragment(match.groupValues[1]))
        }
        cursor = match.range.last + 1
    }
    if (cursor < body.length) {
        withStyle(SpanStyle(color = bodyColor)) {
            append(sanitizeDisplayFragment(body.substring(cursor)))
        }
    }
}

private fun parseCopilotSections(raw: String): List<CopilotVisualSection> {
    if (raw.isBlank()) return emptyList()

    val sections = mutableListOf<CopilotVisualSection>()
    var currentHeading: String? = null
    var currentItems = mutableListOf<CopilotBlockItem>()

    fun flushSection() {
        if (currentHeading != null || currentItems.isNotEmpty()) {
            sections.add(CopilotVisualSection(currentHeading, currentItems.toList()))
            currentHeading = null
            currentItems = mutableListOf()
        }
    }

    val lines = raw.replace("\r\n", "\n").lines()
    for (rawLine in lines) {
        val trimmed = rawLine.trim()
        if (trimmed.isEmpty()) continue

        // Drop markdown horizontal rules (---, ===, ***, ___) and code fences
        if (trimmed.matches(Regex("""^[-=*_]{3,}$""")) || trimmed.startsWith("```")) continue

        // Drop markdown table separator lines (|---|---|)
        if (trimmed.startsWith("|") && trimmed.replace("|", "").replace("-", "").replace(":", "").trim().isEmpty()) {
            continue
        }

        // Convert markdown table rows into clean bullet or key-value items
        if (trimmed.startsWith("|") && trimmed.endsWith("|")) {
            val cells = trimmed.trim('|')
                .split("|")
                .map { cleanInlineText(it) }
                .filter { it.isNotBlank() }
            if (cells.size >= 2) {
                val first = cells.first()
                val rest = cells.drop(1).joinToString(" • ")
                // Skip generic header rows like Metric | Value
                val lowerFirst = first.lowercase()
                if (lowerFirst in setOf("metric", "factor", "parameter", "category", "feature")) continue
                currentItems.add(CopilotBlockItem.Bullet(label = first, body = rest))
            } else if (cells.size == 1) {
                currentItems.add(CopilotBlockItem.Paragraph(cells.first()))
            }
            continue
        }

        // Detect Markdown Headings: ### Title, ## Title, # Title
        val hashHeading = Regex("""^#{1,6}\s+(.+)$""").find(trimmed)
        if (hashHeading != null) {
            flushSection()
            currentHeading = cleanHeadingTitle(hashHeading.groupValues[1])
            continue
        }

        // Detect Numbered Section Headings: "1. **Open IPOs**" or "1) Overnight US & Asia Cues"
        val numberedHeading = Regex("""^(\d{1,2})[.)]\s+(?:\*\*)?([^:\n]{3,75})(?:\*\*)?:?\s*$""").find(trimmed)
        if (numberedHeading != null && !trimmed.contains("₹") && trimmed.length <= 85) {
            flushSection()
            currentHeading = cleanHeadingTitle(numberedHeading.groupValues[2])
            continue
        }

        // Detect Standalone Bold Heading: "**Key Risks to Watch:**"
        val boldHeading = Regex("""^\*\*([^*]{3,70})\*\*:?\s*$""").find(trimmed)
        if (boldHeading != null) {
            flushSection()
            currentHeading = cleanHeadingTitle(boldHeading.groupValues[1])
            continue
        }

        // Detect Bullet Lines: "- ", "* ", "• ", "– ", "— "
        val bulletMatch = Regex("""^(?:[-*•–—]|\d+[.)])\s+(.+)$""").find(trimmed)
        if (bulletMatch != null) {
            val content = bulletMatch.groupValues[1].trim()
            val kvSplit = splitLabelAndBody(content)
            if (kvSplit != null) {
                currentItems.add(CopilotBlockItem.Bullet(label = kvSplit.first, body = kvSplit.second))
            } else {
                currentItems.add(CopilotBlockItem.Bullet(label = null, body = normalizeProse(content)))
            }
            continue
        }

        // Detect clean "Label: Value" line (not a URL)
        val kvSplit = splitLabelAndBody(trimmed)
        if (kvSplit != null && kvSplit.first.length <= 28) {
            currentItems.add(CopilotBlockItem.KeyValue(key = kvSplit.first, value = kvSplit.second))
            continue
        }

        // Regular prose paragraph
        val cleaned = normalizeProse(trimmed)
        if (cleaned.isNotBlank()) {
            currentItems.add(CopilotBlockItem.Paragraph(cleaned))
        }
    }

    flushSection()
    return sections
}

private fun splitLabelAndBody(line: String): Pair<String, String>? {
    // Match "**Label:** body" or "Label: body" (ignoring http:// or https://)
    val boldColon = Regex("""^\*\*([^*\n]{2,42}?)(?::)?\*\*\s*:?\s+(.+)$""").find(line)
    if (boldColon != null) {
        val label = cleanHeadingTitle(boldColon.groupValues[1])
        val body = normalizeProse(boldColon.groupValues[2])
        if (label.isNotBlank() && body.isNotBlank()) return label to body
    }

    val colonIdx = line.indexOf(':')
    if (colonIdx in 2..36) {
        val prefix = line.substring(0, colonIdx)
        val after = line.substring(colonIdx + 1)
        if (!after.startsWith("//") && after.trim().isNotBlank() && !prefix.contains("http", ignoreCase = true)) {
            val cleanLabel = cleanHeadingTitle(prefix)
            val cleanBody = normalizeProse(after.trim())
            if (cleanLabel.isNotBlank() && cleanBody.isNotBlank()) {
                return cleanLabel to cleanBody
            }
        }
    }
    return null
}

private fun cleanHeadingTitle(raw: String): String {
    return raw
        .replace("**", "")
        .replace("__", "")
        .replace("`", "")
        .replace(Regex("""^#+\s*"""), "")
        .replace(Regex("""^\d+[.)]\s*"""), "")
        .replace(Regex("""\s*/\s*"""), " & ")
        .replace(Regex("""\s*-\s*-\s*"""), " ")
        .trim()
        .trimEnd(':', '-', '–', '—')
        .trim()
}

private fun normalizeProse(raw: String): String {
    return raw
        // Convert markdown links [Label](url) into clean "Label"
        .replace(Regex("""\[([^]]+)]\((https?://[^)]+)\)"""), "$1")
        // Replace awkward " / " separators with clean middot or "and" outside URLs
        .replace(Regex("""(?<!:)\s+/\s+"""), " · ")
        // Replace raw pipe separators inside text
        .replace(Regex("""\s+\|\s+"""), " · ")
        // Collapse repeated dashes
        .replace(Regex("""\s--+\s"""), " — ")
        .replace("`", "")
        .trim()
}

private fun cleanInlineText(raw: String): String {
    return sanitizeDisplayFragment(normalizeProse(raw))
}

private fun sanitizeDisplayFragment(fragment: String): String {
    return fragment
        .replace("**", "")
        .replace("__", "")
        .replace("`", "")
        .replace("###", "")
        .replace("##", "")
        .replace(Regex("""\s{2,}"""), " ")
}
