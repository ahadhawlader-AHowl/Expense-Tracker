package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

private val AppShapes = Shapes(
  small = RoundedCornerShape(10.dp),
  medium = RoundedCornerShape(16.dp),
  large = RoundedCornerShape(22.dp),
)

@Composable
fun ExpenseTrackerTheme(
  themeId: String = "auto",
  customBgHex: String = "#F5F4EF",
  customAccHex: String = "#1F5F4A",
  content: @Composable () -> Unit,
) {
  val systemDark = isSystemInDarkTheme()
  val ledgerColors = resolveLedgerColors(
    themeId = themeId,
    customBgHex = customBgHex,
    customAccHex = customAccHex,
    systemInDark = systemDark,
  )

  val colorScheme = if (ledgerColors.isDark) {
    darkColorScheme(
      primary = ledgerColors.acc,
      onPrimary = ledgerColors.accInk,
      primaryContainer = ledgerColors.acc.copy(alpha = 0.18f),
      onPrimaryContainer = ledgerColors.acc,
      secondary = ledgerColors.mute,
      onSecondary = ledgerColors.card,
      background = ledgerColors.bg,
      onBackground = ledgerColors.ink,
      surface = ledgerColors.card,
      onSurface = ledgerColors.ink,
      surfaceVariant = ledgerColors.field,
      onSurfaceVariant = ledgerColors.mute,
      outline = ledgerColors.line,
      outlineVariant = ledgerColors.line,
      error = ledgerColors.exp,
      onError = ledgerColors.accInk,
    )
  } else {
    lightColorScheme(
      primary = ledgerColors.acc,
      onPrimary = ledgerColors.accInk,
      primaryContainer = ledgerColors.acc.copy(alpha = 0.12f),
      onPrimaryContainer = ledgerColors.acc,
      secondary = ledgerColors.mute,
      onSecondary = ledgerColors.card,
      background = ledgerColors.bg,
      onBackground = ledgerColors.ink,
      surface = ledgerColors.card,
      onSurface = ledgerColors.ink,
      surfaceVariant = ledgerColors.field,
      onSurfaceVariant = ledgerColors.mute,
      outline = ledgerColors.line,
      outlineVariant = ledgerColors.line,
      error = ledgerColors.exp,
      onError = ledgerColors.accInk,
    )
  }

  val view = LocalView.current
  if (!view.isInEditMode) {
    SideEffect {
      val window = (view.context as? Activity)?.window
      if (window != null) {
        val controller = WindowCompat.getInsetsController(window, view)
        controller.isAppearanceLightStatusBars = !ledgerColors.isDark
        controller.isAppearanceLightNavigationBars = !ledgerColors.isDark
      }
    }
  }

  CompositionLocalProvider(LocalLedgerColors provides ledgerColors) {
    MaterialTheme(
      colorScheme = colorScheme,
      typography = AppTypography,
      shapes = AppShapes,
      content = content,
    )
  }
}
