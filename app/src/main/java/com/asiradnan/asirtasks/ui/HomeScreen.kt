package com.asiradnan.asirtasks.ui

import android.content.pm.PackageManager
import android.os.Build
import android.text.format.DateFormat
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.Icons.Filled
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircleOutline
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.asiradnan.asirtasks.AsirTasksTopAppBar
import com.asiradnan.asirtasks.R
import com.asiradnan.asirtasks.data.Task
import com.asiradnan.asirtasks.ui.theme.AppTheme
import com.asiradnan.asirtasks.util.ReminderEventBus
import com.asiradnan.asirtasks.util.TaskSection
import com.asiradnan.asirtasks.util.isTaskOverdue
import com.asiradnan.asirtasks.util.toFormattedDate
import com.asiradnan.asirtasks.util.toFormattedTime

@Composable
fun HomeScreen(
    modifier: Modifier = Modifier,
    navigateToTaskEdit: (taskId: String) -> Unit,
    navigateToAuth: () -> Unit,
    viewModel: HomeViewModel = viewModel(factory = AppViewModelProvider.Factory)
) {
    val homeUiState by viewModel.homeUiState.collectAsState()
    val pendingOverrides by viewModel.pendingToggleOverrides.collectAsState()
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    val syncStatus by viewModel.syncStatus.collectAsState()
    val unsyncedCount by viewModel.unsyncedCount.collectAsState()
    val isOnline by viewModel.isOnline.collectAsState()
    val isLoggedIn by viewModel.isLoggedIn.collectAsState()
    val isDarkModePref by viewModel.isDarkMode.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()

    var showSyncDialog by remember { mutableStateOf(false) }
    var showLogoutDialog by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }
    var showQuickAddSheet by rememberSaveable { mutableStateOf(false) }
    var isSearchActive by rememberSaveable { mutableStateOf(false) }

    val effectiveDarkMode = isDarkModePref ?: isSystemInDarkTheme()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(viewModel) {
        viewModel.snackbarEvents.collect { event ->
            snackbarHostState.currentSnackbarData?.dismiss()
            val result = snackbarHostState.showSnackbar(
                message = event.message,
                actionLabel = event.actionLabel,
                duration = if (event.actionLabel != null) SnackbarDuration.Short else SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed) {
                event.onAction?.invoke()
            }
        }
    }

    // Surface due task reminders while the app is open instead of dropping them silently.
    LaunchedEffect(Unit) {
        ReminderEventBus.events.collect { reminder ->
            snackbarHostState.currentSnackbarData?.dismiss()
            val result = snackbarHostState.showSnackbar(
                message = "Reminder: ${reminder.taskName}",
                actionLabel = "View",
                duration = SnackbarDuration.Long
            )
            if (result == SnackbarResult.ActionPerformed) {
                navigateToTaskEdit(reminder.taskUuid)
            }
        }
    }

    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            AsirTasksTopAppBar(
                title = stringResource(R.string.tasks_title),
                isLoggedIn = isLoggedIn,
                isDarkMode = effectiveDarkMode,
                onToggleTheme = { viewModel.toggleTheme(effectiveDarkMode) },
                onAuthClick = {
                    if (isLoggedIn) showLogoutDialog = true else navigateToAuth()
                },
                onAboutClick = { showAboutDialog = true },
                syncStatus = syncStatus,
                onSyncClick = { showSyncDialog = true },
                showMenuIcon = true,
                showSearchIcon = homeUiState.totalTaskCount > 0,
                isSearchActive = isSearchActive,
                searchQuery = searchQuery,
                onSearchActiveChange = { active ->
                    isSearchActive = active
                    if (!active) viewModel.clearSearch()
                },
                onSearchQueryChange = viewModel::onSearchQueryChange
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showQuickAddSheet = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier
                    .padding(8.dp)
                    .size(58.dp)
            ) {
                Icon(
                    imageVector = Filled.Add,
                    contentDescription = stringResource(R.string.add_new_task),
                    modifier = Modifier.size(28.dp)
                )
            }
        }
    ) { innerPadding ->
        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = { viewModel.refreshTasks(isUserInitiated = true) },
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            HomeBody(
                modifier = Modifier.fillMaxSize(),
                uiState = homeUiState,
                pendingOverrides = pendingOverrides,
                onTaskClick = navigateToTaskEdit,
                onToggleTaskCompletion = { task, isCompleted, immediate ->
                    viewModel.toggleTaskCompletion(task, isCompleted, immediate)
                }
            )
        }

        if (showQuickAddSheet) {
            QuickAddTaskSheet(
                onDismiss = { showQuickAddSheet = false },
                onSaveTask = { name, date, time ->
                    viewModel.quickAddTask(name, date, time)
                }
            )
        }

        if (showSyncDialog) {
            SyncStatusDialog(
                status = syncStatus,
                onDismiss = { showSyncDialog = false },
                onLoginClick = { navigateToAuth() },
                onCancelSync = { viewModel.cancelSync() },
                onSyncNow = { viewModel.refreshTasks(isUserInitiated = true) }
            )
        }

        if (showLogoutDialog) {
            val logoutMessage = if (unsyncedCount > 0) {
                stringResource(R.string.confirm_logout_unsynced_message, unsyncedCount)
            } else {
                stringResource(R.string.confirm_logout_message)
            }

            AlertDialog(
                onDismissRequest = { showLogoutDialog = false },
                title = { Text(text = stringResource(R.string.confirm_logout_title)) },
                text = { Text(text = logoutMessage) },
                confirmButton = {
                    TextButton(
                        onClick = {
                            showLogoutDialog = false
                            viewModel.logout()
                        }
                    ) {
                        Text(
                            text = stringResource(R.string.log_out),
                            color = if (unsyncedCount > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                        )
                    }
                },
                dismissButton = {
                    Row {
                        if (unsyncedCount > 0 && isOnline) {
                            TextButton(
                                onClick = {
                                    showLogoutDialog = false
                                    viewModel.refreshTasks(isUserInitiated = true)
                                }
                            ) {
                                Text(stringResource(R.string.sync_first))
                            }
                        }
                        TextButton(onClick = { showLogoutDialog = false }) {
                            Text(stringResource(R.string.cancel))
                        }
                    }
                }
            )
        }

        if (showAboutDialog) {
            AboutAppDialog(onDismiss = { showAboutDialog = false })
        }
    }
}

