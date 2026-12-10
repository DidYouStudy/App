// Co-authored-by: GitHub Copilot
// Co-authored-by: Claude Sonnet 5.5
// Co-authored-by: Claude Opus 5.5
// Co-authored-by: Gemini AI Agent
package com.android.sample.ui.app

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.android.sample.model.auth.AuthRepository
import com.android.sample.model.auth.AuthRepositoryProvider
import com.android.sample.model.notification.SessionNotificationResync
import com.android.sample.model.preferences.OnboardingStore
import com.android.sample.model.preferences.OnboardingStoreProvider
import com.android.sample.model.preferences.PreferencesRepository
import com.android.sample.model.preferences.PreferencesRepositoryProvider
import com.android.sample.model.settings.AppSettingsRepository
import com.android.sample.model.settings.AppSettingsRepositoryProvider
import com.android.sample.ui.navigation.Screen
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

sealed interface AppUiState {
  data object Loading : AppUiState

  data object SignIn : AppUiState

  data object LogOut : AppUiState

  data object FirstTimeSignIn : AppUiState

  data object Dashboard : AppUiState

  data class Error(val message: String) : AppUiState
}

/**
 * Owns app-wide authentication state and the first authenticated destination.
 *
 * @param notificationResync rebuilds the session notifications at each sign-in and sign-out; null
 *   leaves them untouched.
 * @param appSettingsRepository whose reminder lead time, when it changes, rebuilds the session
 *   notifications through [notificationResync]; null leaves them untouched.
 */
