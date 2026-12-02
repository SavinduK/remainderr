package com.example.ui.settings

import android.accounts.AccountManager
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.EmailBatchSummaryEntity
import com.example.data.local.SignedInGmailAccount
import com.example.data.local.TrackedEmailMessageEntity
import com.example.data.local.TrackedEmailRuleEntity
import com.example.ui.theme.RemainderrTheme
import com.google.android.gms.common.AccountPicker
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EmailTrackingScreen(
    viewModel: EmailTrackingViewModel,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val palette = RemainderrTheme.palette
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshConfigSnapshot()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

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
                viewModel.connectPickedAccount(activity, chosenEmail)
            }
        }
    }

    val launchGoogleAccountPicker: () -> Unit = {
        val pickerIntent = AccountPicker.newChooseAccountIntent(
            AccountPicker.AccountChooserOptions.Builder()
                .setAllowableAccountsTypes(listOf("com.google"))
                .setAlwaysShowAccountPicker(true)
                .build(),
        )
        runCatching { accountPickerLauncher.launch(pickerIntent) }
            .onFailure { err ->
                viewModel.reportUiError(err.message ?: "Unable to open Google account picker.")
            }
    }

    LaunchedEffect(state.pendingResolution) {
        val intentSender = state.pendingResolution ?: return@LaunchedEffect
        viewModel.consumeResolution()
        authLauncher.launch(IntentSenderRequest.Builder(intentSender).build())
    }

    var settingsPanelOpen by rememberSaveable { mutableStateOf(false) }
    var showAddEmailDialog by remember { mutableStateOf(false) }
    var isEmailDataExpanded by rememberSaveable { mutableStateOf(false) }
    var selectedRuleFilter by rememberSaveable { mutableStateOf<String?>(null) }

    val availableRuleEmails = remember(state.emails) {
        state.emails.map { it.ruleEmail.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase(Locale.US) }
    }

    val filteredEmails = remember(state.emails, selectedRuleFilter) {
        val filter = selectedRuleFilter
        if (filter == null) state.emails
        else state.emails.filter { it.ruleEmail.equals(filter, ignoreCase = true) }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.background)
            .statusBarsPadding(),
    ) {
        // Minimal Header matching NotificationTrackingScreen
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 22.dp, end = 10.dp, top = 12.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.email_tracking_title),
                color = palette.title,
                fontSize = 24.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.5).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = { settingsPanelOpen = true },
                modifier = Modifier
                    .size(48.dp)
                    .testTag("email_tracker_settings_button"),
            ) {
                Icon(
                    imageVector = Icons.Filled.Tune,
                    contentDescription = "Email tracking settings",
                    tint = if (!state.isConnected) palette.subtext else palette.accent,
                    modifier = Modifier.size(22.dp),
                )
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.weight(1f),
        ) {
            // Optional Status Banner
            state.statusMessage?.let { msg ->
                item(key = "email_status_banner") {
                    val accentColor = if (state.isStatusError) palette.taskRed else palette.accent
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(accentColor.copy(alpha = 0.12f))
                            .border(1.dp, accentColor.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                            .padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = msg,
                            color = palette.title,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp),
                        )
                        IconButton(
                            onClick = { viewModel.dismissStatus() },
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Dismiss status",
                                tint = palette.subtext,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }

            // Minimal Action Row (Fetch & Summarize New)
            if (state.isConnected) {
                item(key = "email_quick_actions") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = {
                                activity?.let { act ->
                                    viewModel.fetchEmailsAcrossEnabledAccounts(act)
                                }
                            },
                            enabled = !state.isFetchingEmails &&
                                !state.isSummarizing &&
                                activity != null &&
                                state.signedInAccounts.any { it.isEnabled },
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.65f)),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("fetch_gmail_emails_button"),
                        ) {
                            if (state.isFetchingEmails) {
                                CircularProgressIndicator(
                                    color = palette.accent,
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Fetching...",
                                    color = palette.accent,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = null,
                                    tint = palette.accent,
                                    modifier = Modifier.size(17.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Fetch",
                                    color = palette.accent,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                )
                            }
                        }

                        Button(
                            onClick = { viewModel.summarize14DayBatches() },
                            enabled = !state.isSummarizing &&
                                !state.isFetchingEmails &&
                                state.unsummarizedCount > 0,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1.25f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("summarize_emails_button"),
                        ) {
                            if (state.isSummarizing) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Summarizing...",
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.AutoAwesome,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(17.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                val label = if (state.unsummarizedCount > 0) {
                                    "Summarize (${state.unsummarizedCount} New)"
                                } else {
                                    "Up to Date"
                                }
                                Text(
                                    text = label,
                                    color = Color.White,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }

            // Summaries List (Latest Updates First)
            if (state.summaries.isEmpty() && !state.isConnected) {
                item(key = "empty_email_setup") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp, horizontal = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = "No Gmail accounts configured",
                            color = palette.subtext,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        TextButton(
                            onClick = { settingsPanelOpen = true },
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("open_email_settings_button"),
                        ) {
                            Text(
                                text = "Configure",
                                color = palette.accent,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            } else if (state.summaries.isEmpty()) {
                item(key = "empty_email_summaries") {
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = palette.card),
                        border = BorderStroke(1.dp, palette.border),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "No summaries yet. Tap Fetch, then Summarize.",
                            color = palette.subtext,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
            } else {
                item(key = "summaries_section_label") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Summaries (${state.summaries.size})",
                            color = palette.title,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold,
                        )
                        Text(
                            text = "Latest first",
                            color = palette.subtext,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }

                items(state.summaries, key = { "email_summary_${it.id}" }) { summary ->
                    EmailBatchSummaryCard(
                        summary = summary,
                        onDelete = { viewModel.deleteSummary(summary.id) },
                    )
                }
            }

            // Collapsed Stored Email Data Section
            if (state.emails.isNotEmpty()) {
                item(key = "collapsed_email_data_toggle") {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = palette.card),
                        border = BorderStroke(1.dp, palette.border),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 52.dp)
                            .clickable { isEmailDataExpanded = !isEmailDataExpanded }
                            .testTag("toggle_email_data_section"),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Stored Email Data (${state.emails.size})",
                                    color = palette.title,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = if (isEmailDataExpanded) "Tap to collapse" else "Collapsed • Tap to inspect",
                                    color = palette.subtext,
                                    fontSize = 12.sp,
                                )
                            }
                            Icon(
                                imageVector = if (isEmailDataExpanded) {
                                    Icons.Filled.KeyboardArrowUp
                                } else {
                                    Icons.Filled.KeyboardArrowDown
                                },
                                contentDescription = if (isEmailDataExpanded) "Collapse email data" else "Expand email data",
                                tint = palette.subtext,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }

                if (isEmailDataExpanded) {
                    if (availableRuleEmails.size > 1) {
                        item(key = "email_data_filter_chips") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                EmailFilterChip(
                                    label = "All",
                                    selected = selectedRuleFilter == null,
                                    onClick = { selectedRuleFilter = null },
                                )
                                availableRuleEmails.forEach { addr ->
                                    val selected = selectedRuleFilter.equals(addr, ignoreCase = true)
                                    EmailFilterChip(
                                        label = addr,
                                        selected = selected,
                                        onClick = { selectedRuleFilter = if (selected) null else addr },
                                    )
                                }
                            }
                        }
                    }

                    items(filteredEmails, key = { "stored_email_${it.id}" }) { email ->
                        StoredEmailMessageCard(
                            email = email,
                            onDelete = { viewModel.deleteStoredEmail(email.id) },
                        )
                    }
                }
            }

            item(key = "bottom_spacer") {
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }

    if (settingsPanelOpen) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { settingsPanelOpen = false },
            sheetState = sheetState,
            containerColor = palette.card,
            modifier = Modifier.testTag("email_tracker_settings_panel"),
        ) {
            EmailTrackerSettingsPanelContent(
                state = state,
                hasActivity = activity != null,
                onDismissStatus = { viewModel.dismissStatus() },
                onAddAccountClick = launchGoogleAccountPicker,
                onToggleAccount = { viewModel.toggleSignedInAccount(it) },
                onRemoveAccount = { viewModel.disconnectSignedInAccount(it.email) },
                onAddFilterClick = { showAddEmailDialog = true },
                onToggleRule = { viewModel.toggleTrackedEmail(it) },
                onDeleteRule = { viewModel.deleteTrackedEmailRule(it.id) },
                onClearSummaries = { viewModel.clearAllSummaries() },
                onClearStoredEmails = { viewModel.clearAllStoredEmails() },
                onClose = { settingsPanelOpen = false },
            )
        }
    }

    if (showAddEmailDialog) {
        AddTrackedEmailDialog(
            onDismiss = { showAddEmailDialog = false },
            onSave = { email, label ->
                if (viewModel.addTrackedEmail(email, label)) {
                    showAddEmailDialog = false
                }
            },
        )
    }
}

