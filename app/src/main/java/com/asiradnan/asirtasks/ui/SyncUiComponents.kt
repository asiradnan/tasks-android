package com.asiradnan.asirtasks.ui

import android.text.format.DateFormat
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.PersonOff
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.SyncProblem
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import com.asiradnan.asirtasks.R
import com.asiradnan.asirtasks.ui.theme.AppTheme
import com.asiradnan.asirtasks.util.toFormattedDate
import com.asiradnan.asirtasks.util.toTimeStr


@Composable
fun SyncStatusIcon(status: SyncStatus, onClick: () -> Unit) {
    val (painter, tint, description) = when (status) {
        is SyncStatus.NotLoggedIn -> Triple(
            rememberVectorPainter(Icons.Default.PersonOff),
            AppTheme.syncColors.muted,
            "Not logged in"
        )
        is SyncStatus.SessionExpired -> Triple(
            rememberVectorPainter(Icons.Default.SyncProblem),
            AppTheme.syncColors.error,
            "Session expired"
        )
        is SyncStatus.Syncing -> Triple(
            rememberVectorPainter(Icons.Default.Sync),
            MaterialTheme.colorScheme.onSurfaceVariant,
            "Syncing tasks"
        )
        is SyncStatus.Offline -> Triple(
            painterResource(R.drawable.sync_saved_locally_off_24px),
            AppTheme.syncColors.muted,
            "Offline"
        )
        is SyncStatus.Unsynced -> Triple(
            rememberVectorPainter(Icons.Default.CloudUpload),
            MaterialTheme.colorScheme.primary,
            "${status.count} unsynced changes"
        )
        is SyncStatus.Synced -> Triple(
            painterResource(R.drawable.sync_saved_locally_24px),
            MaterialTheme.colorScheme.onSurfaceVariant,
            "Tasks synced"
        )
    }

    IconButton(onClick = onClick) {
        if (status is SyncStatus.Syncing) {
            val infiniteTransition = rememberInfiniteTransition(label = "sync")
            val rotation by infiniteTransition.animateFloat(
                initialValue = 0f,
                targetValue = -360f,
                animationSpec = infiniteRepeatable(
                    animation = tween(1200, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart
                ),
                label = "rotation"
            )
            Icon(
                painter = painter,
                contentDescription = description,
                tint = tint,
                modifier = Modifier.graphicsLayer { rotationZ = rotation }
            )
        } else {
            Icon(
                painter = painter,
                contentDescription = description,
                tint = tint
            )
        }
    }
}

@Composable
fun SyncStatusDialog(
    status: SyncStatus,
    onDismiss: () -> Unit,
    onLoginClick: () -> Unit = {},
    onCancelSync: () -> Unit = {},
    onSyncNow: () -> Unit = {}
) {
    val context = LocalContext.current
    val is24Hour = remember(context) { DateFormat.is24HourFormat(context) }

    val title = when (status) {
        is SyncStatus.Synced -> "Sync Status"
        is SyncStatus.Unsynced -> "Unsynced Changes"
        is SyncStatus.Syncing -> "Syncing..."
        is SyncStatus.NotLoggedIn -> "Not Logged In"
        is SyncStatus.SessionExpired -> "Session Expired"
        is SyncStatus.Offline -> "Connection"
    }

    val message = when (status) {
        is SyncStatus.Synced -> {
            if (status.lastSyncTime == 0L) {
                "Signed in, but nothing synced yet."
            } else {
                "Up to date.\nLast synced: ${status.lastSyncTime.toFormattedDate()} at ${
                    status.lastSyncTime.toTimeStr(
                        is24Hour = is24Hour
                    )
                }"
            }
        }

        is SyncStatus.Unsynced -> "You have ${status.count} unsynced change(s). They will sync automatically, or tap Sync now."
        is SyncStatus.Syncing -> "Syncing…"
        is SyncStatus.NotLoggedIn -> "Tasks are saved on this device only.\nLog in to back them up and sync across devices."
        is SyncStatus.SessionExpired -> "Your session has expired. Your local tasks are safely preserved on this device.\nLog in again to resume syncing."
        is SyncStatus.Offline -> "You are offline. Your changes will sync automatically when you're back online."
    }

    val needsLogin = status is SyncStatus.NotLoggedIn || status is SyncStatus.SessionExpired
    val canSyncNow = status is SyncStatus.Unsynced || status is SyncStatus.Synced

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = title, style = MaterialTheme.typography.titleMedium) },
        text = { Text(text = message, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            when {
                needsLogin -> {
                    TextButton(
                        onClick = {
                            onDismiss()
                            onLoginClick()
                        }
                    ) { Text("Log in") }
                }

                canSyncNow -> {
                    TextButton(
                        onClick = {
                            onDismiss()
                            onSyncNow()
                        }
                    ) { Text("Sync now") }
                }

                else -> {
                    TextButton(onClick = onDismiss) { Text("Close") }
                }
            }
        },
        dismissButton = {
            when {
                status is SyncStatus.Syncing -> {
                    TextButton(
                        onClick = {
                            onCancelSync()
                            onDismiss()
                        }
                    ) { Text("Cancel Sync") }
                }

                needsLogin || canSyncNow -> {
                    TextButton(onClick = onDismiss) { Text("Close") }
                }
            }
        }
    )
}
