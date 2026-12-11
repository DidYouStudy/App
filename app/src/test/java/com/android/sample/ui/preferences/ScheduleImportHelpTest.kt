// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5
package com.android.sample.ui.preferences

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.sample.R
import com.android.sample.model.auth.UserAccount
import com.android.sample.model.event.EventType
import com.android.sample.model.preferences.PreferencesRepository
import com.android.sample.model.preferences.UserPreferences
import com.android.sample.model.subject.InMemoryTrackedSubjectRepository
import com.android.sample.ui.auth.TestAuthRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class ScheduleImportHelpTest {
  @get:Rule val composeRule = createComposeRule()

  private val helpButtonDescription =
      ApplicationProvider.getApplicationContext<Context>()
          .getString(R.string.preferences_import_schedule_help_description)
  private val helpLink =
      ApplicationProvider.getApplicationContext<Context>()
          .getString(R.string.preferences_import_help_link)
  private val userId = "import-help-user"

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  // The help button is right of Import, aligned at the top, square, and 56 dp high.
  @Test
  fun helpButton_isRightOfImportAtSameHeight() {
    renderStateless()
    val import = composeRule.onNodeWithTag(Tags.IMPORT_SCHEDULE_BUTTON)
    val help = composeRule.onNodeWithContentDescription(helpButtonDescription)
    help.assertIsDisplayed().assertHasClickAction()
    val importBounds = import.getBoundsInRoot()
    val helpBounds = help.getBoundsInRoot()
    assertTrue(helpBounds.left >= importBounds.right)
    assertEquals(importBounds.top, helpBounds.top)
    assertEquals(importBounds.bottom - importBounds.top, helpBounds.bottom - helpBounds.top)
    assertEquals(helpBounds.right - helpBounds.left, helpBounds.bottom - helpBounds.top)
    val height = helpBounds.bottom - helpBounds.top
    assertEquals(56f, height.value, 0.5f)
  }

  // The existing import action still invokes its callback and opens no help dialog.
  @Test
  fun importButton_unchanged() {
    var imports = 0
    renderStateless(onImportClick = { imports++ })
    composeRule.onNodeWithTag(Tags.IMPORT_SCHEDULE_BUTTON).performClick()
    assertEquals(1, imports)
    composeRule.onNodeWithTag(Tags.IMPORT_HELP_DIALOG).assertDoesNotExist()
  }

  // Opening help exposes the exact dialog structure and instructional text.
  @Test
  fun tappingHelp_opensDialogWithExactContent() {
    var imports = 0
    renderStateless(onImportClick = { imports++ })
    openHelp()
    composeRule.onNodeWithTag(Tags.IMPORT_HELP_DIALOG, true).assertIsDisplayed()
    composeRule.onNodeWithTag(Tags.IMPORT_HELP_ICON, true).assertIsDisplayed()
    composeRule.onNodeWithTag(Tags.IMPORT_HELP_STEPS, true).assertIsDisplayed()
    composeRule
        .onNodeWithText(
            ApplicationProvider.getApplicationContext<Context>()
                .getString(R.string.preferences_import_help_title),
            true,
        )
        .assertIsDisplayed()
    val steps =
        listOf(
            ApplicationProvider.getApplicationContext<Context>()
                .getString(R.string.preferences_import_help_step_one, helpLink),
            ApplicationProvider.getApplicationContext<Context>()
                .getString(R.string.preferences_import_help_step_two),
            ApplicationProvider.getApplicationContext<Context>()
                .getString(R.string.preferences_import_help_step_three),
            ApplicationProvider.getApplicationContext<Context>()
                .getString(R.string.preferences_import_help_step_four),
            ApplicationProvider.getApplicationContext<Context>()
                .getString(R.string.preferences_import_help_step_five),
        )
    steps.forEachIndexed { index, text ->
      composeRule.onNodeWithTag(Tags.importHelpStep(index + 1), true).assertTextEquals(text)
      composeRule
          .onNode(
              hasText(
                  ApplicationProvider.getApplicationContext<Context>()
                      .getString(R.string.preferences_import_help_step_number, index + 1)
              ) and hasAnyAncestor(hasTestTag(Tags.IMPORT_HELP_DIALOG))
          )
          .assertIsDisplayed()
    }
    composeRule
        .onNodeWithTag(Tags.IMPORT_HELP_CONFIRM_BUTTON)
        .assertTextEquals(
            ApplicationProvider.getApplicationContext<Context>()
                .getString(R.string.preferences_import_help_understood)
        )
    assertEquals(0, imports)
  }

  // Confirming closes only the help dialog and permits reopening it.
  @Test
  fun understood_closesDialog() {
    var imports = 0
    renderStateless(onImportClick = { imports++ })
    openHelp()
    composeRule.onNodeWithTag(Tags.IMPORT_HELP_CONFIRM_BUTTON, true).performClick()
    composeRule.onNodeWithTag(Tags.IMPORT_HELP_DIALOG).assertDoesNotExist()
    assertEquals(0, imports)
    openHelp()
    composeRule.onNodeWithTag(Tags.IMPORT_HELP_DIALOG, true).assertIsDisplayed()
  }

  // The stateful screen keeps the selected two-hour session and performs no save after help closes.
  @Test
  fun closingDialog_keepsUnsavedChoices() {
    Dispatchers.setMain(UnconfinedTestDispatcher())
    val repository = FakePreferencesRepository(UserPreferences(userId = userId))
    val viewModel = createViewModel(repository)
    composeRule.setContent {
      PreferencesScreen(viewModel = viewModel, onImportClick = {}, onSaved = {}, onBack = {})
    }
    composeRule.onNodeWithTag(Tags.SESSION_LENGTH_2_HOURS).performScrollTo().performClick()
    composeRule.onNodeWithTag(Tags.SESSION_LENGTH_2_HOURS).assertIsSelected()
    openHelp()
    composeRule.onNodeWithTag(Tags.IMPORT_HELP_CONFIRM_BUTTON, true).performClick()
    composeRule.onNodeWithTag(Tags.SESSION_LENGTH_2_HOURS).assertIsSelected()
    assertEquals(0, repository.saveCalls)
  }

  // An open help dialog survives saved-instance-state restoration.
  @Test
  fun dialogOpenState_survivesRotation() {
    val restoration = StateRestorationTester(composeRule)
    restoration.setContent { RenderStateless() }
    openHelp()
    restoration.emulateSavedInstanceStateRestore()
    composeRule.onNodeWithTag(Tags.IMPORT_HELP_DIALOG, true).assertIsDisplayed()
  }

  // A closed help dialog remains closed after saved-instance-state restoration.
  @Test
  fun closedDialog_staysClosedAfterRotation() {
    val restoration = StateRestorationTester(composeRule)
    restoration.setContent { RenderStateless() }
    composeRule.onNodeWithContentDescription(helpButtonDescription).assertIsDisplayed()
    restoration.emulateSavedInstanceStateRestore()
    composeRule.onNodeWithTag(Tags.IMPORT_HELP_DIALOG).assertDoesNotExist()
  }

  // The schedule link opens the EPFL site without dismissing help.
  @Test
  fun isaLink_opensIsaInBrowser() {
    val opened = mutableListOf<String>()
    renderStateless(
        uriHandler =
            object : UriHandler {
              override fun openUri(uri: String) {
                opened += uri
              }
            }
    )
    openHelp()
    val link = composeRule.onNodeWithTag(Tags.importHelpStep(1), true)
    link.assertHasClickAction().performClick()
    assertEquals(listOf("https://isa.epfl.ch"), opened)
    composeRule.onNodeWithTag(Tags.IMPORT_HELP_DIALOG, true).assertIsDisplayed()
  }

  // The first step styles the schedule link as an underlined primary-color link with its label.
  @Test
  fun isaLink_hasPrimaryUnderlineAndAccessibilityLabel() {
    var primary = Color.Unspecified
    composeRule.setContent {
      MaterialTheme {
        primary = MaterialTheme.colorScheme.primary
        RenderStateless()
      }
    }
    openHelp()
    val config = composeRule.onNodeWithTag(Tags.importHelpStep(1), true).fetchSemanticsNode().config
    val text = config[SemanticsProperties.Text].first()
    val stepOne =
        ApplicationProvider.getApplicationContext<Context>()
            .getString(R.string.preferences_import_help_step_one, helpLink)
    val linkStart = stepOne.indexOf(helpLink)
    val linkStyle =
        text.spanStyles.single { it.start == linkStart && it.end == linkStart + helpLink.length }
    assertEquals(primary, linkStyle.item.color)
    assertEquals(TextDecoration.Underline, linkStyle.item.textDecoration)
    assertEquals(
        ApplicationProvider.getApplicationContext<Context>()
            .getString(R.string.preferences_import_help_link_click_label),
        config[SemanticsActions.OnClick].label,
    )
  }

  // The steps column is scrollable, step 5 can be scrolled to, and the confirmation stays
  // displayed.
  // Real overflow at large fonts is not reproducible under Robolectric and is checked on the
  // emulator.
  @Test
  @Config(qualifiers = "w320dp-h480dp")
  fun largestFont_stepsAreScrollableAndUnderstoodStaysVisible() {
    composeRule.setContent {
      CompositionLocalProvider(
          LocalDensity provides Density(LocalDensity.current.density, fontScale = 2f)
      ) {
        RenderStateless()
      }
    }
    openHelp()
    composeRule.onNodeWithTag(Tags.IMPORT_HELP_CONFIRM_BUTTON, true).assertIsDisplayed()
    composeRule.onNodeWithTag(Tags.IMPORT_HELP_STEPS, true).assert(hasScrollAction())
    composeRule.onNodeWithTag(Tags.importHelpStep(5), true).performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag(Tags.IMPORT_HELP_CONFIRM_BUTTON, true).assertIsDisplayed()
  }

  // The standalone dialog invokes its dismissal callback once.
  @Test
  fun dialogAlone_confirmCallsOnDismissOnce() {
    var dismisses = 0
    composeRule.setContent { ScheduleImportHelpDialog(onDismiss = { dismisses++ }) }
    composeRule.onNodeWithTag(Tags.IMPORT_HELP_CONFIRM_BUTTON, true).performClick()
    assertEquals(1, dismisses)
  }

  // The light preview renders the dialog.
  @Test
  @GraphicsMode(GraphicsMode.Mode.NATIVE)
  fun lightPreview_renders() {
    composeRule.setContent { ScheduleImportHelpDialogLightPreview() }
    composeRule.onNodeWithTag(Tags.IMPORT_HELP_DIALOG).assertIsDisplayed()
  }

  // The dark preview renders the dialog.
  @Test
  @GraphicsMode(GraphicsMode.Mode.NATIVE)
  fun darkPreview_renders() {
    composeRule.setContent { ScheduleImportHelpDialogDarkPreview() }
    composeRule.onNodeWithTag(Tags.IMPORT_HELP_DIALOG).assertIsDisplayed()
  }

  // The stateful screen wires help during onboarding.
  @Test
  fun helpButton_inOnboarding() {
    Dispatchers.setMain(UnconfinedTestDispatcher())
    val repository = FakePreferencesRepository(UserPreferences(userId = userId))
    val viewModel = createViewModel(repository)
    composeRule.setContent {
      PreferencesScreen(viewModel = viewModel, onImportClick = {}, onSaved = {}, onBack = null)
    }
    composeRule.onNodeWithContentDescription(helpButtonDescription).assertIsDisplayed()
  }

  // The stateful screen wires help in edit mode.
  @Test
  fun helpButton_inEditMode() {
    Dispatchers.setMain(UnconfinedTestDispatcher())
    val repository = FakePreferencesRepository(UserPreferences(userId = userId))
    val viewModel = createViewModel(repository)
    composeRule.setContent {
      PreferencesScreen(viewModel = viewModel, onImportClick = {}, onSaved = {}, onBack = {})
    }
    composeRule.onNodeWithContentDescription(helpButtonDescription).assertIsDisplayed()
  }

  private fun openHelp() {
    composeRule.onNodeWithContentDescription(helpButtonDescription).performClick()
  }

  private fun renderStateless(
      onImportClick: () -> Unit = {},
      uriHandler: UriHandler? = null,
  ) {
    composeRule.setContent {
      val content: @Composable () -> Unit = { RenderStateless(onImportClick) }
      if (uriHandler == null) content()
      else CompositionLocalProvider(LocalUriHandler provides uriHandler) { content() }
    }
  }

  @Composable
  private fun RenderStateless(onImportClick: () -> Unit = {}) {
    PreferenceScreenStateless(
        selectedStudyTimes = listOf(StudyTime.MORNING),
        selectedSessionLength = SessionLength.ONE_HOUR,
        selectedBreakDuration = BreakDuration.TEN_MIN,
        selectedBreakFrequency = BreakFrequency.EVERY_45_MIN,
        selectedTrackedEventTypes = listOf(EventType.STUDY_SESSION),
        onImportClick = onImportClick,
        onAddLocationClick = {},
        onStudyTimeToggle = {},
        onSessionLengthSelect = {},
        onBreakDurationSelect = {},
        onBreakFrequencySelect = {},
        onSaveClick = {},
    )
  }

  private fun createViewModel(repository: PreferencesRepository): PreferencesViewModel {
    val auth = TestAuthRepository().apply { currentUser.value = UserAccount(userId, null, null) }
    return PreferencesViewModel(repository, auth, InMemoryTrackedSubjectRepository())
  }

  private class FakePreferencesRepository(private val initial: UserPreferences) :
      PreferencesRepository {
    var saveCalls = 0

    override suspend fun getPreferences(userId: String): Result<UserPreferences?> =
        Result.success(initial)

    override suspend fun savePreferences(preferences: UserPreferences): Result<Unit> {
      saveCalls++
      return Result.success(Unit)
    }
  }

  private companion object {
    val Tags = PreferencesScreenTestTags
  }
}
