package com.example.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb

enum class ThemePresetId(val storageKey: String, val label: String, val isDarkPreset: Boolean) {
  AUTO("auto", "Auto (device)", false),
  LIGHT("light", "Light", false),
  DARK("dark", "Dark", true),
  OCEAN("ocean", "Ocean", false),
  SUNSET("sunset", "Sunset", false),
  MIDNIGHT("midnight", "Midnight", true),
  CUSTOM("custom", "Custom", false);

  companion object {
    fun fromKey(key: String?): ThemePresetId =
      entries.firstOrNull { it.storageKey == key } ?: AUTO
  }
}

data class LedgerColors(
  val bg: Color,
  val card: Color,
  val ink: Color,
  val mute: Color,
  val line: Color,
  val inc: Color,
  val exp: Color,
  val acc: Color,
  val accInk: Color,
  val field: Color,
  val isDark: Boolean,
)

val LightLedgerColors = LedgerColors(
  bg = Color(0xFFECEAE2),
  card = Color(0xFFFFFFFF),
  ink = Color(0xFF1C2420),
  mute = Color(0xFF5D6761),
  line = Color(0xFFBEBAAE),
  inc = Color(0xFF1A7F4B),
  exp = Color(0xFFC3432E),
  acc = Color(0xFF1F5F4A),
  accInk = Color(0xFFFFFFFF),
  field = Color(0xFFF3F1EA),
  isDark = false,
)

val DarkLedgerColors = LedgerColors(
  bg = Color(0xFF111412),
  card = Color(0xFF1A1F1C),
  ink = Color(0xFFE8EDE9),
  mute = Color(0xFF98A39C),
  line = Color(0xFF2A312D),
  inc = Color(0xFF4CC58A),
  exp = Color(0xFFF2826D),
  acc = Color(0xFF4CC58A),
  accInk = Color(0xFF0C1410),
  field = Color(0xFF151A17),
  isDark = true,
)

val OceanLedgerColors = LedgerColors(
  bg = Color(0xFFE0ECF5),
  card = Color(0xFFFFFFFF),
  ink = Color(0xFF12263A),
  mute = Color(0xFF53687D),
  line = Color(0xFFA2BACF),
  inc = Color(0xFF16794F),
  exp = Color(0xFFC2412D),
  acc = Color(0xFF1B6CA8),
  accInk = Color(0xFFFFFFFF),
  field = Color(0xFFECF3F9),
  isDark = false,
)

val SunsetLedgerColors = LedgerColors(
  bg = Color(0xFFF5E3D5),
  card = Color(0xFFFFFCFA),
  ink = Color(0xFF2D1B14),
  mute = Color(0xFF7B5B50),
  line = Color(0xFFD1AD95),
  inc = Color(0xFF2F7D3B),
  exp = Color(0xFFC0392B),
  acc = Color(0xFFD2542A),
  accInk = Color(0xFFFFFFFF),
  field = Color(0xFFF9ECE2),
  isDark = false,
)

val MidnightLedgerColors = LedgerColors(
  bg = Color(0xFF000000),
  card = Color(0xFF0E0E12),
  ink = Color(0xFFECECF1),
  mute = Color(0xFF9A9AA8),
  line = Color(0xFF23232B),
  inc = Color(0xFF4CC58A),
  exp = Color(0xFFF2826D),
  acc = Color(0xFF7AA2FF),
  accInk = Color(0xFF050A18),
  field = Color(0xFF08080B),
  isDark = true,
)

fun parseHexColor(hex: String, fallback: Color): Color {
  return try {
    val clean = hex.trim()
    if (!clean.matches(Regex("^#[0-9A-Fa-f]{6}$"))) fallback
    else Color(android.graphics.Color.parseColor(clean))
  } catch (_: Exception) {
    fallback
  }
}

fun Color.toHexString(): String {
  val rgb = toArgb() and 0xFFFFFF
  return String.format("#%06X", rgb)
}

private fun mixColors(a: Color, b: Color, t: Float): Color {
  val clamped = t.coerceIn(0f, 1f)
  return Color(
    red = a.red + (b.red - a.red) * clamped,
    green = a.green + (b.green - a.green) * clamped,
    blue = a.blue + (b.blue - a.blue) * clamped,
    alpha = 1f,
  )
}

fun customLedgerColors(bgHex: String, accHex: String): LedgerColors {
  val bg = parseHexColor(bgHex, LightLedgerColors.bg)
  val acc = parseHexColor(accHex, LightLedgerColors.acc)
  val isDark = bg.luminance() < 0.45f
  val white = Color.White
  val black = Color.Black
  return LedgerColors(
    bg = bg,
    card = if (isDark) mixColors(bg, white, 0.07f) else mixColors(bg, white, 0.78f),
    ink = if (isDark) Color(0xFFEEF2EF) else Color(0xFF1C2420),
    mute = if (isDark) mixColors(bg, white, 0.6f) else mixColors(bg, black, 0.58f),
    line = if (isDark) mixColors(bg, white, 0.14f) else mixColors(bg, black, 0.24f),
    inc = if (isDark) Color(0xFF4CC58A) else Color(0xFF1A7F4B),
    exp = if (isDark) Color(0xFFF2826D) else Color(0xFFC3432E),
    acc = acc,
    accInk = if (acc.luminance() < 0.36f) Color.White else Color(0xFF0C1410),
    field = if (isDark) mixColors(bg, white, 0.03f) else mixColors(bg, black, 0.04f),
    isDark = isDark,
  )
}

fun resolveLedgerColors(
  themeId: String,
  customBgHex: String,
  customAccHex: String,
  systemInDark: Boolean,
): LedgerColors {
  return when (ThemePresetId.fromKey(themeId)) {
    ThemePresetId.AUTO -> if (systemInDark) DarkLedgerColors else LightLedgerColors
    ThemePresetId.LIGHT -> LightLedgerColors
    ThemePresetId.DARK -> DarkLedgerColors
    ThemePresetId.OCEAN -> OceanLedgerColors
    ThemePresetId.SUNSET -> SunsetLedgerColors
    ThemePresetId.MIDNIGHT -> MidnightLedgerColors
    ThemePresetId.CUSTOM -> customLedgerColors(customBgHex, customAccHex)
  }
}

val LocalLedgerColors = staticCompositionLocalOf { LightLedgerColors }
