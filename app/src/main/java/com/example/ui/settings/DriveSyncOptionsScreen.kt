package com.example.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.StickyNote2
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.SecureConfigStore
import com.example.ui.theme.RemainderrTheme

private data class DriveSyncOptionItem(
    val key: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
)

@Composable
fun DriveSyncOptionsScreen(
    viewModel: SettingsViewModel,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val palette = RemainderrTheme.palette

    val syncOptions = listOf(
        DriveSyncOptionItem(
            key = SecureConfigStore.SYNC_KEY_NOTES,
            title = "Notes & Categories",
            subtitle = "All markdown notes and custom note folders",
            icon = Icons.AutoMirrored.Filled.StickyNote2,
        ),
        DriveSyncOptionItem(
            key = SecureConfigStore.SYNC_KEY_TASKS,
            title = "Pinned & Imported Tasks",
            subtitle = "Pinned tasks and imported schedule JSON tasks",
            icon = Icons.Filled.CheckCircle,
        ),
        DriveSyncOptionItem(
            key = SecureConfigStore.SYNC_KEY_TRANSACTIONS,
            title = "Transactions & Cards",
            subtitle = "Expense logs and saved credit cards",
            icon = Icons.Filled.ReceiptLong,
        ),
        DriveSyncOptionItem(
            key = SecureConfigStore.SYNC_KEY_PASSWORDS,
            title = "Passwords",
            subtitle = "Saved credential vault entries",
            icon = Icons.Filled.Lock,
        ),
        DriveSyncOptionItem(
            key = SecureConfigStore.SYNC_KEY_EXAMS,
            title = "Exams & Results",
            subtitle = "Registrations, streams, and exam marks",
            icon = Icons.Filled.School,
        ),
        DriveSyncOptionItem(
            key = SecureConfigStore.SYNC_KEY_ACADEMIC_SUMMARIES,
            title = "Message Summaries",
            subtitle = "Daily WhatsApp & notification AI summaries",
            icon = Icons.Filled.NotificationsActive,
        ),
        DriveSyncOptionItem(
            key = SecureConfigStore.SYNC_KEY_EMAIL_SUMMARIES,
            title = "Email Summaries",
            subtitle = "AI summaries for tracked email rules",
            icon = Icons.Filled.Email,
        ),
        DriveSyncOptionItem(
            key = SecureConfigStore.SYNC_KEY_GITHUB_SUMMARIES,
            title = "GitHub Summaries",
            subtitle = "Daily commit activity summaries",
            icon = Icons.Filled.Code,
        ),
        DriveSyncOptionItem(
            key = SecureConfigStore.SYNC_KEY_GEMINI_CHAT,
            title = "AI Chat Summaries",
            subtitle = "Focused Gemini chat Q&A and topic categories",
            icon = Icons.Filled.AutoAwesome,
        ),
        DriveSyncOptionItem(
            key = SecureConfigStore.SYNC_KEY_APP_USAGE,
            title = "Daily App Usage",
            subtitle = "Recorded daily app screen time & weekly history",
            icon = Icons.Filled.PieChart,
        ),
        DriveSyncOptionItem(
            key = SecureConfigStore.SYNC_KEY_DOCUMENTS,
            title = "Documents",
            subtitle = "Valuable docs, payment slips & Drive folder tree",
            icon = Icons.Filled.Description,
        ),
        DriveSyncOptionItem(
            key = SecureConfigStore.SYNC_KEY_DIARY,
            title = "Diary & Photos",
            subtitle = "Daily compiled text (.txt) & compressed photos per day",
            icon = Icons.AutoMirrored.Filled.MenuBook,
        ),
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.background)
            .statusBarsPadding(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(top = 18.dp, bottom = 14.dp),
        ) {
            Text(
                text = stringResource(R.string.drive_sync_options_title),
                color = palette.title,
                fontSize = 26.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.5).sp,
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = palette.card),
                border = BorderStroke(1.dp, palette.border),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("drive_sync_options_card"),
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(palette.accent.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CloudSync,
                                    contentDescription = null,
                                    tint = palette.accent,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            Column {
                                Text(
                                    text = "Select What to Sync",
                                    color = palette.title,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = "Choose which data syncs with Google Drive",
                                    color = palette.subtext,
                                    fontSize = 12.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .background(palette.accent.copy(alpha = 0.14f))
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = "${state.enabledDriveSyncItems.size}/${syncOptions.size}",
                                color = palette.accent,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = { viewModel.selectAllDriveSyncItems() },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, palette.border),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("drive_sync_select_all_button"),
                        ) {
                            Text(
                                text = "Select All",
                                color = palette.title,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        OutlinedButton(
                            onClick = { viewModel.clearAllDriveSyncItems() },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, palette.border),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("drive_sync_clear_all_button"),
                        ) {
                            Text(
                                text = "Deselect All",
                                color = palette.subtext,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        syncOptions.forEach { option ->
                            val isEnabled = option.key in state.enabledDriveSyncItems
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 56.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(
                                        if (isEnabled) palette.accent.copy(alpha = 0.10f) else palette.background,
                                    )
                                    .border(
                                        1.dp,
                                        if (isEnabled) palette.accent.copy(alpha = 0.55f) else palette.border,
                                        RoundedCornerShape(14.dp),
                                    )
                                    .clickable { viewModel.toggleDriveSyncItem(option.key) }
                                    .padding(horizontal = 14.dp, vertical = 10.dp)
                                    .testTag("drive_sync_option_${option.key.lowercase()}"),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 10.dp),
                                ) {
                                    Icon(
                                        imageVector = option.icon,
                                        contentDescription = null,
                                        tint = if (isEnabled) palette.accent else palette.subtext,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Column {
                                        Text(
                                            text = option.title,
                                            color = palette.title,
                                            fontSize = 14.5.sp,
                                            fontWeight = FontWeight.Bold,
                                        )
                                        Text(
                                            text = option.subtitle,
                                            color = palette.subtext,
                                            fontSize = 12.sp,
                                        )
                                    }
                                }
                                Switch(
                                    checked = isEnabled,
                                    onCheckedChange = { viewModel.toggleDriveSyncItem(option.key) },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color.White,
                                        checkedTrackColor = palette.accent,
                                        uncheckedThumbColor = palette.subtext,
                                        uncheckedTrackColor = palette.card,
                                    ),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
