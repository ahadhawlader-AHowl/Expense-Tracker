package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "expense_tracker_prefs")

enum class LockMode(val key: String) {
  NONE(""),
  PIN("pin"),
  PASSWORD("pw");

  companion object {
    fun fromKey(key: String?): LockMode = entries.firstOrNull { it.key == key } ?: NONE
  }
}

enum class ReopenScreenMode(val key: String, val label: String) {
  LAST_SCREEN("last", "Where left"),
  HOME("home", "Home tab");

  companion object {
    fun fromKey(key: String?): ReopenScreenMode = entries.firstOrNull { it.key == key } ?: LAST_SCREEN
  }
}

data class LockSettings(
  val mode: LockMode = LockMode.NONE,
  val hashHex: String = "",
  val saltHex: String = "",
  val biometricEnabled: Boolean = false,
)

class LocalPreferencesRepository(private val context: Context) {
  private object Keys {
    val LOCK_MODE = stringPreferencesKey("lock_mode")
    val LOCK_HASH = stringPreferencesKey("lock_hash")
    val LOCK_SALT = stringPreferencesKey("lock_salt")
    val LOCK_BIO = booleanPreferencesKey("lock_bio")
    val FAB_ON_RIGHT = booleanPreferencesKey("fab_on_right")
    val LOCAL_THEME_ID = stringPreferencesKey("local_theme_id")
    val LOCAL_BG_HEX = stringPreferencesKey("local_bg_hex")
    val LOCAL_ACC_HEX = stringPreferencesKey("local_acc_hex")
    val REOPEN_MODE = stringPreferencesKey("reopen_mode")
    val LAST_TAB = stringPreferencesKey("last_tab")
    val LAST_OVERLAY = stringPreferencesKey("last_overlay")
  }

  val lockSettings: Flow<LockSettings> = context.dataStore.data.map { prefs ->
    LockSettings(
      mode = LockMode.fromKey(prefs[Keys.LOCK_MODE]),
      hashHex = prefs[Keys.LOCK_HASH] ?: "",
      saltHex = prefs[Keys.LOCK_SALT] ?: "",
      biometricEnabled = prefs[Keys.LOCK_BIO] ?: false,
    )
  }

  val fabOnRight: Flow<Boolean> = context.dataStore.data.map { prefs ->
    prefs[Keys.FAB_ON_RIGHT] ?: true
  }

  val localThemeConfig: Flow<Triple<String, String, String>> = context.dataStore.data.map { prefs ->
    Triple(
      prefs[Keys.LOCAL_THEME_ID] ?: "auto",
      prefs[Keys.LOCAL_BG_HEX] ?: "#F5F4EF",
      prefs[Keys.LOCAL_ACC_HEX] ?: "#1F5F4A",
    )
  }

  val reopenScreenMode: Flow<ReopenScreenMode> = context.dataStore.data.map { prefs ->
    ReopenScreenMode.fromKey(prefs[Keys.REOPEN_MODE])
  }

  val lastScreen: Flow<Pair<String, String>> = context.dataStore.data.map { prefs ->
    (prefs[Keys.LAST_TAB] ?: "HOME") to (prefs[Keys.LAST_OVERLAY] ?: "NONE")
  }

  suspend fun saveLocalTheme(themeId: String, bgHex: String, accHex: String) {
    context.dataStore.edit { prefs ->
      prefs[Keys.LOCAL_THEME_ID] = themeId
      prefs[Keys.LOCAL_BG_HEX] = bgHex
      prefs[Keys.LOCAL_ACC_HEX] = accHex
    }
  }

  suspend fun setFabOnRight(onRight: Boolean) {
    context.dataStore.edit { prefs ->
      prefs[Keys.FAB_ON_RIGHT] = onRight
    }
  }

  suspend fun setReopenScreenMode(mode: ReopenScreenMode) {
    context.dataStore.edit { prefs ->
      prefs[Keys.REOPEN_MODE] = mode.key
    }
  }

  suspend fun saveLastScreen(tab: String, overlay: String) {
    context.dataStore.edit { prefs ->
      prefs[Keys.LAST_TAB] = tab
      prefs[Keys.LAST_OVERLAY] = overlay
    }
  }

  suspend fun clearAllPreferences() {
    context.dataStore.edit { prefs ->
      prefs.clear()
    }
  }

  suspend fun setAppLock(mode: LockMode, secret: String, biometricEnabled: Boolean) {
    if (mode == LockMode.NONE) {
      clearAppLock()
      return
    }
    val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }.toHex()
    val hash = hashSecret(secret, salt)
    context.dataStore.edit { prefs ->
      prefs[Keys.LOCK_MODE] = mode.key
      prefs[Keys.LOCK_SALT] = salt
      prefs[Keys.LOCK_HASH] = hash
      prefs[Keys.LOCK_BIO] = biometricEnabled
    }
  }

  suspend fun setBiometricEnabled(enabled: Boolean) {
    context.dataStore.edit { prefs ->
      prefs[Keys.LOCK_BIO] = enabled
    }
  }

  suspend fun clearAppLock() {
    context.dataStore.edit { prefs ->
      prefs.remove(Keys.LOCK_MODE)
      prefs.remove(Keys.LOCK_SALT)
      prefs.remove(Keys.LOCK_HASH)
      prefs.remove(Keys.LOCK_BIO)
    }
  }

  suspend fun verifySecret(candidate: String, lockSettings: LockSettings): Boolean {
    if (lockSettings.mode == LockMode.NONE || lockSettings.saltHex.isEmpty() || lockSettings.hashHex.isEmpty()) {
      return true
    }
    val derived = hashSecret(candidate, lockSettings.saltHex)
    return MessageDigest.isEqual(
      derived.toByteArray(Charsets.UTF_8),
      lockSettings.hashHex.toByteArray(Charsets.UTF_8),
    )
  }

  private suspend fun hashSecret(secret: String, saltHex: String): String = withContext(Dispatchers.Default) {
    val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
    val spec = PBEKeySpec(secret.toCharArray(), saltHex.toByteArray(Charsets.UTF_8), 65536, 256)
    factory.generateSecret(spec).encoded.toHex()
  }

  private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }
}
