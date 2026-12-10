// Co-authored-by: Gemini AI Agent
// Co-authored-by: Claude Code
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.sample

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.sample.model.auth.AuthRepository
import com.android.sample.model.auth.AuthRepositoryProvider
import com.android.sample.model.auth.UserAccount
import com.android.sample.model.event.EventsRepositoryProvider
import com.android.sample.model.event.InMemoryEventsRepository
import com.android.sample.model.groupsession.GroupSessionsRepositoryProvider
import com.android.sample.model.groupsession.InMemoryGroupSessionsRepository
import com.android.sample.model.notification.EventSavedSignal
import com.android.sample.model.preferences.OnboardingStore
import com.android.sample.model.preferences.OnboardingStoreProvider
import com.android.sample.model.preferences.PreferencesRepository
import com.android.sample.model.preferences.PreferencesRepositoryProvider
import com.android.sample.model.preferences.UserPreferences
import com.android.sample.model.profile.ProfilePictureRepository
import com.android.sample.model.profile.ProfilePictureRepositoryProvider
import com.android.sample.model.profile.ProfileRepository
import com.android.sample.model.profile.ProfileRepositoryProvider
import com.android.sample.model.profile.UserProfile
import com.android.sample.model.studylog.InMemoryStudyLogRepository
import com.android.sample.model.studylog.StudyLogRepositoryProvider
import com.android.sample.model.subject.InMemoryTrackedSubjectRepository
import com.android.sample.model.subject.TrackedSubjectRepositoryProvider
import com.android.sample.ui.app.AppViewModel
import com.android.sample.ui.auth.SignInScreenTestTags
import com.android.sample.ui.navigation.NavigationTestTags
import com.android.sample.ui.notification.NotificationFirstSavePromptTestTags
import com.android.sample.ui.preferences.PreferencesScreenTestTags
import com.android.sample.ui.profile.ProfileButtonTestTags
import com.android.sample.ui.settings.SettingsScreenTestTags
import com.android.sample.ui.sharedComponents.FakeImageLoaderRule
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.mock
import org.robolectric.annotation.Config

