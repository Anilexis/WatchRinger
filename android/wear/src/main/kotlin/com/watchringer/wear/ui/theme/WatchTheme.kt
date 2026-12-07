package com.watchringer.wear.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.wear.compose.material3.ColorScheme
import androidx.wear.compose.material3.MaterialTheme

val WatchPrimary = Color(0xFF7BD0FF)
val WatchOnPrimary = Color(0xFF003549)
val WatchPrimaryContainer = Color(0xFF004C6A)
val WatchOnPrimaryContainer = Color(0xFFC3E8FF)
val WatchSecondary = Color(0xFFB4C9D6)
val WatchSurface = Color(0xFF151821)
val WatchSurfaceHigh = Color(0xFF1C2029)
val WatchStatusSuccess = Color(0xFF81C784)
val WatchStatusWarning = Color(0xFFFFB74D)
val WatchStatusError = Color(0xFFE57373)
val WatchStatusNeutral = Color(0xFF8E9099)

private val WatchColorScheme = ColorScheme(
    primary = WatchPrimary,
    onPrimary = WatchOnPrimary,
    primaryContainer = WatchPrimaryContainer,
    onPrimaryContainer = WatchOnPrimaryContainer,
    secondary = WatchSecondary,
    onSecondary = Color(0xFF1F333D),
    secondaryContainer = Color(0xFF364954),
    onSecondaryContainer = Color(0xFFD0E6F3),
    background = Color.Black,
    onBackground = Color(0xFFE2E2E6),
    surfaceContainerLow = WatchSurface,
    surfaceContainer = WatchSurfaceHigh,
    surfaceContainerHigh = Color(0xFF272B35),
    onSurface = Color(0xFFE2E2E6),
    onSurfaceVariant = Color(0xFFC2C7CF),
    error = WatchStatusError,
    onError = Color(0xFF680005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6)
)

@Composable
fun WatchRingerWearTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = WatchColorScheme,
        content = content
    )
}
