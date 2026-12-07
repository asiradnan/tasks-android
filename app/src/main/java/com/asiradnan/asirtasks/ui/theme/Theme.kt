package com.asiradnan.asirtasks.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

// Differentiated neutral container steps so dialogs, clock dials, and selected pills stay legible.
private val DarkContainerLow = Color(0xFF141414)
private val DarkContainer = Color(0xFF1A1A1A)
private val DarkContainerHigh = Color(0xFF1E1E1E)
private val DarkContainerHighest = Color(0xFF2E2E2E)
private val DarkSelectedContainer = Color(0xFFEAEAEA)

private val LightContainerLow = Color(0xFFF2F2F2)
private val LightContainer = Color(0xFFE8E8E8)
private val LightContainerHigh = Color(0xFFE4E4E4)
private val LightContainerHighest = Color(0xFFD2D2D2)
private val LightSelectedContainer = Color(0xFF212121)

private val DarkColorScheme = darkColorScheme(
    primary = Color.White,
    onPrimary = Color.Black,
    secondary = Color.White,
    onSecondary = Color.Black,
    tertiary = Color.White,
    onTertiary = Color.Black,
    background = Color.Black,
    onBackground = Color.White,
    surface = Color.Black,
    onSurface = Color.White,
    outline = Color(0xFF666666),
    outlineVariant = Color(0xFF2C2C2C),
    surfaceVariant = Color.Black,
    onSurfaceVariant = Color(0xFFB3B3B3),

    // Distinct container steps for dialogs, TimePicker clock face, and active selector pills
    primaryContainer = DarkSelectedContainer,
    onPrimaryContainer = Color.Black,
    secondaryContainer = DarkContainerHighest,
    onSecondaryContainer = Color.White,
    tertiaryContainer = DarkSelectedContainer,
    onTertiaryContainer = Color.Black,
    surfaceContainer = DarkContainer,
    surfaceContainerLow = DarkContainerLow,
    surfaceContainerHigh = DarkContainerHigh,
    surfaceContainerHighest = DarkContainerHighest,
    surfaceContainerLowest = Color.Black,
)

private val LightColorScheme = lightColorScheme(
    primary = Color.Black,
    onPrimary = Color.White,
    secondary = Color.Black,
    onSecondary = Color.White,
    tertiary = Color.Black,
    onTertiary = Color.White,
    background = Color.White,
    onBackground = Color.Black,
    surface = Color.White,
    onSurface = Color.Black,
    outline = Color(0xFF757575),
    outlineVariant = Color(0xFFD6D6D6),
    surfaceVariant = Color.White,
    onSurfaceVariant = Color(0xFF555555),

    // Distinct container steps for dialogs, TimePicker clock face, and active selector pills
    primaryContainer = LightSelectedContainer,
    onPrimaryContainer = Color.White,
    secondaryContainer = LightContainerHighest,
    onSecondaryContainer = Color.Black,
    tertiaryContainer = LightSelectedContainer,
    onTertiaryContainer = Color.White,
    surfaceContainer = LightContainer,
    surfaceContainerLow = LightContainerLow,
    surfaceContainerHigh = LightContainerHigh,
    surfaceContainerHighest = LightContainerHighest,
    surfaceContainerLowest = Color.White,
)

private val SyncedGreenLight = Color(0xFF2E7D32)
private val ErrorRedLight = Color(0xFFC62828)

private val SyncedGreenDark = Color(0xFF81C784)
private val ErrorRedDark = Color(0xFFE57373)

private val MutedGreyLight = Color(0xFF9E9E9E)  // grey 500
private val MutedGreyDark = Color(0xFF8A8A8A)   // slightly warmer/lighter for dark bg legibility

data class SyncStatusColors(
    val synced: Color,
    val error: Color,
    val muted: Color
)

private val LightSyncColors = SyncStatusColors(
    synced = SyncedGreenLight,
    error = ErrorRedLight,
    muted = MutedGreyLight
)

private val DarkSyncColors = SyncStatusColors(
    synced = SyncedGreenDark,
    error = ErrorRedDark,
    muted = MutedGreyDark
)

val LocalSyncStatusColors = staticCompositionLocalOf { LightSyncColors }

@Composable
fun AsirTasksTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }

        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    val syncColors = if (darkTheme) DarkSyncColors else LightSyncColors

    CompositionLocalProvider(LocalSyncStatusColors provides syncColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}

object AppTheme {
    val syncColors: SyncStatusColors
        @Composable get() = LocalSyncStatusColors.current
}