@Composable
private fun AboutAppDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val versionName = remember(context) {
        runCatching {
            val packageInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
            packageInfo.versionName
        }.getOrNull().orEmpty()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleLarge
                )
                if (versionName.isNotBlank()) {
                    Text(
                        text = "Version $versionName",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        text = {
            val linkStyle = TextLinkStyles(
                style = SpanStyle(
                    color = MaterialTheme.colorScheme.onSurface,
                    textDecoration = TextDecoration.Underline
                )
            )
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = buildAnnotatedString {
                        append("Minimalist, offline-first task manager synced across Android and ")
                        withLink(
                            LinkAnnotation.Url(
                                url = "https://tasks.asiradnan.com",
                                styles = linkStyle,
                                linkInteractionListener = {
                                    runCatching { uriHandler.openUri("https://tasks.asiradnan.com") }
                                }
                            )
                        ) {
                            append("tasks.asiradnan.com")
                        }
                        append(".")
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = buildAnnotatedString {
                        append("Made by ")
                        withLink(
                            LinkAnnotation.Url(
                                url = "https://asiradnan.com",
                                styles = linkStyle,
                                linkInteractionListener = {
                                    runCatching { uriHandler.openUri("https://asiradnan.com") }
                                }
                            )
                        ) {
                            append("Asir Adnan")
                        }
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}

@Composable
fun HomeBody(
    modifier: Modifier = Modifier,
    uiState: HomeUiState,
    pendingOverrides: Map<String, Boolean>,
    onTaskClick: (taskId: String) -> Unit,
    onToggleTaskCompletion: (task: Task, isCompleted: Boolean, immediate: Boolean) -> Unit
) {
    var isCompletedExpanded by rememberSaveable { mutableStateOf(false) }
    val itemPlacementSpec = spring<androidx.compose.ui.unit.IntOffset>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMediumLow
    )
    val context = LocalContext.current
    val is24Hour = remember(context) { DateFormat.is24HourFormat(context) }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            contentPadding = PaddingValues(top = 8.dp, bottom = 96.dp)
        ) {
            if (uiState.isLoading) {
                item(key = "loading") {
                    Box(
                        modifier = Modifier.fillParentMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }
            } else if (uiState.totalTaskCount == 0) {
                item(key = "empty_all") {
                    EmptyStateCard(
                        icon = Icons.Outlined.TaskAlt,
                        title = stringResource(R.string.no_tasks_yet),
                        subtitle = stringResource(R.string.no_tasks_subtitle),
                        modifier = Modifier.fillParentMaxSize()
                    )
                }
            } else if (uiState.sections.isEmpty() && uiState.completedTasks.isEmpty() && uiState.searchQuery.isNotBlank()) {
                item(key = "empty_search") {
                    EmptyStateCard(
                        icon = Icons.Default.SearchOff,
                        title = stringResource(R.string.no_search_results),
                        subtitle = "\"${uiState.searchQuery.trim()}\"",
                        modifier = Modifier.fillParentMaxSize()
                    )
                }
            } else {
                if (uiState.sections.isEmpty() && uiState.completedTasks.isNotEmpty() && uiState.searchQuery.isBlank()) {
                    item(key = "all_caught_up") {
                        AllCaughtUpBanner(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 4.dp)
                                .animateItem(placementSpec = itemPlacementSpec)
                        )
                    }
                }

                uiState.sections.forEachIndexed { sectionIndex, group ->
                    if (sectionIndex > 0) {
                        item(key = "spacer_${group.section.name}") {
                            Spacer(
                                modifier = Modifier
                                    .height(12.dp)
                                    .animateItem(placementSpec = itemPlacementSpec)
                            )
                        }
                    }

                    item(key = "header_${group.section.name}") {
                        SectionHeader(
                            section = group.section,
                            count = group.tasks.size,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp)
                                .animateItem(placementSpec = itemPlacementSpec)
                        )
                    }

                    itemsIndexed(
                        items = group.tasks,
                        key = { _, task -> task.uuid }
                    ) { index, task ->
                        val isFirst = index == 0
                        val isLast = index == group.tasks.size - 1
                        val shape = when {
                            group.tasks.size == 1 -> RoundedCornerShape(14.dp)
                            isFirst -> RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp)
                            isLast -> RoundedCornerShape(bottomStart = 14.dp, bottomEnd = 14.dp)
                            else -> RoundedCornerShape(0.dp)
                        }
                        val effectiveCompleted = pendingOverrides[task.uuid] ?: task.isCompleted

                        SwipeableTaskRow(
                            task = task,
                            isCompleted = effectiveCompleted,
                            isOverdue = group.section == TaskSection.OVERDUE,
                            is24Hour = is24Hour,
                            shape = shape,
                            isFirst = isFirst,
                            isLast = isLast,
                            onClick = { onTaskClick(task.uuid) },
                            onCheckboxToggle = { checked ->
                                onToggleTaskCompletion(task, checked, false)
                            },
                            onSwipeToggle = {
                                onToggleTaskCompletion(task, !task.isCompleted, true)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp)
                                .animateItem(
                                    fadeInSpec = tween(220),
                                    fadeOutSpec = tween(180),
                                    placementSpec = itemPlacementSpec
                                )
                        )
                    }
                }

                if (uiState.completedTasks.isNotEmpty()) {
                    if (uiState.sections.isNotEmpty() || uiState.searchQuery.isBlank()) {
                        item(key = "spacer_completed") {
                            Spacer(
                                Modifier
                                    .height(14.dp)
                                    .animateItem(placementSpec = itemPlacementSpec)
                            )
                        }
                    }

                    item(key = "header_completed") {
                        val bottomCorner by animateDpAsState(
                            targetValue = if (isCompletedExpanded) 0.dp else 14.dp,
                            animationSpec = tween(220),
                            label = "completed_header_corner"
                        )
                        val shape = RoundedCornerShape(
                            topStart = 14.dp,
                            topEnd = 14.dp,
                            bottomStart = bottomCorner,
                            bottomEnd = bottomCorner
                        )

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp)
                                .clip(shape)
                                .background(color = MaterialTheme.colorScheme.surfaceContainerLow)
                                .animateItem(placementSpec = itemPlacementSpec)
                        ) {
                            Row(
                                modifier = Modifier
                                    .clickable { isCompletedExpanded = !isCompletedExpanded }
                                    .fillMaxWidth()
                                    .padding(
                                        start = 16.dp,
                                        end = 12.dp,
                                        top = 10.dp,
                                        bottom = 10.dp
                                    ),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(
                                        R.string.completed_count,
                                        uiState.completedTasks.size
                                    ),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                val rotation by animateFloatAsState(
                                    targetValue = if (isCompletedExpanded) 180f else 0f,
                                    animationSpec = tween(220),
                                    label = "expand_icon_rotation"
                                )
                                Icon(
                                    imageVector = Icons.Default.ExpandMore,
                                    contentDescription = if (isCompletedExpanded) "Collapse" else "Expand",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.graphicsLayer { rotationZ = rotation }
                                )
                            }
                        }
                    }

                    if (isCompletedExpanded) {
                        itemsIndexed(
                            items = uiState.completedTasks,
                            key = { _, task -> task.uuid }
                        ) { index, task ->
                            val isLast = index == uiState.completedTasks.size - 1
                            val itemShape = if (isLast) {
                                RoundedCornerShape(bottomStart = 14.dp, bottomEnd = 14.dp)
                            } else {
                                RoundedCornerShape(0.dp)
                            }
                            val effectiveCompleted = pendingOverrides[task.uuid] ?: task.isCompleted

                            SwipeableTaskRow(
                                task = task,
                                isCompleted = effectiveCompleted,
                                isOverdue = false,
                                is24Hour = is24Hour,
                                shape = itemShape,
                                isFirst = false,
                                isLast = isLast,
                                onClick = { onTaskClick(task.uuid) },
                                onCheckboxToggle = { checked ->
                                    onToggleTaskCompletion(task, checked, false)
                                },
                                onSwipeToggle = {
                                    onToggleTaskCompletion(task, !task.isCompleted, true)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp)
                                    .animateItem(
                                        fadeInSpec = tween(220),
                                        fadeOutSpec = tween(180),
                                        placementSpec = itemPlacementSpec
                                    )
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(
    section: TaskSection,
    count: Int,
    modifier: Modifier = Modifier
) {
    val label = when (section) {
        TaskSection.OVERDUE -> stringResource(R.string.section_overdue)
        TaskSection.TODAY -> stringResource(R.string.section_today)
        TaskSection.TOMORROW -> stringResource(R.string.section_tomorrow)
        TaskSection.UPCOMING -> stringResource(R.string.section_upcoming)
        TaskSection.NO_DATE -> stringResource(R.string.section_no_date)
    }
    val labelColor = if (section == TaskSection.OVERDUE) {
        MaterialTheme.colorScheme.error
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = labelColor
        )
        Text(
            text = "$count",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
        )
    }
}

@Composable
private fun EmptyStateCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
            modifier = Modifier.size(56.dp)
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun AllCaughtUpBanner(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(vertical = 28.dp, horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = Icons.Default.CheckCircleOutline,
            contentDescription = null,
            tint = AppTheme.syncColors.synced,
            modifier = Modifier.size(40.dp)
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = stringResource(R.string.all_caught_up),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.all_caught_up_subtitle),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeableTaskRow(
    task: Task,
    isCompleted: Boolean,
    isOverdue: Boolean,
    is24Hour: Boolean,
    shape: RoundedCornerShape,
    isFirst: Boolean,
    isLast: Boolean,
    onClick: () -> Unit,
    onCheckboxToggle: (Boolean) -> Unit,
    onSwipeToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (value == SwipeToDismissBoxValue.StartToEnd) {
                performCompletionHaptic(view)
                onSwipeToggle()
            }
            false // Snap back smoothly while ViewModel updates list state
        },
        positionalThreshold = { totalDistance -> totalDistance * 0.35f }
    )

    Box(modifier = modifier.clip(shape)) {
        SwipeToDismissBox(
            state = dismissState,
            enableDismissFromStartToEnd = true,
            enableDismissFromEndToStart = false,
            backgroundContent = {
                val targetValue = dismissState.targetValue
                val bgColor by animateColorAsState(
                    targetValue = if (targetValue == SwipeToDismissBoxValue.StartToEnd) {
                        AppTheme.syncColors.synced.copy(alpha = 0.22f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    },
                    animationSpec = tween(180),
                    label = "swipe_bg_color"
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(bgColor)
                        .padding(horizontal = 20.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (dismissState.dismissDirection == SwipeToDismissBoxValue.StartToEnd) {
                        Icon(
                            imageVector = Filled.Check,
                            contentDescription = "Complete task",
                            tint = AppTheme.syncColors.synced
                        )
                    }
                }
            }
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
            ) {
                TaskCard(
                    task = task,
                    isCompleted = isCompleted,
                    isOverdue = isOverdue,
                    is24Hour = is24Hour,
                    modifier = Modifier
                        .clickable(onClick = onClick)
                        .padding(
                            top = if (isFirst) 6.dp else 0.dp,
                            bottom = if (isLast) 6.dp else 0.dp
                        ),
                    onCheckedChange = onCheckboxToggle
                )
            }
        }
    }
}

@Composable
fun TaskCard(
    modifier: Modifier = Modifier,
    task: Task,
    isCompleted: Boolean = task.isCompleted,
    isOverdue: Boolean = !isCompleted && isTaskOverdue(task.date, task.time),
    is24Hour: Boolean = false,
    onCheckedChange: (Boolean) -> Unit
) {
    val progress by animateFloatAsState(
        targetValue = if (isCompleted) 1f else 0f,
        animationSpec = tween(durationMillis = 220),
        label = "strikethrough_progress"
    )
    var textLayoutResult by remember(task.uuid) { mutableStateOf<TextLayoutResult?>(null) }

    val baseTextColor = MaterialTheme.colorScheme.onSurface
    val titleColor = baseTextColor.copy(alpha = 1f - (0.55f * progress))
    val strikeColor = baseTextColor.copy(alpha = 0.55f)
    val metadataColor =
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 1f - (0.45f * progress))

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(end = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CircularCheckbox(
            checked = isCompleted,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.padding(start = 4.dp)
        )
        Column(modifier = Modifier.padding(vertical = 10.dp)) {
            Text(
                text = task.name,
                style = MaterialTheme.typography.bodyLarge,
                color = titleColor,
                onTextLayout = { textLayoutResult = it },
                modifier = Modifier.drawWithContent {
                    drawContent()
                    val layout = textLayoutResult
                    if (progress > 0f && layout != null) {
                        val strokePx = 1.4.dp.toPx()
                        for (line in 0 until layout.lineCount) {
                            val left = layout.getLineLeft(line)
                            val right = layout.getLineRight(line)
                            val centerY =
                                (layout.getLineTop(line) + layout.getLineBottom(line)) / 2f
                            drawLine(
                                color = strikeColor,
                                start = Offset(left, centerY),
                                end = Offset(left + (right - left) * progress, centerY),
                                strokeWidth = strokePx
                            )
                        }
                    }
                }
            )
            if (task.time != null || task.date != null) {
                Spacer(modifier = Modifier.height(3.dp))
                val formattedSchedule = remember(task.date, task.time, is24Hour) {
                    buildString {
                        task.date?.let { append(it.toFormattedDate()) }
                        if (task.date != null && task.time != null) append(", ")
                        task.time?.let { append(it.toFormattedTime(is24Hour = is24Hour)) }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (task.time != null) Icons.Default.AccessTime else Icons.Default.CalendarToday,
                        contentDescription = null,
                        tint = metadataColor,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = formattedSchedule,
                        style = MaterialTheme.typography.bodySmall,
                        color = metadataColor
                    )
                }
            }
        }
    }
}

@Composable
fun CircularCheckbox(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    IconButton(
        onClick = {
            performCompletionHaptic(view)
            onCheckedChange(!checked)
        },
        modifier = modifier.semantics {
            stateDescription = if (checked) "Completed" else "Incomplete"
        }
    ) {
        AnimatedContent(
            targetState = checked,
            transitionSpec = {
                (scaleIn(animationSpec = tween(180)) + fadeIn(tween(180)))
                    .togetherWith(scaleOut(animationSpec = tween(140)) + fadeOut(tween(140)))
            },
            label = "checkbox_animation"
        ) { isChecked ->
            Icon(
                imageVector = if (isChecked) Filled.Check else Icons.Outlined.Circle,
                contentDescription = if (isChecked) "Mark incomplete" else "Mark completed",
                tint = if (isChecked) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(21.dp)
            )
        }
    }
}

private fun performCompletionHaptic(view: android.view.View) {
    val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        HapticFeedbackConstants.CONFIRM
    } else {
        HapticFeedbackConstants.KEYBOARD_TAP
    }
    view.performHapticFeedback(constant)
}
