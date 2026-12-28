package com.example.ui.tasks

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.notes.MarkdownEditorVisualTransformation
import com.example.ui.theme.RemainderrTheme
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun AddTaskScreen(
    onBack: () -> Unit,
    onSave: (
        title: String,
        description: String,
        date: LocalDate,
        startTime: LocalTime?,
        endTime: LocalTime?,
        isPinned: Boolean,
        isHeaderPinned: Boolean,
        isAutoUpdating: Boolean,
    ) -> Unit,
) {
    TaskEditorForm(
        screenTitle = stringResource(R.string.new_task_title),
        initialTitle = "",
        initialDescription = "",
        initialDate = LocalDate.now(),
        initialStartTime = null,
        initialEndTime = null,
        initialIsPinned = false,
        initialIsHeaderPinned = false,
        initialIsAutoUpdating = false,
        onBack = onBack,
        onDelete = null,
        onSave = { title, description, date, startTime, endTime, isPinned, isHeaderPinned, isAutoUpdating ->
            onSave(title, description, date, startTime, endTime, isPinned, isHeaderPinned, isAutoUpdating)
            onBack()
        },
    )
}

@Composable
internal fun TaskEditorForm(
    screenTitle: String,
    initialTitle: String,
    initialDescription: String,
    initialDate: LocalDate,
    initialStartTime: LocalTime?,
    initialEndTime: LocalTime?,
    initialIsPinned: Boolean,
    initialIsHeaderPinned: Boolean,
    initialIsAutoUpdating: Boolean,
    onBack: () -> Unit,
    onDelete: (() -> Unit)?,
    onSave: (
        title: String,
        description: String,
        date: LocalDate,
        startTime: LocalTime?,
        endTime: LocalTime?,
        isPinned: Boolean,
        isHeaderPinned: Boolean,
        isAutoUpdating: Boolean,
    ) -> Unit,
) {
    val palette = RemainderrTheme.palette
    val context = LocalContext.current

    var title by remember(initialTitle) { mutableStateOf(initialTitle) }
    var description by remember(initialDescription) { mutableStateOf(initialDescription) }
    var date by remember(initialDate) { mutableStateOf(initialDate) }
    var startTime by remember(initialStartTime) { mutableStateOf(initialStartTime) }
    var endTime by remember(initialEndTime) { mutableStateOf(initialEndTime) }
    var isPinned by remember(initialIsPinned) { mutableStateOf(initialIsPinned) }
    var isHeaderPinned by remember(initialIsHeaderPinned) { mutableStateOf(initialIsHeaderPinned) }
    var isAutoUpdating by remember(initialIsAutoUpdating) { mutableStateOf(initialIsAutoUpdating) }
    var validationError by remember { mutableStateOf<Pair<String, String>?>(null) }

    val openDatePicker = {
        DatePickerDialog(
            context,
            { _, year, month, dayOfMonth ->
                date = LocalDate.of(year, month + 1, dayOfMonth)
            },
            date.year,
            date.monthValue - 1,
            date.dayOfMonth,
        ).show()
    }

    val openTimePicker: (Boolean) -> Unit = { isStart ->
        val initial = if (isStart) startTime ?: LocalTime.now() else endTime ?: LocalTime.now()
        TimePickerDialog(
            context,
            { _, hourOfDay, minute ->
                val picked = LocalTime.of(hourOfDay, minute)
                if (isStart) startTime = picked else endTime = picked
            },
            initial.hour,
            initial.minute,
            false,
        ).show()
    }

    val attemptSave = {
        when {
            title.isBlank() -> validationError = "Error" to "Please enter a title"
            startTime != null && endTime != null && !endTime!!.isAfter(startTime) -> {
                validationError = "Invalid Time" to "End time must be after start time"
            }
            else -> {
                onSave(
                    title,
                    description,
                    date,
                    startTime,
                    endTime,
                    isPinned,
                    isHeaderPinned,
                    isAutoUpdating,
                )
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState()),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("task_form_back"),
            ) {
                Icon(
                    imageVector = Icons.Filled.ChevronLeft,
                    contentDescription = stringResource(R.string.action_back),
                    tint = palette.title,
                    modifier = Modifier.size(28.dp),
                )
            }
            Text(
                text = screenTitle,
                color = palette.title,
                fontSize = 18.sp,
                fontWeight = FontWeight.ExtraBold,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (onDelete != null) {
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.testTag("delete_task_screen_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = stringResource(R.string.action_delete),
                            tint = palette.taskRed,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(palette.accent)
                        .testTag("save_task_button")
                        .clickable(onClick = attemptSave),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = stringResource(R.string.action_save),
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        val taskMarkdownTransform = remember(palette.title, palette.subtext, palette.accent) {
            MarkdownEditorVisualTransformation(
                textColor = palette.title,
                accentColor = palette.accent,
                checkedColor = palette.subtext.copy(alpha = 0.6f),
                useGlyphForCheckboxes = true,
            )
        }

        Column(modifier = Modifier.padding(horizontal = 20.dp)) {
            FieldLabel("Title")
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                placeholder = { Text("What's on your mind?", color = palette.subtext.copy(alpha = 0.5f)) },
                singleLine = true,
                visualTransformation = taskMarkdownTransform,
                shape = RoundedCornerShape(15.dp),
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
                    .testTag("task_title_input"),
            )

            FieldLabel("Date")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 52.dp)
                    .clip(RoundedCornerShape(15.dp))
                    .background(palette.card)
                    .border(1.dp, palette.border, RoundedCornerShape(15.dp))
                    .clickable(onClick = openDatePicker)
                    .padding(horizontal = 14.dp, vertical = 14.dp)
                    .testTag("task_date_picker"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = date.format(DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US)),
                    color = palette.title,
                    fontWeight = FontWeight.Medium,
                    fontSize = 15.sp,
                )
                Icon(
                    imageVector = Icons.Filled.CalendarToday,
                    contentDescription = "Select date",
                    tint = palette.accent,
                    modifier = Modifier.size(20.dp),
                )
            }

            FieldLabel("Time Range (Optional)")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TimeSelectorBox(
                    label = "Start Time",
                    time = startTime,
                    onClick = { openTimePicker(true) },
                    onClear = { startTime = null },
                    modifier = Modifier.weight(1f),
                )
                TimeSelectorBox(
                    label = "End Time",
                    time = endTime,
                    onClick = { openTimePicker(false) },
                    onClear = { endTime = null },
                    modifier = Modifier.weight(1f),
                )
            }

            FieldLabel("Description (Optional)")
            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                placeholder = { Text("Tap to add notes...", color = palette.subtext.copy(alpha = 0.5f)) },
                minLines = 4,
                visualTransformation = taskMarkdownTransform,
                shape = RoundedCornerShape(15.dp),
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
                    .testTag("task_description_input"),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                horizontalArrangement = Arrangement.Start,
            ) {
                IconButton(
                    onClick = {
                        description = description + if (description.isEmpty() || description.endsWith("\n")) "- [ ] " else "\n- [ ] "
                    },
                    modifier = Modifier.testTag("task_add_checkbox_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.CheckBox,
                        contentDescription = "Add checkbox",
                        tint = palette.accent,
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            TaskToggleCard(
                checked = isAutoUpdating,
                onCheckedChange = { isAutoUpdating = it },
                icon = Icons.Filled.Repeat,
                iconContentDescription = stringResource(R.string.task_auto_update_label),
                title = stringResource(R.string.task_auto_update_label),
                subtitle = "Creates a new task each day. Widget shows only today's task.",
                activeColor = palette.accent,
                testTag = "auto_update_task_toggle",
            )

            Spacer(modifier = Modifier.height(12.dp))

            TaskToggleCard(
                checked = isPinned,
                onCheckedChange = { isPinned = it },
                icon = if (isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                iconContentDescription = "Pin task",
                title = "Pin Task",
                subtitle = "Show on widget every day & sync to Drive",
                activeColor = palette.accent,
                testTag = "pin_task_toggle",
            )

            Spacer(modifier = Modifier.height(12.dp))

            TaskToggleCard(
                checked = isHeaderPinned,
                onCheckedChange = { isHeaderPinned = it },
                icon = if (isHeaderPinned) Icons.Filled.Flag else Icons.Outlined.Flag,
                iconContentDescription = stringResource(R.string.task_high_priority_label),
                title = stringResource(R.string.task_high_priority_label),
                subtitle = "Only one task can appear in the widget header pill",
                activeColor = palette.taskGreen,
                testTag = "header_pin_task_toggle",
            )

            Spacer(modifier = Modifier.height(32.dp))
        }
    }

    validationError?.let { (errTitle, errMsg) ->
        AlertDialog(
            onDismissRequest = { validationError = null },
            containerColor = palette.card,
            title = { Text(errTitle, color = palette.title, fontWeight = FontWeight.Bold) },
            text = { Text(errMsg, color = palette.subtext) },
            confirmButton = {
                TextButton(onClick = { validationError = null }) {
                    Text("OK", color = palette.accent, fontWeight = FontWeight.Bold)
                }
            },
        )
    }
}

@Composable
private fun TaskToggleCard(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    icon: ImageVector,
    iconContentDescription: String,
    title: String,
    subtitle: String,
    activeColor: Color,
    testTag: String,
) {
    val palette = RemainderrTheme.palette
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .clip(RoundedCornerShape(15.dp))
            .background(palette.card)
            .border(
                1.dp,
                if (checked) activeColor.copy(alpha = 0.65f) else palette.border,
                RoundedCornerShape(15.dp),
            )
            .testTag(testTag)
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = iconContentDescription,
                tint = if (checked) activeColor else palette.subtext,
                modifier = Modifier.size(20.dp),
            )
            Column {
                Text(
                    text = title,
                    color = palette.title,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = subtitle,
                    color = palette.subtext,
                    fontSize = 12.sp,
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = activeColor,
                uncheckedThumbColor = palette.subtext,
                uncheckedTrackColor = palette.background,
            ),
        )
    }
}

