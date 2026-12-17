// Co-authored-by: Gemini 4 Neon
package com.android.sample.ui.eventplanning

import com.android.sample.model.auth.AuthRepository
import com.android.sample.model.event.EventDetails
import com.android.sample.model.event.EventType
import com.android.sample.model.event.EventsRepository
import com.android.sample.model.event.PersonalEvent
import com.android.sample.model.groupsession.GroupSessionsRepository
import com.android.sample.model.preferences.UserPreferences
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import org.mockito.kotlin.any
import org.mockito.kotlin.doSuspendableAnswer

@OptIn(ExperimentalCoroutinesApi::class)
class DemoEventDefaultsTest : EventPlanningViewModelTestBase() {

  @Before
  fun setUp() {
    authRepository = mock(AuthRepository::class.java)
    eventsRepository = mock(EventsRepository::class.java)
    groupSessionsRepository = mock(GroupSessionsRepository::class.java)
    `when`(authRepository.currentUser).thenReturn(currentUserFlow)
    `when`(eventsRepository.newEventId()).thenReturn("event-1")
    `when`(eventsRepository.observeSubjects(any())).thenReturn(flowOf(Result.success(emptyList())))
    `when`(groupSessionsRepository.newSessionId()).thenReturn("session-1")
    runBlocking {
      `when`(eventsRepository.saveEvent(any())).thenReturn(Result.success(Unit))
      `when`(groupSessionsRepository.saveSession(any(), any())).thenReturn(Result.success(Unit))
      `when`(preferencesRepository.getPreferences(any()))
          .thenReturn(
              Result.success(UserPreferences(userId = "user123", sessionLengthMinutes = 90))
          )
    }
    currentUserFlow.value = account("user123")
  }

  /** applyDemoDefaults populates personal event fields and autocompletes end time from prefs. */
  @Test
  fun applyDemoDefaults_personal_fillsFieldsAndAutocompletesEndTime() = runTest {
    val viewModel = createViewModel()
    advanceUntilIdle()

    viewModel.applyDemoDefaults(EventKind.PERSONAL)

    val state = viewModel.uiState.value
    assertEquals(EventKind.PERSONAL, state.eventKind)
    assertEquals(EventType.STUDY_SESSION, state.type)
    assertEquals(LocalDate.of(2026, 12, 18), state.date)
    assertEquals(LocalTime.of(16, 0), state.startTime)
    assertEquals(LocalTime.of(17, 30), state.endTime)
    assertFalse(state.hasSetCustomEndTime)
    assertEquals("Linear Algebra", state.subject)
    assertEquals("CO 021", state.location)
    assertEquals("Review lecture 24 and make notes", state.description)
    assertEquals(4, state.tasks.size)
  }

  /** applyDemoDefaults populates group session fields with start time = now + 1 minute. */
  @Test
  fun applyDemoDefaults_groupSession_fillsFieldsWithNowPlusOneMinute() = runTest {
    val viewModel = createViewModel()
    advanceUntilIdle()

    viewModel.applyDemoDefaults(EventKind.GROUP_SESSION)

    val state = viewModel.uiState.value
    val expectedStart = LocalTime.now(clock).plusMinutes(1).withSecond(0).withNano(0)
    assertEquals(EventKind.GROUP_SESSION, state.eventKind)
    assertEquals(EventType.STUDY_SESSION, state.type)
    assertEquals(LocalDate.of(2026, 12, 18), state.date)
    assertEquals(expectedStart, state.startTime)
    assertEquals(expectedStart.plusMinutes(90), state.endTime)
    assertFalse(state.hasSetCustomEndTime)
    assertEquals("Analysis I", state.subject)
    assertEquals("STCC 0 7326", state.location)
    assertEquals("Let's study together and ace our exams !", state.description)
    assertTrue(state.tasks.isEmpty())
  }

  /** Loading preferences updates a pre-filled end time unless the user chose a custom end time. */
  @Test
  fun preferencesLoadedAfterDemoDefaults_updatesNonCustomEndTimeOnly() = runTest {
    val prefsGate = CompletableDeferred<Result<UserPreferences?>>()
    `when`(preferencesRepository.getPreferences(any())).doSuspendableAnswer { prefsGate.await() }

    val viewModel = createViewModel()
    viewModel.applyDemoDefaults(EventKind.PERSONAL)
    assertEquals(LocalTime.of(17, 0), viewModel.uiState.value.endTime)

    prefsGate.complete(
        Result.success(UserPreferences(userId = "user123", sessionLengthMinutes = 45))
    )
    advanceUntilIdle()
    assertEquals(LocalTime.of(16, 45), viewModel.uiState.value.endTime)

    // Custom end time is preserved when preferences emit again.
    viewModel.setEndTime(LocalTime.of(19, 0))
    currentUserFlow.value = account("user456")
    advanceUntilIdle()
    assertEquals(LocalTime.of(19, 0), viewModel.uiState.value.endTime)
  }

  /** applyDemoDefaults is ignored while editing an existing event or showing a tracking prompt. */
  @Test
  fun applyDemoDefaults_ignoredWhileEditingOrShowingTrackingPrompt() = runTest {
    val existing =
        PersonalEvent(
            id = "e-1",
            ownerId = "user123",
            details =
                EventDetails(
                    type = EventType.COURSE,
                    subject = "Existing",
                    startsAt = Instant.parse("2026-12-20T10:00:00Z"),
                    endsAt = Instant.parse("2026-12-20T12:00:00Z"),
                ),
            createdAt = now,
            updatedAt = now,
        )
    `when`(eventsRepository.getEvent("user123", "e-1")).thenReturn(Result.success(existing))
    val viewModel = createViewModel()
    advanceUntilIdle()

    viewModel.loadEvent("e-1", EventKind.PERSONAL)
    advanceUntilIdle()
    viewModel.applyDemoDefaults(EventKind.PERSONAL)
    assertEquals("Existing", viewModel.uiState.value.subject)

    // Trigger subject tracking prompt on add, then verify applyDemoDefaults is ignored.
    viewModel.resetForm(EventKind.PERSONAL)
    viewModel.applyDemoDefaults(EventKind.PERSONAL)
    viewModel.addEvent()
    advanceUntilIdle()
    assertEquals("Linear Algebra", viewModel.uiState.value.subjectTrackingPrompt?.subject)
    viewModel.applyDemoDefaults(EventKind.GROUP_SESSION)
    assertEquals(EventKind.PERSONAL, viewModel.uiState.value.eventKind)
  }
}
