package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

enum class AppThemeMode {
    SYSTEM, LIGHT, DARK
}

private val LightColorScheme = lightColorScheme(
    primary = RoyalPurple,
    onPrimary = PureWhite,
    primaryContainer = SoftLavender,
    onPrimaryContainer = DeepViolet,
    secondary = ElectricViolet,
    onSecondary = PureWhite,
    secondaryContainer = PaleIris,
    onSecondaryContainer = DeepViolet,
    tertiary = OrchidAccent,
    onTertiary = PureWhite,
    background = MistWhite,
    onBackground = SlateInk,
    surface = PureWhite,
    onSurface = SlateInk,
    surfaceVariant = PaleIris,
    onSurfaceVariant = MutedSlate,
    surfaceContainerLowest = PureWhite,
    surfaceContainerLow = MistWhite,
    surfaceContainer = PaleIris,
    surfaceContainerHigh = SoftLavender,
    outline = SoftOutlineLight,
    outlineVariant = SoftOutlineLight,
    error = DangerRose,
    onError = PureWhite
)

private val ColorPaletteElevatedDark = androidx.compose.ui.graphics.Color(0xFF2B2242)

private val DarkColorScheme = darkColorScheme(
    primary = LavenderGlow,
    onPrimary = DeepViolet,
    primaryContainer = DeepViolet,
    onPrimaryContainer = LavenderTint,
    secondary = ElectricViolet,
    onSecondary = PureWhite,
    secondaryContainer = TwilightElevated,
    onSecondaryContainer = LavenderTint,
    tertiary = OrchidAccent,
    onTertiary = PureWhite,
    background = ObsidianSurface,
    onBackground = LightInkDark,
    surface = MidnightCard,
    onSurface = LightInkDark,
    surfaceVariant = TwilightElevated,
    onSurfaceVariant = MutedInkDark,
    surfaceContainerLowest = ObsidianSurface,
    surfaceContainerLow = MidnightCard,
    surfaceContainer = TwilightElevated,
    surfaceContainerHigh = ColorPaletteElevatedDark,
    outline = PlumBorder,
    outlineVariant = PlumBorder,
    error = DangerRoseDark,
    onError = DeepViolet
)

val SatyamShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun SatyamChatingTheme(
    themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
    }

    MaterialTheme(
        colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
        typography = SatyamTypography,
        shapes = SatyamShapes,
        content = content
    )
}