/** Unit tests for [DidYouStudyApp] covering loading, destination resolution, and logout flow. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w411dp-h891dp")
class DidYouStudyAppTest {

  private companion object {
    const val PICTURE_URL = "https://example.com/ann.jpg"
    const val NEW_PICTURE_URL = "https://example.com/ann-new.jpg"
  }

  @get:Rule val composeRule = createAndroidComposeRule<ComponentActivity>()

  @get:Rule val imageLoader = FakeImageLoaderRule()

  private val profileRepository = FakeProfileRepository()

  @Before
  fun setUp() {
    // A signal left pending by an earlier test would show the reminders prompt over the app.
    EventSavedSignal.shared.clear()
    EventsRepositoryProvider.setRepository(InMemoryEventsRepository())
    GroupSessionsRepositoryProvider.setRepository(InMemoryGroupSessionsRepository())
    ProfileRepositoryProvider.setRepository(profileRepository)
    // Settings needs one, and the real one would start Cloud Storage.
    ProfilePictureRepositoryProvider.setRepository(mock<ProfilePictureRepository>())
    TrackedSubjectRepositoryProvider.setRepository(InMemoryTrackedSubjectRepository())
    StudyLogRepositoryProvider.setRepository(InMemoryStudyLogRepository())
  }

  @After
  fun tearDown() {
    AuthRepositoryProvider.setRepository(null)
    PreferencesRepositoryProvider.setRepository(null)
    ProfileRepositoryProvider.setRepository(null)
    ProfilePictureRepositoryProvider.setRepository(null)
    EventsRepositoryProvider.setRepository(null)
    GroupSessionsRepositoryProvider.setRepository(null)
    OnboardingStoreProvider.setStore(null)
    TrackedSubjectRepositoryProvider.setRepository(null)
    StudyLogRepositoryProvider.setRepository(null)
    EventSavedSignal.shared.clear()
  }

  /**
   * Verifies that when an authenticated user has an unknown onboarding state, [DidYouStudyApp]
   * displays the loading indicator while waiting for destination resolution.
   */
  @Test
  fun didYouStudyApp_showsLoadingSpinner_whenStartDestinationIsNull() {
    val user = UserAccount("loading-user", null, null, null)
    val auth = FakeAuthRepository(user)
    val preferencesDeferred = CompletableDeferred<Result<UserPreferences?>>()
    val preferences = DeferredPreferencesRepository(preferencesDeferred)
    val onboardingStore = FakeOnboardingStore()

    AuthRepositoryProvider.setRepository(auth)
    PreferencesRepositoryProvider.setRepository(preferences)
    OnboardingStoreProvider.setStore(onboardingStore)

    val viewModel = AppViewModel(auth, preferences, onboardingStore)

    composeRule.setContent { DidYouStudyApp(applicationViewModel = viewModel) }

    composeRule.onNodeWithTag(NavigationTestTags.LOADING_INDICATOR).assertIsDisplayed()
  }

  /**
   * Verifies that when preferences finish loading for a returning user, [DidYouStudyApp]
   * transitions from the loading spinner to the dashboard.
   */
  @Test
  fun didYouStudyApp_resolvesDestinationToDashboard_whenPreferencesLoaded() {
    val user = UserAccount("existing-user", null, null, null)
    val auth = FakeAuthRepository(user)
    val preferencesDeferred = CompletableDeferred<Result<UserPreferences?>>()
    val preferences = DeferredPreferencesRepository(preferencesDeferred)
    val onboardingStore = FakeOnboardingStore()

    AuthRepositoryProvider.setRepository(auth)
    PreferencesRepositoryProvider.setRepository(preferences)
    OnboardingStoreProvider.setStore(onboardingStore)

    val viewModel = AppViewModel(auth, preferences, onboardingStore)

    composeRule.setContent { DidYouStudyApp(applicationViewModel = viewModel) }

    composeRule.onNodeWithTag(NavigationTestTags.LOADING_INDICATOR).assertIsDisplayed()

    preferencesDeferred.complete(Result.success(UserPreferences(userId = user.uid)))

    composeRule.waitForIdle()

    composeRule.onNodeWithTag(NavigationTestTags.LOADING_INDICATOR).assertDoesNotExist()
    composeRule.onNodeWithTag(NavigationTestTags.BOTTOM_NAVIGATION_MENU).assertIsDisplayed()
  }

  /**
   * Verifies that when preferences finish loading and no preferences exist, [DidYouStudyApp]
   * resolves to the preferences onboarding screen.
   */
  @Test
  fun didYouStudyApp_resolvesDestinationToPreferences_whenNoPreferencesFound() {
    val user = UserAccount("new-user", null, null, null)
    val auth = FakeAuthRepository(user)
    val preferencesDeferred = CompletableDeferred<Result<UserPreferences?>>()
    val preferences = DeferredPreferencesRepository(preferencesDeferred)
    val onboardingStore = FakeOnboardingStore()

    AuthRepositoryProvider.setRepository(auth)
    PreferencesRepositoryProvider.setRepository(preferences)
    OnboardingStoreProvider.setStore(onboardingStore)

    val viewModel = AppViewModel(auth, preferences, onboardingStore)

    composeRule.setContent { DidYouStudyApp(applicationViewModel = viewModel) }

    composeRule.onNodeWithTag(NavigationTestTags.LOADING_INDICATOR).assertIsDisplayed()

    preferencesDeferred.complete(Result.success(null))

    composeRule.waitForIdle()

    composeRule.onNodeWithTag(NavigationTestTags.LOADING_INDICATOR).assertDoesNotExist()
    composeRule.onNodeWithTag(PreferencesScreenTestTags.PREFERENCE_SCREEN).assertIsDisplayed()
  }

  /**
   * Verifies that a save, here an import on the onboarding screen, offers the session reminders in
   * a dialog over the screen being shown.
   */
  @Test
  fun didYouStudyApp_saveDuringOnboarding_offersTheReminders() {
    val user = UserAccount("new-user", null, null, null)
    val auth = FakeAuthRepository(user)
    val preferences = DeferredPreferencesRepository(CompletableDeferred(Result.success(null)))
    val onboardingStore = FakeOnboardingStore()
    AuthRepositoryProvider.setRepository(auth)
    PreferencesRepositoryProvider.setRepository(preferences)
    OnboardingStoreProvider.setStore(onboardingStore)
    val viewModel = AppViewModel(auth, preferences, onboardingStore)
    composeRule.setContent { DidYouStudyApp(applicationViewModel = viewModel) }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag(PreferencesScreenTestTags.PREFERENCE_SCREEN).assertIsDisplayed()

    composeRule.runOnUiThread { EventSavedSignal.shared.create() }
    composeRule.waitForIdle()

    composeRule.onNodeWithTag(NotificationFirstSavePromptTestTags.DIALOG).assertIsDisplayed()
  }

  /**
   * Verifies that when the user logs out, [DidYouStudyApp] handles the logout state and navigates
   * to the authentication screen.
   */
  @Test
  fun didYouStudyApp_navigatesToAuth_onLogOut() {
    val user = UserAccount("logged-in-user", null, null, null)
    val auth = FakeAuthRepository(user)
    val preferences = DeferredPreferencesRepository()
    val onboardingStore = FakeOnboardingStore(mapOf(user.uid to true))

    AuthRepositoryProvider.setRepository(auth)
    PreferencesRepositoryProvider.setRepository(preferences)
    OnboardingStoreProvider.setStore(onboardingStore)

    val viewModel = AppViewModel(auth, preferences, onboardingStore)

    composeRule.setContent { DidYouStudyApp(applicationViewModel = viewModel) }

    composeRule.waitForIdle()
    composeRule.onNodeWithTag(NavigationTestTags.BOTTOM_NAVIGATION_MENU).assertIsDisplayed()

    runBlocking { auth.signOut() }

    composeRule.waitForIdle()
    composeRule.onNodeWithTag(SignInScreenTestTags.SCREEN).assertIsDisplayed()
  }

  /** The signed-in user's picture replaces the person icon in the Dashboard's profile button. */
  @Test
  fun didYouStudyApp_profileButtonShowsTheSignedInUsersPicture() {
    profileRepository.username = "Ann"
    profileRepository.pictureUrl = PICTURE_URL
    showDashboardOfReturningUser()

    composeRule.waitUntil {
      PICTURE_URL in imageLoader.requestedUrls &&
          composeRule
              .onAllNodesWithTag(ProfileButtonTestTags.PERSON_ICON, useUnmergedTree = true)
              .fetchSemanticsNodes()
              .isEmpty()
    }
  }

  /** A picture changed while the user is in Settings shows once they go back. */
  @Test
  fun didYouStudyApp_profileButtonShowsTheNewPictureAfterLeavingSettings() {
    profileRepository.username = "Ann"
    profileRepository.pictureUrl = PICTURE_URL
    showDashboardOfReturningUser()
    composeRule.waitUntil { PICTURE_URL in imageLoader.requestedUrls }

    composeRule.onNodeWithTag(ProfileButtonTestTags.PROFILE_BUTTON).performClick()
    composeRule.onNodeWithTag(SettingsScreenTestTags.SCREEN).assertIsDisplayed()
    profileRepository.pictureUrl = NEW_PICTURE_URL
    composeRule.waitForIdle()
    // Settings read the profile before the change, so only the profile button can ask for it.
    assertFalse(NEW_PICTURE_URL in imageLoader.requestedUrls)

    composeRule.onNodeWithTag(NavigationTestTags.GO_BACK_BUTTON).performClick()

    composeRule.waitUntil { NEW_PICTURE_URL in imageLoader.requestedUrls }
  }

  /** Moving between screens other than Settings does not read the profile again. */
  @Test
  fun didYouStudyApp_profileButtonKeepsItsPictureWhenSwitchingTabs() {
    profileRepository.username = "Ann"
    profileRepository.pictureUrl = PICTURE_URL
    showDashboardOfReturningUser()
    composeRule.waitUntil { PICTURE_URL in imageLoader.requestedUrls }

    // Any new read of the profile would now find this picture and request it.
    profileRepository.pictureUrl = NEW_PICTURE_URL
    composeRule.onNodeWithTag(NavigationTestTags.CALENDAR_TAB).performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag(NavigationTestTags.CALENDAR_TAB).assertIsSelected()
    composeRule.onNodeWithTag(NavigationTestTags.DASHBOARD_TAB).performClick()
    composeRule.waitForIdle()

    assertFalse(NEW_PICTURE_URL in imageLoader.requestedUrls)
  }

  /** Shows the app on the Dashboard for a user who has completed onboarding. */
  private fun showDashboardOfReturningUser() {
    val user = UserAccount("returning-user", null, null, null)
    val auth = FakeAuthRepository(user)
    val preferences = DeferredPreferencesRepository()
    val onboardingStore = FakeOnboardingStore(mapOf(user.uid to true))
    AuthRepositoryProvider.setRepository(auth)
    PreferencesRepositoryProvider.setRepository(preferences)
    OnboardingStoreProvider.setStore(onboardingStore)
    val viewModel = AppViewModel(auth, preferences, onboardingStore)

    composeRule.setContent { DidYouStudyApp(applicationViewModel = viewModel) }
  }

  /** In-memory [OnboardingStore] fake for controlling onboarding flags in tests. */
  private class FakeOnboardingStore(
      initialState: Map<String, Boolean> = emptyMap(),
  ) : OnboardingStore {
    private val state = initialState.toMutableMap()

    override fun hasCompletedOnboarding(userId: String): Boolean? = state[userId]

    override fun setCompletedOnboarding(userId: String, completed: Boolean) {
      state[userId] = completed
    }

    override fun clearOnboarding(userId: String) {
      state.remove(userId)
    }
  }

  /** Fake [AuthRepository] allowing explicit sign out and reactive state updates. */
  private class FakeAuthRepository(user: UserAccount?) : AuthRepository {
    private val currentUserState = MutableStateFlow<UserAccount?>(user)
    override val currentUser: StateFlow<UserAccount?> = currentUserState

    override val isAuthenticated: Boolean
      get() = currentUserState.value != null

    override val currentUserId: String?
      get() = currentUserState.value?.uid

    override suspend fun signInWithGoogle(idToken: String): UserAccount =
        currentUserState.value ?: throw IllegalStateException("Not signed in")

    override suspend fun signOut() {
      currentUserState.value = null
    }
  }

  /** Fake [PreferencesRepository] supporting asynchronous completion via [CompletableDeferred]. */
  private class DeferredPreferencesRepository(
      private val deferred: CompletableDeferred<Result<UserPreferences?>>? = null,
  ) : PreferencesRepository {
    override suspend fun getPreferences(userId: String): Result<UserPreferences?> =
        deferred?.await() ?: Result.success(UserPreferences(userId = userId))

    override suspend fun savePreferences(preferences: UserPreferences): Result<Unit> =
        Result.success(Unit)
  }

  /**
   * Fake [ProfileRepository] whose profiles have [username] and [pictureUrl], or no profile while
   * the username is null.
   */
  private class FakeProfileRepository : ProfileRepository {
    /** Username of every profile read from now on; null means the user has no profile. */
    @Volatile var username: String? = null

    /** Picture URL of every profile read from now on. */
    @Volatile var pictureUrl: String? = null

    override suspend fun getProfile(userId: String): Result<UserProfile?> =
        Result.success(
            username?.let {
              UserProfile(uid = userId, username = it, profilePictureUrl = pictureUrl)
            }
        )

    override suspend fun updateUsername(userId: String, username: String): Result<UserProfile> =
        Result.failure(UnsupportedOperationException("Not needed in this test"))

    override suspend fun createProfile(userId: String): Result<UserProfile> =
        Result.failure(UnsupportedOperationException("Not needed in navigation tests"))

    override suspend fun updateProfilePictureUrl(userId: String, url: String?): Result<Unit> =
        Result.failure(UnsupportedOperationException("Not needed in this test"))
  }
}
