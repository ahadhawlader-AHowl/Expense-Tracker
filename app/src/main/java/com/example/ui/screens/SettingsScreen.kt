package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.LocalCafe
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.LockMode
import com.example.data.local.LockSettings
import com.example.data.local.ReopenScreenMode
import com.example.data.model.ContactProfile
import com.example.data.model.CycleMath
import com.example.data.model.KeepNote
import com.example.data.model.TransactionEntry
import com.example.data.model.UserSettings
import com.example.ui.theme.DarkLedgerColors
import com.example.ui.theme.LightLedgerColors
import com.example.ui.theme.LocalLedgerColors
import com.example.ui.theme.MidnightLedgerColors
import com.example.ui.theme.OceanLedgerColors
import com.example.ui.theme.SunsetLedgerColors
import com.example.ui.theme.ThemePresetId
import com.example.ui.theme.parseHexColor
import com.example.ui.theme.toHexString
import com.example.util.BiometricHelper
import com.example.util.ExportUtils
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class SettingsSubPage(val title: String) {
  MAIN("Settings"),
  CYCLE("Month cycle"),
  PRIVACY("Privacy"),
  THEME("Theme"),
  REOPEN("Reopen screen"),
  EXPORT("Export data"),
  ABOUT("About"),
  COFFEE("Buy me a coffee"),
}

