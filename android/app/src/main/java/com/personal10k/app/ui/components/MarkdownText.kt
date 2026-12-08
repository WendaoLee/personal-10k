package com.personal10k.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personal10k.app.ui.theme.LocalP10kPalette
import com.personal10k.app.ui.theme.P10kPalette

private sealed interface MdBlock {
    data class Heading(val level: Int, val text: String) : MdBlock
    data class Paragraph(val text: String) : MdBlock
    data class BulletItem(val indent: Int, val text: String) : MdBlock
    data class OrderedItem(val indent: Int, val marker: String, val text: String) : MdBlock
    data class Blockquote(val lines: List<String>) : MdBlock
    data class CodeBlock(val language: String, val code: String) : MdBlock
    data class Table(
        val headers: List<String>,
        val alignments: List<TextAlign>,
        val rows: List<List<String>>
    ) : MdBlock
    data object Divider : MdBlock
}

@Composable
fun MarkdownText(
    markdown: String,
    modifier: Modifier = Modifier,
    textColor: Color = LocalP10kPalette.current.ink,
    selectable: Boolean = true,
    onOpenUrl: ((String) -> Unit)? = null
) {
    val palette = LocalP10kPalette.current
    val blocks = remember(markdown) { parseMarkdownBlocks(markdown) }

    val content: @Composable () -> Unit = {
        Column(
            modifier = modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            blocks.forEach { block ->
                when (block) {
                    is MdBlock.Heading -> {
                        val size = when (block.level) {
                            1 -> 18.5.sp
                            2 -> 17.sp
                            3 -> 15.5.sp
                            else -> 14.5.sp
                        }
                        val annotated = remember(block.text, palette, textColor) {
                            parseInlineMarkdown(block.text, palette, textColor, onOpenUrl)
                        }
                        Text(
                            text = annotated,
                            style = TextStyle(
                                fontSize = size,
                                fontWeight = FontWeight.Bold,
                                lineHeight = size * 1.38f,
                                color = textColor,
                                fontFeatureSettings = "tnum"
                            ),
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }

                    is MdBlock.Paragraph -> {
                        val annotated = remember(block.text, palette, textColor) {
                            parseInlineMarkdown(block.text, palette, textColor, onOpenUrl)
                        }
                        Text(
                            text = annotated,
                            style = TextStyle(
                                fontSize = 15.sp,
                                lineHeight = 22.5.sp,
                                color = textColor,
                                fontFeatureSettings = "tnum"
                            )
                        )
                    }

                    is MdBlock.BulletItem -> {
                        val annotated = remember(block.text, palette, textColor) {
                            parseInlineMarkdown(block.text, palette, textColor, onOpenUrl)
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = (block.indent * 14).dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Text(
                                text = "•",
                                fontSize = 15.sp,
                                lineHeight = 22.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.accent,
                                modifier = Modifier.width(16.dp)
                            )
                            Text(
                                text = annotated,
                                style = TextStyle(
                                    fontSize = 15.sp,
                                    lineHeight = 22.5.sp,
                                    color = textColor,
                                    fontFeatureSettings = "tnum"
                                ),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    is MdBlock.OrderedItem -> {
                        val annotated = remember(block.text, palette, textColor) {
                            parseInlineMarkdown(block.text, palette, textColor, onOpenUrl)
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = (block.indent * 14).dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Text(
                                text = block.marker,
                                style = TextStyle(
                                    fontSize = 14.5.sp,
                                    lineHeight = 22.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = palette.accent,
                                modifier = Modifier.widthIn(min = 22.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = annotated,
                                style = TextStyle(
                                    fontSize = 15.sp,
                                    lineHeight = 22.5.sp,
                                    color = textColor,
                                    fontFeatureSettings = "tnum"
                                ),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    is MdBlock.Blockquote -> {
                        val joined = block.lines.joinToString("\n")
                        val annotated = remember(joined, palette) {
                            parseInlineMarkdown(joined, palette, palette.ink2, onOpenUrl)
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min)
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.surfaceAlt)
                                .padding(vertical = 8.dp, horizontal = 10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(palette.accent.copy(alpha = 0.7f))
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = annotated,
                                style = TextStyle(
                                    fontSize = 14.sp,
                                    lineHeight = 21.sp,
                                    color = palette.ink2,
                                    fontFeatureSettings = "tnum"
                                ),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    is MdBlock.CodeBlock -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(palette.canvas)
                                .border(0.5.dp, palette.border, RoundedCornerShape(12.dp))
                        ) {
                            if (block.language.isNotBlank()) {
                                Text(
                                    text = block.language,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = palette.ink3,
                                    modifier = Modifier.padding(start = 12.dp, top = 8.dp, end = 12.dp)
                                )
                            }
                            Text(
                                text = block.code,
                                style = TextStyle(
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 12.5.sp,
                                    lineHeight = 18.5.sp,
                                    color = palette.ink
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                            )
                        }
                    }

                    is MdBlock.Table -> {
                        MarkdownTable(
                            table = block,
                            palette = palette,
                            textColor = textColor,
                            onOpenUrl = onOpenUrl
                        )
                    }

                    MdBlock.Divider -> {
                        HorizontalDivider(
                            thickness = 0.5.dp,
                            color = palette.border,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }

    if (selectable) {
        SelectionContainer { content() }
    } else {
        content()
    }
}

@Composable
private fun MarkdownTable(
    table: MdBlock.Table,
    palette: P10kPalette,
    textColor: Color,
    onOpenUrl: ((String) -> Unit)?
) {
    val colCount = maxOf(table.headers.size, table.rows.maxOfOrNull { it.size } ?: 0)
    if (colCount == 0) return

    // Estimate crisp balanced column widths based on character count so numbers never wrap awkwardly
    val colWidths = remember(table) {
        (0 until colCount).map { c ->
            val maxChars = maxOf(
                displayWidthUnits(table.headers.getOrNull(c).orEmpty()),
                table.rows.maxOfOrNull { row -> displayWidthUnits(row.getOrNull(c).orEmpty()) } ?: 4
            )
            (maxChars * 8.2f + 20f).coerceIn(64f, 196f).dp
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (palette.isDark) Color(0xFF17171A) else Color(0xFFFAFAFC))
            .border(0.5.dp, palette.border.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
            .horizontalScroll(rememberScrollState())
    ) {
        Column {
            // Header row
            Row(
                modifier = Modifier
                    .background(if (palette.isDark) Color(0xFF202024) else Color(0xFFF3F4F6))
                    .padding(vertical = 8.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                for (c in 0 until colCount) {
                    val cellText = table.headers.getOrNull(c).orEmpty()
                    val align = table.alignments.getOrNull(c) ?: TextAlign.Start
                    Text(
                        text = parseInlineMarkdown(cellText, palette, palette.ink2, onOpenUrl),
                        style = TextStyle(
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            lineHeight = 17.sp,
                            color = palette.ink2,
                            textAlign = align,
                            fontFeatureSettings = "tnum"
                        ),
                        modifier = Modifier
                            .width(colWidths[c])
                            .padding(horizontal = 8.dp)
                    )
                }
            }
            HorizontalDivider(thickness = 0.5.dp, color = palette.border)

            // Data rows
            table.rows.forEachIndexed { rIdx, row ->
                Row(
                    modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    for (c in 0 until colCount) {
                        val cellText = row.getOrNull(c).orEmpty()
                        val inferredNumeric = isLikelyNumberCell(cellText)
                        val align = table.alignments.getOrNull(c)?.takeIf { it != TextAlign.Start }
                            ?: if (inferredNumeric) TextAlign.End else TextAlign.Start
                        Text(
                            text = parseInlineMarkdown(cellText, palette, textColor, onOpenUrl),
                            style = TextStyle(
                                fontSize = 13.sp,
                                lineHeight = 18.sp,
                                color = textColor,
                                textAlign = align,
                                fontFeatureSettings = "tnum"
                            ),
                            modifier = Modifier
                                .width(colWidths[c])
                                .padding(horizontal = 8.dp)
                        )
                    }
                }
                if (rIdx != table.rows.lastIndex) {
                    HorizontalDivider(thickness = 0.5.dp, color = palette.border.copy(alpha = 0.65f))
                }
            }
        }
    }
}

private fun displayWidthUnits(text: String): Int {
    val clean = text.replace(Regex("[*_`~]"), "")
    var units = 0
    for (ch in clean) {
        units += if (ch.code > 127) 2 else 1
    }
    return units.coerceAtLeast(3)
}

private fun isLikelyNumberCell(raw: String): Boolean {
    val t = raw.replace(Regex("[*_`~\\s]"), "")
    if (t.isEmpty()) return false
    return Regex("^[+-]?[¥$€£]?[0-9,]+(\\.[0-9]+)?[%元万]?$").matches(t)
}

private fun parseMarkdownBlocks(raw: String): List<MdBlock> {
    val lines = raw.replace("\r\n", "\n").split("\n")
    val out = mutableListOf<MdBlock>()
    var i = 0

    while (i < lines.size) {
        val line = lines[i]
        val trimmed = line.trim()

        if (trimmed.isEmpty()) {
            i++
            continue
        }

        // Fenced code block
        if (trimmed.startsWith("```")) {
            val lang = trimmed.removePrefix("```").trim()
            val buf = StringBuilder()
            i++
            while (i < lines.size && !lines[i].trim().startsWith("```")) {
                if (buf.isNotEmpty()) buf.append('\n')
                buf.append(lines[i])
                i++
            }
            if (i < lines.size && lines[i].trim().startsWith("```")) i++
            out.add(MdBlock.CodeBlock(language = lang, code = buf.toString()))
            continue
        }

        // Horizontal rule
        if (Regex("^([-*_]\\s*){3,}$").matches(trimmed)) {
            out.add(MdBlock.Divider)
            i++
            continue
        }

        // Heading (# to ######)
        val headingMatch = Regex("^(#{1,6})\\s+(.+)$").find(trimmed)
        if (headingMatch != null) {
            out.add(MdBlock.Heading(headingMatch.groupValues[1].length, headingMatch.groupValues[2].trim()))
            i++
            continue
        }

        // Table (header line with | and separator line with ---)
        if (trimmed.contains("|") && i + 1 < lines.size && isTableSeparatorLine(lines[i + 1])) {
            val headers = splitTableRow(trimmed)
            val alignments = parseTableAlignments(lines[i + 1])
            i += 2
            val rows = mutableListOf<List<String>>()
            while (i < lines.size) {
                val rTrim = lines[i].trim()
                if (rTrim.isEmpty() || !rTrim.contains("|")) break
                rows.add(splitTableRow(rTrim))
                i++
            }
            out.add(MdBlock.Table(headers = headers, alignments = alignments, rows = rows))
            continue
        }

        // Blockquote
        if (trimmed.startsWith(">")) {
            val quoteLines = mutableListOf<String>()
            while (i < lines.size && lines[i].trim().startsWith(">")) {
                quoteLines.add(lines[i].trim().removePrefix(">").trimStart())
                i++
            }
            out.add(MdBlock.Blockquote(quoteLines))
            continue
        }

        // Bullet list item
        val bulletMatch = Regex("^(\\s*)[-*+•]\\s+(.+)$").find(line)
        if (bulletMatch != null) {
            val indent = (bulletMatch.groupValues[1].length / 2).coerceAtMost(3)
            out.add(MdBlock.BulletItem(indent = indent, text = bulletMatch.groupValues[2].trim()))
            i++
            continue
        }

        // Ordered list item
        val orderedMatch = Regex("^(\\s*)(\\d+\\.)\\s+(.+)$").find(line)
        if (orderedMatch != null) {
            val indent = (orderedMatch.groupValues[1].length / 2).coerceAtMost(3)
            out.add(
                MdBlock.OrderedItem(
                    indent = indent,
                    marker = orderedMatch.groupValues[2],
                    text = orderedMatch.groupValues[3].trim()
                )
            )
            i++
            continue
        }

        // Paragraph: merge consecutive plain lines
        val para = StringBuilder(trimmed)
        i++
        while (i < lines.size) {
            val next = lines[i]
            val nTrim = next.trim()
            if (nTrim.isEmpty() ||
                nTrim.startsWith("```") ||
                nTrim.startsWith("#") ||
                nTrim.startsWith(">") ||
                Regex("^([-*_]\\s*){3,}$").matches(nTrim) ||
                Regex("^\\s*[-*+•]\\s+").containsMatchIn(next) ||
                Regex("^\\s*\\d+\\.\\s+").containsMatchIn(next) ||
                (nTrim.contains("|") && i + 1 < lines.size && isTableSeparatorLine(lines[i + 1]))
            ) {
                break
            }
            para.append('\n').append(nTrim)
            i++
        }
        out.add(MdBlock.Paragraph(para.toString()))
    }

    return out
}

private fun isTableSeparatorLine(line: String): Boolean {
    val t = line.trim().trim('|').trim()
    if (!t.contains("-")) return false
    val parts = t.split("|")
    return parts.isNotEmpty() && parts.all { Regex("^:?-{2,}:?$").matches(it.trim()) }
}

private fun parseTableAlignments(line: String): List<TextAlign> {
    return line.trim().trim('|').split("|").map { cell ->
        val c = cell.trim()
        when {
            c.startsWith(":") && c.endsWith(":") -> TextAlign.Center
            c.endsWith(":") -> TextAlign.End
            else -> TextAlign.Start
        }
    }
}

private fun splitTableRow(line: String): List<String> {
    val trimmed = line.trim().removePrefix("|").removeSuffix("|")
    return trimmed.split("|").map { it.trim() }
}

private val INLINE_TOKEN_REGEX = Regex(
    """(`[^`\n]+`)|(\[([^\]\n]+)\]\((https?://[^)\s]+)\))|(\*\*([^*\n]+?)\*\*)|(__([^_\n]+?)__)|(~~([^~\n]+?)~~)|(\*([^*\n]+?)\*)"""
)

private fun parseInlineMarkdown(
    text: String,
    palette: P10kPalette,
    baseColor: Color,
    onOpenUrl: ((String) -> Unit)?
): AnnotatedString {
    return buildAnnotatedString {
        var cursor = 0
        for (match in INLINE_TOKEN_REGEX.findAll(text)) {
            if (match.range.first > cursor) {
                append(text.substring(cursor, match.range.first))
            }
            val code = match.groups[1]?.value
            val linkText = match.groups[3]?.value
            val linkUrl = match.groups[4]?.value
            val boldStar = match.groups[6]?.value
            val boldUnder = match.groups[8]?.value
            val strike = match.groups[10]?.value
            val italic = match.groups[12]?.value

            when {
                code != null -> {
                    withStyle(
                        SpanStyle(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 13.sp,
                            color = palette.accent,
                            background = palette.accentSoft
                        )
                    ) {
                        append(" ${code.removeSurrounding("`")} ")
                    }
                }
                linkText != null && linkUrl != null -> {
                    val styles = TextLinkStyles(
                        style = SpanStyle(
                            color = palette.accent,
                            fontWeight = FontWeight.Medium,
                            textDecoration = TextDecoration.Underline
                        )
                    )
                    if (onOpenUrl != null) {
                        withLink(LinkAnnotation.Clickable(tag = linkUrl, styles = styles) { onOpenUrl(linkUrl) }) {
                            append(linkText)
                        }
                    } else {
                        withLink(LinkAnnotation.Url(url = linkUrl, styles = styles)) {
                            append(linkText)
                        }
                    }
                }
                boldStar != null || boldUnder != null -> {
                    withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = baseColor)) {
                        append(boldStar ?: boldUnder.orEmpty())
                    }
                }
                strike != null -> {
                    withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough, color = palette.ink3)) {
                        append(strike)
                    }
                }
                italic != null -> {
                    withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                        append(italic)
                    }
                }
                else -> append(match.value)
            }
            cursor = match.range.last + 1
        }
        if (cursor < text.length) {
            append(text.substring(cursor))
        }
    }
}
