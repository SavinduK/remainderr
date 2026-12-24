package com.savindu.slate.ui.note

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.savindu.slate.R
import com.savindu.slate.ui.components.SlateIconType
import com.savindu.slate.ui.components.SlateVectorIcon
import com.savindu.slate.ui.components.liquidGlass
import com.savindu.slate.ui.theme.LocalSlatePalette
import com.savindu.slate.viewmodel.NoteUiState
import com.savindu.slate.viewmodel.SlateViewModel

enum class NotePopoverState {
    NONE,
    SETTINGS,
    SHARE
}

@Composable
fun NoteSettingsGlassPopover(
    visible: Boolean,
    uiState: NoteUiState,
    viewModel: SlateViewModel,
    onOpenShare: () -> Unit,
    onDismiss: () -> Unit,
    onDeleted: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSlatePalette.current

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(spring(stiffness = Spring.StiffnessMedium)) +
            scaleIn(
                initialScale = 0.88f,
                transformOrigin = TransformOrigin(0.92f, 0f),
                animationSpec = spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMediumLow)
            ),
        exit = fadeOut(spring(stiffness = Spring.StiffnessMedium)) +
            scaleOut(
                targetScale = 0.90f,
                transformOrigin = TransformOrigin(0.92f, 0f)
            ),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .widthIn(min = 264.dp, max = 324.dp)
                .liquidGlass(shape = RoundedCornerShape(28.dp), isMenu = true)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
                .testTag("note_settings_popover"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = stringResource(R.string.note_settings_title),
                style = MaterialTheme.typography.titleMedium,
                color = palette.textPrimary
            )

            NoteActionRow(
                icon = SlateIconType.SHARE,
                label = stringResource(R.string.action_share),
                trailingIcon = SlateIconType.CHEVRON_RIGHT,
                testTag = "note_settings_share_button",
                onClick = onOpenShare
            )

            NoteActionRow(
                icon = if (uiState.backupEnabled) SlateIconType.CLOUD_DONE else SlateIconType.CLOUD_OFF,
                label = stringResource(R.string.slate_backup_title),
                subtitle = stringResource(
                    if (uiState.backupEnabled) R.string.slate_backup_enabled else R.string.slate_backup_disabled
                ),
                active = uiState.backupEnabled,
                testTag = "note_backup_toggle_button",
                onClick = {
                    viewModel.toggleCurrentNoteBackup()
                }
            )

            NoteActionRow(
                icon = SlateIconType.TRASH,
                label = stringResource(R.string.delete_slate),
                tint = Color(0xFFE11D48),
                testTag = "note_delete_button",
                onClick = {
                    onDismiss()
                    viewModel.deleteCurrentNote(onDeleted)
                }
            )
        }
    }
}