@Composable
fun SettingsScreen(
  userSettings: UserSettings,
  lockSettings: LockSettings,
  reopenScreenMode: ReopenScreenMode,
  transactions: List<TransactionEntry>,
  notes: List<KeepNote>,
  profile: ContactProfile,
  onSaveCycleStartDay: (Int) -> Unit,
  onSaveTheme: (themeId: String, customBgHex: String?, customAccHex: String?) -> Unit,
  onSetReopenScreenMode: (ReopenScreenMode) -> Unit,
  onResetAllData: (onComplete: () -> Unit) -> Unit,
  onVerifyCurrentSecret: suspend (String) -> Boolean,
  onSetAppLock: (LockMode, String, Boolean) -> Unit,
  onToggleBiometric: (Boolean) -> Unit,
  onShowToast: (String) -> Unit,
  onBack: () -> Unit,
) {
  var subPage by remember { mutableStateOf(SettingsSubPage.MAIN) }
  var showCoffeeDetails by remember(subPage) { mutableStateOf(false) }
  var versionInfoTrigger by remember { mutableIntStateOf(0) }
  var showVersionInfo by remember(subPage) { mutableStateOf(false) }
  var resetWarningTrigger by remember { mutableIntStateOf(0) }
  var showResetWarning by remember(subPage) { mutableStateOf(false) }
  var showResetDialog by remember { mutableStateOf(false) }

  LaunchedEffect(versionInfoTrigger) {
    if (versionInfoTrigger > 0) {
      showVersionInfo = true
      delay(1800)
      showVersionInfo = false
    }
  }

  LaunchedEffect(resetWarningTrigger) {
    if (resetWarningTrigger > 0) {
      showResetWarning = true
      delay(2800)
      showResetWarning = false
    }
  }

  BackHandler {
    when {
      subPage == SettingsSubPage.COFFEE && showCoffeeDetails -> showCoffeeDetails = false
      subPage == SettingsSubPage.MAIN -> onBack()
      else -> subPage = SettingsSubPage.MAIN
    }
  }

  val colors = LocalLedgerColors.current

  Surface(
    color = colors.bg,
    modifier = Modifier
      .fillMaxSize()
      .safeDrawingPadding(),
  ) {
    if (subPage == SettingsSubPage.COFFEE) {
      CoffeeSupportFullPage(
        showDetails = showCoffeeDetails,
        onShowDetails = { showCoffeeDetails = true },
        onHideDetails = { showCoffeeDetails = false },
        onShowToast = onShowToast,
        onBack = { subPage = SettingsSubPage.MAIN },
      )
    } else {
      Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
          modifier = Modifier
            .widthIn(max = 600.dp)
            .fillMaxSize(),
          contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          item(key = "settings_header") {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Surface(
                shape = RoundedCornerShape(12.dp),
                color = colors.card,
                border = BorderStroke(1.dp, colors.line),
                modifier = Modifier
                  .size(48.dp)
                  .clip(RoundedCornerShape(12.dp))
                  .clickable {
                    if (subPage == SettingsSubPage.MAIN) onBack()
                    else subPage = SettingsSubPage.MAIN
                  }
                  .testTag("settings_back_button"),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Back", tint = colors.ink)
                }
              }
              Text(
                text = subPage.title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = colors.ink,
              )
            }
          }

        when (subPage) {
          SettingsSubPage.MAIN -> {
            item(key = "menu_items") {
              Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SettingsRow("Month cycle", CycleMath.cycleShortRangeLabel(userSettings.cycleStartDay)) {
                  subPage = SettingsSubPage.CYCLE
                }
                SettingsRow("Export data", "CSV / PDF") {
                  subPage = SettingsSubPage.EXPORT
                }
                SettingsRow("Privacy", if (lockSettings.mode != LockMode.NONE) "Locked" else null) {
                  subPage = SettingsSubPage.PRIVACY
                }
                SettingsRow("Theme", ThemePresetId.fromKey(userSettings.themeId).label) {
                  subPage = SettingsSubPage.THEME
                }
                SettingsRow(
                  title = "Reopen screen",
                  trailingText = reopenScreenMode.label,
                  testTag = "settings_reopen_row",
                ) {
                  subPage = SettingsSubPage.REOPEN
                }
                SettingsRow(
                  title = "Reset",
                  showChevron = false,
                  titleColor = colors.exp,
                  testTag = "settings_reset_row",
                ) {
                  if (lockSettings.mode == LockMode.NONE) {
                    resetWarningTrigger++
                  } else {
                    showResetDialog = true
                  }
                }
                SettingsRow("About") {
                  subPage = SettingsSubPage.ABOUT
                }
                SettingsRow("Version", "Alpha 01.00", showChevron = false) {
                  versionInfoTrigger++
                }
                SettingsRow("Buy me a coffee") {
                  subPage = SettingsSubPage.COFFEE
                }
              }
            }
          }

          SettingsSubPage.CYCLE -> {
            item(key = "cycle_page") {
              MonthCycleSection(
                cycleStartDay = userSettings.cycleStartDay,
                onSaveCycleStartDay = onSaveCycleStartDay,
              )
            }
          }

          SettingsSubPage.PRIVACY -> {
            item(key = "privacy_page") {
              PrivacySettingsSection(
                lockSettings = lockSettings,
                onVerifyCurrentSecret = onVerifyCurrentSecret,
                onSetAppLock = onSetAppLock,
                onToggleBiometric = onToggleBiometric,
                onShowToast = onShowToast,
              )
            }
          }

          SettingsSubPage.THEME -> {
            item(key = "theme_page") {
              ThemeSettingsSection(
                userSettings = userSettings,
                onSaveTheme = onSaveTheme,
              )
            }
          }

          SettingsSubPage.REOPEN -> {
            item(key = "reopen_page") {
              ReopenScreenSettingsSection(
                selectedMode = reopenScreenMode,
                onSelectMode = onSetReopenScreenMode,
              )
            }
          }

          SettingsSubPage.EXPORT -> {
            item(key = "export_page") {
              ExportAllDataSection(
                userSettings = userSettings,
                transactions = transactions,
                notes = notes,
                profile = profile,
                onShowToast = onShowToast,
              )
            }
          }

          SettingsSubPage.ABOUT -> {
            item(key = "about_page") {
              Surface(
                shape = RoundedCornerShape(20.dp),
                color = colors.card,
                border = BorderStroke(1.dp, colors.line),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Column(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 48.dp),
                  horizontalAlignment = Alignment.CenterHorizontally,
                  verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  Text(
                    text = "A noob NPC suddenly decided to dig deeper to escape!\nAnd then came the",
                    style = MaterialTheme.typography.headlineMedium,
                    color = colors.ink,
                    textAlign = TextAlign.Center,
                  )
                  Text(
                    text = "\"Game Over\"",
                    style = MaterialTheme.typography.displayLarge.copy(fontSize = 40.sp),
                    fontWeight = FontWeight.Bold,
                    color = colors.acc,
                    textAlign = TextAlign.Center,
                  )
                }
              }
            }
          }

          SettingsSubPage.COFFEE -> Unit
        }
      }

      AnimatedVisibility(
        visible = showVersionInfo && subPage == SettingsSubPage.MAIN,
        enter = fadeIn(animationSpec = tween(durationMillis = 700, easing = FastOutSlowInEasing)),
        exit = fadeOut(animationSpec = tween(durationMillis = 900, easing = FastOutSlowInEasing)),
        modifier = Modifier
          .align(Alignment.BottomCenter)
          .padding(horizontal = 24.dp, vertical = 28.dp),
      ) {
        Text(
          text = "Alpha 01.00",
          style = MaterialTheme.typography.bodyMedium,
          fontWeight = FontWeight.Medium,
          color = colors.ink,
          textAlign = TextAlign.Center,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("version_info_toast"),
        )
      }
      AnimatedVisibility(
        visible = showResetWarning && subPage == SettingsSubPage.MAIN,
        enter = fadeIn(animationSpec = tween(durationMillis = 700, easing = FastOutSlowInEasing)),
        exit = fadeOut(animationSpec = tween(durationMillis = 900, easing = FastOutSlowInEasing)),
        modifier = Modifier
          .align(Alignment.Center)
          .padding(horizontal = 24.dp),
      ) {
        Surface(
          shape = RoundedCornerShape(16.dp),
          color = colors.card,
          border = BorderStroke(1.dp, colors.line),
          shadowElevation = 6.dp,
          modifier = Modifier
            .widthIn(max = 360.dp)
            .fillMaxWidth()
            .testTag("reset_requires_credentials_popup"),
        ) {
          Text(
            text = "Reset can only be done after setting your credentials.",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = colors.ink,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
          )
        }
      }

      if (showResetDialog && lockSettings.mode != LockMode.NONE) {
        ResetAppConfirmDialog(
          lockSettings = lockSettings,
          onVerifyCurrentSecret = onVerifyCurrentSecret,
          onConfirmReset = {
            showResetDialog = false
            onResetAllData {
              subPage = SettingsSubPage.MAIN
            }
          },
          onDismiss = { showResetDialog = false },
        )
      }
      }
    }
  }
}

