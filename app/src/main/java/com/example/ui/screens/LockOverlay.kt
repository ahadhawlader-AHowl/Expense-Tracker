package com.example.ui.screens

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.local.LockMode
import com.example.data.local.LockSettings
import com.example.ui.theme.LocalLedgerColors
import com.example.util.BiometricHelper
import kotlinx.coroutines.launch

@Composable
fun LockOverlay(
  lockSettings: LockSettings,
  onTryUnlock: suspend (String) -> Boolean,
  onBiometricUnlocked: () -> Unit,
) {
  val colors = LocalLedgerColors.current
  val context = LocalContext.current
  val scope = rememberCoroutineScope()

  BackHandler(enabled = true) {
    (context as? Activity)?.moveTaskToBack(true)
  }

  var secret by remember { mutableStateOf("") }
  var errorText by remember { mutableStateOf<String?>(null) }
  var isVerifying by remember { mutableStateOf(false) }

  val bioReady = lockSettings.biometricEnabled && BiometricHelper.isBiometricAvailable(context)
  LaunchedEffect(bioReady) {
    if (bioReady) {
      BiometricHelper.promptBiometric(
        context = context,
        onSuccess = onBiometricUnlocked,
        onError = {},
      )
    }
  }

  fun submit() {
    if (secret.isEmpty() || isVerifying) return
    isVerifying = true
    scope.launch {
      try {
        val ok = onTryUnlock(secret)
        if (ok) {
          secret = ""
          errorText = null
        } else {
          secret = ""
          errorText = "Wrong ${if (lockSettings.mode == LockMode.PIN) "PIN" else "password"}. Try again."
        }
      } finally {
        isVerifying = false
      }
    }
  }

  Surface(
    color = colors.bg,
    modifier = Modifier
      .fillMaxSize()
      .safeDrawingPadding(),
  ) {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .padding(24.dp),
      contentAlignment = Alignment.Center,
    ) {
      Column(
        modifier = Modifier
          .widthIn(max = 340.dp)
          .fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        Icon(
          Icons.Rounded.Lock,
          contentDescription = null,
          tint = colors.acc,
          modifier = Modifier.size(44.dp),
        )
        Text(
          text = if (lockSettings.mode == LockMode.PIN) "Enter PIN" else "Enter password",
          style = MaterialTheme.typography.headlineMedium,
          fontWeight = FontWeight.Bold,
          color = colors.ink,
          textAlign = TextAlign.Center,
        )

        val isPin = lockSettings.mode == LockMode.PIN
        OutlinedTextField(
          value = secret,
          onValueChange = { raw ->
            secret = if (isPin) raw.filter { it.isDigit() }.take(6) else raw
          },
          singleLine = true,
          visualTransformation = PasswordVisualTransformation(),
          keyboardOptions = KeyboardOptions(
            keyboardType = if (isPin) KeyboardType.NumberPassword else KeyboardType.Password,
            imeAction = ImeAction.Done,
          ),
          keyboardActions = KeyboardActions(onDone = { submit() }),
          shape = RoundedCornerShape(14.dp),
          colors = ledgerFieldColors(),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("lock_secret_input"),
        )

        if (errorText != null) {
          Text(errorText!!, style = MaterialTheme.typography.bodyMedium, color = colors.exp)
        }

        Button(
          onClick = { submit() },
          enabled = !isVerifying,
          shape = RoundedCornerShape(14.dp),
          colors = ButtonDefaults.buttonColors(containerColor = colors.acc, contentColor = colors.accInk),
          modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
            .testTag("unlock_button"),
        ) {
          Text("Unlock", style = MaterialTheme.typography.labelLarge)
        }

        if (bioReady) {
          OutlinedButton(
            onClick = {
              BiometricHelper.promptBiometric(
                context = context,
                onSuccess = onBiometricUnlocked,
                onError = { msg -> errorText = msg },
              )
            },
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, colors.line),
            modifier = Modifier
              .fillMaxWidth()
              .height(48.dp),
          ) {
            Icon(Icons.Rounded.Fingerprint, contentDescription = null, tint = colors.acc)
            Text(" Use fingerprint or face", color = colors.ink)
          }
        }
      }
    }
  }
}