@Composable
fun NoteShareGlassPopover(
    visible: Boolean,
    uiState: NoteUiState,
    viewModel: SlateViewModel,
    context: Context,
    activity: Activity?,
    onLaunchDriveConsent: (PendingIntent) -> Unit,
    onLaunchDriveActivityConsent: (Intent) -> Unit,
    onBackToSettings: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSlatePalette.current
    val preparingLinkNotice = stringResource(R.string.share_link_creating)
    val signInNeededNotice = stringResource(R.string.share_link_sign_in_needed)
    val shareLinkBodyTemplate = stringResource(R.string.share_note_link_body_template)
    val noteLabel = stringResource(R.string.note_badge_label)
    val solidBgArgb = palette.canvasBackground.toArgb()

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(spring(stiffness = Spring.StiffnessMedium)) +
            scaleIn(
                initialScale = 0.88f,
                transformOrigin = TransformOrigin(0.92f, 0f),
                animationSpec = spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMediumLow)
            ),
        exit = fadeOut(spring(stiffness = Spring.StiffnessMedium)) +
            scaleOut(
                targetScale = 0.90f,
                transformOrigin = TransformOrigin(0.92f, 0f)
            ),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .widthIn(min = 264.dp, max = 324.dp)
                .liquidGlass(shape = RoundedCornerShape(28.dp), isMenu = true)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
                .testTag("note_share_popover"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .testTag("note_share_back_button")
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = if (palette.isDark) 0.08f else 0.16f))
                        .border(1.dp, Color.White.copy(alpha = 0.38f), CircleShape)
                        .clickable(onClick = onBackToSettings),
                    contentAlignment = Alignment.Center
                ) {
                    SlateVectorIcon(
                        icon = SlateIconType.BACK,
                        contentDescription = stringResource(R.string.action_back),
                        size = 18.dp,
                        tint = palette.textPrimary
                    )
                }

                Text(
                    text = stringResource(R.string.share_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.textPrimary,
                    modifier = Modifier.weight(1f)
                )
            }

            NoteShareOptionCard(
                icon = SlateIconType.SHARE,
                title = stringResource(R.string.note_share_text),
                subtitle = stringResource(R.string.note_share_text_sub),
                testTag = "note_share_text_button",
                onClick = {
                    onDismiss()
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, uiState.content)
                    }
                    context.startActivity(Intent.createChooser(shareIntent, null))
                }
            )

            NoteShareOptionCard(
                icon = SlateIconType.PDF_DOC,
                title = stringResource(R.string.share_option_pdf_a4),
                subtitle = stringResource(R.string.share_option_pdf_a4_sub),
                testTag = "note_share_pdf_button",
                onClick = {
                    onDismiss()
                    viewModel.exportNotePdfA4(solidBgArgb) { uri ->
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "application/pdf"
                            putExtra(Intent.EXTRA_STREAM, uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(Intent.createChooser(intent, null))
                    }
                }
            )

            NoteShareOptionCard(
                icon = SlateIconType.LINK,
                title = stringResource(R.string.share_option_drive_link),
                subtitle = stringResource(R.string.share_option_drive_link_sub),
                testTag = "note_share_link_button",
                onClick = {
                    onDismiss()
                    viewModel.shareNoteEditableDriveLink(
                        activity = activity,
                        onLaunchConsent = onLaunchDriveConsent,
                        onLaunchActivityConsent = onLaunchDriveActivityConsent,
                        preparingNotice = preparingLinkNotice,
                        signInNeededNotice = signInNeededNotice
                    ) { shareUrl ->
                        val body = String.format(shareLinkBodyTemplate, shareUrl)
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, noteLabel)
                            putExtra(Intent.EXTRA_TEXT, body)
                        }
                        context.startActivity(Intent.createChooser(intent, null))
                    }
                }
            )
        }
    }
}

