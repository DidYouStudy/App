// Co-authored-by: Codex AI Agent
// Co-authored-by: Claude AI Agent
// Co-authored-by: Claude Sonnet 5.5
// Co-authored-by: Claude Opus 5.5
// Co-authored-by: Gemini AI Agent
// Co-authored-by: Gemini <noreply@google.com>
// Co-authored-by: OpenAI Codex <noreply@openai.com>
package com.android.sample

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.navigation.navigation
import com.android.sample.model.auth.AuthRepositoryProvider
import com.android.sample.model.groupsession.DemoGroupSessionsRepository
import com.android.sample.model.groupsession.GroupSessionsRepositoryFirestore
import com.android.sample.model.groupsession.GroupSessionsRepositoryProvider
import com.android.sample.model.profile.DemoProfileRepository
import com.android.sample.model.profile.ProfileRepositoryFirestore
import com.android.sample.model.profile.ProfileRepositoryProvider
import com.android.sample.model.settings.AppSettingsRepositoryProvider
import com.android.sample.ui.app.AppUiState
import com.android.sample.ui.app.AppViewModel
import com.android.sample.ui.app.appViewModel
import com.android.sample.ui.auth.SignInRoute
import com.android.sample.ui.calendar.CalendarRoute
import com.android.sample.ui.dashboard.DashboardScreen
import com.android.sample.ui.eventplanning.AddEventScreen
import com.android.sample.ui.eventplanning.EditEventScreen
import com.android.sample.ui.eventplanning.EventDetailsScreen
import com.android.sample.ui.eventplanning.EventKind
import com.android.sample.ui.eventplanning.eventDetailsViewModel
import com.android.sample.ui.groupsession.GroupSessionScreen
import com.android.sample.ui.navigation.NavigationActions
import com.android.sample.ui.navigation.NavigationTestTags
import com.android.sample.ui.navigation.Screen
import com.android.sample.ui.navigation.eventKindArgument
import com.android.sample.ui.notification.NotificationFirstSavePromptHost
import com.android.sample.ui.notification.rememberNotificationFirstSavePrompt
import com.android.sample.ui.preferences.PreferencesScreen
import com.android.sample.ui.preferences.rememberScheduleImportLauncher
import com.android.sample.ui.profile.LocalProfileButtonState
import com.android.sample.ui.profile.profileButtonViewModel
import com.android.sample.ui.sessioncomment.SessionCommentScreen
import com.android.sample.ui.settings.SettingsScreen
import com.android.sample.ui.stats.SubjectStatsDetailScreen
import com.android.sample.ui.theme.DidYouStudyTheme
import com.android.sample.ui.theme.isDark

private const val EVENT_EDITED_RESULT = "eventEdited"

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    enableEdgeToEdge()
    super.onCreate(savedInstanceState)
    GroupSessionsRepositoryProvider.installIfUnset {
      DemoGroupSessionsRepository(GroupSessionsRepositoryFirestore())
    }
    ProfileRepositoryProvider.installIfUnset { DemoProfileRepository(ProfileRepositoryFirestore()) }
    setContent {
      // The chosen theme mode is read here, at the root, so that changing it in Settings restyles
      // the whole app immediately.
      val appSettingsRepository = remember {
        AppSettingsRepositoryProvider.getRepository(applicationContext)
      }
      val appSettings by appSettingsRepository.settings.collectAsStateWithLifecycle()
      DidYouStudyTheme(darkTheme = appSettings.themeMode.isDark()) {
        // A surface container using the 'background' color from the theme
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
          DidYouStudyApp()
        }
      }
    }
  }
}

/**
 * The app's root: a loading indicator until the start screen is known, then the navigation graph,
 * with what the top bars' profile button shows of the signed-in user.
 *
 * @param applicationViewModel decides the start screen and which screens may be opened.
 */
