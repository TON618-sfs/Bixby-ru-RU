package com.bixbyruru.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.material3.Surface
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier

private val BixbyDarkColors = darkColorScheme(
    primary = BixbyBlue,
    onPrimary = TextPrimary,
    primaryContainer = BixbyBlueDark,
    onPrimaryContainer = TextPrimary,
    secondary = BixbyBluePressed,
    onSecondary = TextPrimary,
    background = SurfaceBase,
    onBackground = TextPrimary,
    surface = SurfaceCard,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceVariant,
    onSurfaceVariant = TextSecondary,
    outline = OutlineSubtle,
    error = ErrorRed,
    onError = TextPrimary
)

private val BixbyShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp)
)

/**
 * Forced dark theme in the spirit of Samsung One UI Dark.
 */
@Composable
fun BixbyRuRuTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = BixbyDarkColors,
        typography = Typography(),
        shapes = BixbyShapes
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                content()
            }
        }
    }
}