@Composable
private fun SettingsRow(
  title: String,
  trailingText: String? = null,
  showChevron: Boolean = true,
  titleColor: Color? = null,
  testTag: String? = null,
  onClick: () -> Unit,
) {
  val colors = LocalLedgerColors.current
  val baseModifier = Modifier
    .fillMaxWidth()
    .clip(RoundedCornerShape(16.dp))
    .clickable(onClick = onClick)
  Surface(
    shape = RoundedCornerShape(16.dp),
    color = colors.card,
    border = BorderStroke(1.dp, colors.line),
    modifier = if (testTag != null) baseModifier.testTag(testTag) else baseModifier,
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 16.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Text(title, style = MaterialTheme.typography.titleMedium, color = titleColor ?: colors.ink)
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (trailingText != null) {
          Text(trailingText, style = MaterialTheme.typography.bodyMedium, color = colors.mute)
        }
        if (showChevron) {
          Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = colors.mute)
        }
      }
    }
  }
}

@Composable
private fun ReopenScreenSettingsSection(
  selectedMode: ReopenScreenMode,
  onSelectMode: (ReopenScreenMode) -> Unit,
) {
  val colors = LocalLedgerColors.current
  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Text(
      text = "Choose which screen opens when you reopen the app.",
      style = MaterialTheme.typography.bodyMedium,
      color = colors.mute,
    )
    val options = listOf(
      Triple(
        ReopenScreenMode.LAST_SCREEN,
        "Where left",
        "Reopen the last tab or screen you were using.",
      ),
      Triple(
        ReopenScreenMode.HOME,
        "Home tab",
        "Always start on the Home tab when reopening the app.",
      ),
    )
    options.forEach { (mode, title, subtitle) ->
      val selected = selectedMode == mode
      Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.card,
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) colors.acc else colors.line),
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(16.dp))
          .clickable { onSelectMode(mode) }
          .testTag("reopen_option_${mode.key}"),
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 16.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
          ) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = colors.ink)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colors.mute)
          }
          if (selected) {
            Icon(
              imageVector = Icons.Rounded.CheckCircle,
              contentDescription = "Selected",
              tint = colors.acc,
              modifier = Modifier.size(22.dp),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun ResetAppConfirmDialog(
  lockSettings: LockSettings,
  onVerifyCurrentSecret: suspend (String) -> Boolean,
  onConfirmReset: () -> Unit,
  onDismiss: () -> Unit,
) {
  val colors = LocalLedgerColors.current
  val context = LocalContext.current
  val scope = rememberCoroutineScope()

  val isPin = lockSettings.mode == LockMode.PIN
  val bioReady = lockSettings.biometricEnabled && BiometricHelper.isBiometricAvailable(context)

  var secret by remember { mutableStateOf("") }
  var errorText by remember { mutableStateOf<String?>(null) }
  var isVerifying by remember { mutableStateOf(false) }

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = colors.card,
    titleContentColor = colors.ink,
    textContentColor = colors.ink,
    title = {
      Text(
        text = "Reset app",
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
      )
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text = "This will erase all entries, notes, profile details, restore all deleted categories, and remove your PIN, password, and biometric lock so the app starts like a fresh install.",
          style = MaterialTheme.typography.bodyMedium,
          color = colors.mute,
        )
        OutlinedTextField(
          value = secret,
          onValueChange = { raw ->
            secret = if (isPin) raw.filter { it.isDigit() }.take(6) else raw
            errorText = null
          },
          placeholder = { Text(if (isPin) "Enter current PIN" else "Enter current password") },
          singleLine = true,
          visualTransformation = PasswordVisualTransformation(),
          keyboardOptions = KeyboardOptions(
            keyboardType = if (isPin) KeyboardType.NumberPassword else KeyboardType.Password,
          ),
          shape = RoundedCornerShape(12.dp),
          colors = ledgerFieldColors(),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("reset_secret_input"),
        )
        if (bioReady) {
          OutlinedButton(
            onClick = {
              BiometricHelper.promptBiometric(
                context = context,
                title = "Confirm Reset",
                subtitle = "Verify your fingerprint or face to reset the app",
                onSuccess = onConfirmReset,
                onError = { msg -> errorText = msg },
              )
            },
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, colors.line),
            modifier = Modifier
              .fillMaxWidth()
              .height(48.dp)
              .testTag("reset_biometric_button"),
          ) {
            Icon(Icons.Rounded.Fingerprint, contentDescription = null, tint = colors.acc)
            Spacer(Modifier.width(6.dp))
            Text("Use fingerprint or face", color = colors.ink)
          }
        }
        if (errorText != null) {
          Text(errorText!!, style = MaterialTheme.typography.bodySmall, color = colors.exp)
        }
      }
    },
    confirmButton = {
      Button(
        enabled = !isVerifying,
        onClick = {
          if (secret.isEmpty()) {
            errorText = "Enter your ${if (isPin) "PIN" else "password"} to continue."
            return@Button
          }
          isVerifying = true
          scope.launch {
            try {
              if (onVerifyCurrentSecret(secret)) {
                onConfirmReset()
              } else {
                secret = ""
                errorText = "Wrong ${if (isPin) "PIN" else "password"}. Try again."
              }
            } finally {
              isVerifying = false
            }
          }
        },
        shape = RoundedCornerShape(10.dp),
        colors = ButtonDefaults.buttonColors(
          containerColor = colors.exp,
          contentColor = if (colors.isDark) colors.bg else Color.White,
        ),
        modifier = Modifier
          .height(48.dp)
          .testTag("reset_confirm_button"),
      ) {
        Text("Reset app")
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.height(48.dp),
      ) {
        Text("Cancel", color = colors.acc)
      }
    },
  )
}

