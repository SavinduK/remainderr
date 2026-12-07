package com.example.ui.settings

import android.accounts.AccountManager
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.SecureConfigStore
import com.example.ui.theme.RemainderrTheme
import com.google.android.gms.common.AccountPicker

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onOpenAiConfig: () -> Unit,
    onOpenGitHubConfig: () -> Unit,
    onOpenWidgetCustomize: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val palette = RemainderrTheme.palette
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }

    val authLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        activity?.let { act ->
            viewModel.handleAuthorizationIntentResult(act, result.resultCode, result.data)
        }
    }

    val accountPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val chosenEmail = result.data?.getStringExtra(AccountManager.KEY_ACCOUNT_NAME)
            if (!chosenEmail.isNullOrBlank() && activity != null) {
                viewModel.startDriveAction(activity, DriveAction.CONNECT, accountEmail = chosenEmail)
            }
        }
    }

    val launchDriveAccountPicker: () -> Unit = {
        val pickerIntent = AccountPicker.newChooseAccountIntent(
            AccountPicker.AccountChooserOptions.Builder()
                .setAllowableAccountsTypes(listOf("com.google"))
                .setAlwaysShowAccountPicker(true)
                .build(),
        )
        runCatching { accountPickerLauncher.launch(pickerIntent) }
            .onFailure {
                activity?.let { act -> viewModel.startDriveAction(act, DriveAction.CONNECT) }
            }
    }

    LaunchedEffect(state.pendingResolution) {
        val intentSender = state.pendingResolution ?: return@LaunchedEffect
        viewModel.consumeResolution()
        authLauncher.launch(IntentSenderRequest.Builder(intentSender).build())
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.background)
            .statusBarsPadding(),
    ) {
        // Header
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(top = 18.dp, bottom = 16.dp),
        ) {
            Text(
                text = stringResource(R.string.settings_title),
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
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Google Drive Sync Card
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = palette.card),
                border = BorderStroke(1.dp, palette.border),
                modifier = Modifier.fillMaxWidth(),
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
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(palette.accent.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Cloud,
                                    contentDescription = null,
                                    tint = palette.accent,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            Column {
                                Text(
                                    text = stringResource(R.string.google_drive_sync),
                                    color = palette.title,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = if (state.isConnected) state.connectedEmail else "Cloud backup & device sync",
                                    color = palette.subtext,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        val statusColor = if (state.isConnected) palette.success else palette.subtext
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .background(statusColor.copy(alpha = 0.14f))
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = if (state.isConnected) "Connected" else "Offline",
                                color = statusColor,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    if (!state.isConnected) {
                        Button(
                            onClick = launchDriveAccountPicker,
                            enabled = !state.isSyncing && activity != null,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("connect_google_drive_button"),
                        ) {
                            if (state.isSyncing) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.Cloud,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Connect Google Drive",
                                    color = Color.White,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            OutlinedButton(
                                onClick = { viewModel.disconnectDrive() },
                                enabled = !state.isSyncing,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, palette.delete.copy(alpha = 0.55f)),
                                contentPadding = PaddingValues(vertical = 12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("drive_disconnect_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Logout,
                                    contentDescription = null,
                                    tint = palette.delete,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Logout",
                                    color = palette.delete,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }

                            Button(
                                onClick = { activity?.let { viewModel.startDriveAction(it, DriveAction.SYNC) } },
                                enabled = !state.isSyncing && activity != null,
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
                                contentPadding = PaddingValues(vertical = 12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("drive_sync_now_button"),
                            ) {
                                if (state.isSyncing) {
                                    CircularProgressIndicator(
                                        color = Color.White,
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Syncing...",
                                        color = Color.White,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Filled.Sync,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Sync Now",
                                        color = Color.White,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // AI Configuration Navigation Card
            SettingsNavigationCard(
                icon = Icons.Filled.AutoAwesome,
                title = stringResource(R.string.ai_config_title),
                subtitle = if (state.isGeminiKeySaved) {
                    "Model: ${state.selectedGeminiModelId}"
                } else {
                    "Configure Gemini API key & models"
                },
                testTag = "nav_ai_config",
                onClick = onOpenAiConfig,
            )

            // GitHub Sync Navigation Card (opens separate details screen)
            SettingsNavigationCard(
                icon = Icons.Filled.Code,
                title = stringResource(R.string.github_sync_title),
                subtitle = if (state.isGitHubTokenSaved && state.gitHubUsername.isNotBlank()) {
                    "@${state.gitHubUsername} • Personal token active"
                } else if (state.isGitHubTokenSaved) {
                    "Personal Access Token connected"
                } else {
                    "Configure Personal Access Token"
                },
                testTag = "nav_github_sync",
                onClick = onOpenGitHubConfig,
            )

            // Widget Customize Navigation Card (opens separate screen)
            val optionalLabel = state.widgetOptionalTabs.joinToString(", ") { tab ->
                when (tab) {
                    SecureConfigStore.WIDGET_TAB_EMAIL -> "Email"
                    SecureConfigStore.WIDGET_TAB_GITHUB -> "GitHub"
                    SecureConfigStore.WIDGET_TAB_SCHEDULED -> "Scheduled"
                    else -> tab
                }
            }
            SettingsNavigationCard(
                icon = Icons.Filled.Widgets,
                title = stringResource(R.string.widget_customize_title),
                subtitle = "Tasks, Messages + $optionalLabel",
                testTag = "nav_widget_customize",
                onClick = onOpenWidgetCustomize,
            )

            // Gemini Chat Categories Management Card
            GeminiChatCategoriesCard(
                categories = state.chatCategories,
                newCategoryInput = state.newChatCategoryInput,
                onNewCategoryChanged = viewModel::onNewChatCategoryChanged,
                onAddCategory = viewModel::addChatCategory,
                onRemoveCategory = viewModel::removeChatCategory,
            )
        }
    }

    if (state.restoreConfirmVisible) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissRestoreConfirm() },
            containerColor = palette.card,
            title = {
                Text(
                    text = "Restore from Google Drive",
                    color = palette.title,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Text(
                    text = "This will replace your local notes, tasks, transactions, passwords, and exams with the data stored in \"${state.folderName}\" on Google Drive.",
                    color = palette.subtext,
                )
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissRestoreConfirm() }) {
                    Text(stringResource(R.string.action_cancel), color = palette.subtext)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.dismissRestoreConfirm()
                        activity?.let { viewModel.startDriveAction(it, DriveAction.RESTORE) }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
                ) {
                    Text("Restore", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
        )
    }

    if (state.alertTitle != null && state.alertMessage != null) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissAlert() },
            containerColor = palette.card,
            title = {
                Text(
                    text = state.alertTitle.orEmpty(),
                    color = palette.title,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Text(
                    text = state.alertMessage.orEmpty(),
                    color = palette.subtext,
                )
            },
            confirmButton = {
                TextButton(onClick = { viewModel.dismissAlert() }) {
                    Text("OK", color = palette.accent, fontWeight = FontWeight.Bold)
                }
            },
        )
    }
}

@Composable
private fun SettingsNavigationCard(
    icon: ImageVector,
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
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(palette.accent.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = palette.accent,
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GeminiChatCategoriesCard(
    categories: List<String>,
    newCategoryInput: String,
    onNewCategoryChanged: (String) -> Unit,
    onAddCategory: () -> Unit,
    onRemoveCategory: (String) -> Unit,
) {
    val palette = RemainderrTheme.palette
    val categoryColors = listOf(
        Color(0xFF3B82F6),
        Color(0xFF10B981),
        Color(0xFFF59E0B),
        Color(0xFFA78BFA),
        Color(0xFFEC4899),
        Color(0xFF06B6D4),
    )

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = palette.card),
        border = BorderStroke(1.dp, palette.border),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("gemini_chat_categories_card"),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(palette.accent.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Category,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Column {
                    Text(
                        text = stringResource(R.string.gemini_chat_categories_title),
                        color = palette.title,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "Auto-sort Gemini chats into your custom topics",
                        color = palette.subtext,
                        fontSize = 12.sp,
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                categories.forEachIndexed { index, category ->
                    val isDefault = category.equals(
                        SecureConfigStore.DEFAULT_CHAT_CATEGORY,
                        ignoreCase = true,
                    )
                    val dotColor = if (isDefault) {
                        Color(0xFF64748B)
                    } else {
                        categoryColors[index % categoryColors.size]
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .defaultMinSize(minHeight = 40.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(dotColor.copy(alpha = 0.14f))
                            .padding(
                                start = 12.dp,
                                end = if (isDefault) 12.dp else 4.dp,
                                top = 4.dp,
                                bottom = 4.dp,
                            )
                            .testTag("settings_chat_category_chip_$category"),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(dotColor),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = category,
                            color = palette.title,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        if (isDefault) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Default",
                                color = palette.subtext,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        } else {
                            IconButton(
                                onClick = { onRemoveCategory(category) },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("remove_chat_category_$category"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Remove $category",
                                    tint = palette.subtext,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = newCategoryInput,
                    onValueChange = onNewCategoryChanged,
                    placeholder = {
                        Text(
                            text = "Add category (e.g. Research)",
                            color = palette.subtext,
                            fontSize = 13.sp,
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { onAddCategory() }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = palette.title,
                        unfocusedTextColor = palette.title,
                        focusedBorderColor = palette.accent,
                        unfocusedBorderColor = palette.border,
                        cursorColor = palette.accent,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("new_chat_category_input"),
                )
                Button(
                    onClick = onAddCategory,
                    enabled = newCategoryInput.trim().isNotBlank(),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("add_chat_category_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.action_add),
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}
