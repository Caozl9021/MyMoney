package io.github.mymoney.ui.design

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal sealed interface MarkdownBlock {
    data class Heading(val level: Int, val text: String) : MarkdownBlock
    data class BulletItem(val marker: String?, val text: String) : MarkdownBlock
    data object Divider : MarkdownBlock
    data class Paragraph(val text: String) : MarkdownBlock
}

internal fun parseMarkdownBlocks(raw: String): List<MarkdownBlock> {
    if (raw.isBlank()) return emptyList()
    val blocks = mutableListOf<MarkdownBlock>()
    val paragraphBuffer = StringBuilder()

    fun flushParagraph() {
        val text = paragraphBuffer.toString().trim()
        if (text.isNotEmpty()) blocks += MarkdownBlock.Paragraph(text)
        paragraphBuffer.setLength(0)
    }

    val orderedRegex = Regex("""^(\d+\.)\s+(.+)$""")
    val headingRegex = Regex("""^(#{1,4})\s+(.+)$""")
    val dividerRegex = Regex("""^([-*_])\1{2,}$""")

    raw.replace("\r\n", "\n").lineSequence().forEach { line ->
        val trimmed = line.trim()
        when {
            trimmed.isEmpty() -> flushParagraph()
            dividerRegex.matches(trimmed) -> {
                flushParagraph()
                blocks += MarkdownBlock.Divider
            }
            headingRegex.matches(trimmed) -> {
                flushParagraph()
                val m = headingRegex.matchEntire(trimmed)!!
                blocks += MarkdownBlock.Heading(m.groupValues[1].length, m.groupValues[2].trim())
            }
            trimmed.startsWith("- ") || trimmed.startsWith("* ") || trimmed.startsWith("+ ") -> {
                flushParagraph()
                blocks += MarkdownBlock.BulletItem(null, trimmed.drop(2).trim())
            }
            orderedRegex.matches(trimmed) -> {
                flushParagraph()
                val m = orderedRegex.matchEntire(trimmed)!!
                blocks += MarkdownBlock.BulletItem(m.groupValues[1], m.groupValues[2].trim())
            }
            else -> {
                if (paragraphBuffer.isNotEmpty()) paragraphBuffer.append(' ')
                paragraphBuffer.append(trimmed)
            }
        }
    }
    flushParagraph()
    return blocks
}

private val INLINE_TOKEN_REGEX = Regex(
    """(\*\*[^*\n]+\*\*)|(``[^`\n]+``)|(`[^`\n]+`)|(\[[^\]\n]+\]\(https?://[^)\s]+\))|(\*[^*\n]+\*)""",
)

internal fun buildMarkdownInlineText(
    text: String,
    accentColor: Color,
    codeBgColor: Color,
    codeTextColor: Color,
): AnnotatedString = buildAnnotatedString {
    var cursor = 0
    for (match in INLINE_TOKEN_REGEX.findAll(text)) {
        if (match.range.first > cursor) {
            append(text.substring(cursor, match.range.first))
        }
        val token = match.value
        when {
            token.startsWith("**") && token.endsWith("**") && token.length > 4 -> {
                withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) {
                    append(token.substring(2, token.length - 2))
                }
            }
            token.startsWith("``") && token.endsWith("``") && token.length > 4 -> {
                val inner = token.substring(2, token.length - 2).trim()
                withStyle(
                    SpanStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        color = codeTextColor,
                        background = codeBgColor,
                    ),
                ) {
                    append(" $inner ")
                }
            }
            token.startsWith("`") && token.endsWith("`") && token.length > 2 -> {
                withStyle(
                    SpanStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        color = codeTextColor,
                        background = codeBgColor,
                    ),
                ) {
                    append(" ${token.substring(1, token.length - 1)} ")
                }
            }
            token.startsWith("[") -> {
                val closeBracket = token.indexOf("](")
                if (closeBracket > 1 && token.endsWith(")")) {
                    val label = token.substring(1, closeBracket)
                    val url = token.substring(closeBracket + 2, token.length - 1)
                    withLink(
                        LinkAnnotation.Url(
                            url = url,
                            styles = TextLinkStyles(
                                style = SpanStyle(
                                    color = accentColor,
                                    textDecoration = TextDecoration.Underline,
                                    fontWeight = FontWeight.Medium,
                                ),
                            ),
                        ),
                    ) {
                        append(label)
                    }
                } else {
                    append(token)
                }
            }
            token.startsWith("*") && token.endsWith("*") && token.length > 2 -> {
                withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                    append(token.substring(1, token.length - 1))
                }
            }
            else -> append(token)
        }
        cursor = match.range.last + 1
    }
    if (cursor < text.length) {
        append(text.substring(cursor))
    }
}

/** 轻量更新日志 Markdown 渲染器：支持标题、有序/无序列表、分割线与行内加粗/代码/链接。 */
@Composable
fun MarkdownNotesText(
    markdown: String,
    modifier: Modifier = Modifier,
) {
    val palette = LocalAbPalette.current
    val blocks = remember(markdown) { parseMarkdownBlocks(markdown) }
    val codeBg = palette.fill
    val codeText = palette.label

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        blocks.forEachIndexed { idx, block ->
            when (block) {
                is MarkdownBlock.Heading -> {
                    val topPad = if (idx == 0) 0.dp else 4.dp
                    val style = when {
                        block.level <= 2 -> TextStyle(
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.label,
                        )
                        else -> TextStyle(
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.label,
                        )
                    }
                    Text(
                        text = buildMarkdownInlineText(block.text, palette.accent, codeBg, codeText),
                        style = style,
                        modifier = Modifier.padding(top = topPad),
                    )
                }
                is MarkdownBlock.BulletItem -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Box(
                            modifier = Modifier.widthIn(min = 16.dp),
                            contentAlignment = Alignment.TopCenter,
                        ) {
                            if (block.marker != null) {
                                Text(
                                    text = block.marker,
                                    style = TextStyle(
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = palette.accent,
                                        fontFeatureSettings = "tnum",
                                    ),
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .padding(top = 7.dp)
                                        .size(5.dp)
                                        .clip(CircleShape)
                                        .background(palette.accent),
                                )
                            }
                        }
                        Text(
                            text = buildMarkdownInlineText(block.text, palette.accent, codeBg, codeText),
                            style = TextStyle(
                                fontSize = 13.5.sp,
                                lineHeight = 20.sp,
                                color = palette.label,
                            ),
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                is MarkdownBlock.Divider -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp)
                            .height(1.dp)
                            .background(palette.separator),
                    )
                }
                is MarkdownBlock.Paragraph -> {
                    Text(
                        text = buildMarkdownInlineText(block.text, palette.accent, codeBg, codeText),
                        style = TextStyle(
                            fontSize = 13.5.sp,
                            lineHeight = 20.sp,
                            color = palette.secondaryLabel,
                        ),
                    )
                }
            }
        }
    }
}
