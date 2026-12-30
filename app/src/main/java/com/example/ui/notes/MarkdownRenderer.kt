package com.example.ui.notes

import android.net.Uri
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.ParagraphStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

val HEADING_REGEX = Regex("""^(#{1,3})\s+(.*)$""")
val CHECKBOX_REGEX = Regex("""^(\s*)(?:[-*+]\s+)?\[([ xX])]\s?(.*)$""")
val BULLET_REGEX = Regex("""^(\s*)([-*+•])\s+(.*)$""")
val ORDERED_REGEX = Regex("""^(\s*)(\d+\.)\s+(.*)$""")

private val MARKDOWN_LINK_REGEX = Regex("""^\[([^\]\n]+)]\(([^)\s]+)\)$""")
private val TRAILING_URL_PUNCTUATION = charArrayOf('.', ',', ';', ':', '!', '?', '\'', '"')

// Combined inline token regex: [label](url), bare http(s)/www URLs, ***bold italic***, **bold**, __underline__, *italic*, _italic_, `code`
private val INLINE_TOKEN_REGEX = Regex(
    """(\[[^\]\n]+]\((?:https?://|www\.)[^)\s]+\)|(?:https?://|www\.)[^\s<>\[\](){}]+|\*\*\*[^*\n]+\*\*\*|\*\*[^*\n]+\*\*|__[^_\n]+__|\*[^*\n]+\*|_[^_\n]+_|`[^`\n]+`)""",
    RegexOption.IGNORE_CASE,
)

private fun isBareUrlToken(token: String): Boolean {
    return token.startsWith("http://", ignoreCase = true) ||
        token.startsWith("https://", ignoreCase = true) ||
        token.startsWith("www.", ignoreCase = true)
}

private fun splitTrailingUrlPunctuation(rawUrl: String): Pair<String, String> {
    var end = rawUrl.length
    while (end > 0 && rawUrl[end - 1] in TRAILING_URL_PUNCTUATION) {
        end--
    }
    return rawUrl.substring(0, end) to rawUrl.substring(end)
}

private fun normalizeWebUrl(raw: String): String? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null
    val withScheme = if (trimmed.startsWith("www.", ignoreCase = true)) {
        "https://$trimmed"
    } else {
        trimmed
    }
    val uri = runCatching { Uri.parse(withScheme) }.getOrNull() ?: return null
    val scheme = uri.scheme?.lowercase(Locale.US) ?: return null
    if (scheme != "http" && scheme != "https") return null
    if (uri.host.isNullOrBlank()) return null
    return withScheme
}

data class EditorCheckboxAnchor(
    val lineIndex: Int,
    val isChecked: Boolean,
    val transformedStartOffset: Int,
    val rawLineStart: Int,
)

sealed interface MarkdownBlock {
    val lineIndex: Int

    data class Heading(
        override val lineIndex: Int,
        val level: Int,
        val text: String,
    ) : MarkdownBlock

    data class Checkbox(
        override val lineIndex: Int,
        val indentLevel: Int,
        val isChecked: Boolean,
        val text: String,
    ) : MarkdownBlock

    data class Bullet(
        override val lineIndex: Int,
        val indentLevel: Int,
        val text: String,
    ) : MarkdownBlock

    data class Ordered(
        override val lineIndex: Int,
        val indentLevel: Int,
        val numberPrefix: String,
        val text: String,
    ) : MarkdownBlock

    data class Paragraph(
        override val lineIndex: Int,
        val text: String,
    ) : MarkdownBlock
}

fun parseMarkdownBlocks(markdown: String): List<MarkdownBlock> {
    if (markdown.isEmpty()) return emptyList()
    return markdown.split("\n").mapIndexed { index, rawLine ->
        val headingMatch = HEADING_REGEX.matchEntire(rawLine)
        val checkboxMatch = CHECKBOX_REGEX.matchEntire(rawLine)
        val bulletMatch = BULLET_REGEX.matchEntire(rawLine)
        val orderedMatch = ORDERED_REGEX.matchEntire(rawLine)

        when {
            headingMatch != null -> MarkdownBlock.Heading(
                lineIndex = index,
                level = headingMatch.groupValues[1].length,
                text = headingMatch.groupValues[2],
            )
            checkboxMatch != null -> MarkdownBlock.Checkbox(
                lineIndex = index,
                indentLevel = (checkboxMatch.groupValues[1].length / 2).coerceAtMost(3),
                isChecked = checkboxMatch.groupValues[2].equals("x", ignoreCase = true),
                text = checkboxMatch.groupValues[3],
            )
            bulletMatch != null -> MarkdownBlock.Bullet(
                lineIndex = index,
                indentLevel = (bulletMatch.groupValues[1].length / 2).coerceAtMost(3),
                text = bulletMatch.groupValues[3],
            )
            orderedMatch != null -> MarkdownBlock.Ordered(
                lineIndex = index,
                indentLevel = (orderedMatch.groupValues[1].length / 2).coerceAtMost(3),
                numberPrefix = orderedMatch.groupValues[2],
                text = orderedMatch.groupValues[3],
            )
            else -> MarkdownBlock.Paragraph(
                lineIndex = index,
                text = rawLine,
            )
        }
    }
}

