// Co-authored-by: Claude Sonnet 5.5
package com.android.sample.ui.settings

import com.android.sample.model.auth.AuthRepository
import com.android.sample.model.auth.UserAccount
import com.android.sample.model.profile.ImageCompressor
import com.android.sample.model.profile.ProfilePictureRepository
import com.android.sample.model.profile.ProfileRepository
import com.android.sample.model.profile.UserProfile
import com.android.sample.model.settings.AppSettings
import com.android.sample.model.settings.AppSettingsRepository
import com.android.sample.model.settings.InMemoryAppSettingsRepository
import com.android.sample.model.settings.ThemeMode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.mockito.kotlin.doSuspendableAnswer
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

/**
 * Unit tests for the app settings part of [SettingsViewModel]: the settings and the Google email
 * exposed in [SettingsUiState], and the callbacks that update each setting.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelAppSettingsTest {

  private val testDispatcher = UnconfinedTestDispatcher()
  private val currentUser = MutableStateFlow<UserAccount?>(null)
  private val repository = InMemoryAppSettingsRepository()
  private lateinit var authRepository: AuthRepository
  private lateinit var profileRepository: ProfileRepository

  @Before
  fun setUp() {
    Dispatchers.setMain(testDispatcher)
    authRepository = mock()
    profileRepository = mock()
    whenever(authRepository.currentUser).thenReturn(currentUser)
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  private fun createViewModel(settings: AppSettingsRepository = repository) =
      SettingsViewModel(
          authRepository,
          profileRepository,
          mock<ProfilePictureRepository>(),
          mock<ImageCompressor>(),
          appSettingsRepository = settings,
      )

  // ---------------------------------------------------------------------------
  // Exposed settings
  // ---------------------------------------------------------------------------

  @Test
  fun exposesTheDefaultSettingsInitially() {
    assertEquals(AppSettings(), createViewModel().uiState.value.appSettings)
  }

  @Test
  fun exposesTheSettingsAlreadyStoredInTheRepository() {
    val stored =
        AppSettings(
            themeMode = ThemeMode.DARK,
            notificationsEnabled = false,
            reminderLeadMinutes = 15,
            timerSoundEnabled = false,
            timerVibrationEnabled = false,
        )

    val viewModel = createViewModel(InMemoryAppSettingsRepository(stored))

    assertEquals(stored, viewModel.uiState.value.appSettings)
  }

  @Test
  fun settingsChangedInTheRepositoryReachTheUiState() {
    val viewModel = createViewModel()

    repository.setThemeMode(ThemeMode.LIGHT)

    assertEquals(ThemeMode.LIGHT, viewModel.uiState.value.appSettings.themeMode)
  }

  @Test
  fun worksWithoutAnInjectedRepository() {
    val viewModel =
        SettingsViewModel(
            authRepository,
            profileRepository,
            mock<ProfilePictureRepository>(),
            mock<ImageCompressor>(),
        )

    viewModel.onThemeModeChange(ThemeMode.DARK)

    assertEquals(ThemeMode.DARK, viewModel.uiState.value.appSettings.themeMode)
  }

  // ---------------------------------------------------------------------------
  // Update callbacks
  // ---------------------------------------------------------------------------

  @Test
  fun onThemeModeChangeSavesTheModeAndUpdatesTheState() {
    val viewModel = createViewModel()

    viewModel.onThemeModeChange(ThemeMode.DARK)

    assertEquals(ThemeMode.DARK, repository.settings.value.themeMode)
    assertEquals(ThemeMode.DARK, viewModel.uiState.value.appSettings.themeMode)
  }

  @Test
  fun onNotificationsEnabledChangeSavesTheSwitchAndUpdatesTheState() {
    val viewModel = createViewModel()

    viewModel.onNotificationsEnabledChange(false)

    assertFalse(repository.settings.value.notificationsEnabled)
    assertFalse(viewModel.uiState.value.appSettings.notificationsEnabled)
  }

  @Test
  fun onReminderLeadMinutesChangeSavesTheLeadTimeAndUpdatesTheState() {
    val viewModel = createViewModel()

    viewModel.onReminderLeadMinutesChange(5)

    assertEquals(5, repository.settings.value.reminderLeadMinutes)
    assertEquals(5, viewModel.uiState.value.appSettings.reminderLeadMinutes)
  }

  @Test
  fun onTimerSoundEnabledChangeSavesTheSwitchAndUpdatesTheState() {
    val viewModel = createViewModel()

    viewModel.onTimerSoundEnabledChange(false)

    assertFalse(repository.settings.value.timerSoundEnabled)
    assertFalse(viewModel.uiState.value.appSettings.timerSoundEnabled)
  }

  @Test
  fun onTimerVibrationEnabledChangeSavesTheSwitchAndUpdatesTheState() {
    val viewModel = createViewModel()

    viewModel.onTimerVibrationEnabledChange(false)

    assertFalse(repository.settings.value.timerVibrationEnabled)
    assertFalse(viewModel.uiState.value.appSettings.timerVibrationEnabled)
  }

  @Test
  fun changingOneSettingKeepsTheOthers() {
    val viewModel = createViewModel()

    viewModel.onThemeModeChange(ThemeMode.DARK)
    viewModel.onReminderLeadMinutesChange(15)

    assertEquals(
        AppSettings(themeMode = ThemeMode.DARK, reminderLeadMinutes = 15),
        viewModel.uiState.value.appSettings,
    )
  }

  // ---------------------------------------------------------------------------
  // Google email
  // ---------------------------------------------------------------------------

  @Test
  fun signedOutUserHasNoEmail() {
    currentUser.value = null

    val viewModel = createViewModel()

    assertNull(viewModel.uiState.value.email)
    assertFalse(viewModel.uiState.value.isLoading)
  }

  @Test
  fun signedInUserEmailIsExposed() = runTest {
    whenever(profileRepository.getProfile(USER_ID)).thenReturn(Result.success(null))
    currentUser.value = UserAccount(USER_ID, EMAIL, "Alice", null)

    val viewModel = createViewModel()

    assertEquals(EMAIL, viewModel.uiState.value.email)
  }

  @Test
  fun signedInUserWithoutEmailHasNoEmail() = runTest {
    whenever(profileRepository.getProfile(USER_ID)).thenReturn(Result.success(null))
    currentUser.value = UserAccount(USER_ID, null, "Alice", null)

    val viewModel = createViewModel()

    assertNull(viewModel.uiState.value.email)
  }

  @Test
  fun emailFollowsTheAccountAndDisappearsAtSignOut() = runTest {
    whenever(profileRepository.getProfile(USER_ID)).thenReturn(Result.success(null))
    whenever(profileRepository.getProfile(OTHER_USER_ID)).thenReturn(Result.success(null))
    currentUser.value = UserAccount(USER_ID, EMAIL, "Alice", null)
    val viewModel = createViewModel()

    currentUser.value = UserAccount(OTHER_USER_ID, OTHER_EMAIL, "Bob", null)
    assertEquals(OTHER_EMAIL, viewModel.uiState.value.email)

    currentUser.value = null
    assertNull(viewModel.uiState.value.email)
  }

  /** Shows the new account's email without waiting for its profile lookup. */
  @Test
  fun emailUpdatesWhileTheNewAccountProfileIsLoading() = runTest {
    whenever(profileRepository.getProfile(USER_ID)).thenReturn(Result.success(null))
    val pendingProfile = CompletableDeferred<Result<UserProfile?>>()
    whenever(profileRepository.getProfile(OTHER_USER_ID)).doSuspendableAnswer {
      pendingProfile.await()
    }
    currentUser.value = UserAccount(USER_ID, EMAIL, "Alice", null)
    val viewModel = createViewModel()

    currentUser.value = UserAccount(OTHER_USER_ID, OTHER_EMAIL, "Bob", null)

    assertEquals(OTHER_EMAIL, viewModel.uiState.value.email)

    pendingProfile.complete(Result.success(null))
  }

  /** Keeps the auth email visible if loading the profile throws. */
  @Test
  fun emailRemainsAvailableWhenProfileLookupThrows() = runTest {
    whenever(profileRepository.getProfile(USER_ID)).doSuspendableAnswer {
      throw IllegalStateException("Profile lookup failed")
    }
    currentUser.value = UserAccount(USER_ID, EMAIL, "Alice", null)

    val viewModel = createViewModel()

    assertEquals(EMAIL, viewModel.uiState.value.email)
    assertEquals(SettingsError.LOAD_PROFILE_FAILED, viewModel.uiState.value.error)
  }

  @Test
  fun signOutKeepsTheAppSettings() = runTest {
    whenever(profileRepository.getProfile(USER_ID)).thenReturn(Result.success(null))
    currentUser.value = UserAccount(USER_ID, EMAIL, "Alice", null)
    val viewModel = createViewModel()
    viewModel.onThemeModeChange(ThemeMode.DARK)
    viewModel.onTimerSoundEnabledChange(false)

    currentUser.value = null

    assertEquals(
        AppSettings(themeMode = ThemeMode.DARK, timerSoundEnabled = false),
        viewModel.uiState.value.appSettings,
    )
  }

  // ---------------------------------------------------------------------------
  // Factory
  // ---------------------------------------------------------------------------

  @Test
  fun factoryPassesTheRepositoryToTheViewModel() {
    val factory =
        SettingsViewModelFactory(
            authRepository,
            profileRepository,
            mock<ProfilePictureRepository>(),
            mock<ImageCompressor>(),
            appSettingsRepository = repository,
        )

    val viewModel = factory.create(SettingsViewModel::class.java)
    viewModel.onTimerSoundEnabledChange(false)

    assertFalse(repository.settings.value.timerSoundEnabled)
  }

  private companion object {
    const val USER_ID = "user-1"
    const val OTHER_USER_ID = "user-2"
    const val EMAIL = "alice@example.com"
    const val OTHER_EMAIL = "bob@example.com"
  }
}