@Composable
fun DidYouStudyApp(
    applicationViewModel: AppViewModel = appViewModel(),
) {
  val appState by applicationViewModel.uiState.collectAsStateWithLifecycle()
  // Outside the navigation graph, so one instance serves every screen's profile button. Obtained
  // before the loading indicator below, so the profile already loads while the start screen is
  // decided.
  val profileButtonViewModel = profileButtonViewModel()

  var initialDestination by remember {
    mutableStateOf(applicationViewModel.resolveStartDestination(appState))
  }
  if (initialDestination == null) {
    initialDestination = applicationViewModel.resolveStartDestination(appState)
  }

  val start = initialDestination
  if (start == null) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
      CircularProgressIndicator(
          modifier = Modifier.testTag(NavigationTestTags.LOADING_INDICATOR),
      )
    }
    return
  }

  val navController = rememberNavController()
  val navigationActions = NavigationActions(navController)

  LaunchedEffect(appState) {
    if (appState == AppUiState.LogOut && navigationActions.currentRoute() != Screen.Auth.route) {
      navigationActions.navigateToAndClear(Screen.Auth, Screen.Auth, clearAll = true)
    }
  }

  // The picture is changed in Settings, so read the profile again only when the user leaves that
  // screen. Startup and sign-in need no refresh: the ViewModel loads when the user ID arrives.
  val currentRoute = navController.currentBackStackEntryAsState().value?.destination?.route
  var previousRoute by remember { mutableStateOf<String?>(null) }
  LaunchedEffect(currentRoute) {
    if (previousRoute == Screen.Settings.route && currentRoute != Screen.Settings.route) {
      profileButtonViewModel.refresh()
    }
    previousRoute = currentRoute
  }

  // The offer of the session reminders after a save is shown over any screen, so it lives here.
  val reminderPrompt = rememberNotificationFirstSavePrompt()

  val profileButtonState by profileButtonViewModel.uiState.collectAsStateWithLifecycle()
  CompositionLocalProvider(LocalProfileButtonState provides profileButtonState) {
    NotificationFirstSavePromptHost(reminderPrompt)
    NavHost(
        navController = navController,
        startDestination = start.name,
    ) {
      navigation(
          startDestination = Screen.Auth.route,
          route = Screen.Auth.name,
      ) {
        composable(Screen.Auth.route) {
          SignInRoute(
              onSignedIn = {
                applicationViewModel.onSignedIn { destination ->
                  navigationActions.navigateIfAllowed(
                      destination,
                      applicationViewModel::canNavigateTo,
                      completedFlow = Screen.Auth,
                  )
                }
              },
              getIdToken = AuthRepositoryProvider::requestGoogleIdToken,
          )
        }
      }

      navigation(
          startDestination = Screen.Preferences.route,
          route = Screen.Preferences.name,
      ) {
        composable(Screen.Preferences.route) {
          // A returning user opened this from Settings: edit mode with back navigation.
          // Onboarding has no previous back stack entry. Fixed for the lifetime of this entry.
          val isEditing = remember { navController.previousBackStackEntry != null }
          PreferencesScreen(
              onImportClick = rememberScheduleImportLauncher(),
              onSaved = {
                if (isEditing) {
                  // Only handle the save while its Preferences entry is current. goBack()
                  // separately protects Dashboard from being removed.
                  if (navigationActions.currentRoute() == Screen.Preferences.route) {
                    navigationActions.goBack()
                  }
                } else {
                  applicationViewModel.onPreferencesSaved()
                  navigationActions.navigateIfAllowed(
                      Screen.Dashboard,
                      applicationViewModel::canNavigateTo,
                      completedFlow = Screen.Preferences,
                  )
                }
              },
              onBack = if (isEditing) navigationActions::goBack else null,
          )
        }
      }

      navigation(
          startDestination = Screen.Dashboard.route,
          route = Screen.Dashboard.name,
      ) {
        composable(Screen.Dashboard.route) { entry ->
          DashboardScreen(
              navigationActions = navigationActions,
              onEventClick = {
                navigationActions.navigateIfAllowed(
                    Screen.AddEvent,
                    applicationViewModel::canNavigateTo,
                )
              },
              onGroupSessionClick = {
                navigationActions.navigateIfAllowed(
                    Screen.AddGroupSession,
                    applicationViewModel::canNavigateTo,
                )
              },
              onEventCardClick = { eventId, kind ->
                navController.openEventDetails(
                    entry,
                    navigationActions,
                    applicationViewModel::canNavigateTo,
                    eventId,
                    kind,
                )
              },
              onMoreStatsClick = { subject ->
                navController.runIfCurrentEntry(entry) {
                  navigationActions.navigateIfAllowed(
                      Screen.SubjectStatsDetail(subject),
                      applicationViewModel::canNavigateTo,
                  )
                }
              },
          )
        }
      }

      composable(
          Screen.SubjectStatsDetail.ROUTE,
          arguments = listOf(navArgument(Screen.SUBJECT_ARGUMENT) { type = NavType.StringType }),
      ) { entry ->
        val subject = entry.arguments?.getString(Screen.SUBJECT_ARGUMENT) ?: return@composable
        SubjectStatsDetailScreen(
            subject = subject,
            onBackClick = { navController.runIfCurrentEntry(entry, navigationActions::goBack) },
            onEventClick = { eventId ->
              // Statistics are computed from personal events only.
              navController.openEventDetails(
                  entry,
                  navigationActions,
                  applicationViewModel::canNavigateTo,
                  eventId,
                  EventKind.PERSONAL,
              )
            },
        )
      }

      navigation(
          startDestination = Screen.Calendar.route,
          route = Screen.Calendar.name,
      ) {
        composable(Screen.Calendar.route) { entry ->
          CalendarRoute(
              navigationActions = navigationActions,
              onAddEventClick = {
                navigationActions.navigateIfAllowed(
                    Screen.AddEvent,
                    applicationViewModel::canNavigateTo,
                )
              },
              onEventClick = { eventId, kind ->
                navController.openEventDetails(
                    entry,
                    navigationActions,
                    applicationViewModel::canNavigateTo,
                    eventId,
                    kind,
                )
              },
              onAddGroupSessionClick = {
                navigationActions.navigateIfAllowed(
                    Screen.AddGroupSession,
                    applicationViewModel::canNavigateTo,
                )
              },
          )
        }
      }

      navigation(
          startDestination = Screen.AddEvent.route,
          route = Screen.AddEvent.name,
      ) {
        val renderAddEvent: @Composable (EventKind, String) -> Unit = { initialKind, routePrefix ->
          AddEventScreen(
              initialKind = initialKind,
              onBackClick = {
                if (navigationActions.currentRoute().startsWith(routePrefix)) {
                  navigationActions.goBack()
                }
              },
              onEventSaved = {
                if (navigationActions.currentRoute().startsWith(routePrefix)) {
                  navigationActions.goBack()
                }
              },
          )
        }

        composable(Screen.AddEvent.route) {
          renderAddEvent(EventKind.PERSONAL, Screen.AddEvent.route)
        }

        composable(Screen.AddGroupSession.route) {
          renderAddEvent(EventKind.GROUP_SESSION, Screen.AddGroupSession.route)
        }

        editEventDestination(navController, navigationActions)
      }

      composable(
          Screen.EventDetails.ROUTE,
          arguments =
              listOf(
                  navArgument(Screen.EVENT_ID_ARGUMENT) { type = NavType.StringType },
                  navArgument(Screen.EVENT_KIND_ARGUMENT) {
                    type = NavType.StringType
                    defaultValue = EventKind.PERSONAL.name
                  },
              ),
      ) { entry ->
        val eventId = entry.arguments?.getString(Screen.EVENT_ID_ARGUMENT) ?: return@composable
        val kind = eventKindArgument(entry.arguments?.getString(Screen.EVENT_KIND_ARGUMENT))
        val viewModel = eventDetailsViewModel()
        val eventEdited by
            entry.savedStateHandle
                .getStateFlow(EVENT_EDITED_RESULT, false)
                .collectAsStateWithLifecycle()
        LaunchedEffect(eventEdited) {
          if (eventEdited) {
            viewModel.loadEvent(eventId, kind, refresh = true)
            entry.savedStateHandle[EVENT_EDITED_RESULT] = false
          }
        }
        EventDetailsScreen(
            eventId = eventId,
            kind = kind,
            viewModel = viewModel,
            onNavigateBack = { navController.runIfCurrentEntry(entry, navigationActions::goBack) },
            onEditComment = { id ->
              navController.runIfCurrentEntry(entry) {
                navigationActions.navigateIfAllowed(
                    Screen.SessionComment(id),
                    applicationViewModel::canNavigateTo,
                )
              }
            },
            onEdit = { selectedEventId, selectedKind ->
              navController.runIfCurrentEntry(entry) {
                navigationActions.navigateIfAllowed(
                    Screen.EditEvent(selectedEventId, selectedKind),
                    applicationViewModel::canNavigateTo,
                )
              }
            },
        )
      }

      sessionCommentDestination(navController, navigationActions)

      navigation(
          startDestination = Screen.GroupSession.route,
          route = Screen.GroupSession.name,
      ) {
        composable(Screen.GroupSession.route) {
          GroupSessionScreen(
              navigationActions = navigationActions,
              onAddSessionClick = {
                navigationActions.navigateIfAllowed(
                    Screen.AddGroupSession,
                    applicationViewModel::canNavigateTo,
                )
              },
              onEditSessionClick = { sessionId ->
                navigationActions.navigateIfAllowed(
                    Screen.EditEvent(sessionId, EventKind.GROUP_SESSION),
                    applicationViewModel::canNavigateTo,
                )
              },
          )
        }
      }

      navigation(
          startDestination = Screen.Settings.route,
          route = Screen.Settings.name,
      ) {
        composable(Screen.Settings.route) {
          SettingsScreen(
              onBackClick = navigationActions::goBack,
              onModifyPreferencesClick = {
                navigationActions.navigateIfAllowed(
                    Screen.Preferences,
                    applicationViewModel::canNavigateTo,
                )
              },
          )
        }
      }
    }
  }
}

