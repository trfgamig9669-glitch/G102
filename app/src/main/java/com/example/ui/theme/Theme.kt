package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

enum class AppThemeMode(val label: String) {
    CYBER_NAVY("Cyber Navy"),
    AMOLED_OBSIDIAN("AMOLED Obsidian")
}

private val CyberNavyColorScheme = darkColorScheme(
    primary = NeonCyan,
    onPrimary = VoidBlack,
    primaryContainer = ColorTokens.CyanContainer,
    onPrimaryContainer = NeonCyan,
    secondary = ElectricPurple,
    onSecondary = TextPrimary,
    secondaryContainer = ColorTokens.PurpleContainer,
    onSecondaryContainer = ElectricPurpleBright,
    tertiary = CyberMagenta,
    onTertiary = VoidBlack,
    background = VoidBlack,
    onBackground = TextPrimary,
    surface = DeepNavy,
    onSurface = TextPrimary,
    surfaceVariant = NavySurface,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLow = DeepNavy,
    surfaceContainer = NavySurface,
    surfaceContainerHigh = NavySurfaceElevated,
    outline = NavyCardBorder,
    outlineVariant = ColorTokens.SubtleBorder,
    error = AlertCrimson,
    onError = TextPrimary
)

private val AmoledObsidianColorScheme = darkColorScheme(
    primary = NeonCyan,
    onPrimary = AmoledBlack,
    primaryContainer = ColorTokens.CyanContainer,
    onPrimaryContainer = NeonCyan,
    secondary = ElectricPurple,
    onSecondary = TextPrimary,
    secondaryContainer = ColorTokens.PurpleContainer,
    onSecondaryContainer = ElectricPurpleBright,
    tertiary = CyberMagenta,
    onTertiary = AmoledBlack,
    background = AmoledBlack,
    onBackground = TextPrimary,
    surface = AmoledBlack,
    onSurface = TextPrimary,
    surfaceVariant = AmoledSurface,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLow = AmoledBlack,
    surfaceContainer = AmoledSurface,
    surfaceContainerHigh = AmoledElevated,
    outline = NavyCardBorder,
    outlineVariant = ColorTokens.SubtleBorder,
    error = AlertCrimson,
    onError = TextPrimary
)

private object ColorTokens {
    val CyanContainer = androidx.compose.ui.graphics.Color(0xFF0A2E3D)
    val PurpleContainer = androidx.compose.ui.graphics.Color(0xFF281A4A)
    val SubtleBorder = androidx.compose.ui.graphics.Color(0xFF1C2742)
}

val G102Shapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun G102ControlTheme(
    themeMode: AppThemeMode = AppThemeMode.CYBER_NAVY,
    content: @Composable () -> Unit
) {
    val colorScheme = when (themeMode) {
        AppThemeMode.CYBER_NAVY -> CyberNavyColorScheme
        AppThemeMode.AMOLED_OBSIDIAN -> AmoledObsidianColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = G102Typography,
        shapes = G102Shapes,
        content = content
    )
}
