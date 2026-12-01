package com.example.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.i18n.LocalStrings
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.delay

private sealed interface MdBlock {
    data class Heading(val level: Int, val text: String) : MdBlock
    data class Paragraph(val text: String) : MdBlock
    data class Quote(val text: String) : MdBlock
    data class BulletItem(val marker: String, val text: String) : MdBlock
    data class CodeBlock(val language: String, val code: String) : MdBlock
    data class MathBlock(val latex: String) : MdBlock
    data class TableBlock(val headers: List<String>, val rows: List<List<String>>) : MdBlock
    data object Divider : MdBlock
}

@Composable
fun MarkdownMessageContent(
    markdown: String,
    modifier: Modifier = Modifier,
    messageKey: Any = markdown.take(32),
    allowCollapse: Boolean = true,
    onSaveCodeFile: (suggestedName: String, content: String) -> Unit = { _, _ -> }
) {
    val strings = LocalStrings.current
    val isLong = allowCollapse && (markdown.length > 2000 || markdown.count { it == '\n' } > 34)
    var expanded by remember(messageKey, isLong) { mutableStateOf(!isLong) }

    val displayedText = remember(markdown, expanded, isLong) {
        if (expanded || !isLong) markdown else markdown.take(1500) + "\n…"
    }
    val blocks = remember(displayedText) { parseMarkdownBlocks(displayedText) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        SelectionContainer {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                blocks.forEach { block ->
                    when (block) {
                        is MdBlock.Heading -> {
                            val style = when (block.level) {
                                1 -> MaterialTheme.typography.titleLarge
                                2 -> MaterialTheme.typography.titleMedium
                                else -> MaterialTheme.typography.titleSmall
                            }
                            Text(
                                text = renderInlineMarkdown(block.text, MaterialTheme.colorScheme),
                                style = style.copy(fontWeight = FontWeight.Bold, textDirection = TextDirection.Content),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        is MdBlock.Paragraph -> {
                            Text(
                                text = renderInlineMarkdown(block.text, MaterialTheme.colorScheme),
                                style = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Content),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        is MdBlock.Quote -> {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(IntrinsicSize.Min)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainer)
                                    .padding(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(3.dp)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(MaterialTheme.colorScheme.primary)
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = renderInlineMarkdown(block.text, MaterialTheme.colorScheme),
                                    style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Content),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        is MdBlock.BulletItem -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = block.marker,
                                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = renderInlineMarkdown(block.text, MaterialTheme.colorScheme),
                                    style = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Content),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        is MdBlock.CodeBlock -> {
                            CodeBlockCard(
                                language = block.language,
                                code = block.code,
                                onSaveCodeFile = onSaveCodeFile
                            )
                        }
                        is MdBlock.MathBlock -> {
                            MathBlockView(latex = block.latex)
                        }
                        is MdBlock.TableBlock -> {
                            MarkdownTable(headers = block.headers, rows = block.rows)
                        }
                        MdBlock.Divider -> {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                }
            }
        }

        if (isLong) {
            TextButton(onClick = { expanded = !expanded }) {
                Icon(
                    imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(if (expanded) strings.showLess else strings.showMore)
            }
        }
    }
}

@Composable
private fun CodeBlockCard(
    language: String,
    code: String,
    onSaveCodeFile: (String, String) -> Unit
) {
    val strings = LocalStrings.current
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(2000)
            copied = false
        }
    }

    val ext = when (language.lowercase()) {
        "kotlin", "kt" -> "kt"
        "python", "py" -> "py"
        "javascript", "js" -> "js"
        "typescript", "ts" -> "ts"
        "json" -> "json"
        "html" -> "html"
        "css" -> "css"
        "sql" -> "sql"
        "bash", "sh" -> "sh"
        "yaml", "yml" -> "yml"
        else -> "txt"
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Surface(
            color = Color(0xFF0D111A),
            shape = RoundedCornerShape(12.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF151C2B))
                        .padding(horizontal = 12.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = language.ifBlank { "code" }.lowercase(),
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = Color(0xFF94A3B8)
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { onSaveCodeFile("snippet.$ext", code) },
                            modifier = Modifier.size(44.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Download,
                                contentDescription = strings.downloadCode,
                                tint = Color(0xFF94A3B8),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(code))
                                copied = true
                            },
                            modifier = Modifier.size(44.dp)
                        ) {
                            Icon(
                                imageVector = if (copied) Icons.Outlined.Check else Icons.Outlined.ContentCopy,
                                contentDescription = strings.copyCode,
                                tint = if (copied) Color(0xFF2DD4BF) else Color(0xFF94A3B8),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(12.dp)
                ) {
                    Text(
                        text = highlightCode(code),
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            lineHeight = 20.sp
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun MarkdownTable(headers: List<String>, rows: List<List<String>>) {
    val colCount = maxOf(headers.size, rows.maxOfOrNull { it.size } ?: 0).coerceAtLeast(1)
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.horizontalScroll(rememberScrollState())) {
            if (headers.isNotEmpty()) {
                Row(
                    modifier = Modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh)
                ) {
                    for (c in 0 until colCount) {
                        Text(
                            text = renderInlineMarkdown(headers.getOrElse(c) { "" }, MaterialTheme.colorScheme),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold, textDirection = TextDirection.Content),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .widthIn(min = 96.dp, max = 220.dp)
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
            rows.forEachIndexed { idx, row ->
                Row {
                    for (c in 0 until colCount) {
                        Text(
                            text = renderInlineMarkdown(row.getOrElse(c) { "" }, MaterialTheme.colorScheme),
                            style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Content),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .widthIn(min = 96.dp, max = 220.dp)
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
                if (idx < rows.lastIndex) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                }
            }
        }
    }
}

private val DISPLAY_MATH_ENV_START = Regex("^\\\\begin\\{(equation\\*?|align\\*?|gather\\*?|eqnarray\\*?|cases|pmatrix|bmatrix|vmatrix|Bmatrix|Vmatrix|matrix|split)\\}")

private fun parseMarkdownBlocks(input: String): List<MdBlock> {
    val lines = input.replace("\r\n", "\n").split("\n")
    val blocks = mutableListOf<MdBlock>()
    var i = 0

    while (i < lines.size) {
        val line = lines[i]
        val trimmed = line.trim()

        // Fenced code block
        if (trimmed.startsWith("```")) {
            val lang = trimmed.removePrefix("```").trim()
            val codeLines = mutableListOf<String>()
            i++
            while (i < lines.size && !lines[i].trim().startsWith("```")) {
                codeLines.add(lines[i])
                i++
            }
            if (i < lines.size) i++
            if (lang.equals("math", ignoreCase = true) || lang.equals("latex", ignoreCase = true)) {
                blocks.add(MdBlock.MathBlock(codeLines.joinToString("\n").trim()))
            } else {
                blocks.add(MdBlock.CodeBlock(lang, codeLines.joinToString("\n")))
            }
            continue
        }

        // Display math block $$...$$
        if (trimmed.startsWith("$$")) {
            if (trimmed.length > 4 && trimmed.endsWith("$$")) {
                blocks.add(MdBlock.MathBlock(trimmed.removePrefix("$$").removeSuffix("$$").trim()))
                i++
                continue
            }
            val mathLines = mutableListOf<String>()
            val firstRest = trimmed.removePrefix("$$").trim()
            if (firstRest.isNotEmpty()) mathLines.add(firstRest)
            i++
            while (i < lines.size && !lines[i].trim().endsWith("$$")) {
                mathLines.add(lines[i])
                i++
            }
            if (i < lines.size) {
                val endPart = lines[i].trim().removeSuffix("$$").trim()
                if (endPart.isNotEmpty()) mathLines.add(endPart)
                i++
            }
            blocks.add(MdBlock.MathBlock(mathLines.joinToString("\n")))
            continue
        }

        // Display math block \[...\]
        if (trimmed.startsWith("\\[")) {
            val closeIdx = trimmed.indexOf("\\]", 2)
            if (closeIdx != -1) {
                val latex = trimmed.substring(2, closeIdx).trim()
                val trailing = trimmed.substring(closeIdx + 2).trim()
                if (latex.isNotEmpty()) blocks.add(MdBlock.MathBlock(latex))
                if (trailing.isNotEmpty()) blocks.add(MdBlock.Paragraph(trailing))
                i++
                continue
            }
            val mathLines = mutableListOf<String>()
            val firstRest = trimmed.removePrefix("\\[").trim()
            if (firstRest.isNotEmpty()) mathLines.add(firstRest)
            i++
            while (i < lines.size && !lines[i].contains("\\]")) {
                mathLines.add(lines[i])
                i++
            }
            if (i < lines.size) {
                val endLine = lines[i]
                val idx = endLine.indexOf("\\]")
                val endPart = endLine.substring(0, idx).trim()
                val trailing = endLine.substring(idx + 2).trim()
                if (endPart.isNotEmpty()) mathLines.add(endPart)
                blocks.add(MdBlock.MathBlock(mathLines.joinToString("\n")))
                if (trailing.isNotEmpty()) blocks.add(MdBlock.Paragraph(trailing))
                i++
            } else {
                blocks.add(MdBlock.MathBlock(mathLines.joinToString("\n")))
            }
            continue
        }

        // Display math environment \begin{equation|align|cases|pmatrix|...} ... \end{...}
        val envMatch = DISPLAY_MATH_ENV_START.find(trimmed)
        if (envMatch != null) {
            val envName = envMatch.groupValues[1]
            val endTag = "\\end{$envName}"
            if (trimmed.contains(endTag)) {
                blocks.add(MdBlock.MathBlock(trimmed))
                i++
                continue
            }
            val envLines = mutableListOf(trimmed)
            i++
            while (i < lines.size) {
                val cur = lines[i]
                envLines.add(cur)
                i++
                if (cur.contains(endTag)) break
            }
            blocks.add(MdBlock.MathBlock(envLines.joinToString("\n")))
            continue
        }

        if (trimmed.isEmpty()) {
            i++
            continue
        }

        if (trimmed == "---" || trimmed == "***" || trimmed == "___") {
            blocks.add(MdBlock.Divider)
            i++
            continue
        }

        // Headings
        val headingMatch = Regex("^(#{1,4})\\s+(.+)$").find(trimmed)
        if (headingMatch != null) {
            blocks.add(MdBlock.Heading(headingMatch.groupValues[1].length, headingMatch.groupValues[2]))
            i++
            continue
        }

        // Blockquote
        if (trimmed.startsWith(">")) {
            val quoteLines = mutableListOf<String>()
            while (i < lines.size && lines[i].trim().startsWith(">")) {
                quoteLines.add(lines[i].trim().removePrefix(">").trim())
                i++
            }
            blocks.add(MdBlock.Quote(quoteLines.joinToString("\n")))
            continue
        }

        // Table detection
        if (trimmed.startsWith("|") && trimmed.endsWith("|") && i + 1 < lines.size && isTableSeparator(lines[i + 1])) {
            val headers = splitTableRow(trimmed)
            i += 2
            val tableRows = mutableListOf<List<String>>()
            while (i < lines.size && lines[i].trim().startsWith("|")) {
                tableRows.add(splitTableRow(lines[i].trim()))
                i++
            }
            blocks.add(MdBlock.TableBlock(headers, tableRows))
            continue
        }

        // Bullet or numbered list item
        val bulletMatch = Regex("^([-*•])\\s+(.+)$").find(trimmed)
        if (bulletMatch != null) {
            blocks.add(MdBlock.BulletItem("•", bulletMatch.groupValues[2]))
            i++
            continue
        }
        val numMatch = Regex("^(\\d+[.)])\\s+(.+)$").find(trimmed)
        if (numMatch != null) {
            blocks.add(MdBlock.BulletItem(numMatch.groupValues[1], numMatch.groupValues[2]))
            i++
            continue
        }

        // Paragraph accumulation (split around embedded $$...$$ or \[...\] on the same line)
        val paraLines = mutableListOf<String>()
        val headingRegex = Regex("^#{1,4}\\s+")
        val listRegex = Regex("^([-*•]|\\d+[.)])\\s+")
        while (i < lines.size) {
            val rawLine = lines[i]
            val cur = rawLine.trim()
            if (cur.isEmpty() || cur.startsWith("```") || cur.startsWith("$$") || cur.startsWith("\\[") ||
                DISPLAY_MATH_ENV_START.containsMatchIn(cur) ||
                headingRegex.containsMatchIn(cur) ||
                cur.startsWith(">") || cur == "---" || cur == "***" || cur == "___" ||
                listRegex.containsMatchIn(cur) ||
                (cur.startsWith("|") && i + 1 < lines.size && isTableSeparator(lines[i + 1]))
            ) {
                break
            }
            // Check for embedded display math mid-line (outside backticks)
            val embeddedMath = findFirstEmbeddedDisplayMath(rawLine)
            if (embeddedMath != null) {
                val (startIdx, endIdx, latex) = embeddedMath
                val before = rawLine.substring(0, startIdx).trim()
                if (before.isNotEmpty()) paraLines.add(before)
                if (paraLines.isNotEmpty()) {
                    blocks.add(MdBlock.Paragraph(paraLines.joinToString("\n")))
                    paraLines.clear()
                }
                if (latex.isNotEmpty()) blocks.add(MdBlock.MathBlock(latex))
                val after = rawLine.substring(endIdx).trim()
                if (after.isNotEmpty()) {
                    paraLines.add(after)
                }
                i++
                continue
            }
            paraLines.add(rawLine)
            i++
        }
        if (paraLines.isNotEmpty()) {
            blocks.add(MdBlock.Paragraph(paraLines.joinToString("\n")))
        } else if (i < lines.size && !lines[i].trim().let {
                it.startsWith("```") || it.startsWith("$$") || it.startsWith("\\[") ||
                    DISPLAY_MATH_ENV_START.containsMatchIn(it) || it.isEmpty() ||
                    headingRegex.containsMatchIn(it) || it.startsWith(">") ||
                    it == "---" || it == "***" || it == "___" || listRegex.containsMatchIn(it) ||
                    (it.startsWith("|") && i + 1 < lines.size && isTableSeparator(lines[i + 1]))
            }
        ) {
            i++
        }
    }
    return blocks
}

private fun findFirstEmbeddedDisplayMath(line: String): Triple<Int, Int, String>? {
    var idx = 0
    while (idx < line.length) {
        val ch = line[idx]
        if (ch == '`') {
            val end = line.indexOf('`', idx + 1)
            if (end != -1) {
                idx = end + 1
                continue
            }
        }
        if (line.startsWith("$$", idx)) {
            val ddEnd = line.indexOf("$$", idx + 2)
            if (ddEnd != -1) {
                return Triple(idx, ddEnd + 2, line.substring(idx + 2, ddEnd).trim())
            }
        }
        if (line.startsWith("\\[", idx)) {
            val lbEnd = line.indexOf("\\]", idx + 2)
            if (lbEnd != -1) {
                return Triple(idx, lbEnd + 2, line.substring(idx + 2, lbEnd).trim())
            }
        }
        idx++
    }
    return null
}

private fun isTableSeparator(line: String): Boolean {
    val t = line.trim()
    return t.startsWith("|") && t.contains("---")
}

private fun splitTableRow(row: String): List<String> =
    row.trim().trim('|').split('|').map { it.trim() }

internal fun renderInlineMarkdown(text: String, colors: androidx.compose.material3.ColorScheme): AnnotatedString {
    return buildAnnotatedString {
        var idx = 0
        while (idx < text.length) {
            when {
                text.startsWith("***", idx) -> {
                    val end = text.indexOf("***", idx + 3)
                    if (end != -1 && end > idx + 3) {
                        withStyle(SpanStyle(fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic)) {
                            append(renderInlineMarkdown(text.substring(idx + 3, end), colors))
                        }
                        idx = end + 3
                    } else {
                        append("***")
                        idx += 3
                    }
                }
                text.startsWith("**", idx) -> {
                    val end = text.indexOf("**", idx + 2)
                    if (end != -1) {
                        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                            append(renderInlineMarkdown(text.substring(idx + 2, end), colors))
                        }
                        idx = end + 2
                    } else {
                        append("**")
                        idx += 2
                    }
                }
                text.startsWith("~~", idx) -> {
                    val end = text.indexOf("~~", idx + 2)
                    if (end != -1 && end > idx + 2) {
                        withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) {
                            append(text.substring(idx + 2, end))
                        }
                        idx = end + 2
                    } else {
                        append("~~")
                        idx += 2
                    }
                }
                text[idx] == '`' -> {
                    val end = text.indexOf('`', idx + 1)
                    if (end != -1) {
                        withStyle(
                            SpanStyle(
                                fontFamily = JetBrainsMonoFontFamily,
                                background = colors.surfaceContainerHigh,
                                color = colors.primary
                            )
                        ) {
                            append(" ${text.substring(idx + 1, end)} ")
                        }
                        idx = end + 1
                    } else {
                        append('`')
                        idx++
                    }
                }
                // Inline math \( ... \)
                text.startsWith("\\(", idx) -> {
                    val end = text.indexOf("\\)", idx + 2)
                    if (end != -1 && end > idx + 2) {
                        val latex = text.substring(idx + 2, end)
                        append(formatInlineMathAnnotated(latex, colors))
                        idx = end + 2
                    } else {
                        append("\\(")
                        idx += 2
                    }
                }
                // Inline math $ ... $ (supports spaced "$ x + 1 $" while guarding currency "$50 and $100")
                text[idx] == '$' && (idx == 0 || text[idx - 1] != '\\') && (idx + 1 >= text.length || text[idx + 1] != '$') -> {
                    val end = findInlineMathEnd(text, idx)
                    if (end != -1) {
                        val latex = text.substring(idx + 1, end)
                        append(formatInlineMathAnnotated(latex, colors))
                        idx = end + 1
                    } else {
                        append('$')
                        idx++
                    }
                }
                // Bare LaTeX commands outside math delimiters or escaped chars
                text[idx] == '\\' && idx + 1 < text.length -> {
                    val next = text[idx + 1]
                    if (next == '$' || next == '*' || next == '_' || next == '`') {
                        append(next)
                        idx += 2
                    } else if (next.isLetter()) {
                        val bareLen = extractBareLatexSpanLength(text, idx)
                        if (bareLen > 0) {
                            val latexSlice = text.substring(idx, idx + bareLen)
                            append(formatInlineMathAnnotated(latexSlice, colors))
                            idx += bareLen
                        } else {
                            append('\\')
                            idx++
                        }
                    } else {
                        append('\\')
                        idx++
                    }
                }
                text[idx] == '*' -> {
                    val hasNextNonSpace = idx + 1 < text.length && !text[idx + 1].isWhitespace()
                    val end = if (hasNextNonSpace) text.indexOf('*', idx + 1) else -1
                    if (end != -1 && end > idx + 1 && !text[end - 1].isWhitespace()) {
                        withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                            append(renderInlineMarkdown(text.substring(idx + 1, end), colors))
                        }
                        idx = end + 1
                    } else {
                        append('*')
                        idx++
                    }
                }
                text[idx] == '[' -> {
                    val closeBracket = text.indexOf(']', idx + 1)
                    if (closeBracket != -1 && closeBracket + 1 < text.length && text[closeBracket + 1] == '(') {
                        val closeParen = text.indexOf(')', closeBracket + 2)
                        if (closeParen != -1) {
                            val label = text.substring(idx + 1, closeBracket)
                            val url = text.substring(closeBracket + 2, closeParen).trim()
                            val linkStyle = SpanStyle(
                                color = colors.primary,
                                fontWeight = FontWeight.Medium,
                                textDecoration = TextDecoration.Underline
                            )
                            if (url.startsWith("http://", ignoreCase = true) || url.startsWith("https://", ignoreCase = true)) {
                                withLink(LinkAnnotation.Url(url, TextLinkStyles(style = linkStyle))) {
                                    append(label)
                                }
                            } else {
                                withStyle(linkStyle) {
                                    append(label)
                                }
                            }
                            idx = closeParen + 1
                            continue
                        }
                    }
                    append('[')
                    idx++
                }
                else -> {
                    append(text[idx])
                    idx++
                }
            }
        }
    }
}

internal fun findInlineMathEnd(text: String, openDollarIdx: Int): Int {
    var cursor = openDollarIdx + 1
    while (cursor < text.length) {
        val ch = text[cursor]
        if (ch == '\n') return -1
        if (ch == '\\') {
            cursor += if (cursor + 1 < text.length) 2 else 1
            continue
        }
        if (ch == '$') {
            if (cursor == openDollarIdx + 1) return -1
            if (cursor + 1 < text.length && text[cursor + 1].isDigit()) return -1
            val inner = text.substring(openDollarIdx + 1, cursor)
            val trimmed = inner.trim()
            if (trimmed.isEmpty()) return -1
            // Currency guard: "$50 to $100", "$50 and $100"
            if (trimmed.first().isDigit() && inner.any { it.isWhitespace() } &&
                !inner.any { it in "=\\^_+-*/<>(){}" }
            ) {
                return -1
            }
            return cursor
        }
        cursor++
    }
    return -1
}

private fun extractBareLatexSpanLength(text: String, backslashIdx: Int): Int {
    var end = backslashIdx + 1
    while (end < text.length && text[end].isLetter()) end++
    if (end == backslashIdx + 1) return 0
    val cmd = text.substring(backslashIdx + 1, end)
    val twoArgCmds = setOf("frac", "dfrac", "tfrac", "cfrac", "binom", "dbinom", "tbinom")
    val oneArgCmds = setOf("sqrt", "overline", "vec", "hat", "bar", "text", "mathrm", "mathbf", "mathbb")
    when (cmd) {
        in twoArgCmds -> {
            var pos = skipWs(text, end)
            pos = consumeOptionalBracket(text, pos)
            pos = consumeBraceOrAtom(text, pos) ?: return 0
            pos = skipWs(text, pos)
            pos = consumeBraceOrAtom(text, pos) ?: return 0
            return pos - backslashIdx
        }
        in oneArgCmds -> {
            var pos = skipWs(text, end)
            if (cmd == "sqrt") pos = consumeOptionalBracket(text, pos)
            pos = consumeBraceOrAtom(text, pos) ?: return 0
            return pos - backslashIdx
        }
        else -> {
            val isKnown = cmd in MathSymbols.greekAndSymbols || cmd in MathSymbols.bigOperators
            return if (isKnown) end - backslashIdx else 0
        }
    }
}

private fun skipWs(s: String, start: Int): Int {
    var p = start
    while (p < s.length && s[p] == ' ') p++
    return p
}

private fun consumeOptionalBracket(s: String, start: Int): Int {
    if (start >= s.length || s[start] != '[') return start
    val close = s.indexOf(']', start + 1)
    return if (close != -1 && close - start < 24) skipWs(s, close + 1) else start
}

private fun consumeBraceOrAtom(s: String, start: Int): Int? {
    if (start >= s.length) return null
    if (s[start] != '{') {
        return start + 1
    }
    var depth = 1
    var p = start + 1
    while (p < s.length && depth > 0) {
        when (s[p]) {
            '\\' -> p += if (p + 1 < s.length) 2 else 1
            '{' -> { depth++; p++ }
            '}' -> { depth--; p++ }
            else -> p++
        }
    }
    return if (depth == 0) p else null
}

private fun highlightCode(code: String): AnnotatedString {
    val keywords = setOf(
        "fun", "val", "var", "class", "object", "interface", "return", "if", "else", "when",
        "for", "while", "import", "package", "data", "sealed", "suspend", "private", "public",
        "def", "async", "await", "const", "let", "function", "export", "from", "true", "false",
        "null", "None", "SELECT", "FROM", "WHERE", "INSERT", "UPDATE", "DELETE", "try", "catch"
    )
    return buildAnnotatedString {
        val lines = code.split("\n")
        lines.forEachIndexed { lineIdx, line ->
            val trimmed = line.trimStart()
            if (trimmed.startsWith("//") || trimmed.startsWith("#")) {
                withStyle(SpanStyle(color = Color(0xFF64748B), fontStyle = FontStyle.Italic)) {
                    append(line)
                }
            } else {
                var i = 0
                while (i < line.length) {
                    val ch = line[i]
                    if (ch == '"' || ch == '\'') {
                        val quote = ch
                        var j = i + 1
                        while (j < line.length && line[j] != quote) {
                            if (line[j] == '\\' && j + 1 < line.length) j++
                            j++
                        }
                        val end = (j + 1).coerceAtMost(line.length)
                        withStyle(SpanStyle(color = Color(0xFFFBBF24))) {
                            append(line.substring(i, end))
                        }
                        i = end
                    } else if (ch.isLetter() || ch == '_') {
                        var j = i + 1
                        while (j < line.length && (line[j].isLetterOrDigit() || line[j] == '_')) j++
                        val word = line.substring(i, j)
                        if (word in keywords) {
                            withStyle(SpanStyle(color = Color(0xFF38BDF8), fontWeight = FontWeight.SemiBold)) {
                                append(word)
                            }
                        } else {
                            withStyle(SpanStyle(color = Color(0xFFE2E8F0))) {
                                append(word)
                            }
                        }
                        i = j
                    } else if (ch.isDigit()) {
                        var j = i + 1
                        while (j < line.length && (line[j].isDigit() || line[j] == '.')) j++
                        withStyle(SpanStyle(color = Color(0xFF34D399))) {
                            append(line.substring(i, j))
                        }
                        i = j
                    } else {
                        withStyle(SpanStyle(color = Color(0xFFCBD5E1))) {
                            append(ch)
                        }
                        i++
                    }
                }
            }
            if (lineIdx < lines.lastIndex) append('\n')
        }
    }
}