@Composable
private fun ExportAllDataSection(
  userSettings: UserSettings,
  transactions: List<TransactionEntry>,
  notes: List<KeepNote>,
  profile: ContactProfile,
  onShowToast: (String) -> Unit,
) {
  val colors = LocalLedgerColors.current
  val context = LocalContext.current
  val scope = rememberCoroutineScope()

  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Surface(
      shape = RoundedCornerShape(18.dp),
      color = colors.card,
      border = BorderStroke(1.dp, colors.line),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(
        modifier = Modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text(
          text = "FULL BACKUP & REPORT",
          style = MaterialTheme.typography.labelMedium,
          color = colors.mute,
        )
        Text(
          text = "Export everything in one organised file: account balance, monthly breakdown, all transactions, categories, notes, and your contact card.",
          style = MaterialTheme.typography.bodyMedium,
          color = colors.ink,
        )
        val hasProfile = listOf(profile.firstName, profile.lastName).any { it.isNotBlank() } ||
          profile.phones.any { it.isNotBlank() }
        Text(
          text = "${transactions.size} transactions · ${notes.size} notes · ${if (hasProfile) "Profile included" else "Profile empty"}",
          style = MaterialTheme.typography.bodySmall,
          color = colors.mute,
        )
      }
    }

    Surface(
      shape = RoundedCornerShape(18.dp),
      color = colors.card,
      border = BorderStroke(1.dp, colors.line),
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(18.dp))
        .clickable {
          scope.launch {
            if (!ExportUtils.exportAllDataCsv(context, userSettings, transactions, notes, profile)) {
              onShowToast("Couldn't export data.")
            }
          }
        }
        .testTag("export_all_csv_button"),
    ) {
      Row(
        modifier = Modifier.padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = colors.acc.copy(alpha = 0.12f),
          modifier = Modifier.size(48.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.TableChart, contentDescription = null, tint = colors.acc)
          }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text("Export as CSV", style = MaterialTheme.typography.titleMedium, color = colors.ink)
          Text(
            "Simple spreadsheet sections with running balance — opens in Excel or Google Sheets",
            style = MaterialTheme.typography.bodySmall,
            color = colors.mute,
          )
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = colors.mute)
      }
    }

    Surface(
      shape = RoundedCornerShape(18.dp),
      color = colors.card,
      border = BorderStroke(1.dp, colors.line),
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(18.dp))
        .clickable {
          scope.launch {
            if (!ExportUtils.exportAllDataPdf(context, userSettings, transactions, notes, profile)) {
              onShowToast("Couldn't export data.")
            }
          }
        }
        .testTag("export_all_pdf_button"),
    ) {
      Row(
        modifier = Modifier.padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = colors.acc.copy(alpha = 0.12f),
          modifier = Modifier.size(48.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, tint = colors.acc)
          }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text("Export as PDF", style = MaterialTheme.typography.titleMedium, color = colors.ink)
          Text(
            "Clean A4 report with summary card, monthly tables, ledger, notes, and profile",
            style = MaterialTheme.typography.bodySmall,
            color = colors.mute,
          )
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = colors.mute)
      }
    }
  }
}

