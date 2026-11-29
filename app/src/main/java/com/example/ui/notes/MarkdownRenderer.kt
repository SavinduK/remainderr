package com.example.ui.notes

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.ParagraphStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.sp

private val HEADING_REGEX = Regex("""^(#{1,3})\s+(.*)$""")
private val BULLET_REGEX = Regex("""^(\s*)([-*+•])\s+(.*)$""")
private val ORDERED_REGEX = Regex("""^(\s*)(\d+\.)\s+(.*)$""")

// Combined inline token regex: ***bold italic***, **bold**, __underline__, *italic*, _italic_, `code`
private val INLINE_TOKEN_REGEX = Regex(
    """(\*\*\*[^*\n]+\*\*\*|\*\*[^*\n]+\*\*|__[^_\n]+__|\*[^*\n]+\*|_[^_\n]+_|`[^`\n]+`)""",
)

fun parseMarkdownAnnotatedString(
    markdown: String,
    textColor: Color,
    accentColor: Color,
    codeBackgroundColor: Color = accentColor.copy(alpha = 0.10f),
): AnnotatedString {
    if (markdown.isEmpty()) return AnnotatedString("")
    val lines = markdown.split("\n")

    return buildAnnotatedString {
        lines.forEachIndexed { index, rawLine ->
            val headingMatch = HEADING_REGEX.matchEntire(rawLine)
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
                    appendInlineMarkdown(body, textColor, codeBackgroundColor)
                    pop()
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
                    appendInlineMarkdown(body, textColor, codeBackgroundColor)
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
                    appendInlineMarkdown(body, textColor, codeBackgroundColor)
                    pop()
                }

                else -> {
                    appendInlineMarkdown(rawLine, textColor, codeBackgroundColor)
                }
            }

            if (index < lines.lastIndex) {
                append("\n")
            }
        }
    }
}

private fun AnnotatedString.Builder.appendInlineMarkdown(
    text: String,
    textColor: Color,
    codeBackgroundColor: Color,
) {
    var cursor = 0
    for (match in INLINE_TOKEN_REGEX.findAll(text)) {
        val start = match.range.first
        val end = match.range.last + 1
        if (start > cursor) {
            withStyle(SpanStyle(color = textColor)) {
                append(text.substring(cursor, start))
            }
        }
        val token = match.value
        when {
            token.startsWith("***") && token.endsWith("***") && token.length > 6 -> {
                val inner = token.substring(3, token.length - 3)
                withStyle(
                    SpanStyle(
                        color = textColor,
                        fontWeight = FontWeight.Bold,
                        fontStyle = FontStyle.Italic,
                    ),
                ) {
                    append(inner)
                }
            }

            token.startsWith("**") && token.endsWith("**") && token.length > 4 -> {
                val inner = token.substring(2, token.length - 2)
                withStyle(SpanStyle(color = textColor, fontWeight = FontWeight.Bold)) {
                    append(inner)
                }
            }

            token.startsWith("__") && token.endsWith("__") && token.length > 4 -> {
                val inner = token.substring(2, token.length - 2)
                withStyle(SpanStyle(color = textColor, textDecoration = TextDecoration.Underline)) {
                    append(inner)
                }
            }

            token.startsWith("*") && token.endsWith("*") && token.length > 2 -> {
                val inner = token.substring(1, token.length - 1)
                withStyle(SpanStyle(color = textColor, fontStyle = FontStyle.Italic)) {
                    append(inner)
                }
            }

            token.startsWith("_") && token.endsWith("_") && token.length > 2 -> {
                val inner = token.substring(1, token.length - 1)
                withStyle(SpanStyle(color = textColor, fontStyle = FontStyle.Italic)) {
                    append(inner)
                }
            }

            token.startsWith("`") && token.endsWith("`") && token.length > 2 -> {
                val inner = token.substring(1, token.length - 1)
                withStyle(
                    SpanStyle(
                        color = textColor,
                        fontFamily = FontFamily.Monospace,
                        background = codeBackgroundColor,
                    ),
                ) {
                    append(inner)
                }
            }

            else -> {
                withStyle(SpanStyle(color = textColor)) {
                    append(token)
                }
            }
        }
        cursor = end
    }
    if (cursor < text.length) {
        withStyle(SpanStyle(color = textColor)) {
            append(text.substring(cursor))
        }
    }
}

