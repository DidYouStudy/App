// Co-authored-by: Copilot
// Co-authored-by: Claude Opus 5.5
package com.android.sample.ui.eventplanning

import com.android.sample.model.auth.UserAccount
import com.android.sample.model.event.EventDetails
import com.android.sample.model.event.EventType
import com.android.sample.model.event.PersonalEvent
import com.android.sample.model.preferences.UserPreferences
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.mockito.Mockito.`when`
import org.mockito.kotlin.any
import org.mockito.kotlin.times
import org.mockito.kotlin.verify

/** Tests loading and preserving the signed-in user's favorite event locations. */
@OptIn(ExperimentalCoroutinesApi::class)
class EventPlanningPreferredLocationsTest : EventPlanningViewModelTestBase() {

  private val favoriteLocations = listOf("CO 01", "BC 03")
  private val storedEvent =
      PersonalEvent(
          id = "event-1",
          ownerId = "user123",
          details =
              EventDetails(
                  type = EventType.COURSE,
                  subject = "Algebra",
                  startsAt = startsAt,
                  endsAt = endsAt,
                  location = "INF 1",
              ),
          createdAt = now,
          updatedAt = now,
      )

  @Before
  fun setUp() {
    authRepository =
        org.mockito.Mockito.mock(com.android.sample.model.auth.AuthRepository::class.java)
    eventsRepository =
        org.mockito.Mockito.mock(com.android.sample.model.event.EventsRepository::class.java)
    groupSessionsRepository =
        org.mockito.Mockito.mock(
            com.android.sample.model.groupsession.GroupSessionsRepository::class.java
        )
    `when`(authRepository.currentUser).thenReturn(currentUserFlow)
    `when`(eventsRepository.observeSubjects(any()))
        .thenReturn(kotlinx.coroutines.flow.flowOf(Result.success(emptyList())))
    `when`(eventsRepository.newEventId()).thenReturn("new-event")
    runBlocking {
      `when`(eventsRepository.saveEvent(any())).thenReturn(Result.success(Unit))
      `when`(eventsRepository.deleteEvent(any(), any())).thenReturn(Result.success(Unit))
      `when`(eventsRepository.getEvent("user123", storedEvent.id))
          .thenReturn(Result.success(storedEvent))
      `when`(preferencesRepository.getPreferences(any()))
          .thenReturn(
              Result.success(
                  UserPreferences(userId = "user123", preferredLocations = favoriteLocations)
              )
          )
    }
    currentUserFlow.value = account("user123")
  }

  /** Loads all favorite locations in the saved order for the signed-in user. */
  @Test
  fun signedInUserLoadsPreferredLocationsInSavedOrder() = runTest {
    val viewModel = createViewModel()

    assertEquals(favoriteLocations, viewModel.uiState.value.preferredLocations)
  }

  /** A display-name change for the same user does not reload or change favorite locations. */
  @Test
  fun sameUserWithDifferentDisplayNameDoesNotReloadPreferences() = runTest {
    val viewModel = createViewModel()

    currentUserFlow.value = UserAccount("user123", null, "Different Name")
    advanceUntilIdle()

    verify(preferencesRepository, times(1)).getPreferences("user123")
    assertEquals(favoriteLocations, viewModel.uiState.value.preferredLocations)
  }

  /** A missing preferences document leaves the favorite locations empty. */
  @Test
  fun nullPreferencesLeavePreferredLocationsEmpty() = runTest {
    runBlocking {
      `when`(preferencesRepository.getPreferences(any())).thenReturn(Result.success(null))
    }
    val viewModel = createViewModel()

    assertEquals(emptyList<String>(), viewModel.uiState.value.preferredLocations)
  }

  /** A preferences read failure leaves the favorite locations empty. */
  @Test
  fun failedPreferencesLeavePreferredLocationsEmpty() = runTest {
    runBlocking {
      `when`(preferencesRepository.getPreferences(any()))
          .thenReturn(Result.failure(IllegalStateException("preferences unavailable")))
    }
    val viewModel = createViewModel()

    assertEquals(emptyList<String>(), viewModel.uiState.value.preferredLocations)
  }

  /** Signing out clears favorites and signing in as another user replaces them. */
  @Test
  fun signingOutClearsPreferredLocationsAndAnotherUserReplacesThem() = runTest {
    `when`(preferencesRepository.getPreferences("user456"))
        .thenReturn(
            Result.success(
                UserPreferences(userId = "user456", preferredLocations = listOf("INM 011"))
            )
        )
    val viewModel = createViewModel()

    currentUserFlow.value = null
    advanceUntilIdle()
    assertEquals(emptyList<String>(), viewModel.uiState.value.preferredLocations)

    currentUserFlow.value = account("user456")
    advanceUntilIdle()
    assertEquals(listOf("INM 011"), viewModel.uiState.value.preferredLocations)
  }

  /** Resetting the form and changing to a personal event preserve favorite locations. */
  @Test
  fun formResetsAndEventKindChangesPreservePreferredLocations() = runTest {
    val viewModel = createViewModel()

    viewModel.resetForm()
    assertEquals(favoriteLocations, viewModel.uiState.value.preferredLocations)
    viewModel.resetForm(EventKind.GROUP_SESSION)
    assertEquals(favoriteLocations, viewModel.uiState.value.preferredLocations)
    viewModel.setEventKind(EventKind.PERSONAL)
    assertEquals(EventKind.PERSONAL, viewModel.uiState.value.eventKind)
    assertEquals(favoriteLocations, viewModel.uiState.value.preferredLocations)
  }

  /** Loading an existing event keeps favorite locations in the rebuilt loading state. */
  @Test
  fun loadingEventPreservesPreferredLocations() = runTest {
    val viewModel = createViewModel()

    viewModel.loadEvent(storedEvent.id)
    advanceUntilIdle()

    assertEquals(favoriteLocations, viewModel.uiState.value.preferredLocations)
  }

  /** A successful add keeps favorite locations in the completion state. */
  @Test
  fun successfulAddPreservesPreferredLocations() = runTest {
    val viewModel = createViewModel()
    viewModel.fillValidForm()

    viewModel.addEvent()
    advanceUntilIdle()

    assertEquals(favoriteLocations, viewModel.uiState.value.preferredLocations)
  }

  /** A successful edit keeps favorite locations in the completion state. */
  @Test
  fun successfulEditPreservesPreferredLocations() = runTest {
    val viewModel = createViewModel()
    viewModel.loadEvent(storedEvent.id)
    advanceUntilIdle()

    viewModel.editEvent()
    advanceUntilIdle()

    assertEquals(favoriteLocations, viewModel.uiState.value.preferredLocations)
  }

  /** A successful delete keeps favorite locations in the completion state. */
  @Test
  fun successfulDeletePreservesPreferredLocations() = runTest {
    val viewModel = createViewModel()

    viewModel.deleteEvent(storedEvent.id)
    advanceUntilIdle()

    assertEquals(favoriteLocations, viewModel.uiState.value.preferredLocations)
  }
}
