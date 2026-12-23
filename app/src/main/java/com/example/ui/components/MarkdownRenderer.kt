package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalLufashColors
import com.example.ui.theme.SyntaxCommentDark
import com.example.ui.theme.SyntaxFunctionDark
import com.example.ui.theme.SyntaxKeywordDark
import com.example.ui.theme.SyntaxNumberDark
import com.example.ui.theme.SyntaxStringDark
import com.example.ui.theme.SyntaxTypeDark
import kotlinx.coroutines.delay

private sealed interface MdBlock {
    data class Heading(val level: Int, val text: String) : MdBlock
    data class Paragraph(val text: String) : MdBlock
    data class BulletItem(val text: String, val indent: Int) : MdBlock
    data class NumberedItem(val number: String, val text: String) : MdBlock
    data class BlockQuote(val text: String) : MdBlock
    data class CodeBlock(val language: String, val code: String) : MdBlock
    data class TableBlock(val headers: List<String>, val rows: List<List<String>>) : MdBlock
    data object Divider : MdBlock
}

@Composable
fun MarkdownText(
    markdown: String,
    modifier: Modifier = Modifier,
    isStreaming: Boolean = false
) {
    val blocks = remember(markdown) { parseMarkdownBlocks(markdown) }
    val lufashColors = LocalLufashColors.current

    SelectionContainer(modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            blocks.forEachIndexed { index, block ->
                val isLast = index == blocks.lastIndex
                when (block) {
                    is MdBlock.Heading -> {
                        val style = when (block.level) {
                            1 -> MaterialTheme.typography.headlineSmall
                            2 -> MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp)
                            else -> MaterialTheme.typography.titleSmall.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        }
                        Text(
                            text = formatInlineMarkdown(
                                text = block.text + if (isStreaming && isLast) " ●" else "",
                                codeBg = lufashColors.userBubble,
                                accentColor = MaterialTheme.colorScheme.onBackground
                            ),
                            style = style,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.padding(top = if (index > 0) 4.dp else 0.dp)
                        )
                    }

                    is MdBlock.Paragraph -> {
                        Text(
                            text = formatInlineMarkdown(
                                text = block.text + if (isStreaming && isLast) " ●" else "",
                                codeBg = lufashColors.userBubble,
                                accentColor = MaterialTheme.colorScheme.onBackground
                            ),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }

                    is MdBlock.BulletItem -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = (block.indent * 12).dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Text(
                                text = "•",
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(end = 10.dp)
                            )
                            Text(
                                text = formatInlineMarkdown(
                                    text = block.text + if (isStreaming && isLast) " ●" else "",
                                    codeBg = lufashColors.userBubble,
                                    accentColor = MaterialTheme.colorScheme.onBackground
                                ),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    is MdBlock.NumberedItem -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top
                        ) {
                            Text(
                                text = "${block.number}.",
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(end = 8.dp)
                            )
                            Text(
                                text = formatInlineMarkdown(
                                    text = block.text + if (isStreaming && isLast) " ●" else "",
                                    codeBg = lufashColors.userBubble,
                                    accentColor = MaterialTheme.colorScheme.onBackground
                                ),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    is MdBlock.BlockQuote -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(4.dp))
                                .background(lufashColors.composerBackground.copy(alpha = 0.55f))
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .height(IntrinsicSize.Max)
                                    .background(lufashColors.borderStrong)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = formatInlineMarkdown(
                                    text = block.text,
                                    codeBg = lufashColors.userBubble,
                                    accentColor = MaterialTheme.colorScheme.onBackground
                                ),
                                style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    is MdBlock.CodeBlock -> {
                        CodeBlockCard(
                            language = block.language,
                            code = block.code
                        )
                    }

                    is MdBlock.TableBlock -> {
                        MarkdownTable(block.headers, block.rows)
                    }

                    is MdBlock.Divider -> {
                        HorizontalDivider(
                            color = lufashColors.border,
                            thickness = 1.dp,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CodeBlockCard(
    language: String,
    code: String
) {
    val lufashColors = LocalLufashColors.current
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(2000L)
            copied = false
        }
    }

    val highlighted = remember(code, language) { highlightCode(code, language) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(lufashColors.codeBackground)
            .border(1.dp, lufashColors.border, RoundedCornerShape(14.dp))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF1F1F23))
                .padding(start = 14.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = language.ifBlank { "code" }.lowercase(),
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                color = Color(0xFFA1A1AA)
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable {
                        clipboard.setText(AnnotatedString(code))
                        copied = true
                    }
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Icon(
                    imageVector = if (copied) Icons.Outlined.Check else Icons.Outlined.ContentCopy,
                    contentDescription = if (copied) "Code copied" else "Copy code",
                    tint = if (copied) lufashColors.success else Color(0xFFD4D4D8),
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (copied) "Copied" else "Copy",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (copied) lufashColors.success else Color(0xFFD4D4D8)
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(14.dp)
        ) {
            Text(
                text = highlighted,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 13.sp,
                    lineHeight = 19.sp
                ),
                color = Color(0xFFE4E4E7)
            )
        }
    }
}

@Composable
private fun MarkdownTable(
    headers: List<String>,
    rows: List<List<String>>
) {
    val lufashColors = LocalLufashColors.current
    val scrollState = rememberScrollState()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .border(1.dp, lufashColors.border, RoundedCornerShape(12.dp))
            .horizontalScroll(scrollState)
    ) {
        Row(
            modifier = Modifier
                .background(lufashColors.composerBackground)
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            headers.forEach { header ->
                Text(
                    text = header.trim(),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier
                        .width(140.dp)
                        .padding(end = 8.dp)
                )
            }
        }
        rows.forEach { row ->
            HorizontalDivider(color = lufashColors.border, thickness = 1.dp)
            Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                headers.indices.forEach { col ->
                    Text(
                        text = row.getOrNull(col)?.trim().orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier
                            .width(140.dp)
                            .padding(end = 8.dp)
                    )
                }
            }
        }
    }
}

private fun parseMarkdownBlocks(raw: String): List<MdBlock> {
    val lines = raw.replace("\r\n", "\n").split("\n")
    val result = mutableListOf<MdBlock>()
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
            if (i < lines.size) i++ // consume closing fence
            result.add(MdBlock.CodeBlock(language = lang, code = codeLines.joinToString("\n")))
            continue
        }

        // Blank line
        if (trimmed.isEmpty()) {
            i++
            continue
        }

        // Divider
        if (trimmed == "---" || trimmed == "***" || trimmed == "___") {
            result.add(MdBlock.Divider)
            i++
            continue
        }

        // Heading
        val headingMatch = Regex("^(#{1,4})\\s+(.*)").find(trimmed)
        if (headingMatch != null) {
            result.add(MdBlock.Heading(headingMatch.groupValues[1].length, headingMatch.groupValues[2]))
            i++
            continue
        }

        // Table detection
        if (trimmed.contains("|") && i + 1 < lines.size && lines[i + 1].trim().matches(Regex("^\\|?\\s*:?-+:?\\s*(\\|\\s*:?-+:?\\s*)+\\|?$"))) {
            val headers = trimmed.trim('|').split("|")
            i += 2
            val rows = mutableListOf<List<String>>()
            while (i < lines.size && lines[i].trim().contains("|")) {
                rows.add(lines[i].trim().trim('|').split("|"))
                i++
            }
            result.add(MdBlock.TableBlock(headers, rows))
            continue
        }

        // Blockquote
        if (trimmed.startsWith(">")) {
            val quoteLines = mutableListOf<String>()
            while (i < lines.size && lines[i].trim().startsWith(">")) {
                quoteLines.add(lines[i].trim().removePrefix(">").trim())
                i++
            }
            result.add(MdBlock.BlockQuote(quoteLines.joinToString("\n")))
            continue
        }

        // Bullet list
        val bulletMatch = Regex("^(\\s*)[-*+]\\s+(.*)").find(line)
        if (bulletMatch != null) {
            val indent = (bulletMatch.groupValues[1].length / 2).coerceAtMost(3)
            result.add(MdBlock.BulletItem(bulletMatch.groupValues[2], indent))
            i++
            continue
        }

        // Numbered list
        val numMatch = Regex("^\\s*(\\d+)\\.\\s+(.*)").find(line)
        if (numMatch != null) {
            result.add(MdBlock.NumberedItem(numMatch.groupValues[1], numMatch.groupValues[2]))
            i++
            continue
        }

        // Paragraph accumulation
        val paraLines = mutableListOf<String>()
        while (i < lines.size) {
            val cur = lines[i]
            val curTrim = cur.trim()
            if (curTrim.isEmpty() ||
                curTrim.startsWith("```") ||
                curTrim.startsWith("#") ||
                curTrim.startsWith(">") ||
                curTrim == "---" ||
                cur.matches(Regex("^\\s*[-*+]\\s+.*")) ||
                cur.matches(Regex("^\\s*\\d+\\.\\s+.*"))
            ) {
                break
            }
            paraLines.add(curTrim)
            i++
        }
        result.add(MdBlock.Paragraph(paraLines.joinToString("\n")))
    }

    return result
}

