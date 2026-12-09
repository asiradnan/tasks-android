package com.asiradnan.asirtasks.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.asiradnan.asirtasks.AsirTasksTopAppBar
import com.asiradnan.asirtasks.R
import com.asiradnan.asirtasks.util.AlarmScheduler
import com.asiradnan.asirtasks.util.toFormattedTime
import com.asiradnan.asirtasks.util.toFullDateString
import com.asiradnan.asirtasks.util.todayMidnightMillis
import com.asiradnan.asirtasks.util.tomorrowMidnightMillis
import kotlinx.coroutines.launch

@Composable
fun TaskEditScreen(
    modifier: Modifier = Modifier,
    navigateBack: () -> Unit,
    viewModel: TaskEditViewModel = viewModel(factory = AppViewModelProvider.Factory)
) {
    val coroutineScope = rememberCoroutineScope()
    var showDeleteConfirmation by remember { mutableStateOf(false) }

    val onNavigateUp: () -> Unit = {
        coroutineScope.launch {
            viewModel.saveTaskImmediately()
            navigateBack()
        }
    }

    // Only intercept system back when there are unsaved changes, preserving Android 14+ predictive back.
    BackHandler(enabled = viewModel.hasUnsavedChanges) {
        onNavigateUp()
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            AsirTasksTopAppBar(
                title = stringResource(R.string.edit_task),
                onActionClick = { showDeleteConfirmation = true },
                showDeleteButton = true,
                canNavigateBack = true,
                navigateUp = onNavigateUp
            )
        },
    ) { innerPadding ->
        TaskBody(
            taskDetails = viewModel.taskUiState.taskDetails,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            onValueChange = { viewModel.updateUiState(it) },
            showEmptyTitleWarning = viewModel.isLoaded && !viewModel.taskUiState.isEntryValid
        )

        if (showDeleteConfirmation) {
            ConfirmDeletionAlert(
                onDismiss = { showDeleteConfirmation = false },
                onConfirm = {
                    showDeleteConfirmation = false
                    coroutineScope.launch {
                        viewModel.deleteTask()
                        navigateBack()
                    }
                }
            )
        }
    }
}

@Composable
fun ConfirmDeletionAlert(
    modifier: Modifier = Modifier,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        modifier = modifier,
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.delete_task)) },
        text = { Text("Are you sure you want to delete this task?") },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    text = stringResource(R.string.delete),
                    color = MaterialTheme.colorScheme.error
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.cancel))
            }
        }
    )
}