@Composable
private fun FieldLabel(text: String) {
    val palette = RemainderrTheme.palette
    Text(
        text = text,
        color = palette.subtext,
        fontSize = 13.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(start = 4.dp, top = 18.dp, bottom = 8.dp),
    )
}

@Composable
private fun TimeSelectorBox(
    label: String,
    time: LocalTime?,
    onClick: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = RemainderrTheme.palette
    val display = time?.format(DateTimeFormatter.ofPattern("hh:mm a", Locale.US)) ?: "Select Time"

    Column(modifier = modifier) {
        Text(
            text = label,
            color = palette.subtext,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(start = 4.dp, bottom = 4.dp),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 50.dp)
                .clip(RoundedCornerShape(15.dp))
                .background(palette.card)
                .border(1.dp, palette.border, RoundedCornerShape(15.dp))
                .clickable(onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = display,
                color = if (time != null) palette.title else palette.subtext.copy(alpha = 0.5f),
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
            )
            if (time != null) {
                Icon(
                    imageVector = Icons.Filled.Cancel,
                    contentDescription = "Clear $label",
                    tint = palette.subtext,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(18.dp)
                        .clickable(onClick = onClear),
                )
            } else {
                Icon(
                    imageVector = Icons.Filled.Schedule,
                    contentDescription = label,
                    tint = palette.accent,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}