fun toggleMarkdownCheckboxAtLine(markdown: String, lineIndex: Int): String {
    val lines = markdown.split("\n").toMutableList()
    if (lineIndex !in lines.indices) return markdown
    val line = lines[lineIndex]
    val toggleRegex = Regex("""^(\s*(?:[-*+]\s+)?)\[([ xX])](\s?.*)$""")
    val match = toggleRegex.matchEntire(line) ?: return markdown
    val prefix = match.groupValues[1]
    val wasChecked = match.groupValues[2].equals("x", ignoreCase = true)
    val rest = match.groupValues[3]
    val newMark = if (wasChecked) " " else "x"
    lines[lineIndex] = "$prefix[$newMark]$rest"
    return lines.joinToString("\n")
}

fun parseMarkdownInlineAnnotatedString(
    text: String,
    textColor: Color,
    accentColor: Color,
    codeBackgroundColor: Color = accentColor.copy(alpha = 0.12f),
    baseWeight: FontWeight? = null,
    boldWeight: FontWeight = FontWeight.Bold,
    baseDecoration: TextDecoration? = null,
    enableLinks: Boolean = false,
    onOpenUrl: ((String) -> Unit)? = null,
): AnnotatedString {
    if (text.isEmpty()) return AnnotatedString("")
    return buildAnnotatedString {
        appendInlineMarkdown(
            text = text,
            textColor = textColor,
            accentColor = accentColor,
            codeBackgroundColor = codeBackgroundColor,
            baseWeight = baseWeight,
            boldWeight = boldWeight,
            baseDecoration = baseDecoration,
            enableLinks = enableLinks,
            onOpenUrl = onOpenUrl,
        )
    }
}

fun parseMarkdownAnnotatedString(
    markdown: String,
    textColor: Color,
    accentColor: Color,
    codeBackgroundColor: Color = accentColor.copy(alpha = 0.12f),
    checkedColor: Color = textColor.copy(alpha = 0.55f),
): AnnotatedString {
    if (markdown.isEmpty()) return AnnotatedString("")
    val lines = markdown.split("\n")

    return buildAnnotatedString {
        lines.forEachIndexed { index, rawLine ->
            val headingMatch = HEADING_REGEX.matchEntire(rawLine)
            val checkboxMatch = CHECKBOX_REGEX.matchEntire(rawLine)
            val bulletMatch = BULLET_REGEX.matchEntire(rawLine)
            val orderedMatch = ORDERED_REGEX.matchEntire(rawLine)

            when {
                headingMatch != null -> {
                    val level = headingMatch.groupValues[1].length
                    val body = headingMatch.groupValues[2]
                    val size = when (level) {
                        1 -> 20.sp
                        2 -> 18.sp
                        else -> 16.sp
                    }
                    pushStyle(ParagraphStyle(lineHeight = (size.value + 7).sp))
                    pushStyle(SpanStyle(color = textColor, fontWeight = FontWeight.Bold, fontSize = size))
                    appendInlineMarkdown(body, textColor, accentColor, codeBackgroundColor)
                    pop()
                    pop()
                }

                checkboxMatch != null -> {
                    val indentSpaces = checkboxMatch.groupValues[1].length
                    val indentLevel = (indentSpaces / 2).coerceAtMost(3)
                    val checked = checkboxMatch.groupValues[2].equals("x", ignoreCase = true)
                    val body = checkboxMatch.groupValues[3]
                    val firstIndent = (indentLevel * 14).sp
                    val restIndent = ((indentLevel * 14) + 18).sp

                    pushStyle(
                        ParagraphStyle(
                            textIndent = TextIndent(firstLine = firstIndent, restLine = restIndent),
                        ),
                    )
                    withStyle(
                        SpanStyle(
                            color = if (checked) accentColor else textColor.copy(alpha = 0.7f),
                            fontWeight = FontWeight.Bold,
                        ),
                    ) {
                        append(if (checked) "☑  " else "☐  ")
                    }
                    appendInlineMarkdown(
                        text = body,
                        textColor = if (checked) checkedColor else textColor,
                        accentColor = accentColor,
                        codeBackgroundColor = codeBackgroundColor,
                        baseDecoration = if (checked) TextDecoration.LineThrough else null,
                    )
                    pop()
                }

                bulletMatch != null -> {
                    val indentSpaces = bulletMatch.groupValues[1].length
                    val indentLevel = (indentSpaces / 2).coerceAtMost(3)
                    val firstIndent = (indentLevel * 14).sp
                    val restIndent = ((indentLevel * 14) + 14).sp
                    val body = bulletMatch.groupValues[3]

                    pushStyle(
                        ParagraphStyle(
                            textIndent = TextIndent(firstLine = firstIndent, restLine = restIndent),
                        ),
                    )
                    withStyle(SpanStyle(color = accentColor, fontWeight = FontWeight.Bold)) {
                        append("•  ")
                    }
                    appendInlineMarkdown(body, textColor, accentColor, codeBackgroundColor)
                    pop()
                }

                orderedMatch != null -> {
                    val indentSpaces = orderedMatch.groupValues[1].length
                    val indentLevel = (indentSpaces / 2).coerceAtMost(3)
                    val numberPrefix = orderedMatch.groupValues[2]
                    val firstIndent = (indentLevel * 14).sp
                    val restIndent = ((indentLevel * 14) + 20).sp
                    val body = orderedMatch.groupValues[3]

                    pushStyle(
                        ParagraphStyle(
                            textIndent = TextIndent(firstLine = firstIndent, restLine = restIndent),
                        ),
                    )
                    withStyle(SpanStyle(color = accentColor, fontWeight = FontWeight.Bold)) {
                        append("$numberPrefix ")
                    }
                    appendInlineMarkdown(body, textColor, accentColor, codeBackgroundColor)
                    pop()
                }

                else -> {
                    appendInlineMarkdown(rawLine, textColor, accentColor, codeBackgroundColor)
                }
            }

            if (index < lines.lastIndex) {
                append("\n")
            }
        }
    }
}

