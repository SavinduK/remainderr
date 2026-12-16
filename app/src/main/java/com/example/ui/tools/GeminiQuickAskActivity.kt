package com.example.ui.tools

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.RemainderrApplication
import com.example.ui.theme.RemainderrTheme
import com.example.widget.RemainderrWidget
import kotlinx.coroutines.launch

class GeminiQuickAskActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val container = (application as RemainderrApplication).container
        val hasApiKey = container.secureConfigStore.getGeminiApiKey().isNotBlank()
        val modelId = container.secureConfigStore.getGeminiModelId()

        setContent {
            RemainderrTheme {
                QuickAskOverlay(
                    hasApiKey = hasApiKey,
                    modelId = modelId,
                    onAsk = { question, webSearch, imageUri ->
                        container.geminiChatManager.askQuestion(
                            question = question,
                            enableWebSearch = webSearch,
                            imageUri = imageUri,
                        )
                    },
                    onOpenFullChat = {
                        startActivity(
                            RemainderrWidget.buildOpenAppIntent(
                                this@GeminiQuickAskActivity,
                                RemainderrWidget.DEST_GEMINI_CHAT,
                            ),
                        )
                        finish()
                    },
                    onDismiss = { finish() },
                )
            }
        }
    }
}

@Composable
private fun QuickAskOverlay(
    hasApiKey: Boolean,
    modelId: String,
    onAsk: suspend (String, Boolean, Uri?) -> Result<Pair<com.example.data.local.GeminiChatMessageEntity, com.example.data.local.GeminiChatMessageEntity>>,
    onOpenFullChat: () -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = RemainderrTheme.palette
    val scope = rememberCoroutineScope()
    val focusRequester = remember { FocusRequester() }

    var inputText by remember { mutableStateOf("") }
    var selectedImageUri by remember { mutableStateOf<Uri?>(null) }
    var webSearchEnabled by remember { mutableStateOf(false) }
    var isSending by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var lastQuestion by remember { mutableStateOf<String?>(null) }
    var lastReply by remember { mutableStateOf<String?>(null) }
    var lastCategory by remember { mutableStateOf<String?>(null) }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            selectedImageUri = uri
            errorMessage = null
        }
    }

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    fun submitQuestion() {
        val clean = inputText.trim()
        val uri = selectedImageUri
        if ((clean.isEmpty() && uri == null) || isSending) return
        isSending = true
        errorMessage = null
        lastQuestion = clean.ifBlank { "Image question" }
        lastReply = null
        lastCategory = null
        inputText = ""
        selectedImageUri = null

        scope.launch {
            val res = onAsk(clean, webSearchEnabled, uri)
            res.onSuccess { (_, assistantMsg) ->
                isSending = false
                lastReply = assistantMsg.content
                lastCategory = assistantMsg.category
            }.onFailure { err ->
                isSending = false
                errorMessage = err.message ?: "Failed to ask Gemini."
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.62f))
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
                onClick = onDismiss,
            )
            .imePadding()
            .padding(horizontal = 16.dp, vertical = 24.dp),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = palette.card),
            border = BorderStroke(1.dp, palette.border),
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() },
                    onClick = {},
                ),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .background(palette.accent.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                tint = palette.accent,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Column {
                            Text(
                                text = "Quick Ask Gemini",
                                color = palette.title,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = "$modelId • Focused & categorized",
                                color = palette.subtext,
                                fontSize = 11.5.sp,
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(
                            onClick = onOpenFullChat,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier.defaultMinSize(minHeight = 40.dp),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                contentDescription = "Open full chat",
                                tint = palette.accent,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Full Chat",
                                color = palette.accent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }

                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Close quick ask",
                                tint = palette.subtext,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }

                if (!hasApiKey) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFFF59E0B).copy(alpha = 0.12f))
                            .border(1.dp, Color(0xFFF59E0B).copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                            .padding(12.dp),
                    ) {
                        Text(
                            text = "Gemini API key is not configured yet. Open Full Chat to set up your API key in AI Configuration.",
                            color = Color(0xFFFBBF24),
                            fontSize = 12.5.sp,
                        )
                    }
                }

                if (isSending || lastReply != null || errorMessage != null) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(palette.background)
                            .border(1.dp, palette.border, RoundedCornerShape(16.dp))
                            .padding(12.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            lastQuestion?.let { q ->
                                Text(
                                    text = "Q: $q",
                                    color = palette.accent,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            lastCategory?.takeIf { it.isNotBlank() }?.let { cat ->
                                Spacer(modifier = Modifier.width(6.dp))
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(palette.accent.copy(alpha = 0.16f))
                                        .padding(horizontal = 7.dp, vertical = 2.dp),
                                ) {
                                    Text(
                                        text = cat,
                                        color = palette.accent,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                        }
                        if (isSending) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                CircularProgressIndicator(
                                    color = palette.accent,
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                )
                                Text(
                                    text = "Summarizing focused answer…",
                                    color = palette.subtext,
                                    fontSize = 13.sp,
                                )
                            }
                        }
                        lastReply?.let { reply ->
                            Text(
                                text = reply,
                                color = palette.title,
                                fontSize = 13.5.sp,
                                lineHeight = 19.sp,
                            )
                        }
                        errorMessage?.let { err ->
                            Text(
                                text = err,
                                color = palette.delete,
                                fontSize = 12.5.sp,
                            )
                        }
                    }
                }

                selectedImageUri?.let { uri ->
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box {
                            AsyncImage(
                                model = uri,
                                contentDescription = "Selected image preview",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .border(1.dp, palette.accent.copy(alpha = 0.6f), RoundedCornerShape(10.dp)),
                            )
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(2.dp)
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.72f))
                                    .clickable { selectedImageUri = null },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Remove attached image",
                                    tint = Color.White,
                                    modifier = Modifier.size(12.dp),
                                )
                            }
                        }
                        Text(
                            text = "Image attached",
                            color = palette.subtext,
                            fontSize = 12.sp,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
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
                                if (selectedImageUri != null) palette.accent.copy(alpha = 0.18f) else palette.background,
                            )
                            .border(
                                1.dp,
                                if (selectedImageUri != null) palette.accent else palette.border,
                                CircleShape,
                            ),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AddPhotoAlternate,
                            contentDescription = "Attach image",
                            tint = if (selectedImageUri != null) palette.accent else palette.subtext,
                            modifier = Modifier.size(20.dp),
                        )
                    }

                    IconButton(
                        onClick = { webSearchEnabled = !webSearchEnabled },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(
                                if (webSearchEnabled) palette.accent.copy(alpha = 0.18f) else palette.background,
                            )
                            .border(
                                1.dp,
                                if (webSearchEnabled) palette.accent else palette.border,
                                CircleShape,
                            ),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Public,
                            contentDescription = if (webSearchEnabled) "Web search enabled" else "Enable web search",
                            tint = if (webSearchEnabled) palette.accent else palette.subtext,
                            modifier = Modifier.size(20.dp),
                        )
                    }

                    OutlinedTextField(
                        value = inputText,
                        onValueChange = {
                            inputText = it
                            errorMessage = null
                        },
                        placeholder = {
                            Text(
                                text = if (selectedImageUri != null) "Ask about this image…" else "Ask a focused question…",
                                color = palette.subtext,
                                fontSize = 14.sp,
                            )
                        },
                        maxLines = 3,
                        shape = RoundedCornerShape(20.dp),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = { submitQuestion() }),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = palette.background,
                            unfocusedContainerColor = palette.background,
                            focusedBorderColor = palette.accent,
                            unfocusedBorderColor = palette.border,
                            focusedTextColor = palette.title,
                            unfocusedTextColor = palette.title,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(focusRequester)
                            .testTag("quick_ask_input"),
                    )

                    val sendEnabled = (inputText.isNotBlank() || selectedImageUri != null) && !isSending
                    IconButton(
                        onClick = { submitQuestion() },
                        enabled = sendEnabled,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(if (sendEnabled) palette.accent else palette.background)
                            .border(
                                1.dp,
                                if (sendEnabled) palette.accent else palette.border,
                                CircleShape,
                            )
                            .testTag("quick_ask_send_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Ask Gemini",
                            tint = if (sendEnabled) Color.White else palette.subtext,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
    }
}
