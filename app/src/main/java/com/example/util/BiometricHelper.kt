package com.example.util

import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import androidx.core.content.ContextCompat

object BiometricHelper {
  fun isBiometricAvailable(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      val manager = context.getSystemService(BiometricManager::class.java)
      @Suppress("DEPRECATION")
      manager?.canAuthenticate() == BiometricManager.BIOMETRIC_SUCCESS
    } else {
      true
    }
  }

  fun promptBiometric(
    context: Context,
    title: String = "Unlock Expense Tracker",
    subtitle: String = "Verify your fingerprint or face",
    onSuccess: () -> Unit,
    onError: (String) -> Unit,
  ) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
      onError("Biometric unlock requires Android 9 or higher.")
      return
    }
    val executor = ContextCompat.getMainExecutor(context)
    val signal = CancellationSignal()
    val prompt = BiometricPrompt.Builder(context)
      .setTitle(title)
      .setSubtitle(subtitle)
      .setNegativeButton("Use PIN / Password", executor) { _, _ -> }
      .build()

    prompt.authenticate(
      signal,
      executor,
      object : BiometricPrompt.AuthenticationCallback() {
        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
          super.onAuthenticationSucceeded(result)
          onSuccess()
        }

        override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
          super.onAuthenticationError(errorCode, errString)
          if (errorCode != BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED &&
            errorCode != BiometricPrompt.BIOMETRIC_ERROR_CANCELED &&
            errorCode != 13
          ) {
            onError(errString?.toString() ?: "Biometric authentication failed.")
          }
        }
      },
    )
  }
}
