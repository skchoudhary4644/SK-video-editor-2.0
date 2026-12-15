package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val SkDarkColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = StudioBgDeep,
    primaryContainer = ElectricCyanContainer,
    onPrimaryContainer = ElectricCyan,
    secondary = CoralRecord,
    onSecondary = TextPrimary,
    secondaryContainer = CoralRecordContainer,
    onSecondaryContainer = CoralRecord,
    tertiary = AmberTextTrack,
    onTertiary = StudioBgDeep,
    tertiaryContainer = AmberContainer,
    onTertiaryContainer = AmberTextTrack,
    background = StudioBgDeep,
    onBackground = TextPrimary,
    surface = StudioSurface,
    onSurface = TextPrimary,
    surfaceVariant = StudioSurfaceElevated,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = StudioBgDeep,
    surfaceContainerLow = StudioSurface,
    surfaceContainer = StudioSurfaceElevated,
    surfaceContainerHigh = StudioSurfaceHigh,
    surfaceContainerHighest = StudioBorder,
    outline = StudioBorder,
    outlineVariant = Color(0xFF1F2738),
    error = ErrorCrimson,
    onError = StudioBgDeep
)

private val SkShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun SkVideoEditorTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = SkDarkColorScheme,
        typography = AppTypography,
        shapes = SkShapes,
        content = content
    )
}