private val INLINE_REGEX = Regex(
    "(`[^`]+`)|(\\*\\*[^*]+\\*\\*)|(__[^_]+__)|(~~[^~]+~~)|(\\*[^*\\n]+\\*)|(\\[([^]]+)]\\(([^)]+)\\))"
)

private fun formatInlineMarkdown(
    text: String,
    codeBg: Color,
    accentColor: Color
): AnnotatedString = buildAnnotatedString {
    var cursor = 0
    for (match in INLINE_REGEX.findAll(text)) {
        if (match.range.first > cursor) {
            append(text.substring(cursor, match.range.first))
        }
        val token = match.value
        when {
            match.groups[1] != null -> {
                val inner = token.removeSurrounding("`")
                pushStyle(
                    SpanStyle(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 13.sp,
                        background = codeBg,
                        color = accentColor
                    )
                )
                append(" $inner ")
                pop()
            }
            match.groups[2] != null || match.groups[3] != null -> {
                val inner = token.drop(2).dropLast(2)
                pushStyle(SpanStyle(fontWeight = FontWeight.SemiBold))
                append(inner)
                pop()
            }
            match.groups[4] != null -> {
                val inner = token.drop(2).dropLast(2)
                pushStyle(SpanStyle(textDecoration = TextDecoration.LineThrough))
                append(inner)
                pop()
            }
            match.groups[5] != null -> {
                val inner = token.drop(1).dropLast(1)
                pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
                append(inner)
                pop()
            }
            match.groups[6] != null -> {
                val label = match.groupValues[7]
                pushStyle(
                    SpanStyle(
                        color = SyntaxKeywordDark,
                        textDecoration = TextDecoration.Underline
                    )
                )
                append(label)
                pop()
            }
            else -> append(token)
        }
        cursor = match.range.last + 1
    }
    if (cursor < text.length) {
        append(text.substring(cursor))
    }
}

