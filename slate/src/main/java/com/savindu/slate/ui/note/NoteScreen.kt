package com.savindu.slate.ui.note

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.text.format.DateUtils
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.savindu.slate.R
import com.savindu.slate.ui.components.GlassCapsule
import com.savindu.slate.ui.components.GlassCapsuleIconButton
import com.savindu.slate.ui.components.GlassCircleButton
import com.savindu.slate.ui.components.GlassPillButton
import com.savindu.slate.ui.components.ProvideLiquidGlassBackdrop
import com.savindu.slate.ui.components.SlateIconType
import com.savindu.slate.ui.components.SlateVectorIcon
import com.savindu.slate.ui.components.liquidGlass
import com.savindu.slate.ui.components.liquidGlassBackdropSource
import com.savindu.slate.ui.components.rememberLiquidGlassBackdrop
import com.savindu.slate.ui.theme.LocalSlatePalette
import com.savindu.slate.viewmodel.NoteUiState
import com.savindu.slate.viewmodel.SlateViewModel

@Composable
fun NoteScreen(
    slateId: String,
    uiState: NoteUiState,
    viewModel: SlateViewModel,
    isDark: Boolean,
    onNavigateBack: () -> Unit,
    onLaunchDriveConsent: (PendingIntent) -> Unit = {},
    onLaunchDriveActivityConsent: (Intent) -> Unit = {}
) {
    val context = LocalContext.current
    val palette = LocalSlatePalette.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val backdropState = rememberLiquidGlassBackdrop()

    var activePopover by remember { mutableStateOf(NotePopoverState.NONE) }
    val bodyFocusRequester = remember { FocusRequester() }
    var bodyFieldValue by remember(slateId) {
        mutableStateOf(TextFieldValue(uiState.content, TextRange(uiState.content.length)))
    }

    // Keep TextFieldValue synced with ViewModel on initial load, undo/redo, or checklist toggle
    LaunchedEffect(slateId, uiState.slateId, uiState.content) {
        if (bodyFieldValue.text != uiState.content) {
            val clamped = bodyFieldValue.selection.end.coerceIn(0, uiState.content.length)
            bodyFieldValue = TextFieldValue(
                text = uiState.content,
                selection = TextRange(clamped)
            )
        }
    }

    LaunchedEffect(slateId) {
        viewModel.openNote(slateId)
    }

    LaunchedEffect(uiState.isEditMode) {
        if (!uiState.isEditMode) {
            focusManager.clearFocus()
            keyboardController?.hide()
        }
    }

    DisposableEffect(lifecycleOwner, slateId) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                viewModel.triggerImmediateNoteSave(showBadge = false)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.stopNoteSessionAndSave(expectedSlateId = slateId)
        }
    }

    BackHandler {
        when {
            activePopover == NotePopoverState.SHARE -> activePopover = NotePopoverState.SETTINGS
            activePopover == NotePopoverState.SETTINGS -> activePopover = NotePopoverState.NONE
            uiState.isEditMode && uiState.content.isNotBlank() -> {
                focusManager.clearFocus()
                keyboardController?.hide()
                viewModel.toggleNoteEditMode(false)
            }
            else -> {
                focusManager.clearFocus()
                keyboardController?.hide()
                viewModel.stopNoteSessionAndSave(expectedSlateId = slateId)
                onNavigateBack()
            }
        }
    }

    val relativeUpdated = remember(uiState.updatedAt) {
        if (uiState.updatedAt <= 0L) "" else {
            DateUtils.getRelativeTimeSpanString(
                uiState.updatedAt,
                System.currentTimeMillis(),
                DateUtils.MINUTE_IN_MILLIS,
                DateUtils.FORMAT_ABBREV_RELATIVE
            ).toString()
        }
    }

    ProvideLiquidGlassBackdrop(backdropState = backdropState) {
        Box(modifier = Modifier.fillMaxSize()) {
            // 1. PASSIVE BACKDROP SOURCE (Background Gradient + Ambient Glow — Strictly ZERO .liquidGlass or inputs inside!)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .liquidGlassBackdropSource(backdropState)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(palette.homeBackgroundTop, palette.homeBackgroundBottom)
                        )
                    )
            ) {
                // Soft ambient glow subtle enough to keep text contrast crisp on small screens
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                palette.accentGlow.copy(alpha = if (palette.isDark) 0.14f else 0.10f),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.88f, size.height * 0.12f),
                            radius = size.minDimension * 0.55f
                        ),
                        center = Offset(size.width * 0.88f, size.height * 0.12f),
                        radius = size.minDimension * 0.55f
                    )
                }
            }

            // 2. Scrollable reading/writing column sized cleanly for phones and capped for tablets
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val horizontalPadding = if (maxWidth < 400.dp) 18.dp else 26.dp
                val bottomSpacerHeight = if (uiState.isEditMode) 128.dp else 112.dp

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .imePadding()
                        .verticalScroll(rememberScrollState())
                        .padding(
                            top = 74.dp,
                            start = horizontalPadding,
                            end = horizontalPadding,
                            bottom = 24.dp
                        ),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    val noteCardTint = if (uiState.noteColorArgb != 0L) {
                        Color(uiState.noteColorArgb).copy(alpha = if (palette.isDark) 0.14f else 0.22f)
                    } else {
                        Color.Transparent
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 680.dp)
                            .clip(RoundedCornerShape(28.dp))
                            .background(palette.canvasBackground.copy(alpha = if (palette.isDark) 0.90f else 0.94f))
                            .background(noteCardTint)
                            .border(
                                width = 1.dp,
                                color = Color.White.copy(alpha = if (palette.isDark) 0.14f else 0.62f),
                                shape = RoundedCornerShape(28.dp)
                            )
                            .padding(horizontal = 20.dp, vertical = 22.dp)
                    ) {
                        // Compact metadata strip (word/char count & last modified)
                        Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.note_words_chars, uiState.wordCount, uiState.charCount),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (relativeUpdated.isNotEmpty()) {
                                    Text(
                                        text = "• $relativeUpdated",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = palette.textSecondary.copy(alpha = 0.80f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(1.dp)
                                    .background(palette.textSecondary.copy(alpha = 0.14f))
                            )

                            Spacer(modifier = Modifier.height(16.dp))

                            if (uiState.isEditMode) {
                                BasicTextField(
                                    value = bodyFieldValue,
                                    onValueChange = { updated ->
                                        bodyFieldValue = updated
                                        if (updated.text != uiState.content) {
                                            viewModel.updateNoteContent(updated.text)
                                        }
                                    },
                                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                                        fontSize = 16.sp,
                                        lineHeight = 26.sp,
                                        color = palette.textPrimary
                                    ),
                                    cursorBrush = SolidColor(palette.accentGlow),
                                    keyboardOptions = KeyboardOptions(
                                        capitalization = KeyboardCapitalization.Sentences
                                    ),
                                    decorationBox = { inner ->
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .defaultMinSize(minHeight = 280.dp)
                                        ) {
                                            if (bodyFieldValue.text.isEmpty()) {
                                                Text(
                                                    text = stringResource(R.string.note_body_placeholder),
                                                    style = MaterialTheme.typography.bodyLarge.copy(
                                                        fontSize = 16.sp,
                                                        lineHeight = 26.sp
                                                    ),
                                                    color = palette.textSecondary.copy(alpha = 0.52f)
                                                )
                                            }
                                            inner()
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .focusRequester(bodyFocusRequester)
                                        .testTag("note_body_input")
                                )
                            } else {
                                if (uiState.content.isBlank()) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 36.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        SlateVectorIcon(
                                            icon = SlateIconType.NOTE_TEXT,
                                            contentDescription = null,
                                            size = 38.dp,
                                            tint = palette.accentGlow.copy(alpha = 0.78f)
                                        )
                                        Text(
                                            text = stringResource(R.string.note_empty_view_title),
                                            style = MaterialTheme.typography.titleMedium,
                                            color = palette.textPrimary,
                                            textAlign = TextAlign.Center
                                        )
                                        Text(
                                            text = stringResource(R.string.note_empty_view_hint),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = palette.textSecondary,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.widthIn(max = 280.dp)
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        GlassPillButton(
                                            onClick = { viewModel.toggleNoteEditMode(true) },
                                            active = true,
                                            modifier = Modifier.testTag("note_empty_start_edit_button")
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                SlateVectorIcon(
                                                    icon = SlateIconType.EDIT,
                                                    contentDescription = null,
                                                    size = 18.dp,
                                                    tint = palette.textPrimary
                                                )
                                                Text(
                                                    text = stringResource(R.string.note_start_editing),
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = palette.textPrimary
                                                )
                                            }
                                        }
                                    }
                                } else {
                                    SelectionContainer(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("note_preview_selection_container")
                                    ) {
                                        NoteFormattedViewBody(
                                            content = uiState.content,
                                            onToggleChecklistLine = { lineIndex ->
                                                viewModel.toggleChecklistLine(lineIndex)
                                            }
                                        )
                                    }
                                }
                            }
                        }

                    Spacer(modifier = Modifier.height(bottomSpacerHeight))
                }
            }

            // 2. Floating Top Bar: Back Button + View/Edit Mode Toggle Pill + Settings Button
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                GlassCircleButton(
                    icon = SlateIconType.BACK,
                    contentDescription = stringResource(R.string.action_back),
                    onClick = {
                        focusManager.clearFocus()
                        keyboardController?.hide()
                        viewModel.stopNoteSessionAndSave(expectedSlateId = slateId)
                        onNavigateBack()
                    },
                    size = 48.dp,
                    iconSize = 22.dp,
                    testTagName = "note_back_button"
                )

                // Segmented View / Edit Toggle Pill
                GlassCapsule(
                    cornerRadius = 999.dp,
                    modifier = Modifier.testTag("note_mode_toggle_pill")
                ) {
                    Row(
                        modifier = Modifier.padding(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        NoteModeSegmentButton(
                            icon = SlateIconType.EYE,
                            label = stringResource(R.string.note_mode_view),
                            selected = !uiState.isEditMode,
                            testTag = "note_view_mode_button",
                            onClick = {
                                focusManager.clearFocus()
                                keyboardController?.hide()
                                viewModel.toggleNoteEditMode(false)
                            }
                        )
                        NoteModeSegmentButton(
                            icon = SlateIconType.EDIT,
                            label = stringResource(R.string.note_mode_edit),
                            selected = uiState.isEditMode,
                            testTag = "note_edit_mode_button",
                            onClick = {
                                viewModel.toggleNoteEditMode(true)
                            }
                        )
                    }
                }

                GlassCircleButton(
                    icon = SlateIconType.SETTINGS,
                    contentDescription = stringResource(R.string.action_settings),
                    onClick = {
                        activePopover = if (activePopover == NotePopoverState.NONE) {
                            NotePopoverState.SETTINGS
                        } else {
                            NotePopoverState.NONE
                        }
                    },
                    size = 48.dp,
                    iconSize = 22.dp,
                    active = activePopover != NotePopoverState.NONE,
                    testTagName = "note_settings_button"
                )
            }

            // 3. Saved Badge & Status Toast
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .imePadding()
                    .padding(bottom = 86.dp, start = 24.dp, end = 24.dp)
            ) {
                val bannerText = uiState.toastMessage
                    ?: if (uiState.showSavedBadge) stringResource(R.string.saved_indicator) else null
                AnimatedVisibility(
                    visible = bannerText != null,
                    enter = fadeIn() + scaleIn(initialScale = 0.90f),
                    exit = fadeOut() + scaleOut(targetScale = 0.90f)
                ) {
                    GlassCapsule(
                        cornerRadius = 24.dp,
                        modifier = Modifier.testTag("note_toast_banner")
                    ) {
                        Text(
                            text = bannerText.orEmpty(),
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.textPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp)
                        )
                    }
                }
            }

            // 4. Bottom Action Controls:
            //    - View Mode -> Floating Liquid Glass "Edit" Pill at BottomEnd
            //    - Edit Mode -> Formatting & Undo/Redo Accessory Pill above keyboard
            if (!uiState.isEditMode) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(end = 22.dp, bottom = 22.dp)
                ) {
                    GlassPillButton(
                        onClick = { viewModel.toggleNoteEditMode(true) },
                        active = true,
                        modifier = Modifier.testTag("note_fab_edit")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 13.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SlateVectorIcon(
                                icon = SlateIconType.EDIT,
                                contentDescription = null,
                                size = 20.dp,
                                tint = palette.textPrimary
                            )
                            Text(
                                text = stringResource(R.string.note_mode_edit),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                                color = palette.textPrimary
                            )
                        }
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .imePadding()
                        .padding(horizontal = 14.dp, vertical = 14.dp)
                ) {
                    GlassCapsule(
                        cornerRadius = 999.dp,
                        modifier = Modifier.testTag("note_edit_toolbar")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            GlassCapsuleIconButton(
                                icon = SlateIconType.UNDO,
                                contentDescription = stringResource(R.string.action_undo),
                                onClick = { viewModel.undoNote() },
                                enabled = uiState.canUndo,
                                iconSize = 20.dp,
                                modifier = Modifier.testTag("note_undo_button")
                            )
                            GlassCapsuleIconButton(
                                icon = SlateIconType.REDO,
                                contentDescription = stringResource(R.string.action_redo),
                                onClick = { viewModel.redoNote() },
                                enabled = uiState.canRedo,
                                iconSize = 20.dp,
                                modifier = Modifier.testTag("note_redo_button")
                            )

                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .height(22.dp)
                                    .background(Color.White.copy(alpha = if (palette.isDark) 0.18f else 0.42f))
                            )

                            GlassCapsuleIconButton(
                                icon = SlateIconType.HEADING,
                                contentDescription = stringResource(R.string.note_format_heading),
                                onClick = {
                                    val nextVal = toggleCurrentLinePrefix(bodyFieldValue, "# ")
                                    bodyFieldValue = nextVal
                                    viewModel.updateNoteContent(nextVal.text)
                                },
                                iconSize = 20.dp,
                                modifier = Modifier.testTag("note_format_heading_button")
                            )
                            GlassCapsuleIconButton(
                                icon = SlateIconType.LIST_BULLET,
                                contentDescription = stringResource(R.string.note_format_bullet),
                                onClick = {
                                    val nextVal = toggleCurrentLinePrefix(bodyFieldValue, "- ")
                                    bodyFieldValue = nextVal
                                    viewModel.updateNoteContent(nextVal.text)
                                },
                                iconSize = 20.dp,
                                modifier = Modifier.testTag("note_format_bullet_button")
                            )
                            GlassCapsuleIconButton(
                                icon = SlateIconType.CHECK_SQUARE,
                                contentDescription = stringResource(R.string.note_format_checklist),
                                onClick = {
                                    val nextVal = toggleCurrentLinePrefix(bodyFieldValue, "- [ ] ")
                                    bodyFieldValue = nextVal
                                    viewModel.updateNoteContent(nextVal.text)
                                },
                                iconSize = 20.dp,
                                modifier = Modifier.testTag("note_format_checklist_button")
                            )

                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .height(22.dp)
                                    .background(Color.White.copy(alpha = if (palette.isDark) 0.18f else 0.42f))
                            )

                            GlassCapsuleIconButton(
                                icon = SlateIconType.CHECK,
                                contentDescription = stringResource(R.string.note_mode_view),
                                isActive = true,
                                onClick = {
                                    focusManager.clearFocus()
                                    keyboardController?.hide()
                                    viewModel.toggleNoteEditMode(false)
                                },
                                iconSize = 20.dp,
                                modifier = Modifier.testTag("note_done_edit_button")
                            )
                        }
                    }
                }
            }

            // 5. Scrim + Note Settings & Share Popovers
            if (activePopover != NotePopoverState.NONE) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { activePopover = NotePopoverState.NONE }
                        )
                )
            }

            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(top = 72.dp, end = 16.dp, start = 16.dp)
            ) {
                NoteSettingsGlassPopover(
                    visible = activePopover == NotePopoverState.SETTINGS,
                    uiState = uiState,
                    viewModel = viewModel,
                    onOpenShare = { activePopover = NotePopoverState.SHARE },
                    onDismiss = { activePopover = NotePopoverState.NONE },
                    onDeleted = onNavigateBack
                )

                NoteShareGlassPopover(
                    visible = activePopover == NotePopoverState.SHARE,
                    uiState = uiState,
                    viewModel = viewModel,
                    context = context,
                    activity = context.findHostActivityNote(),
                    onLaunchDriveConsent = onLaunchDriveConsent,
                    onLaunchDriveActivityConsent = onLaunchDriveActivityConsent,
                    onBackToSettings = { activePopover = NotePopoverState.SETTINGS },
                    onDismiss = { activePopover = NotePopoverState.NONE }
                )
            }
        }
    }
}

