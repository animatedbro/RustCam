package com.example.rustcam.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val CameraDarkColors = darkColorScheme(
    primary = Color(0xFFFFC107),
    onPrimary = Color(0xFF141414),
    secondary = Color(0xFF00E5FF),
    onSecondary = Color(0xFF002026),
    background = Color(0xFF000000),
    onBackground = Color(0xFFF5F5F5),
    surface = Color(0xFF121214),
    onSurface = Color(0xFFF5F5F5),
    surfaceVariant = Color(0xFF1E1E22),
    onSurfaceVariant = Color(0xFFB8B8C0),
    error = Color(0xFFFF453A)
)

@Composable
fun RustCamTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = CameraDarkColors,
        content = content
    )
}
