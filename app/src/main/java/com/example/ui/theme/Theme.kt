package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val FunnyVibeLightColorScheme = lightColorScheme(
    primary = VibePurple,
    onPrimary = Color.White,
    primaryContainer = VibeLavender,
    onPrimaryContainer = VibePurpleDark,
    secondary = VibeOrchid,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFAE8FF),
    onSecondaryContainer = Color(0xFF701A75),
    tertiary = VibeEmerald,
    onTertiary = Color.White,
    background = LightBackground,
    onBackground = LightOnBackground,
    surface = LightSurface,
    onSurface = LightOnBackground,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    surfaceContainerLowest = LightBackground,
    surfaceContainerLow = LightSurfaceElevated,
    surfaceContainer = LightSurfaceVariant,
    surfaceContainerHigh = Color(0xFFEEEAF7),
    surfaceContainerHighest = Color(0xFFE6E1F0),
    outline = LightOutline,
    outlineVariant = LightOutlineSubtle,
    error = VibeErrorLight,
    onError = Color.White,
    errorContainer = VibeErrorContainerLight,
    onErrorContainer = Color(0xFF7F1D1D)
)

private val FunnyVibeDarkColorScheme = darkColorScheme(
    primary = VibeIris,
    onPrimary = Color(0xFF1F0A42),
    primaryContainer = Color(0xFF3A1B75),
    onPrimaryContainer = VibeLavender,
    secondary = Color(0xFFF0ABFC),
    onSecondary = Color(0xFF4A044E),
    secondaryContainer = Color(0xFF581C5D),
    onSecondaryContainer = Color(0xFFFAE8FF),
    tertiary = Color(0xFF34D399),
    onTertiary = Color(0xFF064E3B),
    background = DarkBackground,
    onBackground = DarkOnBackground,
    surface = DarkSurface,
    onSurface = DarkOnBackground,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    surfaceContainerLowest = Color(0xFF09070F),
    surfaceContainerLow = DarkSurface,
    surfaceContainer = DarkSurfaceVariant,
    surfaceContainerHigh = DarkSurfaceElevated,
    surfaceContainerHighest = Color(0xFF302A47),
    outline = DarkOutline,
    outlineVariant = DarkOutlineSubtle,
    error = VibeErrorDark,
    onError = Color(0xFF450A0A),
    errorContainer = VibeErrorContainerDark,
    onErrorContainer = Color(0xFFFECACA)
)

val FunnyVibeShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

enum class ThemeMode {
    SYSTEM, LIGHT, DARK
}

@Composable
fun FunnyVibeTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val colorScheme = if (darkTheme) FunnyVibeDarkColorScheme else FunnyVibeLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = FunnyVibeTypography,
        shapes = FunnyVibeShapes,
        content = content
    )
}
