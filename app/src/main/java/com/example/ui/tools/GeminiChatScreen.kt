package com.example.ui.tools

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.GeminiChatMessageEntity
import com.example.data.local.SecureConfigStore
import com.example.ui.theme.RemainderrTheme
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

private data class ChatQaTurn(
    val id: String,
    val dayIso: String,
    val category: String,
    val question: String,
    val imagePath: String?,
    val answer: String?,
    val modelId: String,
    val createdAt: Long,
    val messageIds: List<String>,
)

private val ChatCategoryPalette = listOf(
    Color(0xFF3B82F6), // Blue
    Color(0xFF10B981), // Emerald
    Color(0xFFF59E0B), // Amber
    Color(0xFFA78BFA), // Violet
    Color(0xFFEC4899), // Rose
    Color(0xFF06B6D4), // Cyan
    Color(0xFFFB923C), // Orange
    Color(0xFF84CC16), // Lime
)

private fun chatCategoryColor(category: String): Color {
    val clean = category.trim().lowercase(Locale.US)
    return when (clean) {
        "general", "" -> Color(0xFF64748B)
        "study" -> Color(0xFF10B981)
        "coding" -> Color(0xFF3B82F6)
        "work" -> Color(0xFFF59E0B)
        "ideas" -> Color(0xFFA78BFA)
        else -> ChatCategoryPalette[abs(clean.hashCode()) % ChatCategoryPalette.size]
    }
}

private fun groupMessagesIntoQaTurns(messages: List<GeminiChatMessageEntity>): List<ChatQaTurn> {
    val sorted = messages.sortedBy { it.createdAt }
    val turns = mutableListOf<ChatQaTurn>()
    for (msg in sorted) {
        val msgCategory = msg.category.trim().ifBlank { SecureConfigStore.DEFAULT_CHAT_CATEGORY }
        if (msg.role == GeminiChatMessageEntity.ROLE_USER) {
            turns.add(
                ChatQaTurn(
                    id = msg.id,
                    dayIso = msg.dayIso,
                    category = msgCategory,
                    question = msg.content.trim(),
                    imagePath = msg.imagePath,
                    answer = null,
                    modelId = msg.modelId,
                    createdAt = msg.createdAt,
                    messageIds = listOf(msg.id),
                ),
            )
        } else {
            val lastIdx = turns.lastIndex
            if (lastIdx >= 0 && turns[lastIdx].answer == null) {
                val prev = turns[lastIdx]
                turns[lastIdx] = prev.copy(
                    answer = msg.content.trim(),
                    category = msgCategory,
                    modelId = msg.modelId.ifBlank { prev.modelId },
                    messageIds = prev.messageIds + msg.id,
                )
            } else {
                turns.add(
                    ChatQaTurn(
                        id = msg.id,
                        dayIso = msg.dayIso,
                        category = msgCategory,
                        question = "",
                        imagePath = null,
                        answer = msg.content.trim(),
                        modelId = msg.modelId,
                        createdAt = msg.createdAt,
                        messageIds = listOf(msg.id),
                    ),
                )
            }
        }
    }
    return turns
}

