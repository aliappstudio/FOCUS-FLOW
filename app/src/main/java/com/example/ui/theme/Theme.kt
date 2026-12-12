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
import com.example.data.model.ThemeMode

private val LightColors = lightColorScheme(
    primary = FocusPurple,
    onPrimary = Color.White,
    primaryContainer = FocusPurpleSoft,
    onPrimaryContainer = FocusPurpleDark,
    secondary = FocusBlue,
    onSecondary = Color.White,
    secondaryContainer = FocusBlueSoft,
    onSecondaryContainer = Color(0xFF1E40AF),
    tertiary = FocusCoral,
    onTertiary = Color.White,
    tertiaryContainer = FocusCoralSoft,
    onTertiaryContainer = Color(0xFF991B1B),
    background = LightBackground,
    onBackground = LightOnBackground,
    surface = LightSurface,
    onSurface = LightOnBackground,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    surfaceContainerLow = LightSurface,
    surfaceContainer = LightSurfaceVariant,
    surfaceContainerHigh = Color(0xFFEBE7F6),
    outline = LightOutline,
    outlineVariant = Color(0xFFEDEAF7),
    error = Color(0xFFDC2626),
    onError = Color.White
)

private val DarkColors = darkColorScheme(
    primary = FocusPurple,
    onPrimary = Color.White,
    primaryContainer = FocusPurpleContainerDark,
    onPrimaryContainer = Color(0xFFE9D5FF),
    secondary = FocusBlue,
    onSecondary = Color.White,
    secondaryContainer = FocusBlueContainerDark,
    onSecondaryContainer = Color(0xFFDBEAFE),
    tertiary = FocusCoral,
    onTertiary = Color(0xFF1F1010),
    tertiaryContainer = FocusCoralContainerDark,
    onTertiaryContainer = Color(0xFFFECACA),
    background = DarkBackground,
    onBackground = DarkOnBackground,
    surface = DarkSurface,
    onSurface = DarkOnBackground,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    surfaceContainerLow = DarkSurface,
    surfaceContainer = DarkSurfaceVariant,
    surfaceContainerHigh = Color(0xFF332E4D),
    outline = DarkOutline,
    outlineVariant = Color(0xFF2D2846),
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A)
)

val FocusFlowShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun FocusFlowTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val colorScheme = if (darkTheme) DarkColors else LightColors

    MaterialTheme(
        colorScheme = colorScheme,
        typography = FocusFlowTypography,
        shapes = FocusFlowShapes,
        content = content
    )
}
