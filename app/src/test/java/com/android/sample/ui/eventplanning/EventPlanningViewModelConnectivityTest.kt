// Co-authored-by: Claude Sonnet 5.5
package com.android.sample.ui.eventplanning

import com.android.sample.model.auth.AuthRepository
import com.android.sample.model.connectivity.FakeConnectivityObserver
import com.android.sample.model.event.EventsRepository
import com.android.sample.model.groupsession.GroupSessionsRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import org.mockito.kotlin.any

/**
 * Checks that [EventPlanningViewModel] collects connectivity only while its state is observed, so a
 * ViewModel kept alive in the background does not hold the shared network callback.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class EventPlanningViewModelConnectivityTest : EventPlanningViewModelTestBase() {

  private val connectivity = FakeConnectivityObserver()

  /** Minimal mocks: the ViewModel only needs a signed-out user and empty subject suggestions. */
  @Before
  fun setUp() {
    authRepository = mock(AuthRepository::class.java)
    eventsRepository = mock(EventsRepository::class.java)
    groupSessionsRepository = mock(GroupSessionsRepository::class.java)
    `when`(authRepository.currentUser).thenReturn(currentUserFlow)
    `when`(eventsRepository.observeSubjects(any())).thenReturn(flowOf(Result.success(emptyList())))
  }

  @Test
  fun doesNotCollectConnectivityBeforeTheStateIsObserved() = runTest {
    createViewModel(connectivityObserver = connectivity)
    runCurrent()

    assertEquals(0, connectivity.activeCollectors)
  }

  @Test
  fun collectsConnectivityWhileTheStateIsObserved() = runTest {
    val viewModel = createViewModel(connectivityObserver = connectivity)
    observeState(viewModel)
    runCurrent()

    assertEquals(1, connectivity.activeCollectors)
  }

  @Test
  fun releasesTheConnectivityCollectionWhenTheLastObserverLeaves() = runTest {
    val viewModel = createViewModel(connectivityObserver = connectivity)
    val observer = observeState(viewModel)
    runCurrent()

    observer.cancel()
    runCurrent()

    assertEquals(0, connectivity.activeCollectors)
  }

  /** A change that happens while nobody observes is applied when the screen comes back. */
  @Test
  fun appliesAConnectivityChangeMadeWhileHiddenWhenTheScreenReturns() = runTest {
    val viewModel = createViewModel(connectivityObserver = connectivity)
    val first = observeState(viewModel)
    runCurrent()
    first.cancel()
    runCurrent()

    connectivity.isOnline.value = false
    runCurrent()
    assertFalse(viewModel.uiState.value.isOffline)

    observeState(viewModel)
    runCurrent()

    assertTrue(viewModel.uiState.value.isOffline)
  }
}