@Composable
private fun NoteShareOptionCard(
    icon: SlateIconType,
    title: String,
    subtitle: String?,
    testTag: String,
    onClick: () -> Unit
) {
    val palette = LocalSlatePalette.current
    val shape = RoundedCornerShape(20.dp)

    Row(
        modifier = Modifier
            .testTag(testTag)
            .fillMaxWidth()
            .defaultMinSize(minHeight = 52.dp)
            .clip(shape)
            .background(Color.White.copy(alpha = if (palette.isDark) 0.09f else 0.18f))
            .border(1.dp, Color.White.copy(alpha = 0.40f), shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SlateVectorIcon(
            icon = icon,
            contentDescription = null,
            size = 21.dp,
            tint = palette.textPrimary
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun NoteActionRow(
    icon: SlateIconType,
    label: String,
    subtitle: String? = null,
    trailingIcon: SlateIconType? = null,
    tint: Color? = null,
    active: Boolean = false,
    testTag: String,
    onClick: () -> Unit
) {
    val palette = LocalSlatePalette.current
    val resolvedTint = tint ?: palette.textPrimary
    val shape = RoundedCornerShape(18.dp)

    Row(
        modifier = Modifier
            .testTag(testTag)
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clip(shape)
            .background(
                if (active) {
                    palette.glassBubbleActive
                } else {
                    Color.White.copy(alpha = if (palette.isDark) 0.08f else 0.16f)
                }
            )
            .border(1.dp, Color.White.copy(alpha = 0.42f), shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SlateVectorIcon(
            icon = icon,
            contentDescription = null,
            size = 20.dp,
            tint = resolvedTint
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = resolvedTint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (trailingIcon != null) {
            SlateVectorIcon(
                icon = trailingIcon,
                contentDescription = null,
                size = 16.dp,
                tint = palette.textSecondary
            )
        }
    }
}

@Composable
fun NoteFormattedViewBody(
    content: String,
    onToggleChecklistLine: (Int) -> Unit
) {
    val palette = LocalSlatePalette.current
    val lines = remember(content) { content.split('\n') }
    val checklistDesc = stringResource(R.string.note_toggle_checklist_item)

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        lines.forEachIndexed { index, rawLine ->
            val trimmedStart = rawLine.trimStart()
            when {
                trimmedStart.startsWith("### ") -> {
                    Text(
                        text = trimmedStart.removePrefix("### "),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                            lineHeight = 25.sp
                        ),
                        color = palette.textPrimary,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
                trimmedStart.startsWith("## ") -> {
                    Text(
                        text = trimmedStart.removePrefix("## "),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 20.sp,
                            fontWeight = FontWeight.SemiBold,
                            lineHeight = 28.sp
                        ),
                        color = palette.textPrimary,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
                trimmedStart.startsWith("# ") -> {
                    Text(
                        text = trimmedStart.removePrefix("# "),
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontSize = 23.sp,
                            fontWeight = FontWeight.SemiBold,
                            lineHeight = 30.sp
                        ),
                        color = palette.textPrimary,
                        modifier = Modifier.padding(top = 10.dp)
                    )
                }
                rawLine.startsWith("- [x] ") || rawLine.startsWith("- [X] ") || rawLine.startsWith("- [ ] ") -> {
                    val checked = rawLine.startsWith("- [x] ") || rawLine.startsWith("- [X] ")
                    val itemText = rawLine.drop(6)
                    Row(
                        modifier = Modifier
                            .testTag("note_checklist_row_$index")
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onToggleChecklistLine(index) }
                            .padding(vertical = 8.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .defaultMinSize(minWidth = 22.dp, minHeight = 22.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(
                                    if (checked) palette.accentGlow.copy(alpha = 0.25f)
                                    else Color.White.copy(alpha = if (palette.isDark) 0.08f else 0.28f)
                                )
                                .border(
                                    1.2.dp,
                                    if (checked) palette.accentGlow else palette.textSecondary.copy(alpha = 0.55f),
                                    RoundedCornerShape(7.dp)
                                )
                                .padding(3.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (checked) {
                                SlateVectorIcon(
                                    icon = SlateIconType.CHECK,
                                    contentDescription = checklistDesc,
                                    size = 14.dp,
                                    tint = palette.accentGlow
                                )
                            }
                        }
                        Text(
                            text = itemText.ifEmpty { " " },
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontSize = 16.sp,
                                lineHeight = 24.sp,
                                textDecoration = if (checked) TextDecoration.LineThrough else TextDecoration.None
                            ),
                            color = if (checked) palette.textSecondary else palette.textPrimary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                trimmedStart.startsWith("- ") || trimmedStart.startsWith("* ") -> {
                    val bulletText = trimmedStart.drop(2)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 6.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .padding(top = 10.dp)
                                .defaultMinSize(minWidth = 6.dp, minHeight = 6.dp)
                                .clip(CircleShape)
                                .background(palette.accentGlow)
                        )
                        Text(
                            text = bulletText,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontSize = 16.sp,
                                lineHeight = 25.sp
                            ),
                            color = palette.textPrimary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                rawLine.isEmpty() -> {
                    Box(modifier = Modifier.height(10.dp))
                }
                else -> {
                    Text(
                        text = rawLine,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontSize = 16.sp,
                            lineHeight = 26.sp
                        ),
                        color = palette.textPrimary
                    )
                }
            }
        }
    }
}
