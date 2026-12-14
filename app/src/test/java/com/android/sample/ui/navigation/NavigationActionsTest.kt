// Co-authored-by: GitHub Copilot
// Co-authored-by: Gemini <noreply@google.com>
// Co-authored-by: OpenAI Codex <noreply@openai.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5
package com.android.sample.ui.navigation

import androidx.navigation.NavDestination
import androidx.navigation.NavHostController
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.sample.ui.eventplanning.EventKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.times
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`

/** Verifies guarded navigation used by the authentication and onboarding flows. */
@RunWith(AndroidJUnit4::class)
class NavigationActionsTest {
  @Test
  fun repeatedBackAtDashboardDoesNotPopTheRootDestination() {
    val navController = mock(NavHostController::class.java)
    val dashboard = mock(NavDestination::class.java)
    `when`(dashboard.route).thenReturn(Screen.Dashboard.route)
    `when`(navController.currentDestination).thenReturn(dashboard)

    val actions = NavigationActions(navController)
    repeat(3) { actions.goBack() }

    verify(navController, never()).popBackStack()
  }

  @Test
  fun repeatedBackFromSettingsStopsOnceDashboardIsReached() {
    val navController = mock(NavHostController::class.java)
    val settings = mock(NavDestination::class.java)
    val dashboard = mock(NavDestination::class.java)
    `when`(settings.route).thenReturn(Screen.Settings.route)
    `when`(dashboard.route).thenReturn(Screen.Dashboard.route)
    `when`(navController.currentDestination).thenReturn(settings, dashboard)
    `when`(navController.popBackStack()).thenReturn(true)

    val actions = NavigationActions(navController)
    actions.goBack()
    actions.goBack()

    verify(navController, times(1)).popBackStack()
  }

  /** Recovers to Dashboard if popping the only non-root destination empties the controller. */
  @Test
  fun backFromLastDestinationNavigatesToDashboard() {
    val navController = mock(NavHostController::class.java)
    val settings = mock(NavDestination::class.java)
    `when`(settings.route).thenReturn(Screen.Settings.route)
    `when`(navController.currentDestination).thenReturn(settings, null)
    `when`(navController.popBackStack()).thenReturn(true)
    `when`(
            navController.navigate(
                org.mockito.kotlin.any<String>(),
                org.mockito.kotlin.any<androidx.navigation.NavOptionsBuilder.() -> Unit>(),
            )
        )
        .thenAnswer { invocation ->
          val builder = invocation.getArgument<androidx.navigation.NavOptionsBuilder.() -> Unit>(1)
          androidx.navigation.NavOptionsBuilder().apply(builder)
          null
        }

    NavigationActions(navController).goBack()

    assertTrue(
        org.mockito.Mockito.mockingDetails(navController).invocations.any {
          it.method.name == "navigate" && it.arguments.firstOrNull() == Screen.Dashboard.route
        }
    )
  }

  @Test
  fun blockedDestinationDoesNotNavigateBackIntoAuthenticationFlow() {
    val actions = RecordingNavigationActions(Screen.Preferences.route)

    actions.navigateIfAllowed(Screen.Auth, { false })

    assertTrue(actions.navigatedTo.isEmpty())
    assertTrue(actions.clearedFlows.isEmpty())
  }

  @Test
  fun allowedDestinationClearsCompletedAuthenticationFlow() {
    val actions = RecordingNavigationActions(Screen.Auth.route)

    actions.navigateIfAllowed(Screen.Preferences, { true }, completedFlow = Screen.Auth)

    assertEquals(emptyList<Screen>(), actions.navigatedTo)
    assertEquals(listOf(Screen.Preferences to Screen.Auth), actions.clearedFlows)
  }

  @Test
  fun repeatedDestinationDoesNotCreateAnotherBackStackEntry() {
    val actions = RecordingNavigationActions(Screen.Dashboard.route)

    actions.navigateIfAllowed(Screen.Dashboard, { true })

    assertTrue(actions.navigatedTo.isEmpty())
    assertTrue(actions.clearedFlows.isEmpty())
  }

  @Test
  fun screenRoutesAreConstructedCorrectly() {
    assertEquals("add_event", Screen.AddEvent.route)
    assertEquals("add_group_session", Screen.AddGroupSession.route)
    assertEquals("edit_event/e1?kind=PERSONAL", Screen.EditEvent("e1").route)
    assertEquals(
        "edit_event/e1?kind=GROUP_SESSION",
        Screen.EditEvent("e1", EventKind.GROUP_SESSION).route,
    )
    assertEquals("edit_event/{eventId}?kind={kind}", Screen.EditEvent.ROUTE)
  }

  /** [Screen.EventDetails] carries the kind in its route and defaults to personal. */
  @Test
  fun eventDetailsRouteCarriesKindAndDefaultsToPersonal() {
    assertEquals(EventKind.PERSONAL, Screen.EventDetails("e1").kind)
    assertEquals("event_details/e1?kind=PERSONAL", Screen.EventDetails("e1").route)
    assertEquals(
        "event_details/e%2F1?kind=GROUP_SESSION",
        Screen.EventDetails("e/1", EventKind.GROUP_SESSION).route,
    )
    assertEquals("event_details/{eventId}?kind={kind}", Screen.EventDetails.ROUTE)
  }

  /** [Screen.SessionComment] encodes the event ID as one path segment (A37). */
  @Test
  fun sessionCommentRouteEncodesTheEventId() {
    assertEquals("session_comment/e1", Screen.SessionComment("e1").route)
    assertEquals("session_comment/a%2Fb", Screen.SessionComment("a/b").route)
    assertEquals("session_comment/{eventId}", Screen.SessionComment.ROUTE)
  }

  /** [Screen.SubjectStatsDetail] puts the encoded subject in its route. */
  @Test
  fun subjectStatsDetailRouteCarriesTheEncodedSubject() {
    assertEquals("subject_stats_detail/Math", Screen.SubjectStatsDetail("Math").route)
    assertEquals(
        "subject_stats_detail/Mod%C3%A8les%20%2F%20Algebra",
        Screen.SubjectStatsDetail("Modèles / Algebra").route,
    )
    assertEquals("subject_stats_detail/{subject}", Screen.SubjectStatsDetail.ROUTE)
  }

  /** A missing or unknown kind argument falls back to personal. */
  @Test
  fun eventKindArgumentParsesKnownKindsAndFallsBackToPersonal() {
    assertEquals(EventKind.GROUP_SESSION, eventKindArgument("GROUP_SESSION"))
    assertEquals(EventKind.PERSONAL, eventKindArgument("PERSONAL"))
    assertEquals(EventKind.PERSONAL, eventKindArgument(null))
    assertEquals(EventKind.PERSONAL, eventKindArgument("NOT_A_KIND"))
  }

  /** Verifies that [Screen.EditEvent] defaults to [EventKind.PERSONAL] when kind is omitted. */
  @Test
  fun editEventDefaultsToPersonalKind() {
    val editEvent = Screen.EditEvent("session-42")
    assertEquals(EventKind.PERSONAL, editEvent.kind)
    assertEquals("edit_event/session-42?kind=PERSONAL", editEvent.route)
  }

  /** Encodes an event ID as one path segment while preserving the editor kind argument. */
  @Test
  fun editEventEscapesReservedCharactersInEventId() {
    val editEvent = Screen.EditEvent("session/42?kind=PERSONAL", EventKind.GROUP_SESSION)

    assertEquals("edit_event/session%2F42%3Fkind%3DPERSONAL?kind=GROUP_SESSION", editEvent.route)
  }

  /**
   * Verifies that [Screen.AddEvent] and [Screen.AddGroupSession] are configured as non-top-level
   * destinations.
   */
  @Test
  fun addRoutesAreDistinctNonTopLevel() {
    assertFalse(Screen.AddEvent.isTopLevelDestination)
    assertFalse(Screen.AddGroupSession.isTopLevelDestination)
    assertEquals("AddEvent", Screen.AddEvent.name)
    assertEquals("AddGroupSession", Screen.AddGroupSession.name)
  }

  @Test
  fun navigateToTopLevelDestinationWhenAlreadyThereDoesNothing() {
    val navController = mock(NavHostController::class.java)
    val dest = mock(NavDestination::class.java)
    `when`(dest.route).thenReturn(Screen.Dashboard.route)
    `when`(navController.currentDestination).thenReturn(dest)

    val actions = NavigationActions(navController)
    actions.navigateTo(Screen.Dashboard)

    assertTrue(
        org.mockito.Mockito.mockingDetails(navController).invocations.none {
          it.method.name == "navigate"
        }
    )
  }

  @Test
  fun navigateToDestinationsCallsNavControllerNavigate() {
    val navController = mock(NavHostController::class.java)
    val dest = mock(NavDestination::class.java)
    `when`(dest.route).thenReturn(Screen.Settings.route)
    `when`(navController.currentDestination).thenReturn(dest)
    `when`(
            navController.navigate(
                org.mockito.kotlin.any<String>(),
                org.mockito.kotlin.any<androidx.navigation.NavOptionsBuilder.() -> Unit>(),
            )
        )
        .thenAnswer { invocation ->
          val builder = invocation.getArgument<androidx.navigation.NavOptionsBuilder.() -> Unit>(1)
          androidx.navigation.NavOptionsBuilder().apply(builder)
          null
        }

    val actions = NavigationActions(navController)
    // Top-level destination
    actions.navigateTo(Screen.Dashboard)
    // Non-top-level destination
    actions.navigateTo(Screen.Auth)
    actions.navigateTo(Screen.AddEvent)

    assertTrue(
        org.mockito.Mockito.mockingDetails(navController).invocations.any {
          it.method.name == "navigate" && it.arguments.firstOrNull() == Screen.Dashboard.route
        }
    )
  }

  @Test
  fun navigateToAndClearCallsNavController() {
    val navController = mock(NavHostController::class.java)
    `when`(navController.popBackStack()).thenReturn(true, false)
    `when`(
            navController.navigate(
                org.mockito.kotlin.any<String>(),
                org.mockito.kotlin.any<androidx.navigation.NavOptionsBuilder.() -> Unit>(),
            )
        )
        .thenAnswer { invocation ->
          val builder = invocation.getArgument<androidx.navigation.NavOptionsBuilder.() -> Unit>(1)
          androidx.navigation.NavOptionsBuilder().apply(builder)
          null
        }

    val actions = NavigationActions(navController)
    actions.navigateToAndClear(Screen.Dashboard, Screen.Auth, clearAll = true)
    actions.navigateToAndClear(Screen.Dashboard, Screen.Auth, clearAll = false)

    assertTrue(
        org.mockito.Mockito.mockingDetails(navController).invocations.any {
          it.method.name == "navigate" && it.arguments.firstOrNull() == Screen.Dashboard.route
        }
    )
  }

  @Test
  fun navigateIfAllowedWithoutCompletedFlowNavigatesNormally() {
    val navController = mock(NavHostController::class.java)
    val dest = mock(NavDestination::class.java)
    `when`(dest.route).thenReturn(Screen.Auth.route)
    `when`(navController.currentDestination).thenReturn(dest)

    val actions = NavigationActions(navController)
    actions.navigateIfAllowed(Screen.Dashboard, { true })

    assertTrue(
        org.mockito.Mockito.mockingDetails(navController).invocations.any {
          it.method.name == "navigate" && it.arguments.firstOrNull() == Screen.Dashboard.route
        }
    )
  }

  @Test
  fun navigationActionsWithNullNavControllerDoesNotCrash() {
    val actions = NavigationActions()
    assertEquals("", actions.currentRoute())
    // Should be safe no-ops without throwing NullPointerException
    actions.navigateTo(Screen.Dashboard)
    actions.navigateToAndClear(Screen.Dashboard, Screen.Auth)
    actions.goBack()
  }

  /** Pops the given screen and everything above it, and is a no-op without a controller. */
  @Test
  fun goBackPastPopsTheScreenInclusivelyAndIsSafeWithoutController() {
    val navController = mock(NavHostController::class.java)
    val details = Screen.EventDetails("event/1")

    NavigationActions(navController).goBackPast(details)
    NavigationActions().goBackPast(details)

    verify(navController).popBackStack(details.route, true)
  }

  private class RecordingNavigationActions(currentRoute: String) : NavigationActions(mock()) {
    private val route = currentRoute
    val navigatedTo = mutableListOf<Screen>()
    val clearedFlows = mutableListOf<Pair<Screen, Screen>>()

    override fun currentRoute(): String = route

    override fun navigateTo(screen: Screen) {
      navigatedTo += screen
    }

    override fun navigateToAndClear(
        screen: Screen,
        completedFlow: Screen,
        clearAll: Boolean,
    ) {
      clearedFlows += screen to completedFlow
    }
  }
}
