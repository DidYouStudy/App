// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.sample.ui.eventplanning

import com.android.sample.model.event.EventDetails
import com.android.sample.model.event.EventType
import com.android.sample.model.event.EventsError
import com.android.sample.model.event.EventsException
import com.android.sample.model.event.PersonalEvent
import com.android.sample.model.notification.EventSavedSignal
import com.android.sample.model.notification.FakeSessionNotificationScheduler
import com.android.sample.model.notification.SessionNotificationSchedulerProvider
import com.android.sample.model.preferences.UserPreferences
import java.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

/** Tests that saving and deleting personal events update the notification scheduler. */
@OptIn(ExperimentalCoroutinesApi::class)
class EventPlanningViewModelNotificationTest : EventPlanningViewModelTestBase() {
  private val scheduler = FakeSessionNotificationScheduler()
  private val storedPreferences = UserPreferences(userId = "user123", breakFrequencyMinutes = 30)

  @Before
  fun setUp() {
    authRepository = mock()
    eventsRepository = mock()
    groupSessionsRepository = mock()
    whenever(authRepository.currentUser).thenReturn(currentUserFlow)
    whenever(eventsRepository.observeSubjects(any()))
        .thenReturn(flowOf(Result.success(emptyList())))
    whenever(eventsRepository.newEventId()).thenReturn("event-1")
    whenever(groupSessionsRepository.newSessionId()).thenReturn("session-1")
    runBlocking {
      whenever(eventsRepository.saveEvent(any())).thenReturn(Result.success(Unit))
      whenever(eventsRepository.deleteEvent(any(), any())).thenReturn(Result.success(Unit))
      whenever(groupSessionsRepository.saveSession(any(), any())).thenReturn(Result.success(Unit))
      whenever(groupSessionsRepository.deleteSession(any(), any())).thenReturn(Result.success(Unit))
      whenever(preferencesRepository.getPreferences("user123"))
          .thenReturn(Result.success(storedPreferences))
    }
    currentUserFlow.value = account("user123")
  }

  @After
  fun tearDown() {
    SessionNotificationSchedulerProvider.setScheduler(null)
  }

  /** A new event is scheduled with the user's stored break preferences. */
  @Test
  fun addEvent_schedulesSavedEventWithStoredPreferences() = runTest {
    val viewModel = createViewModel(notificationScheduler = scheduler)
    viewModel.fillValidForm()

    viewModel.addEvent()

    val saved = savedEvents().single()
    assertEquals(
        listOf(FakeSessionNotificationScheduler.Scheduled(saved, storedPreferences)),
        scheduler.scheduled,
    )
    assertTrue(scheduler.cancelledEventIds.isEmpty())
  }

  /**
   * An edited event is scheduled again under the same ID, so the old notifications are replaced.
   */
  @Test
  fun editEvent_schedulesEditedEventUnderTheSameId() = runTest {
    val stored =
        PersonalEvent(
            id = "stored-1",
            ownerId = "user123",
            details = EventDetails(EventType.LAB, "CompSec", startsAt, endsAt),
            createdAt = Instant.parse("2026-10-20T09:00:00Z"),
        )
    whenever(eventsRepository.getEvent("user123", "stored-1")).thenReturn(Result.success(stored))
    val viewModel = createViewModel(notificationScheduler = scheduler)
    viewModel.loadEvent("stored-1")
    viewModel.setSubject("Crypto")

    viewModel.editEvent()

    val saved = savedEvents().single()
    assertEquals("stored-1", saved.id)
    assertEquals("Crypto", saved.details.subject)
    assertEquals(
        listOf(FakeSessionNotificationScheduler.Scheduled(saved, storedPreferences)),
        scheduler.scheduled,
    )
  }

  /** A save that fails leaves the notifications untouched. */
  @Test
  fun addEvent_saveFails_schedulesNothing() = runTest {
    whenever(eventsRepository.saveEvent(any()))
        .thenReturn(Result.failure(EventsException(EventsError.STORAGE_FAILURE)))
    val viewModel = createViewModel(notificationScheduler = scheduler)
    viewModel.fillValidForm()

    viewModel.addEvent()

    assertTrue(scheduler.scheduled.isEmpty())
  }

  /** Preferences that cannot be read do not fail the save: the defaults are used. */
  @Test
  fun addEvent_preferencesUnavailable_schedulesWithDefaults() = runTest {
    whenever(preferencesRepository.getPreferences(any()))
        .thenReturn(Result.failure(RuntimeException("offline")))
    val viewModel = createViewModel(notificationScheduler = scheduler)
    viewModel.fillValidForm()

    viewModel.addEvent()

    assertTrue(viewModel.uiState.value.isEventAdded)
    assertEquals(UserPreferences(userId = "user123"), scheduler.scheduled.single().preferences)
  }