@Composable
private fun MonthCycleSection(
  cycleStartDay: Int,
  onSaveCycleStartDay: (Int) -> Unit,
) {
  val colors = LocalLedgerColors.current
  val currentDay = cycleStartDay.coerceIn(1, 31)
  val currentRange = remember(currentDay) {
    CycleMath.cycleRangeLabel(CycleMath.currentCycleKey(currentDay), currentDay)
  }
  val presets = remember {
    listOf(
      1 to "1st (Calendar)",
      5 to "5th",
      10 to "10th",
      15 to "15th",
      20 to "20th",
      25 to "25th",
    )
  }

  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Surface(
      shape = RoundedCornerShape(18.dp),
      color = colors.card,
      border = BorderStroke(1.dp, colors.line),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(
        modifier = Modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Text(
          text = "CURRENT MONTH CYCLE",
          style = MaterialTheme.typography.labelMedium,
          color = colors.mute,
        )
        Text(
          text = CycleMath.cycleShortRangeLabel(currentDay),
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.Bold,
          color = colors.acc,
        )
        Text(
          text = "Current cycle: $currentRange",
          style = MaterialTheme.typography.bodyMedium,
          color = colors.ink,
        )
        Text(
          text = "Choose the day of the month your pay cycle starts. Shorter months automatically adjust to the last day of the month.",
          style = MaterialTheme.typography.bodySmall,
          color = colors.mute,
        )
      }
    }

    Surface(
      shape = RoundedCornerShape(18.dp),
      color = colors.card,
      border = BorderStroke(1.dp, colors.line),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(
        modifier = Modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text(
          text = "QUICK PRESETS",
          style = MaterialTheme.typography.labelMedium,
          color = colors.mute,
        )
        presets.chunked(3).forEach { rowPresets ->
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            rowPresets.forEach { (day, label) ->
              val selected = currentDay == day
              Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (selected) colors.acc else colors.field,
                border = BorderStroke(1.dp, if (selected) colors.acc else colors.line),
                modifier = Modifier
                  .weight(1f)
                  .height(48.dp)
                  .clip(RoundedCornerShape(12.dp))
                  .clickable { onSaveCycleStartDay(day) }
                  .testTag("cycle_preset_$day"),
              ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp)) {
                  Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (selected) colors.accInk else colors.ink,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                  )
                }
              }
            }
          }
        }
      }
    }

    Surface(
      shape = RoundedCornerShape(18.dp),
      color = colors.card,
      border = BorderStroke(1.dp, colors.line),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(
        modifier = Modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text(
          text = "OR PICK ANY START DAY (1 – 31)",
          style = MaterialTheme.typography.labelMedium,
          color = colors.mute,
        )
        val days = (1..31).toList().chunked(7)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          days.forEach { week ->
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              for (col in 0 until 7) {
                val day = week.getOrNull(col)
                if (day == null) {
                  Spacer(Modifier.weight(1f).height(48.dp))
                } else {
                  val selected = currentDay == day
                  Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (selected) colors.acc else colors.field,
                    border = BorderStroke(1.dp, if (selected) colors.acc else colors.line),
                    modifier = Modifier
                      .weight(1f)
                      .height(48.dp)
                      .clip(RoundedCornerShape(10.dp))
                      .clickable { onSaveCycleStartDay(day) }
                      .testTag("cycle_day_$day"),
                  ) {
                    Box(contentAlignment = Alignment.Center) {
                      Text(
                        text = day.toString(),
                        style = MaterialTheme.typography.labelLarge,
                        color = if (selected) colors.accInk else colors.ink,
                      )
                    }
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}

private enum class LockFormMode { NONE, PIN, PASSWORD, OFF }

@Composable
private fun PrivacySettingsSection(
  lockSettings: LockSettings,
  onVerifyCurrentSecret: suspend (String) -> Boolean,
  onSetAppLock: (LockMode, String, Boolean) -> Unit,
  onToggleBiometric: (Boolean) -> Unit,
  onShowToast: (String) -> Unit,
) {
  val colors = LocalLedgerColors.current
  val context = LocalContext.current
  val scope = rememberCoroutineScope()

  var activeForm by remember { mutableStateOf(LockFormMode.NONE) }
  var currentInput by remember { mutableStateOf("") }
  var newInput1 by remember { mutableStateOf("") }
  var newInput2 by remember { mutableStateOf("") }
  var formError by remember { mutableStateOf<String?>(null) }
  var isVerifying by remember { mutableStateOf(false) }

  fun openForm(mode: LockFormMode) {
    activeForm = mode
    currentInput = ""
    newInput1 = ""
    newInput2 = ""
    formError = null
    isVerifying = false
  }

  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Text(
      text = "Lock the app with a PIN or password. If you forget it, it can't be recovered in the app, so keep it somewhere safe.",
      style = MaterialTheme.typography.bodyMedium,
      color = colors.mute,
    )

    SettingsRow("Pin", if (lockSettings.mode == LockMode.PIN) "On" else "Off") {
      openForm(LockFormMode.PIN)
    }
    SettingsRow("Password", if (lockSettings.mode == LockMode.PASSWORD) "On" else "Off") {
      openForm(LockFormMode.PASSWORD)
    }
    SettingsRow("Biometric", if (lockSettings.biometricEnabled) "On" else "Off") {
      if (lockSettings.biometricEnabled) {
        onToggleBiometric(false)
      } else if (lockSettings.mode == LockMode.NONE) {
        onShowToast("Set a PIN or password first")
      } else if (!BiometricHelper.isBiometricAvailable(context)) {
        onShowToast("Biometric isn't available on this device")
      } else {
        BiometricHelper.promptBiometric(
          context = context,
          title = "Enable Biometric Unlock",
          subtitle = "Confirm your fingerprint or face",
          onSuccess = { onToggleBiometric(true) },
          onError = { msg -> onShowToast(msg) },
        )
      }
    }
    if (lockSettings.mode != LockMode.NONE) {
      SettingsRow("Turn off app lock", showChevron = false) {
        openForm(LockFormMode.OFF)
      }
    }

    if (activeForm != LockFormMode.NONE) {
      Surface(
        shape = RoundedCornerShape(18.dp),
        color = colors.card,
        border = BorderStroke(1.dp, colors.line),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          if (lockSettings.mode != LockMode.NONE) {
            val currentIsPin = lockSettings.mode == LockMode.PIN
            OutlinedTextField(
              value = currentInput,
              onValueChange = { raw ->
                currentInput = if (currentIsPin) raw.filter { it.isDigit() }.take(6) else raw
                formError = null
              },
              label = { Text("Current ${if (currentIsPin) "PIN" else "password"}") },
              singleLine = true,
              visualTransformation = PasswordVisualTransformation(),
              keyboardOptions = KeyboardOptions(
                keyboardType = if (currentIsPin) KeyboardType.NumberPassword else KeyboardType.Password
              ),
              shape = RoundedCornerShape(12.dp),
              colors = ledgerFieldColors(),
              modifier = Modifier.fillMaxWidth(),
            )
          }
          if (activeForm != LockFormMode.OFF) {
            val isPin = activeForm == LockFormMode.PIN
            OutlinedTextField(
              value = newInput1,
              onValueChange = { raw ->
                newInput1 = if (isPin) raw.filter { it.isDigit() }.take(6) else raw
                formError = null
              },
              label = { Text(if (isPin) "New PIN (4 to 6 digits)" else "New password (at least 4 chars)") },
              singleLine = true,
              visualTransformation = PasswordVisualTransformation(),
              keyboardOptions = KeyboardOptions(
                keyboardType = if (isPin) KeyboardType.NumberPassword else KeyboardType.Password
              ),
              shape = RoundedCornerShape(12.dp),
              colors = ledgerFieldColors(),
              modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
              value = newInput2,
              onValueChange = { raw ->
                newInput2 = if (isPin) raw.filter { it.isDigit() }.take(6) else raw
                formError = null
              },
              label = { Text("Repeat it") },
              singleLine = true,
              visualTransformation = PasswordVisualTransformation(),
              keyboardOptions = KeyboardOptions(
                keyboardType = if (isPin) KeyboardType.NumberPassword else KeyboardType.Password
              ),
              shape = RoundedCornerShape(12.dp),
              colors = ledgerFieldColors(),
              modifier = Modifier.fillMaxWidth(),
            )
          }

          if (formError != null) {
            Text(formError!!, style = MaterialTheme.typography.bodyMedium, color = colors.exp)
          }

          Button(
            enabled = !isVerifying,
            onClick = {
              if (isVerifying) return@Button
              isVerifying = true
              scope.launch {
                try {
                  if (lockSettings.mode != LockMode.NONE && !onVerifyCurrentSecret(currentInput)) {
                    formError = "The current ${if (lockSettings.mode == LockMode.PIN) "PIN" else "password"} is wrong."
                    return@launch
                  }
                  if (activeForm == LockFormMode.OFF) {
                    onSetAppLock(LockMode.NONE, "", false)
                    activeForm = LockFormMode.NONE
                    return@launch
                  }
                  val isPin = activeForm == LockFormMode.PIN
                  if (isPin) {
                    if (!newInput1.matches(Regex("^\\d{4,6}$"))) {
                      formError = "Use 4 to 6 digits."
                      return@launch
                    }
                  } else {
                    if (newInput1.length < 4) {
                      formError = "Use at least 4 characters."
                      return@launch
                    }
                  }
                  if (newInput1 != newInput2) {
                    formError = "The two entries do not match."
                    return@launch
                  }
                  onSetAppLock(
                    if (isPin) LockMode.PIN else LockMode.PASSWORD,
                    newInput1,
                    lockSettings.biometricEnabled,
                  )
                  activeForm = LockFormMode.NONE
                } finally {
                  isVerifying = false
                }
              }
            },
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = colors.acc, contentColor = colors.accInk),
            modifier = Modifier
              .fillMaxWidth()
              .height(48.dp),
          ) {
            Text(if (activeForm == LockFormMode.OFF) "Turn off lock" else "Save")
          }
        }
      }
    }
  }
}

@Composable
private fun ThemeSettingsSection(
  userSettings: UserSettings,
  onSaveTheme: (String, String?, String?) -> Unit,
) {
  val colors = LocalLedgerColors.current
  val presets = remember { ThemePresetId.entries }

  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    val rows = presets.chunked(2)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
      rows.forEach { pair ->
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          pair.forEach { preset ->
            val selected = userSettings.themeId == preset.storageKey
            val (bgSwatch, accSwatch) = when (preset) {
              ThemePresetId.AUTO -> LightLedgerColors.bg to DarkLedgerColors.bg
              ThemePresetId.LIGHT -> LightLedgerColors.bg to LightLedgerColors.acc
              ThemePresetId.DARK -> DarkLedgerColors.bg to DarkLedgerColors.acc
              ThemePresetId.OCEAN -> OceanLedgerColors.bg to OceanLedgerColors.acc
              ThemePresetId.SUNSET -> SunsetLedgerColors.bg to SunsetLedgerColors.acc
              ThemePresetId.MIDNIGHT -> MidnightLedgerColors.bg to MidnightLedgerColors.acc
              ThemePresetId.CUSTOM -> parseHexColor(userSettings.customBgHex, LightLedgerColors.bg) to
                parseHexColor(userSettings.customAccHex, LightLedgerColors.acc)
            }
            Surface(
              shape = RoundedCornerShape(16.dp),
              color = colors.card,
              border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) colors.acc else colors.line),
              modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(16.dp))
                .clickable { onSaveTheme(preset.storageKey, null, null) }
                .testTag("theme_${preset.storageKey}"),
            ) {
              Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Box(
                  modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(0.5f to bgSwatch, 0.51f to accSwatch))
                    .border(1.dp, colors.line, CircleShape),
                )
                Text(
                  text = preset.label,
                  style = MaterialTheme.typography.labelLarge,
                  color = colors.ink,
                )
              }
            }
          }
          if (pair.size == 1) {
            Spacer(Modifier.weight(1f))
          }
        }
      }
    }

    if (userSettings.themeId == ThemePresetId.CUSTOM.storageKey) {
      Surface(
        shape = RoundedCornerShape(18.dp),
        color = colors.card,
        border = BorderStroke(1.dp, colors.line),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          ColorPickerBlock(
            title = "BACKGROUND",
            initialHex = userSettings.customBgHex,
            onColorCommitted = { hex -> onSaveTheme("custom", hex, null) },
          )
          ColorPickerBlock(
            title = "ACCENT",
            initialHex = userSettings.customAccHex,
            onColorCommitted = { hex -> onSaveTheme("custom", null, hex) },
          )
        }
      }
    }
  }
}