@Composable
fun TaskBody(
    modifier: Modifier = Modifier,
    taskDetails: TaskDetails,
    onValueChange: (TaskDetails) -> Unit,
    showEmptyTitleWarning: Boolean = false
) {
    val context = LocalContext.current
    val is24Hour = remember(context) { DateFormat.is24HourFormat(context) }
    val alarmScheduler = remember(context) { AlarmScheduler(context) }
    val requestNotificationPermission = rememberReminderPermissionRequester()

    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }

    val todayMillis = remember { todayMidnightMillis() }
    val tomorrowMillis = remember { tomorrowMidnightMillis() }

    Box(
        modifier = modifier
            .fillMaxSize()
            .imePadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
            ) {
                val animatedTextColor by animateColorAsState(
                    targetValue = if (taskDetails.isCompleted) {
                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    animationSpec = tween(durationMillis = 240),
                    label = "textColorAnimation"
                )

                TextField(
                    value = taskDetails.name,
                    onValueChange = { onValueChange(taskDetails.copy(name = it)) },
                    placeholder = {
                        Text(
                            text = "Task",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                    textStyle = MaterialTheme.typography.headlineSmall.copy(
                        textDecoration = if (taskDetails.isCompleted) TextDecoration.LineThrough else TextDecoration.None,
                        color = animatedTextColor
                    ),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        disabledIndicatorColor = Color.Transparent,
                        focusedTextColor = animatedTextColor,
                        unfocusedTextColor = animatedTextColor
                    )
                )

                AnimatedVisibility(visible = showEmptyTitleWarning) {
                    Text(
                        text = "Task title cannot be empty (changes won't be saved until a title is entered)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = taskDetails.date == todayMillis,
                        onClick = {
                            onValueChange(
                                taskDetails.copy(
                                    date = if (taskDetails.date == todayMillis) null else todayMillis
                                )
                            )
                        },
                        label = { Text(stringResource(R.string.quick_today)) }
                    )
                    FilterChip(
                        selected = taskDetails.date == tomorrowMillis,
                        onClick = {
                            onValueChange(
                                taskDetails.copy(
                                    date = if (taskDetails.date == tomorrowMillis) null else tomorrowMillis
                                )
                            )
                        },
                        label = { Text(stringResource(R.string.quick_tomorrow)) }
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showDatePicker = true }
                            .padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.CalendarMonth,
                            contentDescription = null,
                            tint = if (taskDetails.date != null) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                        Spacer(Modifier.width(14.dp))
                        Text(
                            text = taskDetails.date?.toFullDateString()
                                ?: stringResource(R.string.select_date),
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (taskDetails.date != null) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.weight(1f)
                        )
                        if (taskDetails.date != null) {
                            IconButton(onClick = { onValueChange(taskDetails.copy(date = null)) }) {
                                Icon(Icons.Default.Close, contentDescription = "Clear date")
                            }
                        } else {
                            Spacer(modifier = Modifier.size(48.dp))
                        }
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showTimePicker = true }
                            .padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.AccessTime,
                            contentDescription = null,
                            tint = if (taskDetails.time != null) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                        Spacer(Modifier.width(14.dp))
                        Text(
                            text = taskDetails.time?.toFormattedTime(is24Hour = is24Hour)
                                ?: stringResource(R.string.select_time),
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (taskDetails.time != null) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.weight(1f)
                        )
                        if (taskDetails.time != null) {
                            IconButton(onClick = { onValueChange(taskDetails.copy(time = null)) }) {
                                Icon(Icons.Default.Close, contentDescription = "Clear time")
                            }
                        } else {
                            Spacer(modifier = Modifier.size(48.dp))
                        }
                    }
                }

                // Helpful exact-alarm prompt on Android 12+/14+ when a timed reminder is configured.
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    taskDetails.date != null &&
                    taskDetails.time != null &&
                    !alarmScheduler.canScheduleExactAlarms()
                ) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                            .clickable {
                                val intent =
                                    Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                                        data = Uri.fromParts("package", context.packageName, null)
                                    }
                                runCatching { context.startActivity(intent) }
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.NotificationsActive,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Allow exact alarms for on-time reminders",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.End
            ) {
                Button(
                    onClick = {
                        onValueChange(taskDetails.copy(isCompleted = !taskDetails.isCompleted))
                    }
                ) {
                    Text(
                        text = if (taskDetails.isCompleted) {
                            stringResource(R.string.mark_uncompleted)
                        } else {
                            stringResource(R.string.mark_completed)
                        }
                    )
                }
            }
        }
    }

    if (showDatePicker) {
        TaskDatePickerDialog(
            selectedDateMillis = taskDetails.date,
            onDateSelected = { millis ->
                onValueChange(taskDetails.copy(date = millis))
                showDatePicker = false
                if (taskDetails.time != null) {
                    requestNotificationPermission()
                }
            },
            onDismiss = { showDatePicker = false }
        )
    }

    if (showTimePicker) {
        TaskTimePickerDialog(
            selectedTimeMillis = taskDetails.time,
            onTimeSelected = { offsetMillis ->
                val effectiveDate = taskDetails.date ?: todayMidnightMillis()
                onValueChange(taskDetails.copy(date = effectiveDate, time = offsetMillis))
                showTimePicker = false
                requestNotificationPermission()
            },
            onDismiss = { showTimePicker = false }
        )
    }
}
