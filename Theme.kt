package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val LoopDarkColorScheme = darkColorScheme(
  primary = LoopOrange,
  onPrimary = LoopWhite,
  primaryContainer = LoopOrangeContainer,
  onPrimaryContainer = LoopOrangeBright,
  secondary = LoopGold,
  onSecondary = LoopNavyDeep,
  secondaryContainer = LoopNavyElevated,
  onSecondaryContainer = LoopWhite,
  tertiary = LoopEmerald,
  onTertiary = LoopNavyDeep,
  background = LoopNavy,
  onBackground = LoopWhite,
  surface = LoopNavySurface,
  onSurface = LoopWhite,
  surfaceVariant = LoopNavyElevated,
  onSurfaceVariant = LoopMutedText,
  outline = LoopNavyBorder,
  error = LoopCrimson,
  onError = LoopWhite,
)

private val LoopShapes = Shapes(
  small = RoundedCornerShape(10.dp),
  medium = RoundedCornerShape(16.dp),
  large = RoundedCornerShape(24.dp),
)

@Composable
fun LoopIndiaTheme(
  content: @Composable () -> Unit,
) {
  MaterialTheme(
    colorScheme = LoopDarkColorScheme,
    typography = LoopTypography,
    shapes = LoopShapes,
    content = content,
  )
}
