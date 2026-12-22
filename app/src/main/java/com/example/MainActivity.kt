package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.local.AppDatabase
import com.example.data.local.LocalPreferencesRepository
import com.example.data.local.OfflineExpenseRepository
import com.example.data.model.ContactProfile
import com.example.data.model.UserSettings
import com.example.ui.screens.CategoryScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LockOverlay
import com.example.ui.screens.NotesScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.ExpenseTrackerTheme
import com.example.ui.theme.LocalLedgerColors
import com.example.ui.viewmodel.MainViewModel
import com.example.ui.viewmodel.UiState

private enum class MainTab(val label: String) {
  HOME("Home"),
  CATEGORY("Category"),
  NOTES("Notes"),
}

private enum class ModalOverlay {
  NONE,
  PROFILE,
  SETTINGS,
}

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      OfflineExpenseTrackerRoot()
    }
  }
}

@Composable
private fun OfflineExpenseTrackerRoot() {
  val context = LocalContext.current
  val localPrefs = remember(context) { LocalPreferencesRepository(context.applicationContext) }
  val cachedTheme by localPrefs.localThemeConfig.collectAsStateWithLifecycle(
    initialValue = Triple("auto", "#F5F4EF", "#1F5F4A")
  )

  val viewModel: MainViewModel = viewModel(
    factory = viewModelFactory {
      initializer {
        val app = checkNotNull(this[APPLICATION_KEY]) { "APPLICATION_KEY missing" }
        val db = AppDatabase.getInstance(app)
        MainViewModel(
          repository = OfflineExpenseRepository(db.expenseDao()),
          localPrefs = LocalPreferencesRepository(app),
        )
      }
    },
  )

  val lifecycleOwner = LocalLifecycleOwner.current
  DisposableEffect(lifecycleOwner, viewModel) {
    val observer = LifecycleEventObserver { _, event ->
      when (event) {
        Lifecycle.Event.ON_STOP -> viewModel.onAppBackgrounded()
        Lifecycle.Event.ON_START -> viewModel.onAppForegrounded()
        else -> Unit
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  val settingsState by viewModel.settingsState.collectAsStateWithLifecycle()
  val transactionsState by viewModel.transactionsState.collectAsStateWithLifecycle()
  val notesState by viewModel.notesState.collectAsStateWithLifecycle()
  val profileState by viewModel.profileState.collectAsStateWithLifecycle()
  val lockSettings by viewModel.lockSettings.collectAsStateWithLifecycle()
  val isLocked by viewModel.isLocked.collectAsStateWithLifecycle()
  val lockReady by viewModel.lockReady.collectAsStateWithLifecycle()
  val reopenScreenMode by viewModel.reopenScreenMode.collectAsStateWithLifecycle()
  val initialScreen by viewModel.initialScreen.collectAsStateWithLifecycle()
  val resetToHomeOnReopen by viewModel.resetToHomeOnReopen.collectAsStateWithLifecycle()
  val fabOnRight by viewModel.fabOnRight.collectAsStateWithLifecycle()
  val selectedCycleKey by viewModel.selectedCycleKey.collectAsStateWithLifecycle()
  val selectedDayIso by viewModel.selectedDayIso.collectAsStateWithLifecycle()
  val toastMessage by viewModel.toastMessage.collectAsStateWithLifecycle()

  val resolvedSettings = (settingsState as? UiState.Success)?.data ?: UserSettings(
    themeId = cachedTheme.first,
    customBgHex = cachedTheme.second,
    customAccHex = cachedTheme.third,
  )

  ExpenseTrackerTheme(
    themeId = resolvedSettings.themeId,
    customBgHex = resolvedSettings.customBgHex,
    customAccHex = resolvedSettings.customAccHex,
  ) {
    val colors = LocalLedgerColors.current
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(toastMessage) {
      val msg = toastMessage
      if (msg != null) {
        snackbarHostState.showSnackbar(msg)
        viewModel.consumeToast()
      }
    }

    var currentTab by rememberSaveable { mutableStateOf(MainTab.HOME) }
    var activeOverlay by rememberSaveable { mutableStateOf(ModalOverlay.NONE) }
    var hasRestoredInitialScreen by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(lockReady) {
      if (lockReady && !hasRestoredInitialScreen) {
        val (savedTab, savedOverlay) = initialScreen
        currentTab = MainTab.entries.firstOrNull { it.name == savedTab } ?: MainTab.HOME
        activeOverlay = ModalOverlay.entries.firstOrNull { it.name == savedOverlay } ?: ModalOverlay.NONE
        hasRestoredInitialScreen = true
      }
    }

    LaunchedEffect(resetToHomeOnReopen) {
      if (resetToHomeOnReopen) {
        currentTab = MainTab.HOME
        activeOverlay = ModalOverlay.NONE
        viewModel.consumeResetToHomeOnReopen()
      }
    }

    LaunchedEffect(currentTab, activeOverlay, hasRestoredInitialScreen) {
      if (hasRestoredInitialScreen) {
        viewModel.saveLastScreen(currentTab.name, activeOverlay.name)
      }
    }

    Box(modifier = Modifier.fillMaxSize()) {
      if (!lockReady) {
        Surface(color = colors.bg, modifier = Modifier.fillMaxSize()) {
          LoadingPane()
        }
      } else {
        Scaffold(
          containerColor = colors.bg,
          contentWindowInsets = WindowInsets.navigationBars,
          topBar = {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Surface(
                shape = CircleShape,
                color = colors.card,
                border = BorderStroke(1.dp, colors.line),
                modifier = Modifier
                  .size(48.dp)
                  .clip(CircleShape)
                  .clickable { activeOverlay = ModalOverlay.PROFILE }
                  .testTag("contact_profile_button"),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(Icons.Rounded.Person, contentDescription = "Contact profile", tint = colors.ink, modifier = Modifier.size(20.dp))
                }
              }

              Text(
                text = "EXPENSE TRACKER",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = colors.mute,
              )

              Surface(
                shape = CircleShape,
                color = colors.card,
                border = BorderStroke(1.dp, colors.line),
                modifier = Modifier
                  .size(48.dp)
                  .clip(CircleShape)
                  .clickable { activeOverlay = ModalOverlay.SETTINGS }
                  .testTag("settings_gear_button"),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(Icons.Rounded.Settings, contentDescription = "Settings", tint = colors.ink, modifier = Modifier.size(20.dp))
                }
              }
            }
          },
        bottomBar = {
          Surface(
            color = colors.card,
            border = BorderStroke(1.dp, colors.line),
          ) {
            NavigationBar(
              containerColor = colors.card,
              tonalElevation = 0.dp,
            ) {
              MainTab.entries.forEach { tab ->
                val selected = currentTab == tab
                val icon = when (tab) {
                  MainTab.HOME -> if (selected) Icons.Filled.Home else Icons.Outlined.Home
                  MainTab.CATEGORY -> if (selected) Icons.Filled.Category else Icons.Outlined.Category
                  MainTab.NOTES -> if (selected) Icons.Filled.EditNote else Icons.Outlined.EditNote
                }
                NavigationBarItem(
                  selected = selected,
                  onClick = { currentTab = tab },
                  icon = { Icon(icon, contentDescription = tab.label) },
                  label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                  colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = colors.acc,
                    selectedTextColor = colors.acc,
                    indicatorColor = colors.acc.copy(alpha = 0.14f),
                    unselectedIconColor = colors.mute,
                    unselectedTextColor = colors.mute,
                  ),
                  modifier = Modifier.testTag("tab_${tab.name.lowercase()}"),
                )
              }
            }
          }
        },
      ) { innerPadding ->
        Box(
          modifier = Modifier
            .fillMaxSize()
            .padding(innerPadding),
        ) {
          when (currentTab) {
            MainTab.HOME -> {
              when (val txState = transactionsState) {
                is UiState.Loading -> LoadingPane()
                is UiState.Error -> ErrorPane(txState.message)
                is UiState.Success -> {
                  HomeScreen(
                    settings = resolvedSettings,
                    transactions = txState.data,
                    selectedCycleKey = selectedCycleKey,
                    selectedDayIso = selectedDayIso,
                    onSelectCycle = viewModel::selectCycle,
                    onShiftCycle = viewModel::shiftCycle,
                    onToggleDay = viewModel::toggleDayFilter,
                    onClearDay = viewModel::clearDayFilter,
                    onAddTransaction = viewModel::addTransaction,
                    onDeleteTransaction = viewModel::deleteTransaction,
                  )
                }
              }
            }

            MainTab.CATEGORY -> {
              when (val stState = settingsState) {
                is UiState.Loading -> LoadingPane()
                is UiState.Error -> ErrorPane(stState.message)
                is UiState.Success -> {
                  CategoryScreen(
                    settings = stState.data,
                    onSaveOpeningAndCurrency = viewModel::saveOpeningAndCurrency,
                    onAddCategory = viewModel::addCategory,
                    onRenameCategory = viewModel::renameCategory,
                    onDeleteCategory = viewModel::deleteCategory,
                  )
                }
              }
            }

            MainTab.NOTES -> {
              when (val nState = notesState) {
                is UiState.Loading -> LoadingPane()
                is UiState.Error -> ErrorPane(nState.message)
                is UiState.Success -> {
                  NotesScreen(
                    notes = nState.data,
                    fabOnRight = fabOnRight,
                    onSetFabOnRight = viewModel::setFabOnRight,
                    onCreateNote = { type -> viewModel.createNote(type) },
                    onUpdateNote = viewModel::updateNoteDebounced,
                    onDeleteNote = viewModel::deleteNote,
                    onShowToast = viewModel::showToast,
                  )
                }
              }
            }
          }
        }
      }

        // Full-screen Overlays (Contact & Profile, Settings)
        when (activeOverlay) {
          ModalOverlay.PROFILE -> {
            val profileLoaded = profileState is UiState.Success
            val profile = (profileState as? UiState.Success)?.data ?: ContactProfile()
            ProfileScreen(
              profile = profile,
              profileLoaded = profileLoaded,
              onSaveProfile = viewModel::saveProfileDebounced,
              onShowToast = viewModel::showToast,
              onBack = { activeOverlay = ModalOverlay.NONE },
            )
          }

          ModalOverlay.SETTINGS -> {
            val allTx = (transactionsState as? UiState.Success)?.data ?: emptyList()
            val allNotes = (notesState as? UiState.Success)?.data ?: emptyList()
            val curProfile = (profileState as? UiState.Success)?.data ?: ContactProfile()
            SettingsScreen(
              userSettings = resolvedSettings,
              lockSettings = lockSettings,
              reopenScreenMode = reopenScreenMode,
              transactions = allTx,
              notes = allNotes,
              profile = curProfile,
              onSaveCycleStartDay = viewModel::saveCycleStartDay,
              onSaveTheme = viewModel::saveTheme,
              onSetReopenScreenMode = viewModel::setReopenScreenMode,
              onResetAllData = { onComplete ->
                viewModel.resetAllData {
                  onComplete()
                  currentTab = MainTab.HOME
                  activeOverlay = ModalOverlay.NONE
                }
              },
              onVerifyCurrentSecret = viewModel::verifyCurrentSecret,
              onSetAppLock = viewModel::setAppLock,
              onToggleBiometric = viewModel::toggleBiometric,
              onShowToast = viewModel::showToast,
              onBack = { activeOverlay = ModalOverlay.NONE },
            )
          }

          ModalOverlay.NONE -> Unit
        }

        // Global SnackbarHost above tabs and overlays
        SnackbarHost(
          hostState = snackbarHostState,
          modifier = Modifier
            .align(Alignment.BottomCenter)
            .navigationBarsPadding()
            .padding(bottom = if (activeOverlay == ModalOverlay.NONE) 88.dp else 16.dp),
        )

        // App Lock Overlay
        if (isLocked) {
          LockOverlay(
            lockSettings = lockSettings,
            onTryUnlock = viewModel::tryUnlock,
            onBiometricUnlocked = viewModel::unlockWithBiometric,
          )
        }
      }
    }
  }
}

@Composable
private fun LoadingPane() {
  val colors = LocalLedgerColors.current
  Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
    CircularProgressIndicator(color = colors.acc)
  }
}

@Composable
private fun ErrorPane(message: String) {
  val colors = LocalLedgerColors.current
  Box(
    modifier = Modifier
      .fillMaxSize()
      .padding(24.dp),
    contentAlignment = Alignment.Center,
  ) {
    Surface(
      shape = RoundedCornerShape(16.dp),
      color = colors.exp.copy(alpha = 0.1f),
      border = BorderStroke(1.dp, colors.exp.copy(alpha = 0.3f)),
    ) {
      Column(
        modifier = Modifier.padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Text("Storage issue", style = MaterialTheme.typography.titleMedium, color = colors.exp)
        Text(message, style = MaterialTheme.typography.bodyMedium, color = colors.ink, textAlign = TextAlign.Center)
      }
    }
  }
}
