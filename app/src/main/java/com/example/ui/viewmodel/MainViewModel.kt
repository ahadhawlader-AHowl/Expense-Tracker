package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.LocalPreferencesRepository
import com.example.data.local.LockMode
import com.example.data.local.LockSettings
import com.example.data.local.OfflineExpenseRepository
import com.example.data.local.ReopenScreenMode
import com.example.data.model.ContactProfile
import com.example.data.model.CycleMath
import com.example.data.model.DefaultCategories
import com.example.data.model.KeepNote
import com.example.data.model.TransactionEntry
import com.example.data.model.UserSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.math.roundToLong

sealed interface UiState<out T> {
  data object Loading : UiState<Nothing>
  data class Success<T>(val data: T) : UiState<T>
  data class Error(val message: String) : UiState<Nothing>
}

class MainViewModel(
  private val repository: OfflineExpenseRepository,
  private val localPrefs: LocalPreferencesRepository,
) : ViewModel() {

  private fun <T> Flow<T>.toUiState(tag: String): StateFlow<UiState<T>> =
    this.map<T, UiState<T>> { UiState.Success(it) }
      .catch { error ->
        if (error is CancellationException) throw error
        Log.w(TAG, "Stream error ($tag)", error)
        emit(UiState.Error(error.localizedMessage ?: "Failed to load $tag"))
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = UiState.Loading,
      )

  val settingsState: StateFlow<UiState<UserSettings>> =
    repository.observeSettings().toUiState("settings")

  val transactionsState: StateFlow<UiState<List<TransactionEntry>>> =
    repository.observeTransactions().toUiState("transactions")

  val notesState: StateFlow<UiState<List<KeepNote>>> =
    repository.observeNotes().toUiState("notes")

  val profileState: StateFlow<UiState<ContactProfile>> =
    repository.observeProfile().toUiState("profile")

  val lockSettings: StateFlow<LockSettings> = localPrefs.lockSettings
    .stateIn(viewModelScope, SharingStarted.Eagerly, LockSettings())

  val fabOnRight: StateFlow<Boolean> = localPrefs.fabOnRight
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), true)

  val reopenScreenMode: StateFlow<ReopenScreenMode> = localPrefs.reopenScreenMode
    .stateIn(viewModelScope, SharingStarted.Eagerly, ReopenScreenMode.LAST_SCREEN)

  private val _initialScreen = MutableStateFlow("HOME" to "NONE")
  val initialScreen: StateFlow<Pair<String, String>> = _initialScreen.asStateFlow()

  private val _resetToHomeOnReopen = MutableStateFlow(false)
  val resetToHomeOnReopen: StateFlow<Boolean> = _resetToHomeOnReopen.asStateFlow()

  private val _selectedCycleKey = MutableStateFlow(CycleMath.currentCycleKey())
  val selectedCycleKey: StateFlow<String> = _selectedCycleKey.asStateFlow()

  private val _selectedDayIso = MutableStateFlow<String?>(null)
  val selectedDayIso: StateFlow<String?> = _selectedDayIso.asStateFlow()

  private val _toastMessage = MutableStateFlow<String?>(null)
  val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

  private val _isLocked = MutableStateFlow(false)
  val isLocked: StateFlow<Boolean> = _isLocked.asStateFlow()

  private val _lockReady = MutableStateFlow(false)
  val lockReady: StateFlow<Boolean> = _lockReady.asStateFlow()

  private var lockInitialized = false
  private var cycleManuallySelected = false
  private var backgroundedAtMs: Long = 0L
  private val noteSaveJobs = mutableMapOf<String, Job>()
  private var profileSaveJob: Job? = null

  init {
    viewModelScope.launch {
      val ls = localPrefs.lockSettings.first()
      val reopenMode = localPrefs.reopenScreenMode.first()
      val savedScreen = localPrefs.lastScreen.first()
      if (!lockInitialized) {
        lockInitialized = true
        if (ls.mode != LockMode.NONE) {
          _isLocked.value = true
        }
        _initialScreen.value = if (reopenMode == ReopenScreenMode.LAST_SCREEN) {
          savedScreen
        } else {
          "HOME" to "NONE"
        }
        _lockReady.value = true
      }
    }
    viewModelScope.launch {
      repository.observeSettings().collect { st ->
        if (!cycleManuallySelected) {
          _selectedCycleKey.value = CycleMath.currentCycleKey(st.cycleStartDay)
        }
      }
    }
  }

  fun onAppBackgrounded() {
    backgroundedAtMs = System.currentTimeMillis()
  }

  fun onAppForegrounded() {
    val elapsed = if (backgroundedAtMs > 0L) System.currentTimeMillis() - backgroundedAtMs else 0L
    val ls = lockSettings.value
    if (ls.mode != LockMode.NONE && elapsed > 15_000L) {
      _isLocked.value = true
    }
    if (reopenScreenMode.value == ReopenScreenMode.HOME && elapsed > 15_000L) {
      _resetToHomeOnReopen.value = true
    }
    backgroundedAtMs = 0L
  }

  fun consumeResetToHomeOnReopen() {
    _resetToHomeOnReopen.value = false
  }

  suspend fun tryUnlock(secret: String): Boolean {
    val ok = localPrefs.verifySecret(secret, lockSettings.value)
    if (ok) _isLocked.value = false
    return ok
  }

  fun unlockWithBiometric() {
    _isLocked.value = false
  }

  fun selectCycle(cycleKey: String) {
    cycleManuallySelected = true
    _selectedCycleKey.value = cycleKey
    val day = _selectedDayIso.value
    val startDay = currentSettings().cycleStartDay
    if (day != null && CycleMath.cycleKeyForDate(day, startDay) != cycleKey) {
      _selectedDayIso.value = null
    }
  }

  fun shiftCycle(delta: Int) {
    selectCycle(CycleMath.shiftCycleKey(_selectedCycleKey.value, delta))
  }

  fun toggleDayFilter(isoDate: String) {
    _selectedDayIso.value = if (_selectedDayIso.value == isoDate) null else isoDate
  }

  fun clearDayFilter() {
    _selectedDayIso.value = null
  }

  fun showToast(message: String) {
    _toastMessage.value = message
  }

  fun consumeToast() {
    _toastMessage.value = null
  }

  private fun currentSettings(): UserSettings {
    return (settingsState.value as? UiState.Success)?.data ?: UserSettings()
  }

  fun addTransaction(
    type: String,
    date: String,
    category: String,
    rawAmount: Double,
    note: String,
    onResult: (String?) -> Unit,
  ) {
    val rounded = (rawAmount * 100.0).roundToLong() / 100.0
    if (date.isBlank() || rounded <= 0.0) {
      onResult("Please enter a valid date and an amount above 0.")
      return
    }
    if (category.isBlank()) {
      onResult("Please choose a category first.")
      return
    }
    viewModelScope.launch {
      val res = repository.addTransaction(type, date, category, rounded, note)
      if (res.isSuccess) {
        val startDay = currentSettings().cycleStartDay
        val targetCycle = CycleMath.cycleKeyForDate(date, startDay)
        if (targetCycle != CycleMath.currentCycleKey(startDay)) {
          cycleManuallySelected = true
        }
        _selectedCycleKey.value = targetCycle
        val day = _selectedDayIso.value
        if (day != null && day != date) _selectedDayIso.value = null
        onResult(null)
      } else {
        onResult("Couldn't save that entry. Please try again.")
      }
    }
  }

  fun deleteTransaction(id: String) {
    viewModelScope.launch {
      val res = repository.deleteTransaction(id)
      if (res.isFailure) showToast("Couldn't delete entry.")
    }
  }

  fun saveOpeningAndCurrency(openingBalance: Double, currencySymbol: String) {
    val cleanCur = currencySymbol.trim().ifEmpty { "৳" }.take(8)
    val updated = currentSettings().copy(
      openingBalance = openingBalance,
      currencySymbol = cleanCur,
    )
    viewModelScope.launch {
      val res = repository.saveSettings(updated)
      if (res.isSuccess) showToast("Saved") else showToast("Couldn't save settings.")
    }
  }

  fun saveTheme(themeId: String, customBgHex: String? = null, customAccHex: String? = null) {
    val cur = currentSettings()
    val bg = customBgHex ?: cur.customBgHex
    val acc = customAccHex ?: cur.customAccHex
    viewModelScope.launch {
      localPrefs.saveLocalTheme(themeId, bg, acc)
      repository.saveSettings(
        cur.copy(
          themeId = themeId,
          customBgHex = bg,
          customAccHex = acc,
        )
      )
    }
  }

  fun saveCycleStartDay(startDay: Int) {
    val clamped = startDay.coerceIn(1, 31)
    val cur = currentSettings()
    if (cur.cycleStartDay == clamped) return
    cycleManuallySelected = false
    _selectedCycleKey.value = CycleMath.currentCycleKey(clamped)
    val day = _selectedDayIso.value
    if (day != null && CycleMath.cycleKeyForDate(day, clamped) != _selectedCycleKey.value) {
      _selectedDayIso.value = null
    }
    viewModelScope.launch {
      val res = repository.saveSettings(cur.copy(cycleStartDay = clamped))
      if (res.isSuccess) {
        showToast("Cycle updated: ${CycleMath.cycleShortRangeLabel(clamped)}")
      } else {
        showToast("Couldn't save cycle.")
      }
    }
  }

  fun addCategory(type: String, rawName: String): String? {
    val clean = rawName.trim().replace(Regex("\\s+"), " ").take(30)
    if (clean.isEmpty()) return "Please type a category name."
    val cur = currentSettings()
    val list = if (type == "inc") cur.incomeCategories else cur.expenseCategories
    if (list.any { it.equals(clean, ignoreCase = true) }) {
      return "That category already exists."
    }
    if (list.size >= 50) return "Maximum 50 categories reached."
    val newList = list + clean
    val updated = if (type == "inc") cur.copy(incomeCategories = newList) else cur.copy(expenseCategories = newList)
    viewModelScope.launch {
      val res = repository.saveSettings(updated)
      if (res.isFailure) showToast("Couldn't save category.")
    }
    return null
  }

  fun renameCategory(type: String, oldName: String, rawNewName: String): String? {
    val clean = rawNewName.trim().replace(Regex("\\s+"), " ").take(30)
    if (clean.isEmpty()) return "Category name cannot be empty."
    if (clean == oldName) return null
    val cur = currentSettings()
    val list = if (type == "inc") cur.incomeCategories else cur.expenseCategories
    if (list.any { it != oldName && it.equals(clean, ignoreCase = true) }) {
      return "That category already exists."
    }
    val newList = list.map { if (it == oldName) clean else it }
    val updated = if (type == "inc") cur.copy(incomeCategories = newList) else cur.copy(expenseCategories = newList)
    viewModelScope.launch {
      val res = repository.renameCategoryAndTransactions(type, oldName, clean, updated)
      if (res.isFailure) showToast("Couldn't rename category.")
    }
    return null
  }

  fun deleteCategory(type: String, name: String): String? {
    val cur = currentSettings()
    val list = if (type == "inc") cur.incomeCategories else cur.expenseCategories
    if (list.size <= 1) return "Keep at least one category."
    val newList = list.filter { it != name }.ifEmpty {
      if (type == "inc") DefaultCategories.income else DefaultCategories.expense
    }
    val updated = if (type == "inc") cur.copy(incomeCategories = newList) else cur.copy(expenseCategories = newList)
    viewModelScope.launch {
      val res = repository.saveSettings(updated)
      if (res.isFailure) showToast("Couldn't delete category.")
    }
    return null
  }

  fun createNote(noteType: String, onCreated: (String) -> Unit = {}) {
    viewModelScope.launch {
      val res = repository.createNote(noteType)
      res.onSuccess { onCreated(it) }.onFailure { showToast("Couldn't create note.") }
    }
  }

  fun updateNoteDebounced(note: KeepNote, immediate: Boolean = false) {
    noteSaveJobs[note.id]?.cancel()
    noteSaveJobs[note.id] = viewModelScope.launch {
      if (!immediate) delay(380L)
      val res = repository.updateNote(note)
      if (res.isFailure) showToast("Couldn't save note.")
    }
  }

  fun deleteNote(noteId: String) {
    noteSaveJobs[noteId]?.cancel()
    viewModelScope.launch {
      val res = repository.deleteNote(noteId)
      if (res.isFailure) showToast("Couldn't delete note.")
    }
  }

  fun saveProfileDebounced(profile: ContactProfile, immediate: Boolean = false) {
    profileSaveJob?.cancel()
    profileSaveJob = viewModelScope.launch {
      if (!immediate) delay(400L)
      val res = repository.saveProfile(profile)
      if (res.isFailure) showToast("Couldn't save profile.")
    }
  }

  fun setFabOnRight(onRight: Boolean) {
    viewModelScope.launch { localPrefs.setFabOnRight(onRight) }
  }

  fun setReopenScreenMode(mode: ReopenScreenMode) {
    viewModelScope.launch {
      localPrefs.setReopenScreenMode(mode)
      showToast("Reopen screen: ${mode.label}")
    }
  }

  fun saveLastScreen(tab: String, overlay: String) {
    viewModelScope.launch { localPrefs.saveLastScreen(tab, overlay) }
  }

  fun resetAllData(onComplete: () -> Unit) {
    noteSaveJobs.values.forEach { it.cancel() }
    noteSaveJobs.clear()
    profileSaveJob?.cancel()
    profileSaveJob = null
    viewModelScope.launch {
      val res = repository.resetAllData()
      if (res.isSuccess) {
        localPrefs.clearAllPreferences()
        _isLocked.value = false
        cycleManuallySelected = false
        _selectedCycleKey.value = CycleMath.currentCycleKey()
        _selectedDayIso.value = null
        _initialScreen.value = "HOME" to "NONE"
        _resetToHomeOnReopen.value = false
        backgroundedAtMs = 0L
        showToast("App reset to fresh install")
        onComplete()
      } else {
        showToast("Couldn't reset app data.")
      }
    }
  }

  suspend fun verifyCurrentSecret(candidate: String): Boolean {
    return localPrefs.verifySecret(candidate, lockSettings.value)
  }

  fun setAppLock(mode: LockMode, secret: String, keepBiometric: Boolean) {
    viewModelScope.launch {
      localPrefs.setAppLock(mode, secret, keepBiometric)
      showToast(if (mode == LockMode.NONE) "App lock is off" else "App lock saved")
    }
  }

  fun toggleBiometric(enabled: Boolean) {
    viewModelScope.launch {
      localPrefs.setBiometricEnabled(enabled)
      showToast(if (enabled) "Biometric is on" else "Biometric is off")
    }
  }

  private companion object {
    const val TAG = "MainViewModel"
  }
}
