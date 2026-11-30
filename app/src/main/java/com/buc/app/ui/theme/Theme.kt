package com.buc.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val BucColorScheme = darkColorScheme(
    primary = BucCyan,
    onPrimary = Color(0xFF00131A),
    primaryContainer = Color(0xFF0B3A47),
    onPrimaryContainer = Color(0xFFB8F1FF),
    secondary = BucBlue,
    onSecondary = Color(0xFF001A26),
    secondaryContainer = Color(0xFF0A3143),
    onSecondaryContainer = Color(0xFFBDE8FF),
    tertiary = BucOrange,
    onTertiary = Color(0xFF1F1300),
    tertiaryContainer = Color(0xFF3D2A05),
    onTertiaryContainer = Color(0xFFFFE0A3),
    error = BucRed,
    onError = Color.White,
    errorContainer = Color(0xFF4A1111),
    onErrorContainer = Color(0xFFFFD6D6),
    background = BucBackground,
    onBackground = BucText,
    surface = BucSurface,
    onSurface = BucText,
    surfaceVariant = BucSurfaceVariant,
    onSurfaceVariant = BucTextMuted,
    outline = BucOutline,
    outlineVariant = Color(0xFF1F2A36),
)

/**
 * The controller is a dark, industrial "instrument panel". A light scheme is not
 * offered in M1 (spec §18 asks for a dark industrial look); M2 can add a light theme.
 */
@Composable
fun BucTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = BucColorScheme,
        typography = BucTypography,
        content = content,
    )
}