@Composable
private fun NoteModeSegmentButton(
    icon: SlateIconType,
    label: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    val palette = LocalSlatePalette.current
    Row(
        modifier = Modifier
            .testTag(testTag)
            .defaultMinSize(minHeight = 40.dp)
            .clip(CircleShape)
            .background(
                if (selected) palette.glassBubbleActive else Color.Transparent
            )
            .then(
                if (selected) {
                    Modifier.border(
                        width = 1.dp,
                        color = Color.White.copy(alpha = 0.55f),
                        shape = CircleShape
                    )
                } else {
                    Modifier
                }
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        SlateVectorIcon(
            icon = icon,
            contentDescription = null,
            size = 16.dp,
            tint = if (selected) palette.textPrimary else palette.textSecondary
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = if (selected) palette.textPrimary else palette.textSecondary,
            maxLines = 1
        )
    }
}

private fun toggleCurrentLinePrefix(value: TextFieldValue, prefix: String): TextFieldValue {
    val text = value.text
    val cursor = value.selection.start.coerceIn(0, text.length)
    val lineStart = text.lastIndexOf('\n', startIndex = (cursor - 1).coerceAtLeast(0))
        .let { if (it < 0 || cursor == 0) 0 else it + 1 }
    val rawLineEnd = text.indexOf('\n', startIndex = lineStart)
    val lineEnd = if (rawLineEnd < 0) text.length else rawLineEnd
    val line = text.substring(lineStart, lineEnd)

    val existingChecklist = when {
        line.startsWith("- [ ] ") -> "- [ ] "
        line.startsWith("- [x] ") -> "- [x] "
        line.startsWith("- [X] ") -> "- [X] "
        line.startsWith("# ") -> "# "
        line.startsWith("## ") -> "## "
        line.startsWith("### ") -> "### "
        line.startsWith("- ") -> "- "
        else -> null
    }

    val replacementLine: String
    val deltaCursor: Int
    if (existingChecklist == prefix ||
        (prefix == "- [ ] " && (existingChecklist == "- [x] " || existingChecklist == "- [X] "))
    ) {
        replacementLine = line.removePrefix(existingChecklist.orEmpty())
        deltaCursor = -existingChecklist.orEmpty().length
    } else if (existingChecklist != null) {
        val stripped = line.removePrefix(existingChecklist)
        replacementLine = prefix + stripped
        deltaCursor = prefix.length - existingChecklist.length
    } else {
        replacementLine = prefix + line
        deltaCursor = prefix.length
    }

    val newText = text.substring(0, lineStart) + replacementLine + text.substring(lineEnd)
    val nextCursor = (cursor + deltaCursor).coerceIn(lineStart, lineStart + replacementLine.length)
    return TextFieldValue(
        text = newText,
        selection = TextRange(nextCursor)
    )
}

private tailrec fun Context.findHostActivityNote(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findHostActivityNote()
    else -> null
}
