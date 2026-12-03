// Co-authored-by: Claude AI Agent
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Gemini AI Agent
// Co-authored-by: Gemini <noreply@google.com>
package com.android.sample.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.lifecycle.ViewModel
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.sample.model.auth.AuthRepository
import com.android.sample.model.auth.AuthRepositoryProvider
import com.android.sample.model.auth.UserAccount
import com.android.sample.model.event.EventsRepositoryProvider
import com.android.sample.model.event.GroupSession
import com.android.sample.model.event.InMemoryEventsRepository
import com.android.sample.model.groupsession.GroupSessionsRepository
import com.android.sample.model.groupsession.GroupSessionsRepositoryProvider
import com.android.sample.model.location.FakeLocationProvider
import com.android.sample.model.preferences.PreferencesRepository
import com.android.sample.model.preferences.PreferencesRepositoryProvider
import com.android.sample.model.preferences.UserPreferences
import com.android.sample.model.profile.ProfileRepository
import com.android.sample.model.profile.UserProfile
import com.android.sample.model.studylog.InMemoryStudyLogRepository
import com.android.sample.model.studylog.StudyLogRepositoryProvider
import com.android.sample.model.subject.InMemoryTrackedSubjectRepository
import com.android.sample.model.subject.TrackedSubjectRepositoryProvider
import com.android.sample.ui.calendar.CalendarDateHelper
import com.android.sample.ui.calendar.CalendarScreen
import com.android.sample.ui.calendar.CalendarUiState
import com.android.sample.ui.dashboard.DashboardScreen
import com.android.sample.ui.groupsession.GroupSessionScreen
import com.android.sample.ui.groupsession.GroupSessionsViewModel
import com.android.sample.ui.profile.ProfileButtonTestTags
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoMoreInteractions

@RunWith(AndroidJUnit4::class)
class TopLevelScreensProfileButtonTest {
  @get:Rule val composeTestRule = createComposeRule()

  @Before
  fun setUp() {
    AuthRepositoryProvider.setRepository(fakeAuthRepository)
    EventsRepositoryProvider.setRepository(InMemoryEventsRepository())
    GroupSessionsRepositoryProvider.setRepository(EmptyGroupSessionsRepository())
    PreferencesRepositoryProvider.setRepository(FakePreferencesRepository())
    TrackedSubjectRepositoryProvider.setRepository(InMemoryTrackedSubjectRepository())
    StudyLogRepositoryProvider.setRepository(InMemoryStudyLogRepository())
  }

  @After
  fun tearDown() {
    AuthRepositoryProvider.setRepository(null)
    EventsRepositoryProvider.setRepository(null)
    GroupSessionsRepositoryProvider.setRepository(null)
    PreferencesRepositoryProvider.setRepository(null)
    TrackedSubjectRepositoryProvider.setRepository(null)
    StudyLogRepositoryProvider.setRepository(null)
  }

  private val fakeAuthRepository =
      object : AuthRepository {
        override val isAuthenticated: Boolean
          get() = false

        override val currentUserId: String?
          get() = null

        override val currentUser = MutableStateFlow<UserAccount?>(null)

        override suspend fun signInWithGoogle(idToken: String) =
            UserAccount("test-user", null, "Test user", null)

        override suspend fun signOut() = Unit
      }

  private fun <T : ViewModel> assertProfileButtonOpensSettings(
      viewModel: T? = null,
      screen: @Composable (NavigationActions?, T?) -> Unit,
  ) {
    val navigationActions = mock<NavigationActions>()
    composeTestRule.setContent { screen(navigationActions, viewModel) }

    composeTestRule
        .onNodeWithTag(ProfileButtonTestTags.PROFILE_BUTTON)
        .assertIsDisplayed()
        .performClick()

    verify(navigationActions).navigateTo(Screen.Settings)
    verifyNoMoreInteractions(navigationActions)
  }

  @Test
  fun dashboardProfileButtonOpensSettings() {
    assertProfileButtonOpensSettings<ViewModel> { navigationActions, _ ->
      DashboardScreen(navigationActions = navigationActions)
    }
  }

  @Test
  fun calendarProfileButtonOpensSettings() {
    assertProfileButtonOpensSettings<ViewModel> { navigationActions, _ ->
      val today = LocalDate.now()
      val weekDates = CalendarDateHelper().weekDates(today)
      CalendarScreen(
          uiState =
              CalendarUiState(
                  today = today,
                  weekStart = weekDates.first(),
                  weekDates = weekDates,
              ),
          onToday = {},
          onPreviousWeek = {},
          onNextWeek = {},
          onRetry = {},
          navigationActions = navigationActions,
      )
    }
  }

  @Test
  fun groupSessionProfileButtonOpensSettings() {
    val groupSessionsViewModel =
        GroupSessionsViewModel(
            fakeAuthRepository,
            EmptyGroupSessionsRepository(),
            EmptyProfileRepository(),
            locationProvider = FakeLocationProvider(),
        )
    assertProfileButtonOpensSettings(groupSessionsViewModel) { navigationActions, viewModel ->
      GroupSessionScreen(
          navigationActions = navigationActions,
          viewModel = requireNotNull(viewModel),
      )
    }
  }

  @Test
  fun profileButtonWithoutNavigationActionsDoesNotCrash() {
    composeTestRule.setContent { DashboardScreen() }

    composeTestRule.onNodeWithTag(ProfileButtonTestTags.PROFILE_BUTTON).performClick()
  }

  private class EmptyGroupSessionsRepository : GroupSessionsRepository {
    override fun observeSessions(endingAfter: Instant): Flow<Result<List<GroupSession>>> =
        flowOf(Result.success(emptyList()))

    override fun newSessionId(): String = "test-session"

    override suspend fun getSession(sessionId: String): Result<GroupSession> =
        error("Not used by this test")

    override suspend fun saveSession(userId: String, session: GroupSession): Result<Unit> =
        error("Not used by this test")

    override suspend fun deleteSession(userId: String, sessionId: String): Result<Unit> =
        error("Not used by this test")

    override suspend fun joinSession(userId: String, sessionId: String): Result<Unit> =
        error("Not used by this test")

    override suspend fun leaveSession(userId: String, sessionId: String): Result<Unit> =
        error("Not used by this test")
  }

  private class EmptyProfileRepository : ProfileRepository {
    override suspend fun getProfile(userId: String): Result<UserProfile?> = Result.success(null)

    override suspend fun updateUsername(userId: String, username: String): Result<UserProfile> =
        Result.failure(UnsupportedOperationException("Not needed in this test"))

    override suspend fun createProfile(userId: String): Result<UserProfile> =
        Result.success(UserProfile(uid = userId))

    override suspend fun updateProfilePictureUrl(userId: String, url: String?): Result<Unit> =
        Result.failure(UnsupportedOperationException("Not needed in this test"))
  }

  private class FakePreferencesRepository : PreferencesRepository {
    override suspend fun getPreferences(userId: String): Result<UserPreferences?> =
        Result.success(null)

    override suspend fun savePreferences(preferences: UserPreferences): Result<Unit> =
        Result.success(Unit)
  }
}
