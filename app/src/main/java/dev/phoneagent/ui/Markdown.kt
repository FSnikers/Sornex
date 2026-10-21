package dev.phoneagent.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private sealed interface MdBlock {
    data class Paragraph(val text: String) : MdBlock
    data class Heading(val level: Int, val text: String) : MdBlock
    data class Code(val language: String, val code: String) : MdBlock
    data class Bullet(
        val level: Int,
        val order: Int?,
        val text: String
    ) : MdBlock

    data class Quote(val text: String) : MdBlock
    data class Table(val header: List<String>, val rows: List<List<String>>) : MdBlock
    data object Divider : MdBlock
}

@Composable
fun MarkdownText(
    markdown: String,
    modifier: Modifier = Modifier,
    baseStyle: TextStyle = MaterialTheme.typography.bodyLarge
) {
    val blocks = remember(markdown) { parseMarkdown(markdown) }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        blocks.forEach { block ->
            when (block) {
                is MdBlock.Paragraph -> InlineText(block.text, baseStyle)
                is MdBlock.Heading -> {
                    val size = when (block.level) {
                        1 -> 22.sp
                        2 -> 20.sp
                        3 -> 18.sp
                        4 -> 16.sp
                        else -> 15.sp
                    }
                    InlineText(
                        block.text,
                        baseStyle.copy(
                            fontSize = size,
                            lineHeight = (size.value + 6).sp,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }

                is MdBlock.Code -> CodeBlock(block.language, block.code)
                is MdBlock.Bullet -> {
                    Row(
                        modifier = Modifier.padding(start = (block.level.coerceAtMost(4) * 12).dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            text = block.order?.let { "$it." } ?: "•",
                            modifier = Modifier.width(24.dp),
                            style = baseStyle,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                        InlineText(block.text, baseStyle, Modifier.weight(1f))
                    }
                }

                is MdBlock.Quote -> {
                    val color = MaterialTheme.colorScheme.primary
                    Text(
                        text = buildInline(
                            block.text,
                            MaterialTheme.colorScheme.primary,
                            MaterialTheme.colorScheme.surfaceVariant,
                            MaterialTheme.colorScheme.onSurface
                        ),
                        style = baseStyle.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                        modifier = Modifier
                            .drawBehind {
                                drawRect(
                                    color = color.copy(alpha = 0.5f),
                                    size = Size(3.dp.toPx(), size.height)
                                )
                            }
                            .padding(start = 10.dp)
                    )
                }

                is MdBlock.Table -> TableBlock(block)
                MdBlock.Divider -> HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant,
                    modifier = Modifier.padding(vertical = 2.dp)
                )
            }
        }
    }
}

@Composable
private fun InlineText(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier
) {
    val primary = MaterialTheme.colorScheme.primary
    val codeBg = MaterialTheme.colorScheme.surfaceVariant
    val onSurface = MaterialTheme.colorScheme.onSurface
    val annotated = remember(text, primary, codeBg, onSurface) {
        buildInline(text, primary, codeBg, onSurface)
    }
    Text(annotated, modifier = modifier, style = style)
}

@Composable
private fun CodeBlock(language: String, code: String) {
    val clipboard = LocalClipboardManager.current
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    language.ifBlank { "code" },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = { clipboard.setText(AnnotatedString(code)) },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        Icons.Default.ContentCopy,
                        contentDescription = tr("Копировать код", "Copy code"),
                        modifier = Modifier.size(15.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Text(
                code,
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(start = 10.dp, end = 10.dp, top = 4.dp, bottom = 10.dp),
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = FontFamily.Monospace,
                    lineHeight = 18.sp
                ),
                softWrap = false
            )
        }
    }
}

@Composable
private fun TableBlock(block: MdBlock.Table) {
    val columns = maxOf(
        block.header.size,
        block.rows.maxOfOrNull { it.size } ?: 0
    ).coerceAtLeast(1)
    Surface(
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.5f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            TableRow(block.header, columns, header = true)
            block.rows.forEach { row ->
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                TableRow(row, columns, header = false)
            }
        }
    }
}

@Composable
private fun TableRow(cells: List<String>, columns: Int, header: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (header) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                else Color.Transparent
            )
    ) {
        for (i in 0 until columns) {
            Text(
                cells.getOrElse(i) { "" },
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp, vertical = 6.dp),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = if (header) FontWeight.SemiBold else FontWeight.Normal
            )
        }
    }
}

private fun buildInline(
    text: String,
    linkColor: Color,
    codeBackground: Color,
    codeColor: Color
): AnnotatedString = buildAnnotatedString {
    var last = 0
    for (match in INLINE_REGEX.findAll(text)) {
        append(text.substring(last, match.range.first))
        val token = match.value
        when {
            token.startsWith("`") && token.endsWith("`") -> {
                pushStyle(
                    SpanStyle(
                        fontFamily = FontFamily.Monospace,
                        background = codeBackground,
                        color = codeColor
                    )
                )
                append(token.substring(1, token.length - 1))
                pop()
            }

            (token.startsWith("**") && token.endsWith("**")) ||
                (token.startsWith("__") && token.endsWith("__")) -> {
                pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
                append(token.substring(2, token.length - 2))
                pop()
            }

            token.startsWith("~~") && token.endsWith("~~") -> {
                pushStyle(SpanStyle(textDecoration = TextDecoration.LineThrough))
                append(token.substring(2, token.length - 2))
                pop()
            }

            token.startsWith("[") -> {
                val link = LINK_REGEX.find(token)
                if (link == null) {
                    append(token)
                } else {
                    val label = link.groupValues[1]
                    val url = link.groupValues[2]
                    val start = length
                    append(label)
                    addLink(
                        LinkAnnotation.Url(
                            url,
                            TextLinkStyles(
                                style = SpanStyle(
                                    color = linkColor,
                                    textDecoration = TextDecoration.Underline
                                )
                            )
                        ),
                        start,
                        length
                    )
                }
            }

            (token.startsWith("*") && token.endsWith("*")) ||
                (token.startsWith("_") && token.endsWith("_")) -> {
                pushStyle(SpanStyle(fontStyle = androidx.compose.ui.text.font.FontStyle.Italic))
                append(token.substring(1, token.length - 1))
                pop()
            }

            else -> append(token)
        }
        last = match.range.last + 1
    }
    append(text.substring(last))
}

