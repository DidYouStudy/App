// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.sample

import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.sample.model.auth.AuthRepositoryProvider
import com.android.sample.model.auth.UserAccount
import com.android.sample.model.event.EventsRepositoryProvider
import com.android.sample.model.event.InMemoryEventsRepository
import com.android.sample.model.studylog.InMemoryStudyLogRepository
import com.android.sample.model.studylog.StudyLogRepositoryProvider
import com.android.sample.ui.auth.TestAuthRepository
import com.android.sample.ui.eventplanning.SAMPLE_EVENT_ID
import com.android.sample.ui.eventplanning.SAMPLE_OWNER_ID
import com.android.sample.ui.eventplanning.samplePersonalEvent
import com.android.sample.ui.navigation.NavigationActions
import com.android.sample.ui.navigation.Screen
import com.android.sample.ui.sessioncomment.SessionCommentScreenTestTags
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Tests the Session comment navigation destination ([sessionCommentDestination]) in a small
 * NavHost: the route opens the screen, a blank id goes back, and Save or Cancel return.
 */
@Config(qualifiers = "w411dp-h891dp")
@RunWith(AndroidJUnit4::class)
class SessionCommentDestinationTest {
  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  private val auth = TestAuthRepository()
  private val events = InMemoryEventsRepository()
  private val studyLog = InMemoryStudyLogRepository()
  private lateinit var navController: NavHostController

  @Before
  fun setUp() {
    auth.currentUser.value = UserAccount(SAMPLE_OWNER_ID, null, null, null)
    runBlocking { events.saveEvent(samplePersonalEvent()).getOrThrow() }
    AuthRepositoryProvider.setRepository(auth)
    EventsRepositoryProvider.setRepository(events)
    StudyLogRepositoryProvider.setRepository(studyLog)
    composeTestRule.setContent {
      navController = rememberNavController()
      NavHost(navController = navController, startDestination = START) {
        composable(START) { Text("start", modifier = Modifier.testTag(START)) }
        sessionCommentDestination(navController, NavigationActions(navController))
      }
    }
  }

  @After
  fun tearDown() {
    AuthRepositoryProvider.setRepository(null)
    EventsRepositoryProvider.setRepository(null)
    StudyLogRepositoryProvider.setRepository(null)
  }

  private fun open(route: String) {
    composeTestRule.runOnUiThread { navController.navigate(route) }
    composeTestRule.waitForIdle()
  }

  private fun waitForTag(tag: String) {
    composeTestRule.waitUntil(5_000) {
      composeTestRule.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty()
    }
  }

  private fun assertBackAtStart() {
    waitForTag(START)
    composeTestRule.onNodeWithTag(START).assertIsDisplayed()
    assertEquals(START, navController.currentDestination?.route)
  }

  @Test
  fun route_opensTheCommentScreenForThatEvent() {
    open(Screen.SessionComment(SAMPLE_EVENT_ID).route)

    waitForTag(SessionCommentScreenTestTags.FIELD)
    composeTestRule.onNodeWithTag(SessionCommentScreenTestTags.SCREEN).assertIsDisplayed()
    assertEquals(Screen.SessionComment.ROUTE, navController.currentDestination?.route)
  }

  @Test
  fun blankEventId_goesBack() {
    open(Screen.SessionComment(" ").route)

    assertBackAtStart()
  }

  @Test
  fun cancelWithoutChanges_goesBack() {
    open(Screen.SessionComment(SAMPLE_EVENT_ID).route)
    waitForTag(SessionCommentScreenTestTags.FIELD)

    composeTestRule.onNodeWithTag(SessionCommentScreenTestTags.CANCEL_BUTTON).performClick()

    assertBackAtStart()
  }

  @Test
  fun save_storesTheCommentAndGoesBack() {
    open(Screen.SessionComment(SAMPLE_EVENT_ID).route)
    waitForTag(SessionCommentScreenTestTags.FIELD)

    composeTestRule.onNodeWithTag(SessionCommentScreenTestTags.FIELD).performTextInput("Good")
    composeTestRule.onNodeWithTag(SessionCommentScreenTestTags.SAVE_BUTTON).performClick()

    assertBackAtStart()
    val log = runBlocking { studyLog.observeLog(SAMPLE_OWNER_ID, SAMPLE_EVENT_ID).first() }
    assertEquals("Good", log.getOrNull()?.comment)
  }

  private companion object {
    const val START = "start"
  }
}
