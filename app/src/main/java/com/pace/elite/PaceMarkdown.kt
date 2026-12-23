package com.pace.elite

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * Lightweight Markdown renderer for AI coach replies.
 * Supports headings, paragraphs, bold/italic, inline code, fenced code blocks, bullet/ordered
 * lists, blockquotes and horizontal rules. Unknown syntax falls back to readable plain text.
 */
@Composable
internal fun PaceMarkdownText(
    text: String,
    dark: Boolean,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    style: TextStyle = PaceT.Body15
) {
    val c = MiuixTheme.colorScheme
    val bodyColor = if (color == Color.Unspecified) c.onBackground else color
    val blocks = remember(text) { parseMarkdownBlocks(text) }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(7.dp)) {
        blocks.forEach { block ->
            when (block) {
                is MdBlock.Heading -> Text(
                    inlineMarkdown(block.text, dark), color = PaceN.display(dark),
                    style = style.copy(fontWeight = FontWeight.Medium), modifier = Modifier.fillMaxWidth()
                )
                is MdBlock.Paragraph -> Text(
                    inlineMarkdown(block.text, dark), color = bodyColor, style = style,
                    modifier = Modifier.fillMaxWidth()
                )
                is MdBlock.ListItem -> Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                    Text(
                        if (block.ordered) "${block.index}." else "·",
                        color = c.onBackgroundVariant, style = PaceT.Meta,
                        modifier = Modifier.width(22.dp).padding(top = 2.dp), maxLines = 1
                    )
                    Text(
                        inlineMarkdown(block.text, dark), color = bodyColor, style = style,
                        modifier = Modifier.weight(1f)
                    )
                }
                is MdBlock.Quote -> Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                    Box(Modifier.width(2.dp).heightIn(min = 20.dp).background(PaceN.borderVisible(dark)))
                    Spacer(Modifier.width(10.dp))
                    Text(
                        inlineMarkdown(block.text, dark), color = c.onBackgroundVariant, style = style,
                        modifier = Modifier.weight(1f)
                    )
                }
                is MdBlock.Code -> {
                    val shape = RoundedCornerShape(PaceN.ControlRadius)
                    Box(
                        Modifier.fillMaxWidth().clip(shape).background(PaceN.raised(dark))
                            .border(1.dp, PaceN.border(dark), shape)
                            .horizontalScroll(rememberScrollState()).padding(10.dp)
                    ) {
                        Text(
                            block.text, color = bodyColor,
                            style = PaceT.Meta.copy(fontSize = 11.sp, lineHeight = 17.sp),
                            softWrap = false, maxLines = Int.MAX_VALUE
                        )
                    }
                }
                MdBlock.Rule -> PaceHairline(dark, Modifier.padding(vertical = 2.dp))
            }
        }
    }
}

private sealed interface MdBlock {
    data class Heading(val text: String) : MdBlock
    data class Paragraph(val text: String) : MdBlock
    data class ListItem(val text: String, val ordered: Boolean = false, val index: Int = 0) : MdBlock
    data class Quote(val text: String) : MdBlock
    data class Code(val text: String) : MdBlock
    data object Rule : MdBlock
}