@Composable
private fun ColorPickerBlock(
  title: String,
  initialHex: String,
  onColorCommitted: (String) -> Unit,
) {
  val colors = LocalLedgerColors.current
  val currentColor = remember(initialHex) { parseHexColor(initialHex, Color(0xFF1F5F4A)) }
  var r by remember(initialHex) { mutableStateOf(currentColor.red) }
  var g by remember(initialHex) { mutableStateOf(currentColor.green) }
  var b by remember(initialHex) { mutableStateOf(currentColor.blue) }

  val previewColor = Color(red = r, green = g, blue = b)
  val hex = previewColor.toHexString()

  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(title, style = MaterialTheme.typography.labelMedium, color = colors.mute)
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(
          modifier = Modifier
            .size(24.dp)
            .clip(CircleShape)
            .background(previewColor)
            .border(1.dp, colors.line, CircleShape),
        )
        Text(hex, style = MaterialTheme.typography.labelMedium, color = colors.ink)
      }
    }
    Slider(
      value = r,
      onValueChange = { r = it },
      onValueChangeFinished = { onColorCommitted(Color(r, g, b).toHexString()) },
      colors = SliderDefaults.colors(thumbColor = Color.Red, activeTrackColor = Color.Red),
    )
    Slider(
      value = g,
      onValueChange = { g = it },
      onValueChangeFinished = { onColorCommitted(Color(r, g, b).toHexString()) },
      colors = SliderDefaults.colors(thumbColor = Color(0xFF1A7F4B), activeTrackColor = Color(0xFF1A7F4B)),
    )
    Slider(
      value = b,
      onValueChange = { b = it },
      onValueChangeFinished = { onColorCommitted(Color(r, g, b).toHexString()) },
      colors = SliderDefaults.colors(thumbColor = Color(0xFF1B6CA8), activeTrackColor = Color(0xFF1B6CA8)),
    )
  }
}