private fun AnnotatedString.Builder.appendLinkToken(
    label: String,
    normalizedUrl: String,
    accentColor: Color,
    baseWeight: FontWeight?,
    baseDecoration: TextDecoration?,
    enableLinks: Boolean,
    onOpenUrl: ((String) -> Unit)?,
) {
    val combinedDeco = if (baseDecoration == TextDecoration.LineThrough) {
        TextDecoration.combine(listOf(TextDecoration.LineThrough, TextDecoration.Underline))
    } else {
        TextDecoration.Underline
    }
    val linkStyle = SpanStyle(
        color = accentColor,
        fontWeight = baseWeight,
        textDecoration = combinedDeco,
    )
    if (enableLinks) {
        pushLink(
            LinkAnnotation.Url(
                url = normalizedUrl,
                styles = TextLinkStyles(style = linkStyle),
                linkInteractionListener = onOpenUrl?.let { opener ->
                    { opener(normalizedUrl) }
                },
            ),
        )
        append(label)
        pop()
    } else {
        withStyle(linkStyle) {
            append(label)
        }
    }
}

private fun AnnotatedString.Builder.appendInlineMarkdown(
    text: String,
    textColor: Color,
    accentColor: Color,
    codeBackgroundColor: Color,
    baseWeight: FontWeight? = null,
    boldWeight: FontWeight = FontWeight.Bold,
    baseDecoration: TextDecoration? = null,
    enableLinks: Boolean = false,
    onOpenUrl: ((String) -> Unit)? = null,
) {
    var cursor = 0
    for (match in INLINE_TOKEN_REGEX.findAll(text)) {
        val start = match.range.first
        val end = match.range.last + 1
        if (start > cursor) {
            withStyle(
                SpanStyle(
                    color = textColor,
                    fontWeight = baseWeight,
                    textDecoration = baseDecoration,
                ),
            ) {
                append(text.substring(cursor, start))
            }
        }
        val token = match.value
        val mdLinkMatch = MARKDOWN_LINK_REGEX.matchEntire(token)
        when {
            mdLinkMatch != null -> {
                val label = mdLinkMatch.groupValues[1]
                val rawUrl = mdLinkMatch.groupValues[2]
                val normalizedUrl = normalizeWebUrl(rawUrl)
                if (normalizedUrl != null) {
                    appendLinkToken(
                        label = label,
                        normalizedUrl = normalizedUrl,
                        accentColor = accentColor,
                        baseWeight = baseWeight,
                        baseDecoration = baseDecoration,
                        enableLinks = enableLinks,
                        onOpenUrl = onOpenUrl,
                    )
                } else {
                    withStyle(
                        SpanStyle(
                            color = textColor,
                            fontWeight = baseWeight,
                            textDecoration = baseDecoration,
                        ),
                    ) {
                        append(token)
                    }
                }
            }

            isBareUrlToken(token) -> {
                val (urlPart, trailingPunct) = splitTrailingUrlPunctuation(token)
                val normalizedUrl = normalizeWebUrl(urlPart)
                if (normalizedUrl != null) {
                    appendLinkToken(
                        label = urlPart,
                        normalizedUrl = normalizedUrl,
                        accentColor = accentColor,
                        baseWeight = baseWeight,
                        baseDecoration = baseDecoration,
                        enableLinks = enableLinks,
                        onOpenUrl = onOpenUrl,
                    )
                    if (trailingPunct.isNotEmpty()) {
                        withStyle(
                            SpanStyle(
                                color = textColor,
                                fontWeight = baseWeight,
                                textDecoration = baseDecoration,
                            ),
                        ) {
                            append(trailingPunct)
                        }
                    }
                } else {
                    withStyle(
                        SpanStyle(
                            color = textColor,
                            fontWeight = baseWeight,
                            textDecoration = baseDecoration,
                        ),
                    ) {
                        append(token)
                    }
                }
            }

            token.startsWith("***") && token.endsWith("***") && token.length > 6 -> {
                val inner = token.substring(3, token.length - 3)
                withStyle(
                    SpanStyle(
                        color = textColor,
                        fontWeight = boldWeight,
                        fontStyle = FontStyle.Italic,
                        textDecoration = baseDecoration,
                    ),
                ) {
                    append(inner)
                }
            }

            token.startsWith("**") && token.endsWith("**") && token.length > 4 -> {
                val inner = token.substring(2, token.length - 2)
                withStyle(
                    SpanStyle(
                        color = textColor,
                        fontWeight = boldWeight,
                        textDecoration = baseDecoration,
                    ),
                ) {
                    append(inner)
                }
            }

            token.startsWith("__") && token.endsWith("__") && token.length > 4 -> {
                val inner = token.substring(2, token.length - 2)
                val combinedDeco = when {
                    baseDecoration == TextDecoration.LineThrough ->
                        TextDecoration.combine(listOf(TextDecoration.LineThrough, TextDecoration.Underline))
                    else -> TextDecoration.Underline
                }
                withStyle(
                    SpanStyle(
                        color = textColor,
                        fontWeight = baseWeight,
                        textDecoration = combinedDeco,
                    ),
                ) {
                    append(inner)
                }
            }

            token.startsWith("*") && token.endsWith("*") && token.length > 2 -> {
                val inner = token.substring(1, token.length - 1)
                withStyle(
                    SpanStyle(
                        color = textColor,
                        fontWeight = baseWeight,
                        fontStyle = FontStyle.Italic,
                        textDecoration = baseDecoration,
                    ),
                ) {
                    append(inner)
                }
            }

            token.startsWith("_") && token.endsWith("_") && token.length > 2 -> {
                val inner = token.substring(1, token.length - 1)
                withStyle(
                    SpanStyle(
                        color = textColor,
                        fontWeight = baseWeight,
                        fontStyle = FontStyle.Italic,
                        textDecoration = baseDecoration,
                    ),
                ) {
                    append(inner)
                }
            }

            token.startsWith("`") && token.endsWith("`") && token.length > 2 -> {
                val inner = token.substring(1, token.length - 1)
                withStyle(
                    SpanStyle(
                        color = textColor,
                        fontWeight = baseWeight,
                        fontFamily = FontFamily.Monospace,
                        background = codeBackgroundColor,
                        textDecoration = baseDecoration,
                    ),
                ) {
                    append(inner)
                }
            }

            else -> {
                withStyle(
                    SpanStyle(
                        color = textColor,
                        fontWeight = baseWeight,
                        textDecoration = baseDecoration,
                    ),
                ) {
                    append(token)
                }
            }
        }
        cursor = end
    }
    if (cursor < text.length) {
        withStyle(
            SpanStyle(
                color = textColor,
                fontWeight = baseWeight,
                textDecoration = baseDecoration,
            ),
        ) {
            append(text.substring(cursor))
        }
    }
}