private fun parseMarkdownBlocks(raw: String): List<MdBlock> {
    val lines = raw.replace("\r\n", "\n").replace('\r', '\n').split('\n')
    val blocks = mutableListOf<MdBlock>()
    val paragraph = StringBuilder()
    val code = StringBuilder()
    var inCode = false

    fun flushParagraph() {
        if (paragraph.isNotBlank()) {
            blocks += MdBlock.Paragraph(paragraph.toString().trim())
            paragraph.setLength(0)
        }
    }

    for (line in lines) {
        val trimmed = line.trim()
        if (inCode) {
            if (trimmed.startsWith("```")) {
                blocks += MdBlock.Code(code.toString().trimEnd())
                code.setLength(0)
                inCode = false
            } else {
                if (code.isNotEmpty()) code.append('\n')
                code.append(line)
            }
            continue
        }
        if (trimmed.startsWith("```")) {
            flushParagraph()
            code.setLength(0)
            inCode = true
            continue
        }
        when {
            trimmed.isEmpty() -> flushParagraph()
            trimmed.startsWith("#") -> {
                val heading = trimmed.trimStart('#').trim()
                if (heading.isNotEmpty()) {
                    flushParagraph()
                    blocks += MdBlock.Heading(heading)
                }
            }
            trimmed.length >= 3 && trimmed.all { it in "-*_ " } && trimmed.any { it in "-*_" } -> {
                flushParagraph()
                blocks += MdBlock.Rule
            }
            trimmed.startsWith(">") -> {
                flushParagraph()
                blocks += MdBlock.Quote(trimmed.removePrefix(">").trimStart())
            }
            trimmed.startsWith("- ") || trimmed.startsWith("* ") || trimmed.startsWith("+ ") || trimmed.startsWith("• ") -> {
                flushParagraph()
                blocks += MdBlock.ListItem(trimmed.drop(2).trim())
            }
            else -> {
                val ordered = Regex("""^(\d+)[.)]\s+(.+)$""").find(trimmed)
                if (ordered != null) {
                    flushParagraph()
                    blocks += MdBlock.ListItem(
                        ordered.groupValues[2].trim(),
                        ordered = true,
                        index = ordered.groupValues[1].toIntOrNull() ?: 1
                    )
                } else {
                    if (paragraph.isNotEmpty()) paragraph.append('\n')
                    paragraph.append(line.trimEnd())
                }
            }
        }
    }
    if (inCode && code.isNotEmpty()) blocks += MdBlock.Code(code.toString().trimEnd())
    flushParagraph()
    return blocks.ifEmpty { listOf(MdBlock.Paragraph(raw.trim())) }
}

private fun inlineMarkdown(text: String, dark: Boolean): AnnotatedString = buildAnnotatedString {
    val display = PaceN.display(dark)
    val codeBg = PaceN.raised(dark)
    var i = 0
    while (i < text.length) {
        val rest = text.substring(i)
        when {
            rest.startsWith("**") || rest.startsWith("__") -> {
                val marker = rest.take(2)
                val end = text.indexOf(marker, i + 2)
                if (end > i + 2) {
                    withStyle(SpanStyle(fontWeight = FontWeight.Medium, color = display)) {
                        append(text.substring(i + 2, end))
                    }
                    i = end + 2
                } else {
                    append(text[i]); i++
                }
            }
            rest.startsWith("`") -> {
                val end = text.indexOf('`', i + 1)
                if (end > i + 1) {
                    withStyle(SpanStyle(fontFamily = SpaceMono, background = codeBg, color = display)) {
                        append(text.substring(i + 1, end))
                    }
                    i = end + 1
                } else {
                    append(text[i]); i++
                }
            }
            rest.startsWith("*") && !rest.startsWith("**") -> {
                val end = text.indexOf('*', i + 1)
                if (end > i + 1) {
                    withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                        append(text.substring(i + 1, end))
                    }
                    i = end + 1
                } else {
                    append(text[i]); i++
                }
            }
            rest.startsWith("[") -> {
                val closeLabel = text.indexOf(']', i + 1)
                if (closeLabel > i + 1 && closeLabel + 1 < text.length && text[closeLabel + 1] == '(') {
                    val closeUrl = text.indexOf(')', closeLabel + 2)
                    if (closeUrl > closeLabel + 2) {
                        withStyle(SpanStyle(color = display, textDecoration = TextDecoration.Underline)) {
                            append(text.substring(i + 1, closeLabel))
                        }
                        i = closeUrl + 1
                    } else {
                        append(text[i]); i++
                    }
                } else {
                    append(text[i]); i++
                }
            }
            else -> {
                append(text[i]); i++
            }
        }
    }
}
