package com.savindu.slate.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.savindu.slate.R
import com.savindu.slate.model.DriveSyncUiState
import com.savindu.slate.model.SyncStatus
import com.savindu.slate.ui.theme.LocalSlatePalette

/**
 * Compact Liquid Glass Sync Status Pill shown right next to "Sync with Google Drive" in Settings:
 * - Signed out -> Slate dot + "Off"
 * - Logged in & synced -> Emerald green dot + "Active"
 * - Syncing -> Spinning cyan arrows + "Syncing"
 * - Offline -> Amber dot + "Offline"
 * - Error -> Rose dot + "Error"
 */
@Composable
fun DriveInlineStatusBadge(
    driveState: DriveSyncUiState,
    modifier: Modifier = Modifier
) {
    val palette = LocalSlatePalette.current
    val (label, dotColor) = when {
        !driveState.isSignedIn -> stringResource(R.string.sync_status_off) to palette.textSecondary.copy(alpha = 0.55f)
        driveState.status == SyncStatus.SYNCING -> stringResource(R.string.sync_status_syncing) to Color(0xFF0EA5E9)
        driveState.status == SyncStatus.OFFLINE -> stringResource(R.string.sync_status_offline) to Color(0xFFF59E0B)
        driveState.status == SyncStatus.ERROR -> stringResource(R.string.sync_status_error) to Color(0xFFF43F5E)
        else -> stringResource(R.string.sync_status_active) to Color(0xFF10B981)
    }

    val spinTransition = rememberInfiniteTransition(label = "syncSpinBadge")
    val spinDeg by spinTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1050, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "syncSpinAngleBadge"
    )

    Row(
        modifier = modifier
            .testTag("settings_sync_status_chip")
            .clip(CircleShape)
            .background(
                if (driveState.isSyncActive) {
                    dotColor.copy(alpha = if (palette.isDark) 0.18f else 0.14f)
                } else {
                    Color.White.copy(alpha = if (palette.isDark) 0.08f else 0.18f)
                }
            )
            .border(
                width = 1.dp,
                color = if (driveState.isSyncActive) {
                    dotColor.copy(alpha = 0.55f)
                } else {
                    Color.White.copy(alpha = 0.42f)
                },
                shape = CircleShape
            )
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (driveState.isSignedIn && driveState.status == SyncStatus.SYNCING) {
            SlateVectorIcon(
                icon = SlateIconType.SYNC_ARROWS,
                contentDescription = label,
                size = 14.dp,
                tint = dotColor,
                modifier = Modifier.graphicsLayer { rotationZ = spinDeg }
            )
        } else {
            Box(
                modifier = Modifier
                    .size(7.5.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp
            ),
            color = if (driveState.isSignedIn) palette.textPrimary else palette.textSecondary,
            maxLines = 1
        )
    }
}

/**
 * Google Drive Sync section inside the Settings Liquid Glass panel:
 * - Shows "Sync with Google Drive" with inline login state + active sync status badge right beside it
 * - When signed out: tapping the row initiates Google Drive (`drive.file`) sign-in
 * - When signed in: displays logged-in email, active status badge, and `Sync now` / `Sign out` capsules
 */
@Composable
fun DriveSettingsGlassSection(
    driveState: DriveSyncUiState,
    onSignInClick: () -> Unit,
    onSyncNowClick: () -> Unit,
    onSignOutClick: () -> Unit
) {
    val palette = LocalSlatePalette.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(
                if (driveState.isSignedIn) {
                    Color.White.copy(alpha = if (palette.isDark) 0.09f else 0.18f)
                } else {
                    palette.glassBubbleActive
                }
            )
            .border(1.dp, Color.White.copy(alpha = 0.46f), RoundedCornerShape(22.dp))
            .then(
                if (!driveState.isSignedIn) {
                    Modifier
                        .testTag("settings_sync_drive_button")
                        .clickable(onClick = onSignInClick)
                } else {
                    Modifier.testTag("settings_sync_drive_card")
                }
            )
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Primary "Sync with Google Drive" header row + inline Active / Off status badge right next to it
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 36.dp)
                .then(
                    if (driveState.isSignedIn) {
                        Modifier.clickable(onClick = onSyncNowClick)
                    } else {
                        Modifier
                    }
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SlateVectorIcon(
                icon = SlateIconType.CLOUD_SYNC,
                contentDescription = null,
                size = 22.dp,
                tint = palette.iconTint
            )

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.sync_with_drive),
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.5.sp
                    ),
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                val loginSubtitle = if (driveState.isSignedIn) {
                    stringResource(
                        R.string.sync_logged_in_as,
                        driveState.signedInEmail.orEmpty()
                    )
                } else {
                    stringResource(R.string.sync_not_logged_in)
                }

                Text(
                    text = loginSubtitle,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("settings_signed_in_email")
                )
            }

            DriveInlineStatusBadge(driveState = driveState)
        }

        if (driveState.isSignedIn && !driveState.errorMessage.isNullOrBlank()) {
            Text(
                text = driveState.errorMessage,
                style = MaterialTheme.typography.labelSmall,
                color = if (driveState.status == SyncStatus.OFFLINE) {
                    Color(0xFFF59E0B)
                } else {
                    Color(0xFFF43F5E)
                },
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (driveState.isSignedIn) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 44.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = if (palette.isDark) 0.08f else 0.18f))
                        .border(1.dp, Color.White.copy(alpha = 0.40f), CircleShape)
                        .clickable(onClick = onSyncNowClick)
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .testTag("settings_sync_now_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    SlateVectorIcon(
                        icon = SlateIconType.SYNC_ARROWS,
                        contentDescription = null,
                        size = 17.dp,
                        tint = palette.iconTint
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.sync_now),
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = palette.textPrimary,
                        maxLines = 1
                    )
                }

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 44.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = if (palette.isDark) 0.08f else 0.18f))
                        .border(1.dp, Color.White.copy(alpha = 0.40f), CircleShape)
                        .clickable(onClick = onSignOutClick)
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .testTag("settings_sign_out_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    SlateVectorIcon(
                        icon = SlateIconType.LOGOUT,
                        contentDescription = null,
                        size = 17.dp,
                        tint = palette.iconTint
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.sign_out),
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textPrimary,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
