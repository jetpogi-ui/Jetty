package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val WinBoxColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = ObsidianBg,
    primaryContainer = DeepCyanContainer,
    onPrimaryContainer = ElectricCyan,
    secondary = LiveEmerald,
    onSecondary = ObsidianBg,
    secondaryContainer = DeepEmeraldContainer,
    onSecondaryContainer = LiveEmerald,
    tertiary = WineAmber,
    onTertiary = ObsidianBg,
    tertiaryContainer = DeepAmberContainer,
    onTertiaryContainer = WineAmber,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = ObsidianSurface,
    onSurface = TextPrimary,
    surfaceVariant = ObsidianCard,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianCard,
    surfaceContainerHigh = ObsidianElevated,
    surfaceContainerHighest = Color(0xFF23344D),
    outline = ObsidianBorder,
    outlineVariant = ObsidianBorderSubtle,
    error = ErrorCoral,
    onError = ObsidianBg,
    errorContainer = DeepErrorContainer,
    onErrorContainer = ErrorCoral,
)

private val WinBoxShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun WinBoxTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = WinBoxColorScheme,
        typography = AppTypography,
        shapes = WinBoxShapes,
        content = content
    )
}
