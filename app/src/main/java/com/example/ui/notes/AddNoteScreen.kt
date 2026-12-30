package com.example.ui.notes

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.FormatItalic
import androidx.compose.material.icons.filled.FormatUnderlined
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Title
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.RemainderrTheme
import kotlin.math.roundToInt

@Composable
fun AddNoteScreen(
    noteId: String?,
    viewModel: NotesViewModel,
    onBack: () -> Unit,
    initialCategory: String? = null,
) {
    val palette = RemainderrTheme.palette
    val density = LocalDensity.current

    var editorValue by remember { mutableStateOf(TextFieldValue("")) }
    var isCompleted by remember { mutableStateOf(false) }
    var activeCategory by remember(initialCategory) { mutableStateOf(initialCategory) }
    var isPreviewMode by remember { mutableStateOf(false) }
    var textLayoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }

    val undoStack = remember { mutableStateListOf<TextFieldValue>() }
    val redoStack = remember { mutableStateListOf<TextFieldValue>() }

    LaunchedEffect(noteId) {
        if (noteId != null) {
            val existing = viewModel.getNoteById(noteId)
            if (existing != null) {
                isCompleted = existing.isCompleted
                activeCategory = existing.category?.trim()?.takeIf { it.isNotEmpty() } ?: activeCategory
                val loadedText = when {
                    existing.title.isNotBlank() && existing.title != "Untitled Note" && existing.content.isNotBlank() ->
                        "${existing.title}\n${existing.content}"
                    existing.title.isNotBlank() && existing.title != "Untitled Note" ->
                        existing.title
                    else -> existing.content
                }
                editorValue = TextFieldValue(
                    text = loadedText,
                    selection = TextRange(loadedText.length),
                )
            }
        }
    }

    val commitEditorValue: (TextFieldValue) -> Unit = { next ->
        val adjusted = applySmartMarkdownEditing(editorValue, next)
        if (adjusted.text != editorValue.text) {
            undoStack.add(editorValue)
            redoStack.clear()
        }
        editorValue = adjusted
    }

    val toggleCheckboxInNote: (Int) -> Unit = { lineIndex ->
        val updatedText = toggleMarkdownCheckboxAtLine(editorValue.text, lineIndex)
        if (updatedText != editorValue.text) {
            undoStack.add(editorValue)
            redoStack.clear()
            val clampedStart = editorValue.selection.start.coerceIn(0, updatedText.length)
            val clampedEnd = editorValue.selection.end.coerceIn(0, updatedText.length)
            editorValue = editorValue.copy(
                text = updatedText,
                selection = TextRange(clampedStart, clampedEnd),
            )
        }
    }

    val markdownVisualTransformation = remember(palette.title, palette.subtext, palette.accent) {
        MarkdownEditorVisualTransformation(
            textColor = palette.title,
            accentColor = palette.accent,
            checkedColor = palette.subtext.copy(alpha = 0.6f),
            useGlyphForCheckboxes = false,
        )
    }

    val transformedEditorMeta = remember(editorValue.text, palette.title, palette.subtext, palette.accent) {
        transformMarkdownForEditor(
            raw = editorValue.text,
            textColor = palette.title,
            accentColor = palette.accent,
            checkedColor = palette.subtext.copy(alpha = 0.6f),
            useGlyphForCheckboxes = false,
        )
    }

    val saveAndBack = {
        viewModel.saveNote(
            existingId = noteId,
            content = editorValue.text,
            isCompleted = isCompleted,
            initialCategory = initialCategory,
            onDone = onBack,
        )
    }

    BackHandler { saveAndBack() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
    ) {
        // Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                IconButton(
                    onClick = saveAndBack,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("note_back_save_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.action_back),
                        tint = palette.title,
                    )
                }
                activeCategory?.takeIf { it.isNotBlank() }?.let { catLabel ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.card)
                            .border(1.dp, palette.border, RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    ) {
                        Text(
                            text = catLabel,
                            color = palette.accent,
                            fontSize = 12.sp,
                            maxLines = 1,
                        )
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { isCompleted = !isCompleted },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("note_toggle_completed_button"),
                ) {
                    Icon(
                        imageVector = if (isCompleted) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                        contentDescription = if (isCompleted) "Mark active" else "Mark completed",
                        tint = if (isCompleted) palette.taskGreen else palette.subtext,
                    )
                }

                IconButton(
                    onClick = { isPreviewMode = !isPreviewMode },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("note_preview_toggle_button"),
                ) {
                    Icon(
                        imageVector = if (isPreviewMode) Icons.Filled.Edit else Icons.Filled.Visibility,
                        contentDescription = if (isPreviewMode) "Edit note" else "Preview rendered note",
                        tint = if (isPreviewMode) palette.accent else palette.subtext,
                    )
                }

                IconButton(
                    onClick = saveAndBack,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("note_save_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = stringResource(R.string.action_save),
                        tint = palette.accent,
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 320.dp)
                    .padding(top = 8.dp, bottom = 24.dp),
            ) {
                if (isPreviewMode) {
                    if (editorValue.text.isBlank()) {
                        Text(
                            text = "Nothing to preview",
                            color = palette.subtext,
                            fontSize = 17.sp,
                            lineHeight = 25.sp,
                        )
                    } else {
                        MarkdownBlockContent(
                            markdown = editorValue.text,
                            textColor = palette.title,
                            accentColor = palette.accent,
                            checkedColor = palette.subtext.copy(alpha = 0.6f),
                            checkboxBorderColor = palette.subtext.copy(alpha = 0.6f),
                            checkedFillColor = palette.accent,
                            fontSize = 17.sp,
                            lineHeight = 26.sp,
                            blockSpacing = 6.dp,
                            onToggleCheckbox = toggleCheckboxInNote,
                            enableLinks = true,
                            testTagPrefix = "note_preview",
                            modifier = Modifier.testTag("note_markdown_preview"),
                        )
                    }
                } else {
                    if (editorValue.text.isEmpty()) {
                        Text(
                            text = "Tap to add text",
                            color = palette.subtext,
                            fontSize = 17.sp,
                            lineHeight = 26.sp,
                        )
                    }
                    BasicTextField(
                        value = editorValue,
                        onValueChange = commitEditorValue,
                        onTextLayout = { textLayoutResult = it },
                        textStyle = TextStyle(
                            color = palette.title,
                            fontSize = 17.sp,
                            lineHeight = 26.sp,
                        ),
                        visualTransformation = markdownVisualTransformation,
                        cursorBrush = SolidColor(palette.accent),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 280.dp)
                            .testTag("note_content_input"),
                    )

                    // Interactive checkbox overlays aligned to each checkbox line in Edit Mode
                    val layout = textLayoutResult
                    val transformedLen = transformedEditorMeta.transformedText.length
                    if (layout != null && layout.layoutInput.text.text == transformedEditorMeta.transformedText.text) {
                        val boxSizePx = with(density) { 20.dp.toPx() }
                        val tapTargetDp = 28.dp
                        val tapHalfExtraPx = with(density) { (tapTargetDp.toPx() - boxSizePx) / 2f }

                        transformedEditorMeta.checkboxAnchors.forEach { anchor ->
                            val offset = anchor.transformedStartOffset
                            if (offset in 0 until transformedLen && offset < layout.layoutInput.text.length) {
                                val line = layout.getLineForOffset(offset)
                                val lineTop = layout.getLineTop(line)
                                val lineBottom = layout.getLineBottom(line)
                                val leftPx = layout.getHorizontalPosition(offset, usePrimaryDirection = true)
                                val topPx = ((lineTop + lineBottom - boxSizePx) / 2f) - tapHalfExtraPx
                                val xOffset = (leftPx - tapHalfExtraPx).roundToInt().coerceAtLeast(0)
                                val yOffset = topPx.roundToInt().coerceAtLeast(0)

                                val fillColor by animateColorAsState(
                                    targetValue = if (anchor.isChecked) palette.accent else palette.background,
                                    animationSpec = spring(),
                                    label = "editor_checkbox_fill_${anchor.lineIndex}",
                                )

                                Box(
                                    modifier = Modifier
                                        .offset { IntOffset(xOffset, yOffset) }
                                        .size(tapTargetDp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { toggleCheckboxInNote(anchor.lineIndex) }
                                        .testTag("editor_checkbox_${anchor.lineIndex}"),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(20.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(fillColor)
                                            .border(
                                                width = 1.8.dp,
                                                color = if (anchor.isChecked) {
                                                    palette.accent
                                                } else {
                                                    palette.subtext.copy(alpha = 0.65f)
                                                },
                                                shape = RoundedCornerShape(6.dp),
                                            ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (anchor.isChecked) {
                                            Icon(
                                                imageVector = Icons.Filled.Check,
                                                contentDescription = "Checked item",
                                                tint = Color.White,
                                                modifier = Modifier.size(13.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Bottom Formatting & Undo/Redo Toolbar
        if (!isPreviewMode) {
            HorizontalDivider(color = palette.border)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = {
                        commitEditorValue(cycleHeadingOnCurrentLine(editorValue))
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("note_toolbar_heading"),
                ) {
                    Icon(Icons.Filled.Title, contentDescription = "Heading", tint = palette.subtext)
                }
                IconButton(
                    onClick = {
                        commitEditorValue(applyInlineMarker(editorValue, marker = "**", placeholder = "bold"))
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("note_toolbar_bold"),
                ) {
                    Icon(Icons.Filled.FormatBold, contentDescription = "Bold", tint = palette.subtext)
                }
                IconButton(
                    onClick = {
                        commitEditorValue(applyInlineMarker(editorValue, marker = "*", placeholder = "italic"))
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("note_toolbar_italic"),
                ) {
                    Icon(Icons.Filled.FormatItalic, contentDescription = "Italic", tint = palette.subtext)
                }
                IconButton(
                    onClick = {
                        commitEditorValue(applyInlineMarker(editorValue, marker = "__", placeholder = "underline"))
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("note_toolbar_underline"),
                ) {
                    Icon(Icons.Filled.FormatUnderlined, contentDescription = "Underline", tint = palette.subtext)
                }
                IconButton(
                    onClick = {
                        commitEditorValue(toggleLinePrefix(editorValue, targetPrefix = "- "))
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("note_toolbar_bullet"),
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.FormatListBulleted,
                        contentDescription = "Bullet list",
                        tint = palette.subtext,
                    )
                }
                IconButton(
                    onClick = {
                        commitEditorValue(toggleLinePrefix(editorValue, targetPrefix = "- [ ] "))
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("note_toolbar_checkbox"),
                ) {
                    Icon(
                        Icons.Filled.CheckBox,
                        contentDescription = "Checkbox",
                        tint = palette.accent,
                    )
                }
                IconButton(
                    onClick = {
                        if (undoStack.isNotEmpty()) {
                            redoStack.add(editorValue)
                            editorValue = undoStack.removeAt(undoStack.lastIndex)
                        }
                    },
                    enabled = undoStack.isNotEmpty(),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("note_toolbar_undo"),
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.Undo,
                        contentDescription = "Undo",
                        tint = if (undoStack.isNotEmpty()) palette.title else palette.subtext.copy(alpha = 0.4f),
                    )
                }
                IconButton(
                    onClick = {
                        if (redoStack.isNotEmpty()) {
                            undoStack.add(editorValue)
                            editorValue = redoStack.removeAt(redoStack.lastIndex)
                        }
                    },
                    enabled = redoStack.isNotEmpty(),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("note_toolbar_redo"),
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.Redo,
                        contentDescription = "Redo",
                        tint = if (redoStack.isNotEmpty()) palette.title else palette.subtext.copy(alpha = 0.4f),
                    )
                }
            }
        }
    }
}

private fun applyInlineMarker(
    value: TextFieldValue,
    marker: String,
    placeholder: String,
): TextFieldValue {
    val text = value.text
    val start = value.selection.min.coerceIn(0, text.length)
    val end = value.selection.max.coerceIn(0, text.length)
    val mLen = marker.length

    if (start == end) {
        // Check if cursor sits right before closing marker, e.g. **word|** -> step cursor outside
        if (start + mLen <= text.length && text.substring(start, start + mLen) == marker) {
            return value.copy(selection = TextRange(start + mLen))
        }
        val inserted = "$marker$placeholder$marker"
        val updated = text.substring(0, start) + inserted + text.substring(end)
        return TextFieldValue(
            text = updated,
            selection = TextRange(start + mLen, start + mLen + placeholder.length),
        )
    }

    val selected = text.substring(start, end)
    // Toggle off if selection itself is wrapped by marker or sits immediately inside marker
    if (selected.startsWith(marker) && selected.endsWith(marker) && selected.length >= mLen * 2) {
        val inner = selected.substring(mLen, selected.length - mLen)
        val updated = text.substring(0, start) + inner + text.substring(end)
        return TextFieldValue(
            text = updated,
            selection = TextRange(start, start + inner.length),
        )
    }
    if (start >= mLen && end + mLen <= text.length &&
        text.substring(start - mLen, start) == marker &&
        text.substring(end, end + mLen) == marker
    ) {
        val updated = text.substring(0, start - mLen) + selected + text.substring(end + mLen)
        return TextFieldValue(
            text = updated,
            selection = TextRange(start - mLen, end - mLen),
        )
    }

    val updated = text.substring(0, start) + marker + selected + marker + text.substring(end)
    return TextFieldValue(
        text = updated,
        selection = TextRange(start + mLen, end + mLen),
    )
}

private fun currentLineBounds(text: String, cursor: Int): Pair<Int, Int> {
    val safeCursor = cursor.coerceIn(0, text.length)
    val lineStart = text.lastIndexOf('\n', (safeCursor - 1).coerceAtLeast(0)).let { idx ->
        if (safeCursor == 0 || idx < 0) 0 else idx + 1
    }
    val lineEnd = text.indexOf('\n', safeCursor).let { idx ->
        if (idx < 0) text.length else idx
    }
    return lineStart to lineEnd
}

private fun cycleHeadingOnCurrentLine(value: TextFieldValue): TextFieldValue {
    val text = value.text
    val cursor = value.selection.start.coerceIn(0, text.length)
    val (lineStart, lineEnd) = currentLineBounds(text, cursor)
    val line = text.substring(lineStart, lineEnd)

    val headingMatch = HEADING_REGEX.matchEntire(line)
    val nextLine = when {
        headingMatch == null -> "# ${stripListOrCheckboxPrefix(line)}"
        headingMatch.groupValues[1].length == 1 -> "## ${headingMatch.groupValues[2]}"
        headingMatch.groupValues[1].length == 2 -> "### ${headingMatch.groupValues[2]}"
        else -> headingMatch.groupValues[2]
    }

    val delta = nextLine.length - line.length
    val updated = text.substring(0, lineStart) + nextLine + text.substring(lineEnd)
    val newCursor = (cursor + delta).coerceIn(lineStart, lineStart + nextLine.length)
    return TextFieldValue(text = updated, selection = TextRange(newCursor))
}

private fun toggleLinePrefix(value: TextFieldValue, targetPrefix: String): TextFieldValue {
    val text = value.text
    val cursor = value.selection.start.coerceIn(0, text.length)
    val (lineStart, lineEnd) = currentLineBounds(text, cursor)
    val line = text.substring(lineStart, lineEnd)

    val checkboxMatch = CHECKBOX_REGEX.matchEntire(line)
    val bulletMatch = BULLET_REGEX.matchEntire(line)
    val headingMatch = HEADING_REGEX.matchEntire(line)

    val isTargetCheckbox = targetPrefix == "- [ ] "
    val nextLine = when {
        isTargetCheckbox && checkboxMatch != null -> {
            // Remove checkbox prefix when already a checkbox
            checkboxMatch.groupValues[1] + checkboxMatch.groupValues[3]
        }
        !isTargetCheckbox && bulletMatch != null && checkboxMatch == null -> {
            // Remove bullet prefix when already a bullet
            bulletMatch.groupValues[1] + bulletMatch.groupValues[3]
        }
        checkboxMatch != null -> {
            checkboxMatch.groupValues[1] + targetPrefix + checkboxMatch.groupValues[3]
        }
        bulletMatch != null -> {
            bulletMatch.groupValues[1] + targetPrefix + bulletMatch.groupValues[3]
        }
        headingMatch != null -> {
            targetPrefix + headingMatch.groupValues[2]
        }
        else -> targetPrefix + line
    }

    val delta = nextLine.length - line.length
    val updated = text.substring(0, lineStart) + nextLine + text.substring(lineEnd)
    val newCursor = (cursor + delta).coerceIn(lineStart, lineStart + nextLine.length)
    return TextFieldValue(text = updated, selection = TextRange(newCursor))
}

private fun stripListOrCheckboxPrefix(line: String): String {
    CHECKBOX_REGEX.matchEntire(line)?.let { return it.groupValues[3] }
    BULLET_REGEX.matchEntire(line)?.let { return it.groupValues[3] }
    ORDERED_REGEX.matchEntire(line)?.let { return it.groupValues[3] }
    return line
}

private fun applySmartMarkdownEditing(
    oldValue: TextFieldValue,
    newValue: TextFieldValue,
): TextFieldValue {
    val oldText = oldValue.text
    val newText = newValue.text
    if (oldText == newText || !newValue.selection.collapsed) return newValue

    val cursor = newValue.selection.start.coerceIn(0, newText.length)

    // 1. Smart Enter continuation for checkboxes, bullets, and numbered lists
    if (newText.length == oldText.length + 1 && cursor > 0 && newText[cursor - 1] == '\n') {
        val prevLineEnd = cursor - 1
        val prevLineStart = newText.lastIndexOf('\n', (prevLineEnd - 1).coerceAtLeast(0)).let { idx ->
            if (prevLineEnd == 0 || idx < 0) 0 else idx + 1
        }
        val prevLine = newText.substring(prevLineStart, prevLineEnd)

        val checkboxMatch = CHECKBOX_REGEX.matchEntire(prevLine)
        if (checkboxMatch != null) {
            val indent = checkboxMatch.groupValues[1]
            val body = checkboxMatch.groupValues[3]
            return if (body.isBlank()) {
                // Exit checklist on empty item
                val updated = newText.substring(0, prevLineStart) + newText.substring(cursor)
                TextFieldValue(text = updated, selection = TextRange(prevLineStart))
            } else {
                val continuation = "$indent- [ ] "
                val updated = newText.substring(0, cursor) + continuation + newText.substring(cursor)
                TextFieldValue(text = updated, selection = TextRange(cursor + continuation.length))
            }
        }

        val bulletMatch = BULLET_REGEX.matchEntire(prevLine)
        if (bulletMatch != null) {
            val indent = bulletMatch.groupValues[1]
            val marker = bulletMatch.groupValues[2]
            val body = bulletMatch.groupValues[3]
            return if (body.isBlank()) {
                val updated = newText.substring(0, prevLineStart) + newText.substring(cursor)
                TextFieldValue(text = updated, selection = TextRange(prevLineStart))
            } else {
                val continuation = "$indent$marker "
                val updated = newText.substring(0, cursor) + continuation + newText.substring(cursor)
                TextFieldValue(text = updated, selection = TextRange(cursor + continuation.length))
            }
        }

        val orderedMatch = ORDERED_REGEX.matchEntire(prevLine)
        if (orderedMatch != null) {
            val indent = orderedMatch.groupValues[1]
            val num = orderedMatch.groupValues[2].removeSuffix(".").toIntOrNull()
            val body = orderedMatch.groupValues[3]
            if (num != null) {
                return if (body.isBlank()) {
                    val updated = newText.substring(0, prevLineStart) + newText.substring(cursor)
                    TextFieldValue(text = updated, selection = TextRange(prevLineStart))
                } else {
                    val continuation = "$indent${num + 1}. "
                    val updated = newText.substring(0, cursor) + continuation + newText.substring(cursor)
                    TextFieldValue(text = updated, selection = TextRange(cursor + continuation.length))
                }
            }
        }
    }

    // 2. Smart Backspace: cleanly remove hidden list/checkbox/heading prefix or empty markers
    if (newText.length < oldText.length) {
        val (lineStart, lineEnd) = currentLineBounds(newText, cursor)
        val brokenLine = newText.substring(lineStart, lineEnd)
        val brokenPrefixMatch = Regex("""^(\s*(?:[-*+]\s+\[[ xX]]|[-*+•]|#{1,3}))(.*)$""").matchEntire(brokenLine)
        if (brokenPrefixMatch != null && cursor <= lineStart + brokenPrefixMatch.groupValues[1].length) {
            val oldLineBounds = currentLineBounds(oldText, oldValue.selection.start)
            val oldLine = oldText.substring(oldLineBounds.first, oldLineBounds.second)
            if (CHECKBOX_REGEX.matches(oldLine) || BULLET_REGEX.matches(oldLine) || HEADING_REGEX.matches(oldLine)) {
                val body = brokenPrefixMatch.groupValues[2].trimStart()
                val updated = newText.substring(0, lineStart) + body + newText.substring(lineEnd)
                return TextFieldValue(text = updated, selection = TextRange(lineStart))
            }
        }

        // Remove empty inline marker pairs left when deleting the last inner character
        val emptyMarkerPairs = listOf("******", "****", "**", "____", "``")
        for (pair in emptyMarkerPairs) {
            val half = pair.length / 2
            val checkStart = (cursor - half).coerceAtLeast(0)
            val checkEnd = (cursor + half).coerceAtMost(newText.length)
            if (checkEnd - checkStart == pair.length && newText.substring(checkStart, checkEnd) == pair) {
                val updated = newText.substring(0, checkStart) + newText.substring(checkEnd)
                return TextFieldValue(text = updated, selection = TextRange(checkStart))
            }
        }
    }

    return newValue
}