@Composable
fun MarkdownBlockContent(
    markdown: String,
    textColor: Color,
    accentColor: Color,
    checkedColor: Color = textColor.copy(alpha = 0.55f),
    checkboxBorderColor: Color = textColor.copy(alpha = 0.45f),
    checkedFillColor: Color = accentColor,
    fontSize: TextUnit = 15.sp,
    lineHeight: TextUnit = 22.sp,
    maxBlocks: Int? = null,
    blockSpacing: androidx.compose.ui.unit.Dp = 4.dp,
    onToggleCheckbox: ((Int) -> Unit)? = null,
    enableLinks: Boolean = false,
    testTagPrefix: String? = null,
    modifier: Modifier = Modifier,
) {
    val uriHandler = LocalUriHandler.current
    val openSafeUrl = remember(uriHandler) {
        { url: String ->
            normalizeWebUrl(url)?.let { safe ->
                runCatching { uriHandler.openUri(safe) }
            }
            Unit
        }
    }
    val blocks = remember(markdown, maxBlocks) {
        val parsed = parseMarkdownBlocks(markdown)
        if (maxBlocks != null && parsed.size > maxBlocks) parsed.take(maxBlocks) else parsed
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(blockSpacing),
    ) {
        blocks.forEach { block ->
            when (block) {
                is MarkdownBlock.Heading -> {
                    val headingSize = when (block.level) {
                        1 -> (fontSize.value + 5f).sp
                        2 -> (fontSize.value + 3f).sp
                        else -> (fontSize.value + 1.5f).sp
                    }
                    val rendered = remember(block.text, textColor, accentColor, enableLinks, openSafeUrl) {
                        parseMarkdownInlineAnnotatedString(
                            text = block.text,
                            textColor = textColor,
                            accentColor = accentColor,
                            baseWeight = FontWeight.Bold,
                            boldWeight = FontWeight.ExtraBold,
                            enableLinks = enableLinks,
                            onOpenUrl = if (enableLinks) openSafeUrl else null,
                        )
                    }
                    Text(
                        text = rendered,
                        color = textColor,
                        fontSize = headingSize,
                        fontWeight = FontWeight.Bold,
                        lineHeight = (headingSize.value + 6f).sp,
                        maxLines = if (maxBlocks != null) 2 else Int.MAX_VALUE,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                is MarkdownBlock.Checkbox -> {
                    val checkFill by animateColorAsState(
                        targetValue = if (block.isChecked) checkedFillColor else Color.Transparent,
                        animationSpec = spring(),
                        label = "md_checkbox_fill",
                    )
                    val rendered = remember(block.text, block.isChecked, textColor, checkedColor, accentColor, enableLinks, openSafeUrl) {
                        parseMarkdownInlineAnnotatedString(
                            text = block.text,
                            textColor = if (block.isChecked) checkedColor else textColor,
                            accentColor = accentColor,
                            baseDecoration = if (block.isChecked) TextDecoration.LineThrough else null,
                            enableLinks = enableLinks,
                            onOpenUrl = if (enableLinks) openSafeUrl else null,
                        )
                    }
                    val checkboxModifier = Modifier
                        .size(20.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(checkFill)
                        .border(
                            width = 1.8.dp,
                            color = if (block.isChecked) checkedFillColor else checkboxBorderColor,
                            shape = RoundedCornerShape(6.dp),
                        )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = (block.indentLevel * 14).dp)
                            .then(
                                if (onToggleCheckbox != null) {
                                    Modifier
                                        .defaultMinSize(minHeight = 28.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { onToggleCheckbox(block.lineIndex) }
                                        .then(
                                            if (testTagPrefix != null) {
                                                Modifier.testTag("${testTagPrefix}_checkbox_${block.lineIndex}")
                                            } else {
                                                Modifier
                                            },
                                        )
                                        .padding(vertical = 2.dp)
                                } else {
                                    Modifier.padding(vertical = 1.dp)
                                },
                            ),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Box(
                            modifier = Modifier
                                .padding(top = 1.dp)
                                .then(checkboxModifier),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (block.isChecked) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = "Checked item",
                                    tint = Color.White,
                                    modifier = Modifier.size(13.dp),
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = rendered,
                            color = if (block.isChecked) checkedColor else textColor,
                            fontSize = fontSize,
                            lineHeight = lineHeight,
                            maxLines = if (maxBlocks != null) 2 else Int.MAX_VALUE,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .alpha(if (block.isChecked) 0.78f else 1f),
                        )
                    }
                }

                is MarkdownBlock.Bullet -> {
                    val rendered = remember(block.text, textColor, accentColor, enableLinks, openSafeUrl) {
                        parseMarkdownInlineAnnotatedString(
                            text = block.text,
                            textColor = textColor,
                            accentColor = accentColor,
                            enableLinks = enableLinks,
                            onOpenUrl = if (enableLinks) openSafeUrl else null,
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = (block.indentLevel * 14).dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Text(
                            text = "•",
                            color = accentColor,
                            fontSize = fontSize,
                            fontWeight = FontWeight.ExtraBold,
                            lineHeight = lineHeight,
                            modifier = Modifier.padding(end = 8.dp),
                        )
                        Text(
                            text = rendered,
                            color = textColor,
                            fontSize = fontSize,
                            lineHeight = lineHeight,
                            maxLines = if (maxBlocks != null) 2 else Int.MAX_VALUE,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                is MarkdownBlock.Ordered -> {
                    val rendered = remember(block.text, textColor, accentColor, enableLinks, openSafeUrl) {
                        parseMarkdownInlineAnnotatedString(
                            text = block.text,
                            textColor = textColor,
                            accentColor = accentColor,
                            enableLinks = enableLinks,
                            onOpenUrl = if (enableLinks) openSafeUrl else null,
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = (block.indentLevel * 14).dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Text(
                            text = block.numberPrefix,
                            color = accentColor,
                            fontSize = fontSize,
                            fontWeight = FontWeight.Bold,
                            lineHeight = lineHeight,
                            modifier = Modifier.padding(end = 6.dp),
                        )
                        Text(
                            text = rendered,
                            color = textColor,
                            fontSize = fontSize,
                            lineHeight = lineHeight,
                            maxLines = if (maxBlocks != null) 2 else Int.MAX_VALUE,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                is MarkdownBlock.Paragraph -> {
                    if (block.text.isEmpty()) {
                        Spacer(modifier = Modifier.size(6.dp))
                    } else {
                        val rendered = remember(block.text, textColor, accentColor, enableLinks, openSafeUrl) {
                            parseMarkdownInlineAnnotatedString(
                                text = block.text,
                                textColor = textColor,
                                accentColor = accentColor,
                                enableLinks = enableLinks,
                                onOpenUrl = if (enableLinks) openSafeUrl else null,
                            )
                        }
                        Text(
                            text = rendered,
                            color = textColor,
                            fontSize = fontSize,
                            lineHeight = lineHeight,
                            maxLines = if (maxBlocks != null) 3 else Int.MAX_VALUE,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Computes transformed AnnotatedString, exact OffsetMapping, and checkbox anchors for WYSIWYG editing
 * where raw markdown characters (**bold**, *italic*, __underline__, `code`, # heading, - bullet, - [ ] checkbox)
 * are hidden from display while keeping full cursor/selection/editing fidelity.
 */
data class TransformedMarkdownResult(
    val transformedText: AnnotatedString,
    val offsetMapping: OffsetMapping,
    val checkboxAnchors: List<EditorCheckboxAnchor>,
)

fun transformMarkdownForEditor(
    raw: String,
    textColor: Color,
    accentColor: Color,
    checkedColor: Color = textColor.copy(alpha = 0.50f),
    useGlyphForCheckboxes: Boolean = false,
): TransformedMarkdownResult {
    if (raw.isEmpty()) {
        return TransformedMarkdownResult(
            transformedText = AnnotatedString(""),
            offsetMapping = OffsetMapping.Identity,
            checkboxAnchors = emptyList(),
        )
    }

    val rawToTrans = IntArray(raw.length + 1)
    val transToRawList = ArrayList<Int>(raw.length + 16)
    val checkboxAnchors = mutableListOf<EditorCheckboxAnchor>()
    val codeBackgroundColor = accentColor.copy(alpha = 0.14f)

    val out = buildAnnotatedString {
        fun appendMappedChar(ch: Char, rawIndex: Int) {
            val tPos = length
            rawToTrans[rawIndex] = tPos
            append(ch)
            transToRawList.add(rawIndex)
        }

        fun appendSyntheticPrefix(prefix: String, rawAnchorForPrefix: Int, rawStart: Int, rawEnd: Int) {
            val tStart = length
            for (r in rawStart until rawEnd) {
                rawToTrans[r] = tStart
            }
            append(prefix)
            repeat(prefix.length) {
                transToRawList.add(rawAnchorForPrefix)
            }
        }

        fun appendInlineMapped(
            segment: String,
            segmentRawStart: Int,
            color: Color,
            baseWeight: FontWeight? = null,
            baseDecoration: TextDecoration? = null,
            baseFontSize: TextUnit = TextUnit.Unspecified,
        ) {
            var cursor = 0
            for (match in INLINE_TOKEN_REGEX.findAll(segment)) {
                val start = match.range.first
                val end = match.range.last + 1
                if (start > cursor) {
                    pushStyle(
                        SpanStyle(
                            color = color,
                            fontWeight = baseWeight,
                            textDecoration = baseDecoration,
                            fontSize = baseFontSize,
                        ),
                    )
                    for (i in cursor until start) {
                        appendMappedChar(segment[i], segmentRawStart + i)
                    }
                    pop()
                }

                val token = match.value
                val isLinkToken = MARKDOWN_LINK_REGEX.matches(token) || isBareUrlToken(token)
                val (delimLen, style) = when {
                    isLinkToken -> {
                        val linkDeco = if (baseDecoration == TextDecoration.LineThrough) {
                            TextDecoration.combine(listOf(TextDecoration.LineThrough, TextDecoration.Underline))
                        } else {
                            TextDecoration.Underline
                        }
                        0 to SpanStyle(
                            color = accentColor,
                            fontWeight = baseWeight,
                            textDecoration = linkDeco,
                            fontSize = baseFontSize,
                        )
                    }
                    token.startsWith("***") && token.endsWith("***") && token.length > 6 -> 3 to SpanStyle(
                        color = color,
                        fontWeight = FontWeight.Bold,
                        fontStyle = FontStyle.Italic,
                        textDecoration = baseDecoration,
                        fontSize = baseFontSize,
                    )
                    token.startsWith("**") && token.endsWith("**") && token.length > 4 -> 2 to SpanStyle(
                        color = color,
                        fontWeight = FontWeight.Bold,
                        textDecoration = baseDecoration,
                        fontSize = baseFontSize,
                    )
                    token.startsWith("__") && token.endsWith("__") && token.length > 4 -> {
                        val combinedDeco = if (baseDecoration == TextDecoration.LineThrough) {
                            TextDecoration.combine(listOf(TextDecoration.LineThrough, TextDecoration.Underline))
                        } else {
                            TextDecoration.Underline
                        }
                        2 to SpanStyle(
                            color = color,
                            fontWeight = baseWeight,
                            textDecoration = combinedDeco,
                            fontSize = baseFontSize,
                        )
                    }
                    token.startsWith("*") && token.endsWith("*") && token.length > 2 -> 1 to SpanStyle(
                        color = color,
                        fontWeight = baseWeight,
                        fontStyle = FontStyle.Italic,
                        textDecoration = baseDecoration,
                        fontSize = baseFontSize,
                    )
                    token.startsWith("_") && token.endsWith("_") && token.length > 2 -> 1 to SpanStyle(
                        color = color,
                        fontWeight = baseWeight,
                        fontStyle = FontStyle.Italic,
                        textDecoration = baseDecoration,
                        fontSize = baseFontSize,
                    )
                    token.startsWith("`") && token.endsWith("`") && token.length > 2 -> 1 to SpanStyle(
                        color = color,
                        fontWeight = baseWeight,
                        fontFamily = FontFamily.Monospace,
                        background = codeBackgroundColor,
                        textDecoration = baseDecoration,
                        fontSize = baseFontSize,
                    )
                    else -> 0 to SpanStyle(
                        color = color,
                        fontWeight = baseWeight,
                        textDecoration = baseDecoration,
                        fontSize = baseFontSize,
                    )
                }

                if (delimLen > 0) {
                    val innerRawStart = segmentRawStart + start + delimLen
                    val innerRawEnd = segmentRawStart + end - delimLen
                    val transInnerStart = length
                    for (r in (segmentRawStart + start) until innerRawStart) {
                        rawToTrans[r] = transInnerStart
                    }
                    pushStyle(style)
                    for (r in innerRawStart until innerRawEnd) {
                        appendMappedChar(raw[r], r)
                    }
                    pop()
                    val transInnerEnd = length
                    for (r in innerRawEnd until (segmentRawStart + end)) {
                        rawToTrans[r] = transInnerEnd
                    }
                } else if (isBareUrlToken(token)) {
                    val (urlPart, trailingPunct) = splitTrailingUrlPunctuation(token)
                    val urlEnd = start + urlPart.length
                    pushStyle(style)
                    for (i in start until urlEnd) {
                        appendMappedChar(segment[i], segmentRawStart + i)
                    }
                    pop()
                    if (trailingPunct.isNotEmpty()) {
                        pushStyle(
                            SpanStyle(
                                color = color,
                                fontWeight = baseWeight,
                                textDecoration = baseDecoration,
                                fontSize = baseFontSize,
                            ),
                        )
                        for (i in urlEnd until end) {
                            appendMappedChar(segment[i], segmentRawStart + i)
                        }
                        pop()
                    }
                } else {
                    pushStyle(style)
                    for (i in start until end) {
                        appendMappedChar(segment[i], segmentRawStart + i)
                    }
                    pop()
                }
                cursor = end
            }

            if (cursor < segment.length) {
                pushStyle(
                    SpanStyle(
                        color = color,
                        fontWeight = baseWeight,
                        textDecoration = baseDecoration,
                        fontSize = baseFontSize,
                    ),
                )
                for (i in cursor until segment.length) {
                    appendMappedChar(segment[i], segmentRawStart + i)
                }
                pop()
            }
        }

        val lines = raw.split("\n")
        var rawLineStart = 0
        lines.forEachIndexed { lineIdx, line ->
            val rawLineEnd = rawLineStart + line.length

            val headingMatch = HEADING_REGEX.matchEntire(line)
            val checkboxMatch = CHECKBOX_REGEX.matchEntire(line)
            val bulletMatch = BULLET_REGEX.matchEntire(line)
            val orderedMatch = ORDERED_REGEX.matchEntire(line)

            when {
                headingMatch != null -> {
                    val level = headingMatch.groupValues[1].length
                    val body = headingMatch.groupValues[2]
                    val prefixLen = line.length - body.length
                    val bodyRawStart = rawLineStart + prefixLen
                    val tStart = length
                    for (r in rawLineStart until bodyRawStart) {
                        rawToTrans[r] = tStart
                    }
                    val levelSize = when (level) {
                        1 -> 22.sp
                        2 -> 19.5.sp
                        else -> 18.sp
                    }
                    pushStyle(ParagraphStyle(lineHeight = (levelSize.value + 7f).sp))
                    appendInlineMapped(
                        segment = body,
                        segmentRawStart = bodyRawStart,
                        color = textColor,
                        baseWeight = FontWeight.Bold,
                        baseFontSize = levelSize,
                    )
                    pop()
                }

                checkboxMatch != null -> {
                    val indent = checkboxMatch.groupValues[1]
                    val isChecked = checkboxMatch.groupValues[2].equals("x", ignoreCase = true)
                    val body = checkboxMatch.groupValues[3]
                    val indentLevel = (indent.length / 2).coerceAtMost(3)
                    val prefixLen = line.length - body.length
                    val bodyRawStart = rawLineStart + prefixLen
                    val firstIndent = (indentLevel * 14).sp
                    val restIndent = ((indentLevel * 14) + 28).sp

                    pushStyle(
                        ParagraphStyle(
                            textIndent = TextIndent(firstLine = firstIndent, restLine = restIndent),
                        ),
                    )
                    val boxAnchorTransOffset = length
                    checkboxAnchors.add(
                        EditorCheckboxAnchor(
                            lineIndex = lineIdx,
                            isChecked = isChecked,
                            transformedStartOffset = boxAnchorTransOffset,
                            rawLineStart = rawLineStart,
                        ),
                    )
                    val visualPrefix = if (useGlyphForCheckboxes) {
                        if (isChecked) "☑  " else "☐  "
                    } else {
                        // Reserve crisp space for the clickable Compose checkbox overlay
                        "\u00A0\u00A0\u00A0\u00A0\u00A0 "
                    }
                    pushStyle(
                        SpanStyle(
                            color = if (useGlyphForCheckboxes) {
                                if (isChecked) accentColor else textColor.copy(alpha = 0.7f)
                            } else {
                                Color.Transparent
                            },
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                    appendSyntheticPrefix(
                        prefix = visualPrefix,
                        rawAnchorForPrefix = bodyRawStart,
                        rawStart = rawLineStart,
                        rawEnd = bodyRawStart,
                    )
                    pop()
                    appendInlineMapped(
                        segment = body,
                        segmentRawStart = bodyRawStart,
                        color = if (isChecked) checkedColor else textColor,
                        baseDecoration = if (isChecked) TextDecoration.LineThrough else null,
                    )
                    pop()
                }

                bulletMatch != null -> {
                    val indent = bulletMatch.groupValues[1]
                    val body = bulletMatch.groupValues[3]
                    val indentLevel = (indent.length / 2).coerceAtMost(3)
                    val prefixLen = line.length - body.length
                    val bodyRawStart = rawLineStart + prefixLen
                    val firstIndent = (indentLevel * 14).sp
                    val restIndent = ((indentLevel * 14) + 16).sp

                    pushStyle(
                        ParagraphStyle(
                            textIndent = TextIndent(firstLine = firstIndent, restLine = restIndent),
                        ),
                    )
                    pushStyle(SpanStyle(color = accentColor, fontWeight = FontWeight.ExtraBold))
                    appendSyntheticPrefix(
                        prefix = "•  ",
                        rawAnchorForPrefix = bodyRawStart,
                        rawStart = rawLineStart,
                        rawEnd = bodyRawStart,
                    )
                    pop()
                    appendInlineMapped(
                        segment = body,
                        segmentRawStart = bodyRawStart,
                        color = textColor,
                    )
                    pop()
                }

                orderedMatch != null -> {
                    val indent = orderedMatch.groupValues[1]
                    val numberPrefix = orderedMatch.groupValues[2]
                    val body = orderedMatch.groupValues[3]
                    val indentLevel = (indent.length / 2).coerceAtMost(3)
                    val prefixLen = line.length - body.length
                    val bodyRawStart = rawLineStart + prefixLen
                    val firstIndent = (indentLevel * 14).sp
                    val restIndent = ((indentLevel * 14) + 22).sp

                    pushStyle(
                        ParagraphStyle(
                            textIndent = TextIndent(firstLine = firstIndent, restLine = restIndent),
                        ),
                    )
                    pushStyle(SpanStyle(color = accentColor, fontWeight = FontWeight.Bold))
                    appendSyntheticPrefix(
                        prefix = "$numberPrefix ",
                        rawAnchorForPrefix = bodyRawStart,
                        rawStart = rawLineStart,
                        rawEnd = bodyRawStart,
                    )
                    pop()
                    appendInlineMapped(
                        segment = body,
                        segmentRawStart = bodyRawStart,
                        color = textColor,
                    )
                    pop()
                }

                else -> {
                    appendInlineMapped(
                        segment = line,
                        segmentRawStart = rawLineStart,
                        color = textColor,
                    )
                }
            }

            if (lineIdx < lines.lastIndex) {
                appendMappedChar('\n', rawLineEnd)
            }
            rawLineStart = rawLineEnd + 1
        }
        rawToTrans[raw.length] = length
        transToRawList.add(raw.length)
    }

    val transToRaw = IntArray(transToRawList.size) { transToRawList[it] }
    // Ensure monotonic non-decreasing invariant and strict range bounds
    for (i in 1 until rawToTrans.size) {
        if (rawToTrans[i] < rawToTrans[i - 1]) rawToTrans[i] = rawToTrans[i - 1]
    }
    for (i in 1 until transToRaw.size) {
        if (transToRaw[i] < transToRaw[i - 1]) transToRaw[i] = transToRaw[i - 1]
    }

    val maxTrans = out.length
    val maxRaw = raw.length
    val mapping = object : OffsetMapping {
        override fun originalToTransformed(offset: Int): Int =
            rawToTrans[offset.coerceIn(0, maxRaw)].coerceIn(0, maxTrans)

        override fun transformedToOriginal(offset: Int): Int =
            transToRaw[offset.coerceIn(0, maxTrans)].coerceIn(0, maxRaw)
    }

    return TransformedMarkdownResult(
        transformedText = out,
        offsetMapping = mapping,
        checkboxAnchors = checkboxAnchors,
    )
}

class MarkdownEditorVisualTransformation(
    private val textColor: Color,
    private val accentColor: Color,
    private val checkedColor: Color = textColor.copy(alpha = 0.50f),
    private val useGlyphForCheckboxes: Boolean = false,
) : VisualTransformation {

    override fun filter(text: AnnotatedString): TransformedText {
        val result = transformMarkdownForEditor(
            raw = text.text,
            textColor = textColor,
            accentColor = accentColor,
            checkedColor = checkedColor,
            useGlyphForCheckboxes = useGlyphForCheckboxes,
        )
        return TransformedText(result.transformedText, result.offsetMapping)
    }
}
