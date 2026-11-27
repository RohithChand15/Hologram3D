package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

private val HoloDarkColorScheme = darkColorScheme(
    primary = HoloCyan,
    onPrimary = HoloVoid,
    primaryContainer = HoloSurfaceElevated,
    onPrimaryContainer = HoloCyan,
    secondary = HoloTeal,
    onSecondary = HoloVoid,
    secondaryContainer = HoloSurfaceElevated,
    onSecondaryContainer = HoloTeal,
    tertiary = HoloViolet,
    onTertiary = HoloVoid,
    background = HoloVoid,
    onBackground = HoloTextPrimary,
    surface = HoloSurface,
    onSurface = HoloTextPrimary,
    surfaceVariant = HoloSurfaceElevated,
    onSurfaceVariant = HoloTextSecondary,
    outline = HoloBorderGlow,
    error = HoloDanger,
    onError = HoloVoid
)

private val HoloShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp)
)

@Composable
fun HoloDrawTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = HoloDarkColorScheme,
        typography = HoloTypography,
        shapes = HoloShapes,
        content = content
    )
}
