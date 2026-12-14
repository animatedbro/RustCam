package com.example.rustcam.ui.theme

import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.example.rustcam.R

val WildLoveFontFamily = FontFamily(
    Font(R.font.wild_love, FontWeight.Normal),
    Font(R.font.wild_love, FontWeight.Medium),
    Font(R.font.wild_love, FontWeight.SemiBold),
    Font(R.font.wild_love, FontWeight.Bold)
)

private val BaseTypography = Typography()
private val WildLoveTypography = Typography(
    displayLarge = BaseTypography.displayLarge.copy(fontFamily = WildLoveFontFamily),
    displayMedium = BaseTypography.displayMedium.copy(fontFamily = WildLoveFontFamily),
    displaySmall = BaseTypography.displaySmall.copy(fontFamily = WildLoveFontFamily),
    headlineLarge = BaseTypography.headlineLarge.copy(fontFamily = WildLoveFontFamily),
    headlineMedium = BaseTypography.headlineMedium.copy(fontFamily = WildLoveFontFamily),
    headlineSmall = BaseTypography.headlineSmall.copy(fontFamily = WildLoveFontFamily),
    titleLarge = BaseTypography.titleLarge.copy(fontFamily = WildLoveFontFamily),
    titleMedium = BaseTypography.titleMedium.copy(fontFamily = WildLoveFontFamily),
    titleSmall = BaseTypography.titleSmall.copy(fontFamily = WildLoveFontFamily),
    bodyLarge = BaseTypography.bodyLarge.copy(fontFamily = WildLoveFontFamily),
    bodyMedium = BaseTypography.bodyMedium.copy(fontFamily = WildLoveFontFamily),
    bodySmall = BaseTypography.bodySmall.copy(fontFamily = WildLoveFontFamily),
    labelLarge = BaseTypography.labelLarge.copy(fontFamily = WildLoveFontFamily),
    labelMedium = BaseTypography.labelMedium.copy(fontFamily = WildLoveFontFamily),
    labelSmall = BaseTypography.labelSmall.copy(fontFamily = WildLoveFontFamily)
)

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
        typography = WildLoveTypography
    ) {
        CompositionLocalProvider(
            LocalTextStyle provides LocalTextStyle.current.copy(fontFamily = WildLoveFontFamily),
            content = content
        )
    }
}
