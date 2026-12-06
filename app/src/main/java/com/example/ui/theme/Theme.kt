package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

private val KadixDarkColorScheme = darkColorScheme(
    primary = ElectricBlue,
    onPrimary = SoftWhite,
    primaryContainer = ElectricBlueContainerDark,
    onPrimaryContainer = ElectricBlueBright,
    secondary = ElectricBlueBright,
    onSecondary = MidnightNavy,
    secondaryContainer = MidnightSurfaceHigh,
    onSecondaryContainer = SoftWhite,
    tertiary = EmeraldSuccess,
    onTertiary = MidnightNavy,
    tertiaryContainer = EmeraldSuccessContainerDark,
    onTertiaryContainer = SoftWhite,
    background = MidnightNavy,
    onBackground = SoftWhite,
    surface = MidnightSurface,
    onSurface = SoftWhite,
    surfaceVariant = MidnightSurfaceElevated,
    onSurfaceVariant = SilverGray,
    surfaceContainerLowest = MidnightNavy,
    surfaceContainerLow = MidnightSurface,
    surfaceContainer = MidnightSurfaceElevated,
    surfaceContainerHigh = MidnightSurfaceHigh,
    surfaceContainerHighest = MidnightOutlineSubtle,
    outline = MidnightOutline,
    outlineVariant = MidnightOutlineSubtle,
    error = CrimsonError,
    onError = SoftWhite,
    errorContainer = CrimsonErrorContainerDark,
    onErrorContainer = SoftWhite
)

private val KadixLightColorScheme = lightColorScheme(
    primary = ElectricBlue,
    onPrimary = SoftWhite,
    primaryContainer = ElectricBlueContainerLight,
    onPrimaryContainer = ElectricBlueDeep,
    secondary = ElectricBlueDeep,
    onSecondary = SoftWhite,
    secondaryContainer = LightSurfaceHigh,
    onSecondaryContainer = DeepNavyInk,
    tertiary = EmeraldSuccess,
    onTertiary = SoftWhite,
    tertiaryContainer = EmeraldSuccessContainerLight,
    onTertiaryContainer = DeepNavyInk,
    background = LightBackground,
    onBackground = DeepNavyInk,
    surface = LightSurface,
    onSurface = DeepNavyInk,
    surfaceVariant = LightSurfaceElevated,
    onSurfaceVariant = SlateInk,
    surfaceContainerLowest = SoftWhite,
    surfaceContainerLow = LightBackground,
    surfaceContainer = LightSurfaceElevated,
    surfaceContainerHigh = LightSurfaceHigh,
    surfaceContainerHighest = LightOutlineSubtle,
    outline = LightOutline,
    outlineVariant = LightOutlineSubtle,
    error = CrimsonError,
    onError = SoftWhite,
    errorContainer = CrimsonErrorContainerLight,
    onErrorContainer = DeepNavyInk
)

val KadixShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun KadixAiTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) KadixDarkColorScheme else KadixLightColorScheme
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val insetsController = WindowCompat.getInsetsController(window, view)
                insetsController.isAppearanceLightStatusBars = !darkTheme
                insetsController.isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = KadixTypography,
        shapes = KadixShapes,
        content = content
    )
}
