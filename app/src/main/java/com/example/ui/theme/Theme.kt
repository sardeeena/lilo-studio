package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.Composable
import com.example.data.preferences.ThemeMode

private val LiloDarkColorScheme =
  darkColorScheme(
    primary = StudioMagenta,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF3A1538),
    onPrimaryContainer = Color(0xFFFFB8F1),
    secondary = StudioMagenta,
    onSecondary = Color.White,
    secondaryContainer = CharcoalElevated,
    onSecondaryContainer = TextPrimaryDark,
    tertiary = StudioTeal,
    onTertiary = ObsidianBackground,
    background = ObsidianBackground,
    onBackground = TextPrimaryDark,
    surface = ObsidianSecondary,
    onSurface = TextPrimaryDark,
    surfaceVariant = CharcoalSurface,
    onSurfaceVariant = TextSecondaryDark,
    surfaceContainerLowest = ObsidianBackground,
    surfaceContainerLow = ObsidianSecondary,
    surfaceContainer = CharcoalSurface,
    surfaceContainerHigh = CharcoalElevated,
    surfaceContainerHighest = CharcoalHigh,
    outline = OutlineDark,
    outlineVariant = OutlineVariantDark,
    error = StudioCoralError,
    onError = ObsidianBackground,
    errorContainer = StudioErrorContainerDark,
    onErrorContainer = TextPrimaryDark,
  )

private val LiloLightColorScheme =
  lightColorScheme(
    primary = Color(0xFF9C168B),
    onPrimary = PureCardLight,
    primaryContainer = Color(0xFFF8D7F2),
    onPrimaryContainer = Color(0xFF3B0834),
    secondary = Color(0xFF9C168B),
    onSecondary = PureCardLight,
    secondaryContainer = SoftCardElevatedLight,
    onSecondaryContainer = TextPrimaryLight,
    tertiary = StudioTeal,
    onTertiary = PureCardLight,
    background = IvoryBackground,
    onBackground = TextPrimaryLight,
    surface = IvoryBackground,
    onSurface = TextPrimaryLight,
    surfaceVariant = StoneSecondary,
    onSurfaceVariant = TextSecondaryLight,
    surfaceContainerLowest = PureCardLight,
    surfaceContainerLow = StoneSecondary,
    surfaceContainer = PureCardLight,
    surfaceContainerHigh = SoftCardElevatedLight,
    surfaceContainerHighest = SoftCardHighLight,
    outline = OutlineLight,
    outlineVariant = OutlineVariantLight,
    error = StudioCoralError,
    onError = PureCardLight,
    errorContainer = StudioErrorContainerLight,
    onErrorContainer = TextPrimaryLight,
  )

@Composable
fun LiloStudioTheme(
  themeMode: ThemeMode = ThemeMode.DARK,
  content: @Composable () -> Unit,
) {
  val useDarkTheme =
    when (themeMode) {
      ThemeMode.DARK -> true
      ThemeMode.LIGHT -> false
      ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

  val colorScheme = if (useDarkTheme) LiloDarkColorScheme else LiloLightColorScheme

  MaterialTheme(
    colorScheme = colorScheme,
    typography = LiloTypography,
    shapes = LiloShapes,
    content = content,
  )
}
