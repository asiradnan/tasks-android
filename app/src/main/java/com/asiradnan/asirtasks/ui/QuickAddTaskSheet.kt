package com.asiradnan.asirtasks.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.asiradnan.asirtasks.R
import com.asiradnan.asirtasks.util.defaultNextHourMillis
import com.asiradnan.asirtasks.util.getHourFromMillis
import com.asiradnan.asirtasks.util.getMinuteFromMillis
import com.asiradnan.asirtasks.util.toFormattedDate
import com.asiradnan.asirtasks.util.toFormattedTime
import com.asiradnan.asirtasks.util.todayMidnightMillis
import com.asiradnan.asirtasks.util.tomorrowMidnightMillis
import java.util.Calendar
import java.util.TimeZone

/**
 * Shared notification permission helper that prompts ONLY after the user actually
 * sets a reminder—never stacked simultaneously on top of a DatePicker or TimePicker.
 */
@Composable
fun rememberReminderPermissionRequester(): () -> Unit {
    val context = LocalContext.current
    var showSettingsDialog by remember { mutableStateOf(false) }
    val prefs = remember(context) {
        context.getSharedPreferences("task_prefs", Context.MODE_PRIVATE)
    }
    var dontAskPermission by remember {
        mutableStateOf(prefs.getBoolean("dont_ask_notification", false))
    }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { isGranted ->
            if (!isGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val activity = context as? Activity
                if (activity != null && !ActivityCompat.shouldShowRequestPermissionRationale(
                        activity,
                        Manifest.permission.POST_NOTIFICATIONS
                    )
                ) {
                    showSettingsDialog = true
                }
            }
        }
    )

    if (showSettingsDialog) {
        AlertDialog(
            onDismissRequest = { showSettingsDialog = false },
            title = { Text("Permission Required") },
            text = { Text("Notifications are disabled. Enable them in Settings to receive task reminders.") },
            confirmButton = {
                TextButton(onClick = {
                    showSettingsDialog = false
                    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = Uri.fromParts("package", context.packageName, null)
                    }
                    runCatching { context.startActivity(intent) }
                }) {
                    Text("Open Settings")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showSettingsDialog = false
                    dontAskPermission = true
                    prefs.edit().putBoolean("dont_ask_notification", true).apply()
                }) {
                    Text("Don't ask again")
                }
            }
        )
    }

    return remember(context, dontAskPermission) {
        {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !dontAskPermission) {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
                if (!granted) {
                    launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskDatePickerDialog(
    selectedDateMillis: Long?,
    onDateSelected: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val localSourceCal = remember(selectedDateMillis) {
        Calendar.getInstance().apply {
            selectedDateMillis?.let { timeInMillis = it }
        }
    }
    val initialSelectedUtc = remember(localSourceCal) {
        Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            set(
                localSourceCal.get(Calendar.YEAR),
                localSourceCal.get(Calendar.MONTH),
                localSourceCal.get(Calendar.DAY_OF_MONTH),
                0, 0, 0
            )
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialSelectedUtc)

    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                val selectedUtc = datePickerState.selectedDateMillis ?: initialSelectedUtc
                val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                    timeInMillis = selectedUtc
                }
                val localCal = Calendar.getInstance().apply {
                    set(
                        utcCal.get(Calendar.YEAR),
                        utcCal.get(Calendar.MONTH),
                        utcCal.get(Calendar.DAY_OF_MONTH),
                        0, 0, 0
                    )
                    set(Calendar.MILLISECOND, 0)
                }
                onDateSelected(localCal.timeInMillis)
            }) { Text("OK") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    ) {
        DatePicker(
            state = datePickerState,
            showModeToggle = false,
            title = null,
            headline = null
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskTimePickerDialog(
    selectedTimeMillis: Long?,
    onTimeSelected: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val is24Hour = remember(context) { DateFormat.is24HourFormat(context) }
    val fallbackTime = remember { defaultNextHourMillis() }
    val initialTime = selectedTimeMillis ?: fallbackTime
    var useKeyboardInput by rememberSaveable { mutableStateOf(false) }

    val timePickerState = rememberTimePickerState(
        initialHour = initialTime.getHourFromMillis(),
        initialMinute = initialTime.getMinuteFromMillis(),
        is24Hour = is24Hour
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { useKeyboardInput = !useKeyboardInput }) {
                    Icon(
                        imageVector = if (useKeyboardInput) Icons.Default.Schedule else Icons.Default.Keyboard,
                        contentDescription = if (useKeyboardInput) "Switch to clock dial" else "Switch to text input"
                    )
                }
                Row {
                    TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
                    TextButton(onClick = {
                        val offsetMillis =
                            (timePickerState.hour * 3600L + timePickerState.minute * 60L) * 1000L
                        onTimeSelected(offsetMillis)
                    }) { Text("OK") }
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (useKeyboardInput) {
                    TimeInput(state = timePickerState)
                } else {
                    TimePicker(state = timePickerState)
                }
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickAddTaskSheet(
    onDismiss: () -> Unit,
    onSaveTask: (name: String, date: Long?, time: Long?) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val context = LocalContext.current
    val is24Hour = remember(context) { DateFormat.is24HourFormat(context) }
    val focusRequester = remember { FocusRequester() }
    val requestNotificationPermission = rememberReminderPermissionRequester()

    var title by rememberSaveable { mutableStateOf("") }
    var selectedDate by rememberSaveable { mutableStateOf<Long?>(null) }
    var selectedTime by rememberSaveable { mutableStateOf<Long?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }

    val todayMillis = remember { todayMidnightMillis() }
    val tomorrowMillis = remember { tomorrowMidnightMillis() }

    val submitIfValid: () -> Unit = {
        val trimmed = title.trim()
        if (trimmed.isNotEmpty()) {
            onSaveTask(trimmed, selectedDate, selectedTime)
            onDismiss()
        }
    }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 16.dp)
        ) {
            TextField(
                value = title,
                onValueChange = { title = it },
                placeholder = {
                    Text(
                        text = "New task",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
                textStyle = MaterialTheme.typography.titleLarge,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(onDone = { submitIfValid() }),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent
                )
            )

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .animateContentSize(animationSpec = tween(180)),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AnimatedContent(
                    targetState = selectedDate != null,
                    transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(120)) },
                    label = "quick_add_date_chips"
                ) { hasDate ->
                    if (hasDate) {
                        val dateLabel = selectedDate?.toFormattedDate() ?: "Date"
                        FilterChip(
                            selected = true,
                            onClick = { showDatePicker = true },
                            leadingIcon = {
                                Icon(
                                    Icons.Default.CalendarMonth,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = { Text(dateLabel) },
                            trailingIcon = {
                                IconButton(
                                    onClick = { selectedDate = null },
                                    modifier = Modifier.size(18.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = "Clear date",
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        )
                    } else {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilterChip(
                                selected = false,
                                onClick = { selectedDate = todayMillis },
                                label = { Text(stringResource(R.string.quick_today)) }
                            )
                            FilterChip(
                                selected = false,
                                onClick = { selectedDate = tomorrowMillis },
                                label = { Text(stringResource(R.string.quick_tomorrow)) }
                            )
                            FilterChip(
                                selected = false,
                                onClick = { showDatePicker = true },
                                leadingIcon = {
                                    Icon(
                                        Icons.Default.CalendarMonth,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = { Text("Date") }
                            )
                        }
                    }
                }
                FilterChip(
                    selected = selectedTime != null,
                    onClick = { showTimePicker = true },
                    leadingIcon = {
                        Icon(
                            Icons.Default.AccessTime,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = {
                        Text(selectedTime?.toFormattedTime(is24Hour = is24Hour) ?: "Time")
                    },
                    trailingIcon = if (selectedTime != null) {
                        {
                            IconButton(
                                onClick = { selectedTime = null },
                                modifier = Modifier.size(18.dp)
                            ) {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = "Clear time",
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    } else null
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.cancel))
                }
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = submitIfValid,
                    enabled = title.isNotBlank()
                ) {
                    Text(stringResource(R.string.save))
                }
            }
        }
    }

    if (showDatePicker) {
        TaskDatePickerDialog(
            selectedDateMillis = selectedDate,
            onDateSelected = { millis ->
                selectedDate = millis
                showDatePicker = false
                if (selectedTime != null) {
                    requestNotificationPermission()
                }
            },
            onDismiss = { showDatePicker = false }
        )
    }

    if (showTimePicker) {
        TaskTimePickerDialog(
            selectedTimeMillis = selectedTime,
            onTimeSelected = { offsetMillis ->
                selectedTime = offsetMillis
                // Auto-default date to Today when user picks a time without a date so reminders fire.
                if (selectedDate == null) {
                    selectedDate = todayMidnightMillis()
                }
                showTimePicker = false
                requestNotificationPermission()
            },
            onDismiss = { showTimePicker = false }
        )
    }
}