/** Registers the editor shared by personal event details and the group session list. */
private fun NavGraphBuilder.editEventDestination(
    navController: NavHostController,
    navigationActions: NavigationActions,
) {
  composable(
      route = Screen.EditEvent.ROUTE,
      arguments =
          listOf(
              navArgument(Screen.EVENT_ID_ARGUMENT) { type = NavType.StringType },
              navArgument(Screen.EVENT_KIND_ARGUMENT) {
                type = NavType.StringType
                defaultValue = EventKind.PERSONAL.name
              },
          ),
  ) { entry ->
    val eventId = entry.arguments?.getString(Screen.EVENT_ID_ARGUMENT).orEmpty()
    if (eventId.isBlank()) {
      LaunchedEffect(Unit) { navController.runIfCurrentEntry(entry, navigationActions::goBack) }
      return@composable
    }
    val kind = eventKindArgument(entry.arguments?.getString(Screen.EVENT_KIND_ARGUMENT))
    EditEventScreen(
        eventId = eventId,
        eventKind = kind,
        onBackClick = { navController.runIfCurrentEntry(entry, navigationActions::goBack) },
        onEventSaved = {
          navController.runIfCurrentEntry(entry) {
            navController
                .previousEventDetails(eventId, kind)
                ?.savedStateHandle
                ?.set(EVENT_EDITED_RESULT, true)
            navigationActions.goBack()
          }
        },
        onEventDelete = {
          navController.runIfCurrentEntry(entry) {
            if (navController.previousEventDetails(eventId, kind) != null) {
              navigationActions.goBackPast(Screen.EventDetails(eventId, kind))
            } else {
              navigationActions.goBack()
            }
          }
        },
    )
  }
}