private fun parseMarkdown(markdown: String): List<MdBlock> {
    val lines = markdown.replace("\r\n", "\n").replace('\r', '\n').split('\n')
    val blocks = mutableListOf<MdBlock>()
    var i = 0

    while (i < lines.size) {
        val line = lines[i]
        val trimmed = line.trim()

        if (trimmed.isEmpty()) {
            i++
            continue
        }

        if (trimmed.startsWith("```")) {
            val language = trimmed.removePrefix("```").trim()
            val code = StringBuilder()
            i++
            while (i < lines.size && !lines[i].trimStart().startsWith("```")) {
                code.appendLine(lines[i])
                i++
            }
            if (i < lines.size) i++
            blocks.add(MdBlock.Code(language, code.toString().trimEnd('\n')))
            continue
        }

        val heading = HEADING_REGEX.find(trimmed)
        if (heading != null) {
            blocks.add(MdBlock.Heading(heading.groupValues[1].length, heading.groupValues[2].trim()))
            i++
            continue
        }

        if (isDivider(trimmed)) {
            blocks.add(MdBlock.Divider)
            i++
            continue
        }

        if (trimmed.startsWith(">")) {
            val quote = StringBuilder()
            while (i < lines.size && lines[i].trimStart().startsWith(">")) {
                if (quote.isNotEmpty()) quote.append('\n')
                quote.append(lines[i].trimStart().removePrefix(">").trimStart())
                i++
            }
            blocks.add(MdBlock.Quote(quote.toString()))
            continue
        }

        val list = LIST_REGEX.find(line)
        if (list != null) {
            val indent = list.groupValues[1].length
            val marker = list.groupValues[2]
            val order = marker.dropLast(1).toIntOrNull()
            blocks.add(
                MdBlock.Bullet(
                    level = indent / 2,
                    order = order,
                    text = list.groupValues[3]
                )
            )
            i++
            continue
        }

        if (i + 1 < lines.size && trimmed.contains('|') && isTableSeparator(lines[i + 1])) {
            val header = splitTableRow(line)
            i += 2
            val rows = mutableListOf<List<String>>()
            while (i < lines.size) {
                val row = lines[i]
                if (row.trim().isEmpty() || !row.contains('|')) break
                rows.add(splitTableRow(row))
                i++
            }
            blocks.add(MdBlock.Table(header, rows))
            continue
        }

        val paragraph = StringBuilder()
        while (i < lines.size) {
            val candidate = lines[i]
            if (candidate.trim().isEmpty()) break
            if (paragraph.isNotEmpty() && isBlockStart(lines, i)) break
            if (paragraph.isNotEmpty()) paragraph.append('\n')
            paragraph.append(candidate)
            i++
        }
        if (paragraph.isNotEmpty()) {
            blocks.add(MdBlock.Paragraph(paragraph.toString()))
        }
    }
    return blocks
}

private fun isBlockStart(lines: List<String>, index: Int): Boolean {
    val line = lines[index]
    val trimmed = line.trim()
    if (trimmed.isEmpty()) return true
    if (trimmed.startsWith("```")) return true
    if (HEADING_REGEX.matches(trimmed)) return true
    if (isDivider(trimmed)) return true
    if (trimmed.startsWith(">")) return true
    if (LIST_REGEX.matches(line)) return true
    if (index + 1 < lines.size && trimmed.contains('|') && isTableSeparator(lines[index + 1])) return true
    return false
}

private fun isDivider(line: String): Boolean {
    val compact = line.replace(" ", "")
    return compact.length >= 3 &&
        compact.all { it == compact.first() } &&
        compact.first() in charArrayOf('-', '*', '_')
}

private fun isTableSeparator(line: String): Boolean {
    val cells = line.trim().trim('|').split('|')
    if (cells.isEmpty()) return false
    return cells.all { cell ->
        val t = cell.trim()
        t.isNotEmpty() && t.matches(Regex("^:?-{2,}:?$"))
    }
}

private fun splitTableRow(line: String): List<String> =
    line.trim().trim('|').split('|').map { it.trim() }

private val HEADING_REGEX = Regex("^(#{1,6})\\s+(.+)$")
private val LIST_REGEX = Regex("^(\\s*)([-*+]|\\d+[.)])\\s+(.+)$")
private val LINK_REGEX = Regex("^\\[([^\\]]+)]\\(([^)]+)\\)$")
private val INLINE_REGEX = Regex(
    "(`[^`\\n]+`|\\*\\*[^*\\n]+\\*\\*|__[^_\\n]+__|~~[^~\\n]+~~|\\[[^\\]\\n]+]\\([^)\\n]+\\)|\\*[^*\\n]+\\*|_[^_\\n]+_)"
)