@Composable
private fun CoffeeSupportFullPage(
  showDetails: Boolean,
  onShowDetails: () -> Unit,
  onHideDetails: () -> Unit,
  onShowToast: (String) -> Unit,
  onBack: () -> Unit,
) {
  val colors = LocalLedgerColors.current
  val clipboard = LocalClipboardManager.current

  Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    // Background layer (blurs when Bkash & Bank overlay is visible)
    Column(
      modifier = Modifier
        .widthIn(max = 600.dp)
        .fillMaxSize()
        .blur(if (showDetails) 16.dp else 0.dp)
        .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = colors.card,
          border = BorderStroke(1.dp, colors.line),
          modifier = Modifier
            .size(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onBack)
            .testTag("settings_back_button"),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Back", tint = colors.ink)
          }
        }
        Text(
          text = SettingsSubPage.COFFEE.title,
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.Bold,
          color = colors.ink,
        )
      }

      Surface(
        shape = RoundedCornerShape(20.dp),
        color = colors.card,
        border = BorderStroke(1.dp, colors.line),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text(
          text = "Your contribution will inspire for more to dive in this world.",
          style = MaterialTheme.typography.headlineSmall.copy(
            fontSize = 21.sp,
            lineHeight = 30.sp,
            fontWeight = FontWeight.Medium,
          ),
          color = colors.ink,
          modifier = Modifier.padding(20.dp),
        )
      }

      Spacer(Modifier.weight(1f))

      Box(
        modifier = Modifier
          .fillMaxWidth()
          .padding(bottom = 36.dp),
        contentAlignment = Alignment.Center,
      ) {
        Surface(
          shape = CircleShape,
          color = colors.card,
          border = BorderStroke(1.5.dp, colors.line),
          shadowElevation = 6.dp,
          modifier = Modifier
            .size(164.dp)
            .clip(CircleShape)
            .clickable(onClick = onShowDetails)
            .testTag("coffee_cup_button"),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Rounded.LocalCafe,
              contentDescription = "Tap to view support details",
              tint = colors.acc,
              modifier = Modifier.size(96.dp),
            )
          }
        }
      }
    }

    // Blurred scrim + revealed Bkash & Bank details
    AnimatedVisibility(
      visible = showDetails,
      enter = fadeIn(),
      exit = fadeOut(),
    ) {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(colors.bg.copy(alpha = 0.68f))
          .clickable(
            indication = null,
            interactionSource = remember { MutableInteractionSource() },
            onClick = onHideDetails,
          )
          .padding(horizontal = 16.dp, vertical = 24.dp),
        contentAlignment = Alignment.Center,
      ) {
        Surface(
          shape = RoundedCornerShape(20.dp),
          color = colors.card,
          border = BorderStroke(1.dp, colors.line),
          shadowElevation = 12.dp,
          modifier = Modifier
            .widthIn(max = 520.dp)
            .fillMaxWidth()
            .clickable(
              indication = null,
              interactionSource = remember { MutableInteractionSource() },
            ) {},
        ) {
          Column(
            modifier = Modifier
              .verticalScroll(rememberScrollState())
              .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {

            SupportDetailBox(
              title = "Bkash",
              body = "01884554812",
              onCopy = {
                clipboard.setText(AnnotatedString("01884554812"))
                onShowToast("Bkash number copied")
              },
            )

            SupportDetailBox(
              title = "Bank",
              body = "Account Number : 1069230260001\nAccount Name : MD. AHAD HAWLADER\nBank Name : BRAC Bank PLC\nBranch Name : KHILGAON BRANCH\nRouting Number : 060270988\nSWIFT Code : BRAKBDDH",
              onCopy = {
                clipboard.setText(AnnotatedString("1069230260001"))
                onShowToast("Account number copied")
              },
            )
          }
        }
      }
    }
  }
}

@Composable
private fun SupportDetailBox(
  title: String,
  body: String,
  onCopy: () -> Unit,
) {
  val colors = LocalLedgerColors.current
  Surface(
    shape = RoundedCornerShape(14.dp),
    color = colors.field,
    border = BorderStroke(1.dp, colors.line),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = colors.acc)
        OutlinedButton(
          onClick = onCopy,
          shape = RoundedCornerShape(10.dp),
          border = BorderStroke(1.dp, colors.line),
          contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
        ) {
          Icon(Icons.Rounded.ContentCopy, contentDescription = null, tint = colors.ink, modifier = Modifier.size(15.dp))
          Spacer(Modifier.width(5.dp))
          Text("Copy", style = MaterialTheme.typography.labelMedium, color = colors.ink)
        }
      }
      Text(body, style = MaterialTheme.typography.bodyMedium, color = colors.ink)
    }
  }
}
