package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val GravZeroColorScheme = darkColorScheme(
    primary = OrbitalCyan,
    onPrimary = DeepSpace,
    primaryContainer = OrbitalCyanDim,
    onPrimaryContainer = StarWhite,
    secondary = SolarAmber,
    onSecondary = DeepSpace,
    secondaryContainer = SpaceSurfaceHighlight,
    onSecondaryContainer = SolarAmberBright,
    tertiary = TargetEmerald,
    onTertiary = DeepSpace,
    background = DeepSpace,
    onBackground = StarWhite,
    surface = SpaceSurface,
    onSurface = StarWhite,
    surfaceVariant = SpaceSurfaceElevated,
    onSurfaceVariant = TelemetryMuted,
    outline = SpaceBorder,
    outlineVariant = SpaceSurfaceHighlight,
    error = SingularityCoral,
    onError = DeepSpace
)

private val GravZeroShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun GravZeroTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = GravZeroColorScheme,
        typography = GravZeroTypography,
        shapes = GravZeroShapes,
        content = content
    )
}
