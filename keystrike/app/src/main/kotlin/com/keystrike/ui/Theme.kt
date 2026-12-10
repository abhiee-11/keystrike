package com.keystrike.ui

import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily

val KsBg = Color(0xFF0A0A0C)
val KsSurface = Color(0xFF141418)
val KsSurface2 = Color(0xFF1C1C22)
val KsBorder = Color(0xFF2A2A32)
val KsAccent = Color(0xFFC1121F)
val KsAccentDim = Color(0xFF7A0B13)
val KsText = Color(0xFFE6E6E6)
val KsTextDim = Color(0xFF9A9AA3)
val KsGreen = Color(0xFF4CAF7D)
val KsYellow = Color(0xFFD4A24C)
val KsError = Color(0xFFE05A5A)

private val scheme = darkColorScheme(
    primary = KsAccent,
    onPrimary = Color.White,
    secondary = KsAccentDim,
    background = KsBg,
    onBackground = KsText,
    surface = KsSurface,
    onSurface = KsText,
    surfaceVariant = KsSurface2,
    onSurfaceVariant = KsTextDim,
    outline = KsBorder,
    error = KsError,
)

@Composable
fun KeystrikeTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = scheme,
        typography = Typography(),
        content = content,
    )
}

val Mono = FontFamily.Monospace
