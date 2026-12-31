package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val SolsticeColorScheme = darkColorScheme(
  primary = ChampagneGold,
  onPrimary = ObsidianBase,
  primaryContainer = ChampagneGoldDim,
  onPrimaryContainer = ChampagneGoldBright,
  secondary = PacificTealLight,
  onSecondary = ObsidianBase,
  secondaryContainer = PacificTeal,
  onSecondaryContainer = Limestone,
  tertiary = ProfitEmerald,
  onTertiary = ObsidianBase,
  background = ObsidianBase,
  onBackground = Limestone,
  surface = ObsidianSurface,
  onSurface = Limestone,
  surfaceVariant = ObsidianElevated,
  onSurfaceVariant = LimestoneMuted,
  outline = HairlineBorder,
  error = AlertTerracotta,
  onError = Limestone,
)

private val SolsticeShapes = Shapes(
  small = RoundedCornerShape(10.dp),
  medium = RoundedCornerShape(16.dp),
  large = RoundedCornerShape(22.dp),
  extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun SolsticeMotorsTheme(content: @Composable () -> Unit) {
  MaterialTheme(
    colorScheme = SolsticeColorScheme,
    typography = SolsticeTypography,
    shapes = SolsticeShapes,
    content = content,
  )
}