private val CODE_KEYWORDS = setOf(
    "fun", "val", "var", "class", "object", "interface", "data", "sealed", "enum",
    "return", "if", "else", "when", "for", "while", "do", "try", "catch", "finally",
    "import", "package", "private", "public", "internal", "override", "suspend",
    "def", "lambda", "async", "await", "from", "as", "with", "yield", "pass", "None",
    "True", "False", "function", "const", "let", "export", "default", "new", "this",
    "true", "false", "null", "void", "int", "float", "double", "boolean", "String",
    "select", "where", "insert", "update", "delete", "create", "table", "into", "values"
)

private val CODE_TOKEN_REGEX = Regex(
    "(//[^\\n]*|#[^\\n]*)|(/\\*[\\s\\S]*?\\*/)|(\"\"\"[\\s\\S]*?\"\"\"|\"(?:\\\\.|[^\"\\\\])*\"|'(?:\\\\.|[^'\\\\])*')|(\\b\\d+(?:\\.\\d+)?\\b)|(@[A-Za-z_][A-Za-z0-9_]*)|(\\b[A-Za-z_][A-Za-z0-9_]*\\b)(?=\\s*\\()|(\\b[A-Z][A-Za-z0-9_]*\\b)|(\\b[a-zA-Z_][A-Za-z0-9_]*\\b)"
)

private fun highlightCode(code: String, language: String): AnnotatedString = buildAnnotatedString {
    var cursor = 0
    val isPythonOrShell = language.lowercase() in setOf("python", "py", "bash", "sh", "yaml", "yml", "ruby")
    for (match in CODE_TOKEN_REGEX.findAll(code)) {
        if (match.range.first > cursor) {
            append(code.substring(cursor, match.range.first))
        }
        val tok = match.value
        val style = when {
            (match.groups[1] != null && (tok.startsWith("//") || isPythonOrShell)) || match.groups[2] != null ->
                SpanStyle(color = SyntaxCommentDark, fontStyle = FontStyle.Italic)
            match.groups[3] != null ->
                SpanStyle(color = SyntaxStringDark)
            match.groups[4] != null ->
                SpanStyle(color = SyntaxNumberDark)
            match.groups[5] != null ->
                SpanStyle(color = SyntaxNumberDark)
            match.groups[6] != null && tok !in CODE_KEYWORDS ->
                SpanStyle(color = SyntaxFunctionDark)
            match.groups[7] != null && tok !in CODE_KEYWORDS ->
                SpanStyle(color = SyntaxTypeDark)
            match.groups[8] != null && tok in CODE_KEYWORDS ->
                SpanStyle(color = SyntaxKeywordDark, fontWeight = FontWeight.Medium)
            else -> null
        }
        if (style != null) {
            pushStyle(style)
            append(tok)
            pop()
        } else {
            append(tok)
        }
        cursor = match.range.last + 1
    }
    if (cursor < code.length) {
        append(code.substring(cursor))
    }
}
