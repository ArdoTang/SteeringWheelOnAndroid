package com.example.steeringwheelonandroid.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val CockpitColorScheme = darkColorScheme(
    primary = AccentAmber,
    onPrimary = CockpitBg,
    secondary = StatusReady,
    onSecondary = CockpitBg,
    tertiary = ThrottleGreen,
    onTertiary = CockpitBg,
    background = CockpitBg,
    onBackground = TextPrimary,
    surface = CockpitPanel,
    onSurface = TextPrimary,
    surfaceVariant = CockpitSurface,
    onSurfaceVariant = TextSecondary,
    outline = CockpitBorder,
    error = BrakeRed,
    onError = TextPrimary,
)

@Composable
fun SteeringWheelOnAndroidTheme(
    @Suppress("UNUSED_PARAMETER") darkTheme: Boolean = true,
    @Suppress("UNUSED_PARAMETER") dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = CockpitColorScheme,
        typography = Typography,
        content = content,
    )
}