class AppViewModel(
    private val authRepository: AuthRepository,
    private val preferencesRepository: PreferencesRepository,
    private val onboardingStore: OnboardingStore = OnboardingStoreProvider.getStore(),
    private val notificationResync: SessionNotificationResync? = null,
    private val appSettingsRepository: AppSettingsRepository? = null,
) : ViewModel() {
  companion object {
    private const val SIGN_IN_TIMEOUT_MILLIS = 10_000L
    private const val SIGN_IN_TIMEOUT_MESSAGE = "Timed out waiting for signed-in user"

    /**
     * Resolves the initial start destination for NavHost given a candidate [startDestination] and
     * the current [appState].
     */
    fun resolveStartDestination(startDestination: Screen?, appState: AppUiState): Screen? =
        startDestination
            ?: when (appState) {
              AppUiState.Dashboard -> Screen.Dashboard
              AppUiState.FirstTimeSignIn,
              is AppUiState.Error -> Screen.Preferences
              AppUiState.SignIn,
              AppUiState.LogOut -> Screen.Auth
              else -> null
            }
  }

  private val mutableUiState = MutableStateFlow<AppUiState>(AppUiState.Loading)
  val uiState: StateFlow<AppUiState> = mutableUiState.asStateFlow()
  private var hadSignedInUser = false

  /**
   * Initial start destination for NavHost.
   *
   * Authenticated users who have completed onboarding start on [Screen.Dashboard]. Authenticated
   * users who have explicitly not completed onboarding start directly on [Screen.Preferences].
   * Unauthenticated users start on [Screen.Auth]. When authenticated but the onboarding completion
   * status is unknown (missing local flag), returns null so UI can display a loading state until
   * preferences are fetched.
   */
  val startDestination: Screen? =
      when {
        !authRepository.isAuthenticated -> Screen.Auth
        else ->
            when (authRepository.currentUserId?.let(onboardingStore::hasCompletedOnboarding)) {
              true -> Screen.Dashboard
              false -> Screen.Preferences
              null -> null
            }
      }

  /**
   * Resolves the initial start destination for the application NavHost.
   *
   * If [startDestination] is already known, it is returned immediately. Otherwise, the destination
   * is resolved from the given [appState] once determined.
   */
  fun resolveStartDestination(appState: AppUiState = uiState.value): Screen? =
      resolveStartDestination(startDestination, appState)

  init {
    viewModelScope.launch {
      authRepository.currentUser.collect { user ->
        if (user == null) {
          mutableUiState.value = if (hadSignedInUser) AppUiState.LogOut else AppUiState.SignIn
        } else {
          hadSignedInUser = true
          loadDestination(user.uid)
        }
      }
    }
    notificationResync?.let { resync ->
      // Separate from the collector above, so that neither waits for the other's reads.
      viewModelScope.launch { authRepository.currentUser.collect { resync.resync() } }
      appSettingsRepository?.let { settings ->
        viewModelScope.launch {
          // The value at start is skipped: the sign-in collector already resyncs then.
          settings.settings
              .map { it.reminderLeadMinutes }
              .distinctUntilChanged()
              .drop(1)
              .collect { resync.resync() }
        }
      }
    }
  }

  /**
   * Moves to the dashboard after PreferencesViewModel confirms the first-time (onboarding) save.
   * Not called when a returning user edits preferences from Settings: they are already in
   * [AppUiState.Dashboard].
   */
  fun onPreferencesSaved() {
    mutableUiState.value = AppUiState.Dashboard
  }

  /** Re-evaluates the destination after SignInRoute reports a successful sign-in. */
  fun onSignedIn(onDestinationReady: (Screen) -> Unit = {}) {
    mutableUiState.value = AppUiState.Loading
    viewModelScope.launch {
      val user =
          withTimeoutOrNull(SIGN_IN_TIMEOUT_MILLIS.milliseconds) {
            authRepository.currentUser.first { it != null }
          }
      if (user == null) {
        mutableUiState.value = AppUiState.Error(SIGN_IN_TIMEOUT_MESSAGE)
        onDestinationReady(Screen.Auth)
        return@launch
      }
      loadDestination(user.uid)
      when (mutableUiState.value) {
        AppUiState.FirstTimeSignIn -> onDestinationReady(Screen.Preferences)
        AppUiState.Dashboard -> onDestinationReady(Screen.Dashboard)
        else -> Unit
      }
    }
  }

  /**
   * Allows only destinations valid for the current app authentication state.
   *
   * A returning user ([AppUiState.Dashboard]) may open [Screen.Preferences] from Settings to edit
   * their saved preferences; only [Screen.Auth] stays off-limits once signed in.
   */
  fun canNavigateTo(screen: Screen): Boolean =
      when (val state = mutableUiState.value) {
        AppUiState.Loading -> false
        is AppUiState.Error -> screen == Screen.Auth
        AppUiState.SignIn,
        AppUiState.LogOut -> screen == Screen.Auth
        AppUiState.FirstTimeSignIn -> screen == Screen.Preferences
        AppUiState.Dashboard -> screen != Screen.Auth
      }

  private suspend fun loadDestination(userId: String) {
    preferencesRepository
        .getPreferences(userId)
        .onSuccess { preferences ->
          if (preferences != null) {
            onboardingStore.setCompletedOnboarding(userId, true)
            mutableUiState.value = AppUiState.Dashboard
          } else {
            onboardingStore.setCompletedOnboarding(userId, false)
            mutableUiState.value = AppUiState.FirstTimeSignIn
          }
        }
        .onFailure { exception ->
          mutableUiState.value =
              AppUiState.Error(exception.localizedMessage ?: "Failed to load preferences")
        }
  }
}

/** Creates [AppViewModel] instances with repository contracts. */
class AppViewModelFactory(
    private val authRepository: AuthRepository,
    private val preferencesRepository: PreferencesRepository,
    private val onboardingStore: OnboardingStore? = null,
    private val appSettingsRepository: AppSettingsRepository? = null,
) : ViewModelProvider.Factory {
  override fun <T : ViewModel> create(modelClass: Class<T>): T {
    require(modelClass == AppViewModel::class.java) { "Unsupported ViewModel: ${modelClass.name}" }
    @Suppress("UNCHECKED_CAST")
    return AppViewModel(
        authRepository,
        preferencesRepository,
        onboardingStore ?: OnboardingStoreProvider.getStore(),
        SessionNotificationResync(authRepository, preferences = preferencesRepository),
        appSettingsRepository,
    )
        as T
  }
}

/** Returns the application ViewModel backed by the application's repositories. */
@Composable
fun appViewModel(): AppViewModel {
  val context = LocalContext.current
  return viewModel(
      factory =
          AppViewModelFactory(
              AuthRepositoryProvider.getRepository(context),
              PreferencesRepositoryProvider.getRepository(),
              OnboardingStoreProvider.getStore(context),
              AppSettingsRepositoryProvider.getRepository(context),
          )
  )
}
