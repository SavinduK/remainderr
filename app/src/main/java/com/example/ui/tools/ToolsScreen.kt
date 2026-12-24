package com.example.ui.tools

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AttachMoney
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.RemainderrTheme

@Composable
fun ToolsScreen(
    onOpenDiary: () -> Unit,
    onOpenPasswords: () -> Unit,
    onOpenTransactions: () -> Unit,
    onOpenDocuments: () -> Unit,
    onOpenSlate: () -> Unit,
    onOpenAppUsage: () -> Unit,
    onOpenGeminiChat: () -> Unit,
    onOpenNotificationTracking: () -> Unit,
    onOpenEmailTracking: () -> Unit,
    onOpenGitHubActivity: () -> Unit,
    onOpenScheduledAi: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = RemainderrTheme.palette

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
                .padding(top = 18.dp, bottom = 16.dp),
        ) {
            Text(
                text = stringResource(R.string.nav_tools),
                color = palette.title,
                fontSize = 28.sp,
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
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ToolsSectionLabel(text = "PERSONAL")

            ToolNavigationCard(
                icon = Icons.AutoMirrored.Filled.MenuBook,
                accentColor = palette.accent,
                title = stringResource(R.string.nav_diary),
                subtitle = "Write daily journal entries & photos",
                testTag = "nav_diary",
                onClick = onOpenDiary,
            )

            ToolNavigationCard(
                icon = Icons.Filled.Key,
                accentColor = palette.taskGreen,
                title = stringResource(R.string.nav_passwords),
                subtitle = "Manage saved credentials securely",
                testTag = "nav_passwords",
                onClick = onOpenPasswords,
            )

            ToolNavigationCard(
                icon = Icons.Filled.AttachMoney,
                accentColor = Color(0xFFF59E0B),
                title = stringResource(R.string.transactions_title),
                subtitle = "Track expenses, income, and cards",
                testTag = "nav_transactions",
                onClick = onOpenTransactions,
            )

            ToolNavigationCard(
                icon = Icons.Filled.Folder,
                accentColor = Color(0xFFF59E0B),
                title = stringResource(R.string.documents_vault_title),
                subtitle = "Compressed PDFs, images & payment slips synced to Drive",
                testTag = "nav_documents_vault",
                onClick = onOpenDocuments,
            )

            ToolNavigationCard(
                icon = Icons.Filled.Draw,
                accentColor = Color(0xFF6366F1),
                title = stringResource(R.string.slate_title),
                subtitle = "Infinite canvas sketches, notes & Drive sync",
                testTag = "nav_slate",
                onClick = onOpenSlate,
            )

            ToolNavigationCard(
                icon = Icons.Filled.PieChart,
                accentColor = palette.taskGreen,
                title = stringResource(R.string.app_usage_title),
                subtitle = "Daily usage calculator, history & weekly report",
                testTag = "nav_app_usage",
                onClick = onOpenAppUsage,
            )

            ToolsSectionLabel(
                text = "AI & AUTOMATION",
                modifier = Modifier.padding(top = 8.dp),
            )

            ToolNavigationCard(
                icon = Icons.Filled.AutoAwesome,
                accentColor = Color(0xFF38BDF8),
                title = stringResource(R.string.gemini_chat_title),
                subtitle = "Ask focused questions & get concise replies",
                testTag = "nav_gemini_chat",
                onClick = onOpenGeminiChat,
            )

            ToolNavigationCard(
                icon = Icons.Filled.NotificationsActive,
                accentColor = palette.accent,
                title = stringResource(R.string.notification_tracking_title),
                subtitle = "Track group & app messages locally",
                testTag = "nav_notification_tracking",
                onClick = onOpenNotificationTracking,
            )

            ToolNavigationCard(
                icon = Icons.Filled.Email,
                accentColor = palette.taskGreen,
                title = stringResource(R.string.email_tracking_title),
                subtitle = "Sign in multiple Gmail accounts & summarize",
                testTag = "nav_email_tracking",
                onClick = onOpenEmailTracking,
            )

            ToolNavigationCard(
                icon = Icons.Filled.Code,
                accentColor = Color(0xFF06B6D4),
                title = stringResource(R.string.github_activity_title),
                subtitle = "Track daily commits & AI summaries",
                testTag = "nav_github_activity",
                onClick = onOpenGitHubActivity,
            )

            ToolNavigationCard(
                icon = Icons.Filled.Schedule,
                accentColor = Color(0xFFA78BFA),
                title = stringResource(R.string.scheduled_ai_title),
                subtitle = "Weekly & monthly short AI search digests",
                testTag = "nav_scheduled_ai",
                onClick = onOpenScheduledAi,
            )
        }
    }
}

@Composable
private fun ToolsSectionLabel(
    text: String,
    modifier: Modifier = Modifier,
) {
    val palette = RemainderrTheme.palette
    Text(
        text = text,
        color = palette.subtext,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.8.sp,
        modifier = modifier.padding(horizontal = 4.dp, vertical = 2.dp),
    )
}

@Composable
private fun ToolNavigationCard(
    icon: ImageVector,
    accentColor: Color,
    title: String,
    subtitle: String,
    testTag: String,
    onClick: () -> Unit,
) {
    val palette = RemainderrTheme.palette
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = palette.card),
        border = BorderStroke(1.dp, palette.border),
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 64.dp)
            .clickable(onClick = onClick)
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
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
                        .size(40.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(accentColor.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Column {
                    Text(
                        text = title,
                        color = palette.title,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = subtitle,
                        color = palette.subtext,
                        fontSize = 12.sp,
                    )
                }
            }
            Icon(
                imageVector = Icons.Filled.ChevronRight,
                contentDescription = title,
                tint = palette.subtext,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