@Composable
fun GeminiChatScreen(
    viewModel: GeminiChatViewModel,
    onOpenAiSettings: () -> Unit,
    onOpenCategorySettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val palette = RemainderrTheme.palette
    val lifecycleOwner = LocalLifecycleOwner.current
    val listState = rememberLazyListState()
    var confirmClearToday by remember { mutableStateOf(false) }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            viewModel.onImageSelected(uri)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.refreshConfig()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshConfig()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val groupedByDay = remember(state.messages) {
        state.messages.groupBy { it.dayIso }.toList().sortedBy { it.first }
    }

    val qaTurns = remember(state.messages) {
        groupMessagesIntoQaTurns(state.messages).sortedByDescending { it.createdAt }
    }

    LaunchedEffect(state.messages.size, state.isSending, state.activeTab) {
        if (state.activeTab == GeminiChatTab.ALL && state.messages.isNotEmpty()) {
            val totalItems = groupedByDay.size + state.messages.size
            if (totalItems > 0) {
                listState.animateScrollToItem((totalItems - 1).coerceAtLeast(0))
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.background)
            .statusBarsPadding()
            .imePadding(),
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 22.dp, end = 10.dp, top = 12.dp, bottom = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.gemini_chat_title),
                    color = palette.title,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.5).sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${state.modelId} • Focused & auto-sorted",
                    color = palette.subtext,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (state.hasTodayMessages) {
                    IconButton(
                        onClick = { confirmClearToday = true },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("clear_today_chat_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = "Clear today's chat",
                            tint = palette.subtext,
                            modifier = Modifier.size(21.dp),
                        )
                    }
                }

                IconButton(
                    onClick = onOpenAiSettings,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("chat_ai_settings_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Tune,
                        contentDescription = "AI Configuration",
                        tint = palette.accent,
                        modifier = Modifier.size(21.dp),
                    )
                }
            }
        }

        // Sub-tabs: Chat & Categories
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            val tabs = listOf(
                GeminiChatTab.ALL to "Chat",
                GeminiChatTab.CATEGORIES to stringResource(R.string.categories_tab),
            )
            tabs.forEach { (tab, label) ->
                val active = state.activeTab == tab
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clickable { viewModel.setTab(tab) }
                        .padding(horizontal = 20.dp, vertical = 6.dp)
                        .testTag("gemini_chat_tab_${tab.name.lowercase()}"),
                ) {
                    Text(
                        text = label,
                        color = if (active) palette.accent else palette.subtext,
                        fontSize = 15.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    if (active) {
                        Box(
                            modifier = Modifier
                                .width(72.dp)
                                .height(3.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(palette.accent),
                        )
                    } else {
                        Spacer(modifier = Modifier.height(3.dp))
                    }
                }
            }
        }

        if (!state.hasApiKey) {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = palette.card),
                border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                        Text(
                            text = "Gemini API Key Needed",
                            color = palette.title,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "Add your key in AI Configuration to start asking questions.",
                            color = palette.subtext,
                            fontSize = 12.sp,
                        )
                    }
                    Button(
                        onClick = onOpenAiSettings,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.defaultMinSize(minHeight = 40.dp),
                    ) {
                        Text(
                            text = "Setup",
                            color = Color.White,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }

        state.errorMessage?.let { err ->
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = palette.delete.copy(alpha = 0.14f)),
                border = BorderStroke(1.dp, palette.delete.copy(alpha = 0.4f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = err,
                        color = palette.delete,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = { viewModel.dismissError() },
                        modifier = Modifier.size(40.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Dismiss error",
                            tint = palette.delete,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }

        if (state.activeTab == GeminiChatTab.CATEGORIES) {
            ChatCategoriesSection(
                categories = state.categories,
                turns = qaTurns,
                selectedCategoryFilter = state.selectedCategoryFilter,
                onSelectCategoryFilter = { viewModel.selectCategoryFilter(it) },
                onDeleteTurn = { ids -> viewModel.deleteTurnMessages(ids) },
                onManageCategories = onOpenCategorySettings,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            )
        } else {
            // Chat Feed
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                if (state.messages.isEmpty() && !state.isSending) {
                    EmptyChatState(
                        onPickSuggestion = { suggestion ->
                            viewModel.sendPrompt(suggestion)
                        },
                    )
                } else {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        groupedByDay.forEach { (dayIso, dayMessages) ->
                            item(key = "header_$dayIso") {
                                ChatDayDivider(
                                    dayIso = dayIso,
                                    isToday = dayIso == state.todayIso,
                                )
                            }
                            items(
                                items = dayMessages,
                                key = { it.id },
                            ) { msg ->
                                if (msg.role == GeminiChatMessageEntity.ROLE_USER) {
                                    UserChatBubble(
                                        message = msg,
                                        onDelete = { viewModel.deleteMessage(msg.id) },
                                    )
                                } else {
                                    AssistantChatBubble(
                                        message = msg,
                                        onDelete = { viewModel.deleteMessage(msg.id) },
                                    )
                                }
                            }
                        }

                        if (state.isSending) {
                            item(key = "sending_indicator") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(18.dp))
                                            .background(palette.card)
                                            .border(1.dp, palette.border, RoundedCornerShape(18.dp))
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            CircularProgressIndicator(
                                                color = palette.accent,
                                                modifier = Modifier.size(15.dp),
                                                strokeWidth = 2.dp,
                                            )
                                            Text(
                                                text = "Summarizing focused reply…",
                                                color = palette.subtext,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Medium,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Bottom Input Bar
            Surface(
                color = palette.background,
                tonalElevation = 2.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    state.selectedImageUri?.let { uri ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box {
                                AsyncImage(
                                    model = uri,
                                    contentDescription = "Selected image preview",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(64.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .border(1.dp, palette.accent.copy(alpha = 0.6f), RoundedCornerShape(12.dp)),
                                )
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(2.dp)
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.72f))
                                        .clickable { viewModel.onImageSelected(null) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = "Remove attached image",
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                            }
                            Text(
                                text = "Image attached • Ask a question or send directly",
                                color = palette.subtext,
                                fontSize = 12.sp,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        IconButton(
                            onClick = {
                                imagePickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                )
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(
                                    if (state.selectedImageUri != null) palette.accent.copy(alpha = 0.18f) else palette.card,
                                )
                                .border(
                                    1.dp,
                                    if (state.selectedImageUri != null) palette.accent else palette.border,
                                    CircleShape,
                                )
                                .testTag("attach_chat_image_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AddPhotoAlternate,
                                contentDescription = "Attach image",
                                tint = if (state.selectedImageUri != null) palette.accent else palette.subtext,
                                modifier = Modifier.size(20.dp),
                            )
                        }

                        IconButton(
                            onClick = { viewModel.toggleWebSearch() },
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(
                                    if (state.webSearchEnabled) palette.accent.copy(alpha = 0.18f) else palette.card,
                                )
                                .border(
                                    1.dp,
                                    if (state.webSearchEnabled) palette.accent else palette.border,
                                    CircleShape,
                                )
                                .testTag("toggle_chat_web_search"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Public,
                                contentDescription = if (state.webSearchEnabled) "Web grounding enabled" else "Enable web grounding",
                                tint = if (state.webSearchEnabled) palette.accent else palette.subtext,
                                modifier = Modifier.size(20.dp),
                            )
                        }

                        OutlinedTextField(
                            value = state.inputText,
                            onValueChange = { viewModel.onInputChanged(it) },
                            placeholder = {
                                Text(
                                    text = when {
                                        state.selectedImageUri != null -> "Ask about this image…"
                                        state.webSearchEnabled -> "Ask with live web search…"
                                        else -> "Ask a focused question…"
                                    },
                                    color = palette.subtext,
                                    fontSize = 14.sp,
                                )
                            },
                            maxLines = 4,
                            shape = RoundedCornerShape(22.dp),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(
                                onSend = { viewModel.sendPrompt() },
                            ),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = palette.card,
                                unfocusedContainerColor = palette.card,
                                focusedBorderColor = palette.accent,
                                unfocusedBorderColor = palette.border,
                                focusedTextColor = palette.title,
                                unfocusedTextColor = palette.title,
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("gemini_chat_input"),
                        )

                        val sendEnabled = (state.inputText.isNotBlank() || state.selectedImageUri != null) && !state.isSending
                        IconButton(
                            onClick = { viewModel.sendPrompt() },
                            enabled = sendEnabled,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(if (sendEnabled) palette.accent else palette.card)
                                .border(
                                    1.dp,
                                    if (sendEnabled) palette.accent else palette.border,
                                    CircleShape,
                                )
                                .testTag("gemini_chat_send_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = "Send question",
                                tint = if (sendEnabled) Color.White else palette.subtext,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    if (confirmClearToday) {
        AlertDialog(
            onDismissRequest = { confirmClearToday = false },
            containerColor = palette.card,
            title = {
                Text(
                    text = "Clear Today's Chat?",
                    color = palette.title,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Text(
                    text = "Remove all Gemini chat messages from today? This also clears today's chat widget.",
                    color = palette.subtext,
                )
            },
            dismissButton = {
                TextButton(onClick = { confirmClearToday = false }) {
                    Text(stringResource(R.string.action_cancel), color = palette.subtext)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmClearToday = false
                        viewModel.clearTodayMessages()
                    },
                ) {
                    Text("Clear", color = palette.delete, fontWeight = FontWeight.Bold)
                }
            },
        )
    }
}

@Composable
private fun ChatCategoriesSection(
    categories: List<String>,
    turns: List<ChatQaTurn>,
    selectedCategoryFilter: String?,
    onSelectCategoryFilter: (String?) -> Unit,
    onDeleteTurn: (List<String>) -> Unit,
    onManageCategories: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = RemainderrTheme.palette

    val groupedByCategory = remember(categories, turns) {
        val buckets = linkedMapOf<String, MutableList<ChatQaTurn>>()
        categories.forEach { cat -> buckets[cat] = mutableListOf() }
        turns.forEach { turn ->
            val matched = categories.firstOrNull { it.equals(turn.category, ignoreCase = true) }
                ?: categories.firstOrNull()
                ?: SecureConfigStore.DEFAULT_CHAT_CATEGORY
            buckets.getOrPut(matched) { mutableListOf() }.add(turn)
        }
        buckets
    }

    val visibleCategories = remember(groupedByCategory, selectedCategoryFilter) {
        if (selectedCategoryFilter == null) {
            groupedByCategory.entries.filter { it.value.isNotEmpty() }
        } else {
            groupedByCategory.entries.filter { it.key.equals(selectedCategoryFilter, ignoreCase = true) }
        }
    }

    Column(modifier = modifier) {
        // Horizontal category filter strip + Manage in Settings chip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val allSelected = selectedCategoryFilter == null
            CategoryFilterPill(
                label = "All (${turns.size})",
                dotColor = palette.accent,
                selected = allSelected,
                onClick = { onSelectCategoryFilter(null) },
                testTag = "chat_cat_filter_all",
            )

            categories.forEach { cat ->
                val count = groupedByCategory[cat]?.size ?: 0
                val selected = selectedCategoryFilter?.equals(cat, ignoreCase = true) == true
                CategoryFilterPill(
                    label = "$cat ($count)",
                    dotColor = chatCategoryColor(cat),
                    selected = selected,
                    onClick = { onSelectCategoryFilter(if (selected) null else cat) },
                    testTag = "chat_cat_filter_${cat.lowercase(Locale.US)}",
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .defaultMinSize(minHeight = 36.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(palette.card)
                    .border(1.dp, palette.border, RoundedCornerShape(20.dp))
                    .clickable(onClick = onManageCategories)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .testTag("manage_chat_categories_from_chat"),
            ) {
                Icon(
                    imageVector = Icons.Filled.Settings,
                    contentDescription = "Manage categories in Settings",
                    tint = palette.accent,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = "Manage",
                    color = palette.accent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        if (turns.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Filled.Folder,
                        contentDescription = null,
                        tint = palette.subtext,
                        modifier = Modifier.size(40.dp),
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "No categorized chats yet",
                        color = palette.title,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Every question or image you send is automatically sorted into one of your categories.",
                        color = palette.subtext,
                        fontSize = 12.5.sp,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        } else if (visibleCategories.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "No chats sorted into \"${selectedCategoryFilter.orEmpty()}\" yet.",
                    color = palette.subtext,
                    fontSize = 13.5.sp,
                    textAlign = TextAlign.Center,
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                visibleCategories.forEach { (categoryName, categoryTurns) ->
                    val catColor = chatCategoryColor(categoryName)
                    item(key = "cat_hdr_$categoryName") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp, bottom = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(catColor.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Folder,
                                        contentDescription = null,
                                        tint = catColor,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                                Text(
                                    text = categoryName,
                                    color = palette.title,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            Text(
                                text = "${categoryTurns.size} ${if (categoryTurns.size == 1) "chat" else "chats"}",
                                color = palette.subtext,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }

                    items(
                        items = categoryTurns,
                        key = { "cat_${categoryName}_${it.id}" },
                    ) { turn ->
                        CategorizedChatTurnCard(
                            turn = turn,
                            categoryColor = catColor,
                            onDelete = { onDeleteTurn(turn.messageIds) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryFilterPill(
    label: String,
    dotColor: Color,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
) {
    val palette = RemainderrTheme.palette
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .defaultMinSize(minHeight = 36.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(if (selected) dotColor.copy(alpha = 0.18f) else palette.card)
            .border(
                1.dp,
                if (selected) dotColor else palette.border,
                RoundedCornerShape(20.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag(testTag),
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(dotColor),
        )
        Text(
            text = label,
            color = if (selected) palette.title else palette.subtext,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        )
    }
}

@Composable
private fun CategorizedChatTurnCard(
    turn: ChatQaTurn,
    categoryColor: Color,
    onDelete: () -> Unit,
) {
    val palette = RemainderrTheme.palette
    val dateFmt = remember { DateTimeFormatter.ofPattern("d MMM • h:mm a", Locale.US) }
    val timeLabel = remember(turn.createdAt) {
        runCatching {
            Instant.ofEpochMilli(turn.createdAt).atZone(ZoneId.systemDefault()).format(dateFmt)
        }.getOrDefault("")
    }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = palette.card),
        border = BorderStroke(1.dp, palette.border),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(categoryColor.copy(alpha = 0.16f))
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    ) {
                        Text(
                            text = turn.category,
                            color = categoryColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Text(
                        text = timeLabel,
                        color = palette.subtext,
                        fontSize = 11.sp,
                    )
                }

                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = "Delete chat item",
                        tint = palette.subtext,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            if (turn.imagePath != null && File(turn.imagePath).exists()) {
                Spacer(modifier = Modifier.height(8.dp))
                AsyncImage(
                    model = File(turn.imagePath),
                    contentDescription = "Uploaded chat image",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 160.dp)
                        .clip(RoundedCornerShape(14.dp)),
                )
            }

            if (turn.question.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = turn.question,
                    color = palette.title,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 20.sp,
                )
            }

            turn.answer?.let { answer ->
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = answer,
                    color = palette.text,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                )
            }
        }
    }
}

@Composable
private fun ChatDayDivider(
    dayIso: String,
    isToday: Boolean,
) {
    val palette = RemainderrTheme.palette
    val formatted = remember(dayIso, isToday) {
        val parsed = runCatching { LocalDate.parse(dayIso) }.getOrNull()
        val label = parsed?.format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.US)) ?: dayIso
        if (isToday) "TODAY • $label" else label.uppercase(Locale.US)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(20.dp))
                .background(if (isToday) palette.accent.copy(alpha = 0.14f) else palette.card)
                .border(
                    1.dp,
                    if (isToday) palette.accent.copy(alpha = 0.4f) else palette.border,
                    RoundedCornerShape(20.dp),
                )
                .padding(horizontal = 12.dp, vertical = 4.dp),
        ) {
            Text(
                text = formatted,
                color = if (isToday) palette.accent else palette.subtext,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.5.sp,
            )
        }
    }
}

@Composable
private fun UserChatBubble(
    message: GeminiChatMessageEntity,
    onDelete: () -> Unit,
) {
    val palette = RemainderrTheme.palette
    val timeLabel = remember(message.createdAt) { formatChatTime(message.createdAt) }
    val hasImageFile = remember(message.imagePath) {
        message.imagePath?.let { File(it).exists() } == true
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
    ) {
        Column(
            horizontalAlignment = Alignment.End,
            modifier = Modifier.widthIn(max = 310.dp),
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 6.dp, bottomStart = 20.dp, bottomEnd = 20.dp))
                    .background(palette.accent)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (hasImageFile && message.imagePath != null) {
                        AsyncImage(
                            model = File(message.imagePath),
                            contentDescription = "Uploaded image",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 200.dp)
                                .clip(RoundedCornerShape(12.dp)),
                        )
                    }
                    Text(
                        text = message.content,
                        color = Color.White,
                        fontSize = 14.5.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(top = 2.dp, end = 4.dp),
            ) {
                Text(
                    text = timeLabel,
                    color = palette.subtext,
                    fontSize = 10.5.sp,
                )
                Text(
                    text = "Remove",
                    color = palette.subtext,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(onClick = onDelete)
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun AssistantChatBubble(
    message: GeminiChatMessageEntity,
    onDelete: () -> Unit,
) {
    val palette = RemainderrTheme.palette
    val timeLabel = remember(message.createdAt) { formatChatTime(message.createdAt) }
    val resolvedCategory = message.category.trim().ifBlank { SecureConfigStore.DEFAULT_CHAT_CATEGORY }
    val categoryColor = remember(resolvedCategory) { chatCategoryColor(resolvedCategory) }
    val lines = remember(message.content) {
        message.content.lines().map { it.trimEnd() }.filter { it.isNotBlank() }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Start,
    ) {
        Card(
            shape = RoundedCornerShape(topStart = 6.dp, topEnd = 22.dp, bottomStart = 22.dp, bottomEnd = 22.dp),
            colors = CardDefaults.cardColors(containerColor = palette.card),
            border = BorderStroke(1.dp, palette.border),
            modifier = Modifier.widthIn(max = 336.dp),
        ) {
            Column(modifier = Modifier.padding(horizontal = 15.dp, vertical = 12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(palette.accent.copy(alpha = 0.16f))
                                .padding(horizontal = 7.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = "Summary",
                                color = palette.accent,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(categoryColor.copy(alpha = 0.16f))
                                .padding(horizontal = 7.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = resolvedCategory,
                                color = categoryColor,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = timeLabel,
                            color = palette.subtext,
                            fontSize = 10.5.sp,
                        )
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Delete reply",
                            tint = palette.subtext,
                            modifier = Modifier
                                .size(16.dp)
                                .clickable(onClick = onDelete),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    lines.forEachIndexed { index, line ->
                        val isTakeaway = index == 0 && !line.trimStart().startsWith("•")
                        Text(
                            text = line,
                            color = if (isTakeaway) palette.title else palette.text,
                            fontSize = if (isTakeaway) 14.5.sp else 13.5.sp,
                            fontWeight = if (isTakeaway) FontWeight.SemiBold else FontWeight.Normal,
                            lineHeight = 20.sp,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyChatState(
    onPickSuggestion: (String) -> Unit,
) {
    val palette = RemainderrTheme.palette
    val suggestions = listOf(
        "Key differences between REST and GraphQL",
        "Summarize best practices for Android WorkManager",
        "Quick checklist to improve daily focus",
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(58.dp)
                .clip(CircleShape)
                .background(palette.accent.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.AutoAwesome,
                contentDescription = null,
                tint = palette.accent,
                modifier = Modifier.size(28.dp),
            )
        }
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = "Focused Gemini Chat",
            color = palette.title,
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Ask questions or upload an image. Replies stay concise, auto-sorted into categories, and synced to today's Chat Widget.",
            color = palette.subtext,
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
            lineHeight = 19.sp,
        )
        Spacer(modifier = Modifier.height(18.dp))

        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            suggestions.forEach { prompt ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.card)
                        .border(1.dp, palette.border, RoundedCornerShape(14.dp))
                        .clickable { onPickSuggestion(prompt) }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text(
                        text = prompt,
                        color = palette.accent,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

private fun formatChatTime(epochMillis: Long): String {
    return runCatching {
        Instant.ofEpochMilli(epochMillis)
            .atZone(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("h:mm a", Locale.US))
    }.getOrDefault("")
}
