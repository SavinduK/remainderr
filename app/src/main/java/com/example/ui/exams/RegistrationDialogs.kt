package com.example.ui.exams

import android.app.DatePickerDialog
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.DetectedExamRegistrationEntity
import com.example.data.local.ExamRegistrationEntity
import com.example.ui.theme.RemainderrTheme
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddEditRegistrationSheet(
    editingItem: ExamRegistrationEntity?,
    prefillDetected: DetectedExamRegistrationEntity? = null,
    streamSuggestions: List<String>,
    onImportReceiptUri: suspend (Uri) -> String?,
    onDismiss: () -> Unit,
    onSave: (
        existingId: String?,
        stream: String,
        examName: String,
        examDate: LocalDate,
        isRegistered: Boolean,
        isCompleted: Boolean,
        receiptPath: String?,
        previousReceiptPath: String?,
    ) -> Unit,
) {
    val palette = RemainderrTheme.palette
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var stream by remember(editingItem, prefillDetected) {
        mutableStateOf(editingItem?.stream ?: prefillDetected?.stream.orEmpty())
    }
    var examName by remember(editingItem, prefillDetected) {
        mutableStateOf(editingItem?.examName ?: prefillDetected?.examName.orEmpty())
    }
    var examDate by remember(editingItem, prefillDetected) {
        mutableStateOf(
            editingItem?.let { ExamCalculations.parseDate(it.examDate) }
                ?: prefillDetected?.let {
                    ExamCalculations.parseDate(it.examDate) ?: ExamCalculations.parseDate(it.deadlineDate)
                }
                ?: LocalDate.now().plusDays(14),
        )
    }
    var isRegistered by remember(editingItem, prefillDetected) { mutableStateOf(editingItem?.isRegistered ?: false) }
    var isCompleted by remember(editingItem, prefillDetected) { mutableStateOf(editingItem?.isCompleted ?: false) }
    var receiptPath by remember(editingItem, prefillDetected) { mutableStateOf(editingItem?.receiptPath) }
    var validationError by remember { mutableStateOf<String?>(null) }
    var sourceChooserVisible by remember { mutableStateOf(false) }
    var fullScreenViewerPath by remember { mutableStateOf<String?>(null) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var pendingCameraFile by remember { mutableStateOf<File?>(null) }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val saved = onImportReceiptUri(uri)
                if (saved != null) {
                    receiptPath = saved
                }
            }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture(),
    ) { success ->
        val uri = pendingCameraUri
        val tempFile = pendingCameraFile
        if (success && uri != null) {
            scope.launch {
                val saved = onImportReceiptUri(uri)
                if (saved != null) {
                    receiptPath = saved
                }
                tempFile?.delete()
            }
        } else {
            tempFile?.delete()
        }
        pendingCameraUri = null
        pendingCameraFile = null
    }

    val launchCamera = {
        runCatching {
            val cacheDir = File(context.cacheDir, "camera_temp").apply { mkdirs() }
            val tempFile = File.createTempFile("receipt_cam_", ".jpg", cacheDir)
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                tempFile,
            )
            pendingCameraFile = tempFile
            pendingCameraUri = uri
            cameraLauncher.launch(uri)
        }
    }

    val openDatePicker = {
        DatePickerDialog(
            context,
            { _, year, month, dayOfMonth ->
                examDate = LocalDate.of(year, month + 1, dayOfMonth)
            },
            examDate.year,
            examDate.monthValue - 1,
            examDate.dayOfMonth,
        ).show()
    }

    val filteredSuggestions = remember(stream, streamSuggestions) {
        val q = stream.trim().lowercase()
        if (q.isEmpty()) {
            streamSuggestions
        } else {
            streamSuggestions.filter { it.lowercase().contains(q) && !it.equals(stream.trim(), ignoreCase = true) }
        }
    }

    val receiptExists = remember(receiptPath) {
        !receiptPath.isNullOrBlank() && File(receiptPath!!).exists()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.background,
        contentColor = palette.title,
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (editingItem == null) "Add Exam" else "Edit Exam",
                    color = palette.title,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.action_cancel),
                        tint = palette.subtext,
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            FieldHeader("Stream")
            OutlinedTextField(
                value = stream,
                onValueChange = {
                    stream = it
                    validationError = null
                },
                placeholder = { Text("e.g., Medicine, Surgery", color = palette.subtext.copy(alpha = 0.6f)) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = palette.card,
                    unfocusedContainerColor = palette.card,
                    focusedBorderColor = palette.accent,
                    unfocusedBorderColor = palette.border,
                    focusedTextColor = palette.title,
                    unfocusedTextColor = palette.title,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("exam_stream_input"),
            )

            if (filteredSuggestions.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    filteredSuggestions.forEach { suggestion ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .background(palette.secondarySurface)
                                .border(1.dp, palette.border, RoundedCornerShape(20.dp))
                                .clickable { stream = suggestion }
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                        ) {
                            Text(
                                text = suggestion,
                                color = palette.text,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            FieldHeader("Exam Name")
            OutlinedTextField(
                value = examName,
                onValueChange = {
                    examName = it
                    validationError = null
                },
                placeholder = { Text("e.g., Final Clinical OSCE", color = palette.subtext.copy(alpha = 0.6f)) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = palette.card,
                    unfocusedContainerColor = palette.card,
                    focusedBorderColor = palette.accent,
                    unfocusedBorderColor = palette.border,
                    focusedTextColor = palette.title,
                    unfocusedTextColor = palette.title,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("exam_name_input"),
            )

            Spacer(modifier = Modifier.height(14.dp))
            FieldHeader("Exam Date")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 54.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(palette.card)
                    .border(1.dp, palette.border, RoundedCornerShape(16.dp))
                    .clickable(onClick = openDatePicker)
                    .padding(horizontal = 16.dp, vertical = 14.dp)
                    .testTag("exam_date_picker"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = examDate.format(DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.US)),
                    color = palette.title,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                )
                Icon(
                    imageVector = Icons.Filled.CalendarToday,
                    contentDescription = "Select exam date",
                    tint = palette.accent,
                    modifier = Modifier.size(20.dp),
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Registered Toggle Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(palette.card)
                    .border(1.dp, palette.border, RoundedCornerShape(18.dp))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Registered",
                            color = palette.title,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "Mark if exam registration is confirmed",
                            color = palette.subtext,
                            fontSize = 12.sp,
                        )
                    }
                    Switch(
                        checked = isRegistered,
                        onCheckedChange = { isRegistered = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = palette.taskGreen,
                        ),
                        modifier = Modifier.testTag("exam_registered_switch"),
                    )
                }

                if (isRegistered) {
                    Spacer(modifier = Modifier.height(12.dp))
                    if (receiptExists && receiptPath != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(palette.secondarySurface)
                                .border(1.dp, palette.border, RoundedCornerShape(14.dp))
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { fullScreenViewerPath = receiptPath }
                                    .testTag("exam_receipt_thumbnail"),
                            ) {
                                AsyncImage(
                                    model = File(receiptPath!!),
                                    contentDescription = "Registration receipt thumbnail",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(4.dp)
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(Color(0x99000000)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.ZoomIn,
                                        contentDescription = "View full screen",
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Receipt attached",
                                    color = palette.title,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = "Tap thumbnail to view full screen",
                                    color = palette.subtext,
                                    fontSize = 11.sp,
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = { sourceChooserVisible = true },
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.6f)),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                        modifier = Modifier.defaultMinSize(minHeight = 36.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Refresh,
                                            contentDescription = null,
                                            tint = palette.accent,
                                            modifier = Modifier.size(15.dp),
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Replace", color = palette.accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                    OutlinedButton(
                                        onClick = { receiptPath = null },
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, palette.delete.copy(alpha = 0.6f)),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                        modifier = Modifier.defaultMinSize(minHeight = 36.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.DeleteOutline,
                                            contentDescription = null,
                                            tint = palette.delete,
                                            modifier = Modifier.size(15.dp),
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Remove", color = palette.delete, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    } else {
                        OutlinedButton(
                            onClick = { sourceChooserVisible = true },
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.65f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("upload_receipt_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.UploadFile,
                                contentDescription = null,
                                tint = palette.accent,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Upload registration receipt",
                                color = palette.accent,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Completed Toggle Card
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(palette.card)
                    .border(1.dp, palette.border, RoundedCornerShape(18.dp))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Completed",
                        color = palette.title,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "Mark when you have sat this exam",
                        color = palette.subtext,
                        fontSize = 12.sp,
                    )
                }
                Switch(
                    checked = isCompleted,
                    onCheckedChange = { isCompleted = it },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = palette.accent,
                    ),
                    modifier = Modifier.testTag("exam_completed_switch"),
                )
            }

            if (validationError != null) {
                Spacer(modifier = Modifier.height(12.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.taskRed.copy(alpha = 0.14f))
                        .border(1.dp, palette.taskRed.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                ) {
                    Text(
                        text = validationError.orEmpty(),
                        color = palette.taskRed,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            Button(
                onClick = {
                    when {
                        stream.isBlank() -> validationError = "Please enter a stream name."
                        examName.isBlank() -> validationError = "Please enter an exam name."
                        else -> {
                            onSave(
                                editingItem?.id,
                                stream,
                                examName,
                                examDate,
                                isRegistered,
                                isCompleted,
                                receiptPath,
                                editingItem?.receiptPath,
                            )
                            onDismiss()
                        }
                    }
                },
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_exam_registration_button"),
            ) {
                Text(
                    text = if (editingItem == null) "Save Exam" else "Update Exam",
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }

    if (sourceChooserVisible) {
        AlertDialog(
            onDismissRequest = { sourceChooserVisible = false },
            containerColor = palette.card,
            title = {
                Text(
                    text = "Upload Registration Receipt",
                    color = palette.title,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 52.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(palette.secondarySurface)
                            .border(1.dp, palette.border, RoundedCornerShape(14.dp))
                            .clickable {
                                sourceChooserVisible = false
                                galleryLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                )
                            }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PhotoLibrary,
                            contentDescription = null,
                            tint = palette.accent,
                        )
                        Text(
                            text = "Choose from Gallery",
                            color = palette.title,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 52.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(palette.secondarySurface)
                            .border(1.dp, palette.border, RoundedCornerShape(14.dp))
                            .clickable {
                                sourceChooserVisible = false
                                launchCamera()
                            }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PhotoCamera,
                            contentDescription = null,
                            tint = palette.accent,
                        )
                        Text(
                            text = "Take Photo with Camera",
                            color = palette.title,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { sourceChooserVisible = false }) {
                    Text(stringResource(R.string.action_cancel), color = palette.subtext)
                }
            },
        )
    }

    fullScreenViewerPath?.let { path ->
        FullScreenReceiptDialog(
            receiptPath = path,
            onDismiss = { fullScreenViewerPath = null },
        )
    }
}

@Composable
fun FullScreenReceiptDialog(
    receiptPath: String,
    onDismiss: () -> Unit,
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val transformState = rememberTransformableState { zoomChange, panChange, _ ->
        val nextScale = (scale * zoomChange).coerceIn(1f, 4f)
        scale = nextScale
        offset = if (nextScale > 1f) offset + panChange else Offset.Zero
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            AsyncImage(
                model = File(receiptPath),
                contentDescription = "Full screen registration receipt",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .transformable(state = transformState)
                    .graphicsLayer(
                        scaleX = scale,
                        scaleY = scale,
                        translationX = offset.x,
                        translationY = offset.y,
                    ),
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(16.dp)
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(Color(0x991C1C1E))
                    .testTag("close_fullscreen_receipt"),
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Close receipt viewer",
                    tint = Color.White,
                )
            }
        }
    }
}

@Composable
internal fun FieldHeader(text: String) {
    val palette = RemainderrTheme.palette
    Text(
        text = text,
        color = palette.subtext,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(start = 4.dp, bottom = 6.dp),
    )
}
