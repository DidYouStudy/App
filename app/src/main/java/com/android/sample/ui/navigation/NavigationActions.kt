// Co-authored-by: Claude AI Agent
// Co-authored-by: Gemini AI Agent
// Co-authored-by: OpenAI Codex <noreply@openai.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Gemini <noreply@google.com>
// Co-authored-by: Claude Sonnet 5.5
package com.android.sample.ui.navigation

import android.net.Uri
import androidx.navigation.NavHostController
import com.android.sample.ui.eventplanning.EventKind

sealed class Screen(
    val route: String,
    val name: String,
    val isTopLevelDestination: Boolean = false,
) {
  object Auth : Screen(route = "auth", name = "Authentication")

  object Dashboard : Screen(route = "dashboard", name = "Dashboard", isTopLevelDestination = true)

  object Preferences : Screen(route = "preferences", name = "Preferences")

  object Settings : Screen(route = "settings", name = "Settings")

  object Calendar : Screen(route = "calendar", name = "Calendar", isTopLevelDestination = true)

  object GroupSession :
      Screen(route = "group_session", name = "GroupSession", isTopLevelDestination = true)

  object AddEvent : Screen(route = "add_event", name = "AddEvent")

  object AddGroupSession : Screen(route = "add_group_session", name = "AddGroupSession")

  /** Details destination for a personal event or a group session. */
  data class EventDetails(val eventId: String, val kind: EventKind = EventKind.PERSONAL) :
      Screen(
          route = "$PATH/${Uri.encode(eventId)}?$EVENT_KIND_ARGUMENT=${kind.name}",
          name = "EventDetails",
      ) {
    companion object {
      private const val PATH = "event_details"
      const val ROUTE = "$PATH/{$EVENT_ID_ARGUMENT}?$EVENT_KIND_ARGUMENT={$EVENT_KIND_ARGUMENT}"
    }
  }

  /** Shared editor destination for a personal event or a group session. */
  data class EditEvent(val eventId: String, val kind: EventKind = EventKind.PERSONAL) :
      Screen(
          route = "$PATH/${Uri.encode(eventId)}?$EVENT_KIND_ARGUMENT=${kind.name}",
          name = "EditEvent",
      ) {
    companion object {
      private const val PATH = "edit_event"
      const val ROUTE = "$PATH/{$EVENT_ID_ARGUMENT}?$EVENT_KIND_ARGUMENT={$EVENT_KIND_ARGUMENT}"
    }
  }

  /**
   * Session comment editor for one personal event, opened from Event details or after a session.
   */
  data class SessionComment(val eventId: String) :
      Screen(route = "$PATH/${Uri.encode(eventId)}", name = "SessionComment") {
    companion object {
      private const val PATH = "session_comment"
      const val ROUTE = "$PATH/{$EVENT_ID_ARGUMENT}"
    }
  }

  /**
   * Detail statistics destination for one tracked subject, opened from the Dashboard stats card.
   */
  data class SubjectStatsDetail(val subject: String) :
      Screen(route = "$PATH/${Uri.encode(subject)}", name = "SubjectStatsDetail") {
    companion object {
      private const val PATH = "subject_stats_detail"
      const val ROUTE = "$PATH/{$SUBJECT_ARGUMENT}"
    }
  }

  companion object {
    const val EVENT_ID_ARGUMENT = "eventId"
    const val EVENT_KIND_ARGUMENT = "kind"
    const val SUBJECT_ARGUMENT = "subject"
  }
}

open class NavigationActions(
    private val navController: NavHostController? = null,
) {
  /**
   * Navigate to the specified screen.
   *
   * @param screen The screen to navigate to
   */
  open fun navigateTo(screen: Screen) {
    if (screen.isTopLevelDestination && currentRoute() == screen.route) {
      // If the user is already on the top-level destination, do nothing
      return
    }

    // Forward to another tab: fresh screen state (no restore)
    navController?.navigate(screen.route) {
      if (screen.isTopLevelDestination) {
        // If the destination is already on top of stack, don’t push another copy to stack
        launchSingleTop = true
        // Before adding the new destination,
        // pop stack entries until the given screen is on top (according to options).
        // Useful for tab-style navigation to avoid deep stacks.
        popUpTo(screen.route) {
          // Pops destinations until the start destination is on top of the stack,
          // start destination included (<=> clears stack)
          inclusive = true
          // Pops destinations without saving their UI state for future restore
          saveState = false
        }
      }

      if (screen !is Screen.Auth) {
        // Restore state when re selecting a previously selected item
        restoreState = true
      }
    }
  }

  /** Navigates forward and removes the completed flow from the back stack. */
  open fun navigateToAndClear(
      screen: Screen,
      completedFlow: Screen,
      clearAll: Boolean = false,
  ) {
    if (clearAll) {
      while (navController?.popBackStack() == true) {}
      navController?.navigate(screen.route) { launchSingleTop = true }
      return
    }

    navController?.navigate(screen.route) {
      popUpTo(completedFlow.name) {
        inclusive = true
        saveState = false
      }
      launchSingleTop = true
    }
  }

  /** Performs a navigation only when the destination is allowed by the current app state. */
  open fun navigateIfAllowed(
      screen: Screen,
      isAllowed: (Screen) -> Boolean,
      completedFlow: Screen? = null,
  ) {
    if (!isAllowed(screen) || currentRoute() == screen.route) return
    if (completedFlow == null) navigateTo(screen) else navigateToAndClear(screen, completedFlow)
  }

  /**
   * Navigate back without allowing an explicit back action to remove the dashboard.
   *
   * System Back remains owned by Navigation, so it can still finish the activity from the
   * dashboard. If a non-dashboard destination is the only remaining entry, recover to Dashboard.
   */
  open fun goBack() {
    if (currentRoute() == Screen.Dashboard.route) return
    navController?.popBackStack()
    if (currentRoute().isEmpty()) {
      navController?.navigate(Screen.Dashboard.route) { launchSingleTop = true }
    }
  }

  /** Returns to the entry immediately before [screen], removing it and any entries above it. */
  fun goBackPast(screen: Screen) {
    navController?.popBackStack(screen.route, inclusive = true)
  }

  /**
   * Get the current route of the navigation controller.
   *
   * @return The current route
   */
  open fun currentRoute(): String {
    return navController?.currentDestination?.route ?: ""
  }
}

/** Parses a route's kind argument, falling back to [EventKind.PERSONAL] when missing or unknown. */
internal fun eventKindArgument(value: String?): EventKind =
    value?.let { runCatching { EventKind.valueOf(it) }.getOrNull() } ?: EventKind.PERSONAL
