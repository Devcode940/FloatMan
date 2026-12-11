package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val SophisticatedColorScheme = darkColorScheme(
    primary = SophisticatedPrimary,
    onPrimary = SophisticatedTextPrimary,
    primaryContainer = SophisticatedToolbarBg,
    onPrimaryContainer = SophisticatedTextPrimary,
    secondary = SophisticatedPrimaryDark,
    onSecondary = SophisticatedTextPrimary,
    background = SophisticatedBg,
    onBackground = SophisticatedTextPrimary,
    surface = SophisticatedFloatingBg,
    onSurface = SophisticatedTextPrimary,
    surfaceVariant = SophisticatedToolbarBg,
    onSurfaceVariant = SophisticatedTextSecondary,
    outline = SophisticatedBorder,
    error = SophisticatedAccent,
    onError = SophisticatedTextPrimary
)

@Composable
fun MyApplicationTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = SophisticatedColorScheme,
        typography = Typography,
        content = content
    )
}