@Composable
private fun EmailTrackerSettingsPanelContent(
    state: EmailTrackingUiState,
    hasActivity: Boolean,
    onDismissStatus: () -> Unit,
    onAddAccountClick: () -> Unit,
    onToggleAccount: (SignedInGmailAccount) -> Unit,
    onRemoveAccount: (SignedInGmailAccount) -> Unit,
    onAddFilterClick: () -> Unit,
    onToggleRule: (TrackedEmailRuleEntity) -> Unit,
    onDeleteRule: (TrackedEmailRuleEntity) -> Unit,
    onClearSummaries: () -> Unit,
    onClearStoredEmails: () -> Unit,
    onClose: () -> Unit,
) {
    val palette = RemainderrTheme.palette

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight(0.88f),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 12.dp, top = 4.dp, bottom = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Settings",
                color = palette.title,
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold,
            )
            TextButton(
                onClick = onClose,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
            ) {
                Text(
                    text = stringResource(R.string.action_done),
                    color = palette.accent,
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        HorizontalDivider(color = palette.border)

        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.weight(1f),
        ) {
            if (state.statusMessage != null) {
                item(key = "panel_email_status") {
                    AnimatedVisibility(visible = state.statusMessage != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(palette.background)
                                .border(1.dp, palette.border, RoundedCornerShape(12.dp))
                                .padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = state.statusMessage.orEmpty(),
                                color = palette.title,
                                fontSize = 13.sp,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp),
                            )
                            IconButton(
                                onClick = onDismissStatus,
                                modifier = Modifier.size(48.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Dismiss",
                                    tint = palette.subtext,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Gmail Accounts Section
            item(key = "panel_gmail_accounts_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Gmail Accounts (${state.signedInAccounts.size})",
                        color = palette.title,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    TextButton(
                        onClick = onAddAccountClick,
                        enabled = !state.isFetchingEmails && !state.isSummarizing && hasActivity,
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("add_gmail_account_button"),
                    ) {
                        Text(
                            text = "Add Account",
                            color = palette.accent,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }

            if (state.signedInAccounts.isEmpty()) {
                item(key = "panel_empty_accounts") {
                    Text(
                        text = "None",
                        color = palette.subtext,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
            } else {
                items(state.signedInAccounts, key = { "panel_acct_${it.email}" }) { account ->
                    SignedInGmailAccountRow(
                        account = account,
                        enabled = !state.isFetchingEmails && !state.isSummarizing,
                        onToggle = { onToggleAccount(account) },
                        onRemove = { onRemoveAccount(account) },
                    )
                }
            }

            // Sender Filters Section
            item(key = "panel_sender_filters_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Sender Filters (${state.rules.size})",
                        color = palette.title,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    TextButton(
                        onClick = onAddFilterClick,
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("add_tracked_email_button"),
                    ) {
                        Text(
                            text = "Add Filter",
                            color = palette.accent,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }

            if (state.rules.isEmpty()) {
                item(key = "panel_empty_filters") {
                    Text(
                        text = "None (fetching inbox mails from active accounts)",
                        color = palette.subtext,
                        fontSize = 12.5.sp,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
            } else {
                items(state.rules, key = { "panel_rule_${it.id}" }) { rule ->
                    TrackedEmailRuleCard(
                        rule = rule,
                        onToggle = { onToggleRule(rule) },
                        onDelete = { onDeleteRule(rule) },
                    )
                }
            }

            // Model & Clear Actions
            item(key = "panel_email_maintenance") {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = palette.background),
                    border = BorderStroke(1.dp, palette.border),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Model",
                                color = palette.title,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = state.activeGeminiModelId,
                                color = palette.subtext,
                                fontSize = 12.5.sp,
                            )
                        }

                        if (state.summaries.isNotEmpty()) {
                            HorizontalDivider(color = palette.border)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 52.dp)
                                    .clickable(onClick = onClearSummaries)
                                    .padding(horizontal = 16.dp, vertical = 10.dp)
                                    .testTag("clear_email_summaries_button"),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "Clear summaries (${state.summaries.size})",
                                    color = palette.delete,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }

                        if (state.emails.isNotEmpty()) {
                            HorizontalDivider(color = palette.border)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 52.dp)
                                    .clickable(onClick = onClearStoredEmails)
                                    .padding(horizontal = 16.dp, vertical = 10.dp)
                                    .testTag("clear_stored_emails_button"),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "Clear stored emails (${state.emails.size})",
                                    color = palette.delete,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun SignedInGmailAccountRow(
    account: SignedInGmailAccount,
    enabled: Boolean,
    onToggle: () -> Unit,
    onRemove: () -> Unit,
) {
    val palette = RemainderrTheme.palette
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(palette.background)
            .border(1.dp, palette.border, RoundedCornerShape(12.dp))
            .padding(start = 14.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = account.email,
            color = palette.title,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Switch(
                checked = account.isEnabled,
                onCheckedChange = { if (enabled) onToggle() },
                enabled = enabled,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = palette.accent,
                    uncheckedThumbColor = palette.subtext,
                    uncheckedTrackColor = palette.secondarySurface,
                ),
                modifier = Modifier.testTag("toggle_gmail_account_${account.email}"),
            )
            IconButton(
                onClick = onRemove,
                enabled = enabled,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("remove_gmail_account_${account.email}"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Logout,
                    contentDescription = "Sign out ${account.email}",
                    tint = palette.delete,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun TrackedEmailRuleCard(
    rule: TrackedEmailRuleEntity,
    onToggle: () -> Unit,
    onDelete: () -> Unit,
) {
    val palette = RemainderrTheme.palette
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = palette.background),
        border = BorderStroke(1.dp, palette.border),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp),
            ) {
                Text(
                    text = rule.label.ifBlank { rule.emailAddress },
                    color = palette.title,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (rule.label.isNotBlank()) {
                    Text(
                        text = rule.emailAddress,
                        color = palette.subtext,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(
                    checked = rule.isEnabled,
                    onCheckedChange = { onToggle() },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = palette.accent,
                        uncheckedThumbColor = palette.subtext,
                        uncheckedTrackColor = palette.secondarySurface,
                    ),
                    modifier = Modifier.testTag("toggle_email_rule_${rule.id}"),
                )
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("delete_email_rule_${rule.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = "Delete tracked email",
                        tint = palette.delete,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun EmailBatchSummaryCard(
    summary: EmailBatchSummaryEntity,
    onDelete: () -> Unit,
) {
    val palette = RemainderrTheme.palette
    val windowLabel = remember(summary.batchStartMillis, summary.batchEndMillis) {
        formatBatchWindow(summary.batchStartMillis, summary.batchEndMillis)
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = palette.card),
        border = BorderStroke(1.dp, palette.border),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("email_batch_summary_card_${summary.id}"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = windowLabel,
                        color = palette.accent,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    Text(
                        text = "${summary.emailCount} email(s) • ${summary.trackedEmailsLabel}",
                        color = palette.subtext,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = "Delete summary",
                        tint = palette.subtext,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            HorizontalDivider(color = palette.border, modifier = Modifier.padding(end = 10.dp, bottom = 10.dp))

            Text(
                text = summary.summaryText,
                color = palette.title,
                fontSize = 13.5.sp,
                lineHeight = 20.sp,
                modifier = Modifier.padding(end = 10.dp),
            )
        }
    }
}

@Composable
private fun StoredEmailMessageCard(
    email: TrackedEmailMessageEntity,
    onDelete: () -> Unit,
) {
    val palette = RemainderrTheme.palette
    val timeLabel = remember(email.receivedAt) { formatEmailTimestamp(email.receivedAt) }
    var expanded by remember { mutableStateOf(false) }

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = palette.card),
        border = BorderStroke(1.dp, palette.border),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = email.ruleEmail,
                    color = palette.accent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = timeLabel,
                        color = palette.subtext,
                        fontSize = 11.sp,
                    )
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = "Delete email",
                            tint = palette.subtext,
                            modifier = Modifier.size(17.dp),
                        )
                    }
                }
            }

            Text(
                text = email.subject,
                color = palette.title,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = if (expanded) Int.MAX_VALUE else 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(end = 10.dp),
            )
            Text(
                text = "From: ${email.sender}",
                color = palette.subtext,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp, end = 10.dp),
            )

            Spacer(modifier = Modifier.height(6.dp))

            val bodyPreview = if (expanded) email.bodyText.ifBlank { email.snippet } else email.snippet.ifBlank { email.bodyText }
            Text(
                text = bodyPreview,
                color = palette.text,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                maxLines = if (expanded) Int.MAX_VALUE else 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(end = 10.dp),
            )
        }
    }
}

@Composable
private fun EmailFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val palette = RemainderrTheme.palette
    val color = if (selected) palette.accent else palette.subtext
    Box(
        modifier = Modifier
            .defaultMinSize(minHeight = 36.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(if (selected) palette.accent.copy(alpha = 0.14f) else palette.card)
            .border(1.dp, if (selected) palette.accent else palette.border, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = color,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun AddTrackedEmailDialog(
    onDismiss: () -> Unit,
    onSave: (email: String, label: String) -> Unit,
) {
    val palette = RemainderrTheme.palette
    var emailInput by remember { mutableStateOf("") }
    var labelInput by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.card,
        title = {
            Text(
                text = "Add Sender Filter",
                color = palette.title,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = emailInput,
                    onValueChange = {
                        emailInput = it
                        errorMsg = null
                    },
                    label = { Text("Email address") },
                    placeholder = { Text("department@university.edu") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = palette.background,
                        unfocusedContainerColor = palette.background,
                        focusedBorderColor = palette.accent,
                        unfocusedBorderColor = palette.border,
                        focusedTextColor = palette.title,
                        unfocusedTextColor = palette.title,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tracked_email_address_input"),
                )
                OutlinedTextField(
                    value = labelInput,
                    onValueChange = { labelInput = it },
                    label = { Text("Label (optional)") },
                    placeholder = { Text("Faculty Office") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = palette.background,
                        unfocusedContainerColor = palette.background,
                        focusedBorderColor = palette.accent,
                        unfocusedBorderColor = palette.border,
                        focusedTextColor = palette.title,
                        unfocusedTextColor = palette.title,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tracked_email_label_input"),
                )
                errorMsg?.let { err ->
                    Text(
                        text = err,
                        color = palette.taskRed,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel), color = palette.subtext)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = emailInput.trim()
                    if (!com.example.data.remote.GmailTrackingManager.isValidEmail(trimmed)) {
                        errorMsg = "Enter a valid email address."
                    } else {
                        onSave(trimmed, labelInput.trim())
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
                modifier = Modifier.testTag("confirm_add_tracked_email_button"),
            ) {
                Text(stringResource(R.string.action_add), color = Color.White, fontWeight = FontWeight.Bold)
            }
        },
    )
}

private fun formatEmailTimestamp(epochMillis: Long): String {
    val zone = ZoneId.systemDefault()
    val dateTime = Instant.ofEpochMilli(epochMillis).atZone(zone)
    return dateTime.format(DateTimeFormatter.ofPattern("MMM d, h:mm a", Locale.US))
}

private fun formatBatchWindow(startMillis: Long, endMillis: Long): String {
    val zone = ZoneId.systemDefault()
    val fmt = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US)
    val start = Instant.ofEpochMilli(startMillis).atZone(zone).toLocalDate().format(fmt)
    val end = Instant.ofEpochMilli(endMillis).atZone(zone).toLocalDate().format(fmt)
    return "$start – $end"
}
