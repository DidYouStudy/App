// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.sample.ui.sessioncomment

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.lifecycle.ViewModel
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.sample.model.auth.AuthRepositoryProvider
import com.android.sample.model.event.EventsRepositoryProvider
import com.android.sample.model.event.InMemoryEventsRepository
import com.android.sample.model.studylog.InMemoryStudyLogRepository
import com.android.sample.model.studylog.StudyLogRepositoryProvider
import com.android.sample.ui.auth.TestAuthRepository
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Tests [SessionCommentViewModelFactory] and the provider-backed [sessionCommentViewModel]. */
@RunWith(AndroidJUnit4::class)
class SessionCommentViewModelFactoryTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val authRepository = TestAuthRepository()
  private val eventsRepository = InMemoryEventsRepository()
  private val studyLogRepository = InMemoryStudyLogRepository()
  private val factory =
      SessionCommentViewModelFactory(authRepository, eventsRepository, studyLogRepository)

  private class OtherViewModel : ViewModel()

  @After
  fun clearProviders() {
    AuthRepositoryProvider.setRepository(null)
    EventsRepositoryProvider.setRepository(null)
    StudyLogRepositoryProvider.setRepository(null)
  }

  @Test
  fun createReturnsASessionCommentViewModel() {
    val viewModel = factory.create(SessionCommentViewModel::class.java)

    assertEquals(SessionCommentViewModel::class.java, viewModel.javaClass)
  }

  @Test
  fun createRejectsAnotherViewModelTypeAndNamesIt() {
    val error =
        assertThrows(IllegalArgumentException::class.java) {
          factory.create(OtherViewModel::class.java)
        }

    assertTrue(error.message.orEmpty().contains(OtherViewModel::class.java.name))
  }

  @Test
  fun sessionCommentViewModelUsesProvidersAndSurvivesRecomposition() {
    AuthRepositoryProvider.setRepository(authRepository)
    EventsRepositoryProvider.setRepository(eventsRepository)
    StudyLogRepositoryProvider.setRepository(studyLogRepository)
    val trigger = mutableStateOf(0)
    val received = mutableListOf<SessionCommentViewModel>()

    composeTestRule.setContent {
      trigger.value
      received += sessionCommentViewModel()
    }
    composeTestRule.runOnIdle { trigger.value++ }
    composeTestRule.waitForIdle()

    assertTrue(received.size >= 2)
    assertSame(received.first(), received.last())
  }
}