/**
 * Registers the Session comment screen. A blank event ID goes straight back; Back, Cancel and a
 * successful Save return to the previous screen.
 */
internal fun NavGraphBuilder.sessionCommentDestination(
    navController: NavHostController,
    navigationActions: NavigationActions,
) {
  composable(
      Screen.SessionComment.ROUTE,
      arguments = listOf(navArgument(Screen.EVENT_ID_ARGUMENT) { type = NavType.StringType }),
  ) { entry ->
    val eventId = entry.arguments?.getString(Screen.EVENT_ID_ARGUMENT).orEmpty()
    if (eventId.isBlank()) {
      LaunchedEffect(Unit) { navController.runIfCurrentEntry(entry, navigationActions::goBack) }
      return@composable
    }
    SessionCommentScreen(
        eventId = eventId,
        onNavigateBack = { navController.runIfCurrentEntry(entry, navigationActions::goBack) },
        onSaved = { navController.runIfCurrentEntry(entry, navigationActions::goBack) },
    )
  }
}

/**
 * Opens the Event details of [eventId] from the screen of [entry]. Does nothing when [entry] is no
 * longer current, so a repeated tap opens the screen once, or when [isAllowed] refuses the
 * destination.
 */
private fun NavHostController.openEventDetails(
    entry: NavBackStackEntry,
    navigationActions: NavigationActions,
    isAllowed: (Screen) -> Boolean,
    eventId: String,
    kind: EventKind,
) {
  runIfCurrentEntry(entry) {
    navigationActions.navigateIfAllowed(Screen.EventDetails(eventId, kind), isAllowed)
  }
}

/** Finds the preceding Details entry with the same event ID and kind. */
private fun NavHostController.previousEventDetails(
    eventId: String,
    kind: EventKind,
): NavBackStackEntry? {
  return previousBackStackEntry?.takeIf {
    it.destination.route == Screen.EventDetails.ROUTE &&
        it.arguments?.getString(Screen.EVENT_ID_ARGUMENT) == eventId &&
        eventKindArgument(it.arguments?.getString(Screen.EVENT_KIND_ARGUMENT)) == kind
  }
}

/** Runs a navigation callback only while its originating back-stack entry is current. */
private fun NavHostController.runIfCurrentEntry(entry: NavBackStackEntry, action: () -> Unit) {
  if (currentBackStackEntry == entry) action()
}