  /** A user who never saved preferences gets the defaults too. */
  @Test
  fun addEvent_noStoredPreferences_schedulesWithDefaults() = runTest {
    whenever(preferencesRepository.getPreferences(any())).thenReturn(Result.success(null))
    val viewModel = createViewModel(notificationScheduler = scheduler)
    viewModel.fillValidForm()

    viewModel.addEvent()

    assertEquals(UserPreferences(userId = "user123"), scheduler.scheduled.single().preferences)
  }

  /** Group sessions are not personal events, so they get no notifications. */
  @Test
  fun addEvent_groupSession_schedulesNothing() = runTest {
    val viewModel = createViewModel(notificationScheduler = scheduler)
    viewModel.setEventKind(EventKind.GROUP_SESSION)
    viewModel.fillValidForm()

    viewModel.addEvent()

    assertTrue(viewModel.uiState.value.isEventAdded)
    assertTrue(scheduler.scheduled.isEmpty())
  }

  /** Deleting a personal event cancels its notifications. */
  @Test
  fun deleteEvent_cancelsNotifications() = runTest {
    val viewModel = createViewModel(notificationScheduler = scheduler)

    viewModel.deleteEvent("stored-1")

    assertEquals(listOf("stored-1"), scheduler.cancelledEventIds)
  }

  /** A delete that fails keeps the event, so its notifications stay. */
  @Test
  fun deleteEvent_deleteFails_cancelsNothing() = runTest {
    whenever(eventsRepository.deleteEvent(any(), any()))
        .thenReturn(Result.failure(EventsException(EventsError.STORAGE_FAILURE)))
    val viewModel = createViewModel(notificationScheduler = scheduler)

    viewModel.deleteEvent("stored-1")

    assertTrue(scheduler.cancelledEventIds.isEmpty())
  }

  /** Deleting a group session leaves the personal notifications alone. */
  @Test
  fun deleteEvent_groupSession_cancelsNothing() = runTest {
    val viewModel = createViewModel(notificationScheduler = scheduler)
    viewModel.setEventKind(EventKind.GROUP_SESSION)

    viewModel.deleteEvent("session-1")

    assertTrue(viewModel.uiState.value.isEventDeleted)
    assertTrue(scheduler.cancelledEventIds.isEmpty())
  }

  /** A saved personal event creates the signal that lets the UI offer the reminders. */
  @Test
  fun addEvent_createsTheSavedSignal() = runTest {
    val savedSignal = EventSavedSignal()
    val viewModel = createViewModel(notificationScheduler = scheduler, savedSignal = savedSignal)
    viewModel.fillValidForm()

    viewModel.addEvent()

    assertTrue(savedSignal.pending.value)
  }

  /** A save that fails creates no signal: no event was saved. */
  @Test
  fun addEvent_saveFails_createsNoSavedSignal() = runTest {
    whenever(eventsRepository.saveEvent(any()))
        .thenReturn(Result.failure(EventsException(EventsError.STORAGE_FAILURE)))
    val savedSignal = EventSavedSignal()
    val viewModel = createViewModel(notificationScheduler = scheduler, savedSignal = savedSignal)
    viewModel.fillValidForm()

    viewModel.addEvent()

    assertFalse(savedSignal.pending.value)
  }

  /** A group session gets no notifications, so it creates no signal either. */
  @Test
  fun addEvent_groupSession_createsNoSavedSignal() = runTest {
    val savedSignal = EventSavedSignal()
    val viewModel = createViewModel(notificationScheduler = scheduler, savedSignal = savedSignal)
    viewModel.setEventKind(EventKind.GROUP_SESSION)
    viewModel.fillValidForm()

    viewModel.addEvent()

    assertFalse(savedSignal.pending.value)
  }

  /** Without an injected scheduler, the one installed in the provider is used at call time. */
  @Test
  fun withoutInjectedScheduler_usesTheSharedOneInstalledLater() = runTest {
    val viewModel = createViewModel()
    SessionNotificationSchedulerProvider.setScheduler(scheduler)
    viewModel.fillValidForm()

    viewModel.addEvent()
    viewModel.deleteEvent("stored-1")

    assertEquals(1, scheduler.scheduled.size)
    assertEquals(listOf("stored-1"), scheduler.cancelledEventIds)
  }
}