class MarkdownEditorVisualTransformation(
    private val textColor: Color,
    private val syntaxColor: Color,
    private val accentColor: Color,
) : VisualTransformation {

    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        val styled = buildAnnotatedString {
            append(raw)
            var lineStart = 0
            val lines = raw.split("\n")
            lines.forEach { line ->
                val lineEnd = lineStart + line.length

                val headingMatch = HEADING_REGEX.matchEntire(line)
                val bulletMatch = BULLET_REGEX.matchEntire(line)
                val orderedMatch = ORDERED_REGEX.matchEntire(line)

                if (headingMatch != null) {
                    val hashesLen = headingMatch.groupValues[1].length
                    val levelSize = when (hashesLen) {
                        1 -> 21.sp
                        2 -> 19.sp
                        else -> 18.sp
                    }
                    addStyle(SpanStyle(color = syntaxColor), lineStart, lineStart + hashesLen)
                    addStyle(
                        SpanStyle(color = textColor, fontWeight = FontWeight.Bold, fontSize = levelSize),
                        lineStart + hashesLen,
                        lineEnd,
                    )
                } else if (bulletMatch != null) {
                    val prefixLen = bulletMatch.groupValues[1].length + bulletMatch.groupValues[2].length
                    addStyle(
                        SpanStyle(color = accentColor, fontWeight = FontWeight.Bold),
                        lineStart + bulletMatch.groupValues[1].length,
                        lineStart + prefixLen,
                    )
                } else if (orderedMatch != null) {
                    val prefixLen = orderedMatch.groupValues[1].length + orderedMatch.groupValues[2].length
                    addStyle(
                        SpanStyle(color = accentColor, fontWeight = FontWeight.Bold),
                        lineStart + orderedMatch.groupValues[1].length,
                        lineStart + prefixLen,
                    )
                }

                for (match in INLINE_TOKEN_REGEX.findAll(line)) {
                    val start = lineStart + match.range.first
                    val end = lineStart + match.range.last + 1
                    val token = match.value
                    when {
                        token.startsWith("***") && token.endsWith("***") && token.length > 6 -> {
                            addStyle(SpanStyle(color = syntaxColor), start, start + 3)
                            addStyle(
                                SpanStyle(fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic),
                                start + 3,
                                end - 3,
                            )
                            addStyle(SpanStyle(color = syntaxColor), end - 3, end)
                        }

                        token.startsWith("**") && token.endsWith("**") && token.length > 4 -> {
                            addStyle(SpanStyle(color = syntaxColor), start, start + 2)
                            addStyle(SpanStyle(fontWeight = FontWeight.Bold), start + 2, end - 2)
                            addStyle(SpanStyle(color = syntaxColor), end - 2, end)
                        }

                        token.startsWith("__") && token.endsWith("__") && token.length > 4 -> {
                            addStyle(SpanStyle(color = syntaxColor), start, start + 2)
                            addStyle(SpanStyle(textDecoration = TextDecoration.Underline), start + 2, end - 2)
                            addStyle(SpanStyle(color = syntaxColor), end - 2, end)
                        }

                        token.startsWith("*") && token.endsWith("*") && token.length > 2 -> {
                            addStyle(SpanStyle(color = syntaxColor), start, start + 1)
                            addStyle(SpanStyle(fontStyle = FontStyle.Italic), start + 1, end - 1)
                            addStyle(SpanStyle(color = syntaxColor), end - 1, end)
                        }

                        token.startsWith("_") && token.endsWith("_") && token.length > 2 -> {
                            addStyle(SpanStyle(color = syntaxColor), start, start + 1)
                            addStyle(SpanStyle(fontStyle = FontStyle.Italic), start + 1, end - 1)
                            addStyle(SpanStyle(color = syntaxColor), end - 1, end)
                        }

                        token.startsWith("`") && token.endsWith("`") && token.length > 2 -> {
                            addStyle(SpanStyle(color = syntaxColor), start, start + 1)
                            addStyle(
                                SpanStyle(
                                    fontFamily = FontFamily.Monospace,
                                    background = accentColor.copy(alpha = 0.10f),
                                ),
                                start + 1,
                                end - 1,
                            )
                            addStyle(SpanStyle(color = syntaxColor), end - 1, end)
                        }
                    }
                }

                lineStart = lineEnd + 1
            }
        }
        return TransformedText(styled, OffsetMapping.Identity)
    }
}
