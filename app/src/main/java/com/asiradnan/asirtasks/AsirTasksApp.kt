package com.asiradnan.asirtasks

import androidx.annotation.StringRes
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.asiradnan.asirtasks.auth.ui.LoginScreen
import com.asiradnan.asirtasks.ui.HomeScreen
import com.asiradnan.asirtasks.ui.SyncStatus
import com.asiradnan.asirtasks.ui.SyncStatusIcon
import com.asiradnan.asirtasks.ui.TaskEditScreen

enum class AsirTasksScreen(@param:StringRes val title: Int) {
    Start(title = R.string.app_name),
    TaskEdit(title = R.string.edit_task),
    Login(title = R.string.log_in)
}

@Composable
fun AsirTasksApp(
    modifier: Modifier = Modifier,
    initialTaskUuid: String? = null,
    onConsumeInitialNavigation: () -> Unit = {},
    navController: NavHostController = rememberNavController()
) {
    LaunchedEffect(initialTaskUuid) {
        if (!initialTaskUuid.isNullOrBlank()) {
            navController.navigate("${AsirTasksScreen.TaskEdit.name}/$initialTaskUuid") {
                launchSingleTop = true
            }
            onConsumeInitialNavigation()
        }
    }

    NavHost(
        navController = navController,
        startDestination = AsirTasksScreen.Start.name,
        modifier = modifier,
        // Material 3 Shared-Axis X parallax transitions (subtle 22% travel + fast-out-slow-in fade)
        enterTransition = {
            slideInHorizontally(
                initialOffsetX = { (it * 0.22f).toInt() },
                animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing)
            ) + fadeIn(animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing))
        },
        exitTransition = {
            slideOutHorizontally(
                targetOffsetX = { -(it * 0.14f).toInt() },
                animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
            ) + fadeOut(animationSpec = tween(durationMillis = 160))
        },
        popEnterTransition = {
            slideInHorizontally(
                initialOffsetX = { -(it * 0.14f).toInt() },
                animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing)
            ) + fadeIn(animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing))
        },
        popExitTransition = {
            slideOutHorizontally(
                targetOffsetX = { (it * 0.22f).toInt() },
                animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
            ) + fadeOut(animationSpec = tween(durationMillis = 160))
        }
    ) {
        composable(route = AsirTasksScreen.Start.name) {
            HomeScreen(
                navigateToTaskEdit = {
                    navController.navigate("${AsirTasksScreen.TaskEdit.name}/$it")
                },
                navigateToAuth = { navController.navigate(AsirTasksScreen.Login.name) }
            )
        }
        composable(
            route = "${AsirTasksScreen.TaskEdit.name}/{taskId}",
            arguments = listOf(navArgument("taskId") { type = NavType.StringType })
        ) {
            TaskEditScreen(
                navigateBack = { navController.popBackStack() },
            )
        }
        composable(route = AsirTasksScreen.Login.name) {
            LoginScreen(
                onLoginSuccess = {
                    navController.popBackStack()
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AsirTasksTopAppBar(
    modifier: Modifier = Modifier,
    canNavigateBack: Boolean = false,
    navigateUp: () -> Unit = {},
    title: String,
    showDeleteButton: Boolean = false,
    onActionClick: () -> Unit = {},
    syncStatus: SyncStatus? = null,
    onSyncClick: () -> Unit = {},
    isLoggedIn: Boolean = false,
    isDarkMode: Boolean = false,
    onToggleTheme: () -> Unit = {},
    onAuthClick: () -> Unit = {},
    onAboutClick: () -> Unit = {},
    showMenuIcon: Boolean = false,
    showSearchIcon: Boolean = false,
    isSearchActive: Boolean = false,
    searchQuery: String = "",
    onSearchActiveChange: (Boolean) -> Unit = {},
    onSearchQueryChange: (String) -> Unit = {}
) {
    if (isSearchActive) {
        val focusRequester = remember { FocusRequester() }
        LaunchedEffect(Unit) {
            focusRequester.requestFocus()
        }
        TopAppBar(
            modifier = modifier,
            navigationIcon = {
                IconButton(onClick = { onSearchActiveChange(false) }) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.back_button)
                    )
                }
            },
            title = {
                TextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    placeholder = {
                        Text(
                            text = stringResource(R.string.search_tasks),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent
                    )
                )
            },
            actions = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchQueryChange("") }) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.clear_search)
                        )
                    }
                }
            }
        )
        return
    }

    var showMenu by remember { mutableStateOf(false) }

    CenterAlignedTopAppBar(
        modifier = modifier,
        navigationIcon = {
            if (canNavigateBack) {
                IconButton(onClick = navigateUp) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.back_button)
                    )
                }
            } else if (showSearchIcon) {
                IconButton(onClick = { onSearchActiveChange(true) }) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = stringResource(R.string.search_tasks)
                    )
                }
            }
        },
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Medium
            )
        },
        actions = {
            if (syncStatus != null) {
                SyncStatusIcon(status = syncStatus, onClick = onSyncClick)
            }
            if (showMenuIcon) {
                Box {
                    IconButton(onClick = { showMenu = true }) {
                        Icon(
                            Icons.Default.MoreVert,
                            contentDescription = stringResource(R.string.menu)
                        )
                    }
                    DropdownMenu(
                        expanded = showMenu,
                        onDismissRequest = { showMenu = false },
                        offset = DpOffset(x = (-8).dp, y = 4.dp),
                        shape = RoundedCornerShape(16.dp),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        tonalElevation = 6.dp,
                        shadowElevation = 8.dp,
                        border = BorderStroke(
                            width = 1.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        ),
                        modifier = Modifier.widthIn(min = 180.dp)
                    ) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = if (isDarkMode) stringResource(R.string.light_mode)
                                    else stringResource(R.string.dark_mode),
                                    style = MaterialTheme.typography.bodyLarge
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    if (isDarkMode) Icons.Default.LightMode else Icons.Default.DarkMode,
                                    contentDescription = null
                                )
                            },
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                            onClick = {
                                onToggleTheme()
                                showMenu = false
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = if (isLoggedIn) stringResource(R.string.log_out)
                                    else stringResource(R.string.log_in),
                                    style = MaterialTheme.typography.bodyLarge
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    if (isLoggedIn) Icons.AutoMirrored.Filled.Logout else Icons.AutoMirrored.Filled.Login,
                                    contentDescription = null
                                )
                            },
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                            onClick = {
                                onAuthClick()
                                showMenu = false
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = stringResource(R.string.about),
                                    style = MaterialTheme.typography.bodyLarge
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    Icons.Default.Info,
                                    contentDescription = null
                                )
                            },
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                            onClick = {
                                onAboutClick()
                                showMenu = false
                            }
                        )
                    }
                }
            }

            if (showDeleteButton) {
                IconButton(onClick = onActionClick) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = stringResource(R.string.delete_task)
                    )
                }
            }
        }
    )
}
