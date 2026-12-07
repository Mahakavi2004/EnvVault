package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val EnvVaultLightScheme = lightColorScheme(
  primary = EmeraldPrimaryLight,
  onPrimary = OnEmeraldPrimaryLight,
  primaryContainer = EmeraldContainerLight,
  onPrimaryContainer = OnEmeraldContainerLight,
  secondary = CobaltSecondaryLight,
  onSecondary = OnCobaltSecondaryLight,
  secondaryContainer = CobaltContainerLight,
  onSecondaryContainer = OnCobaltContainerLight,
  tertiary = TealTertiaryLight,
  onTertiary = OnTealTertiaryLight,
  tertiaryContainer = TealContainerLight,
  onTertiaryContainer = OnTealContainerLight,
  background = BackgroundLight,
  onBackground = OnBackgroundLight,
  surface = SurfaceLight,
  onSurface = OnSurfaceLight,
  surfaceVariant = SurfaceVariantLight,
  onSurfaceVariant = OnSurfaceVariantLight,
  outline = OutlineLight,
  outlineVariant = OutlineVariantLight,
  error = ErrorLight,
  onError = OnErrorLight,
  errorContainer = ErrorContainerLight,
  onErrorContainer = OnErrorContainerLight,
)

private val EnvVaultDarkScheme = darkColorScheme(
  primary = EmeraldPrimaryDark,
  onPrimary = OnEmeraldPrimaryDark,
  primaryContainer = EmeraldContainerDark,
  onPrimaryContainer = OnEmeraldContainerDark,
  secondary = CobaltSecondaryDark,
  onSecondary = OnCobaltSecondaryDark,
  secondaryContainer = CobaltContainerDark,
  onSecondaryContainer = OnCobaltContainerDark,
  tertiary = TealTertiaryDark,
  onTertiary = OnTealTertiaryDark,
  tertiaryContainer = TealContainerDark,
  onTertiaryContainer = OnTealContainerDark,
  background = BackgroundDark,
  onBackground = OnBackgroundDark,
  surface = SurfaceDark,
  onSurface = OnSurfaceDark,
  surfaceVariant = SurfaceVariantDark,
  onSurfaceVariant = OnSurfaceVariantDark,
  outline = OutlineDark,
  outlineVariant = OutlineVariantDark,
  error = ErrorDark,
  onError = OnErrorDark,
  errorContainer = ErrorContainerDark,
  onErrorContainer = OnErrorContainerDark,
)

val EnvVaultShapes = Shapes(
  small = RoundedCornerShape(10.dp),
  medium = RoundedCornerShape(14.dp),
  large = RoundedCornerShape(20.dp),
  extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun EnvVaultTheme(
  darkTheme: Boolean = isSystemInDarkTheme(),
  content: @Composable () -> Unit,
) {
  val colorScheme = if (darkTheme) EnvVaultDarkScheme else EnvVaultLightScheme

  MaterialTheme(
    colorScheme = colorScheme,
    typography = EnvVaultTypography,
    shapes = EnvVaultShapes,
    content = content,
  )
}
