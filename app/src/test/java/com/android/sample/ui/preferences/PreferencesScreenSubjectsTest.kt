// Co-authored-by: Claude Opus 5.5
// Co-authored-by: Claude Sonnet 5.5
package com.android.sample.ui.preferences

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.text.TextRange
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.sample.R
import com.android.sample.model.auth.UserAccount
import com.android.sample.model.preferences.PreferencesRepository
import com.android.sample.model.preferences.UserPreferences
import com.android.sample.model.subject.InMemoryTrackedSubjectRepository
import com.android.sample.model.subject.TrackedSubjectError
import com.android.sample.model.subject.TrackedSubjectException
import com.android.sample.model.subject.TrackedSubjectRepository
import com.android.sample.ui.auth.TestAuthRepository
import com.android.sample.ui.preferences.PreferencesScreenTestTags as Tags
import com.android.sample.ui.sharedComponents.TextLimitMessageTestTags
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import org.mockito.kotlin.any

/** Checks the "Choose subjects to track" section of [PreferencesScreen]. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class PreferencesScreenSubjectsTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val context = ApplicationProvider.getApplicationContext<Context>()
  private val userId = "user-1"
  private lateinit var tracked: InMemoryTrackedSubjectRepository
  private var saved = 0

  @Before
  fun setUp() = runTest {
    Dispatchers.setMain(UnconfinedTestDispatcher())
    tracked = InMemoryTrackedSubjectRepository()
    saved = 0
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  /** Opens the screen in edit mode, where Save only enables once something changed. */
  private fun launch(
      subjects: TrackedSubjectRepository = tracked,
      restorationTester: StateRestorationTester? = null,
  ) {
    val preferences = mock(PreferencesRepository::class.java)
    runBlocking {
      `when`(preferences.getPreferences(userId))
          .thenReturn(Result.success(UserPreferences(userId = userId)))
      `when`(preferences.savePreferences(any())).thenReturn(Result.success(Unit))
    }
    val auth = TestAuthRepository()
    auth.currentUser.value = UserAccount(userId, null, null)
    val viewModel = PreferencesViewModel(preferences, auth, subjects)
    val screen: @Composable () -> Unit = {
      PreferencesScreen(
          viewModel = viewModel,
          onImportClick = {},
          onSaved = { saved++ },
          onBack = {},
      )
    }
    if (restorationTester == null) composeTestRule.setContent(screen)
    else restorationTester.setContent(screen)
  }

  /**
   * Scrolls to the node and triggers its click action. The pinned Save button overlaps the bottom
   * of the scrolled content, so a touch at the node's position could land on Save instead.
   */
  private fun SemanticsNodeInteraction.activate() =
      performScrollTo().performSemanticsAction(SemanticsActions.OnClick)

  private fun addSubject(name: String) {
    composeTestRule.onNodeWithTag(Tags.SUBJECT_INPUT).performScrollTo().performTextInput(name)
    composeTestRule.onNodeWithTag(Tags.SUBJECT_ADD_BUTTON).activate()
  }

  private fun counter(tracked: Int, total: Int) =
      context.resources.getQuantityString(
          R.plurals.preferences_subjects_counter,
          total,
          tracked,
          total,
      )

  @Test
  fun emptyState_showsHeadingSubtitleAndAddRowButNoCards() {
    launch()

    composeTestRule.onNodeWithTag(Tags.SUBJECTS_LABEL).performScrollTo().assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(Tags.SUBJECTS_LABEL)
        .assertTextEquals(context.getString(R.string.preferences_subjects_label))
    composeTestRule
        .onNodeWithTag(Tags.SUBJECTS_SUBTITLE)
        .assertTextEquals(context.getString(R.string.preferences_subjects_subtitle))
    composeTestRule.onNodeWithTag(Tags.SUBJECT_INPUT).performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag(Tags.SUBJECT_ADD_BUTTON).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(Tags.SUBJECTS_COUNTER).assertDoesNotExist()
  }

  @Test
  fun addSubject_showsATrackedCardAndUpdatesTheCounter() {
    launch()

    addSubject("Algebra")

    composeTestRule
        .onNodeWithTag(Tags.subjectCard("Algebra"))
        .performScrollTo()
        .assertIsDisplayed()
        .assertIsOn()
    composeTestRule.onNodeWithTag(Tags.SUBJECTS_COUNTER).assertTextEquals(counter(1, 1))
    // The field was cleared, so there is nothing left to add.
    composeTestRule.onNodeWithTag(Tags.SUBJECT_ADD_BUTTON).assertIsNotEnabled()
  }

  @Test
  fun addSubject_viaTheKeyboardDoneKey() {
    launch()

    composeTestRule.onNodeWithTag(Tags.SUBJECT_INPUT).performScrollTo().performTextInput("Algebra")
    composeTestRule.onNodeWithTag(Tags.SUBJECT_INPUT).performImeAction()

    composeTestRule.onNodeWithTag(Tags.subjectCard("Algebra")).performScrollTo().assertIsOn()
    composeTestRule.onNodeWithTag(Tags.SUBJECT_ADD_BUTTON).assertIsNotEnabled()
  }

  @Test
  fun doneKeyOnBlankInput_addsNothing() {
    launch()

    composeTestRule.onNodeWithTag(Tags.SUBJECT_INPUT).performScrollTo().performTextInput("  ")
    composeTestRule.onNodeWithTag(Tags.SUBJECT_INPUT).performImeAction()

    composeTestRule.onNodeWithTag(Tags.SUBJECTS_COUNTER).assertDoesNotExist()
  }

  @Test
  fun addSubject_enablesAddOnlyForNonBlankInput() {
    launch()
    val input = composeTestRule.onNodeWithTag(Tags.SUBJECT_INPUT)

    input.performScrollTo().performTextInput("   ")
    composeTestRule.onNodeWithTag(Tags.SUBJECT_ADD_BUTTON).assertIsNotEnabled()
    input.performTextInput("Algebra")

    composeTestRule.onNodeWithTag(Tags.SUBJECT_ADD_BUTTON).assertIsEnabled()
  }

  /** A name that fills the field shows the limit message, which goes away once it is added. */
  @Test
  fun subjectName_atTheLengthLimit_showsAMessageUntilAdded() {
    launch()
    val input = composeTestRule.onNodeWithTag(Tags.SUBJECT_INPUT)
    val message = composeTestRule.onNodeWithTag(TextLimitMessageTestTags.MESSAGE)

    input.performScrollTo().performTextInput("a".repeat(MAX_SUBJECT_LENGTH - 1))
    message.assertDoesNotExist()
    input.performTextInput("aa")
    message.performScrollTo().assertIsDisplayed()

    composeTestRule.onNodeWithTag(Tags.SUBJECT_ADD_BUTTON).activate()

    message.assertDoesNotExist()
    // The extra character was dropped, so the added subject has exactly the longest allowed name.
    composeTestRule
        .onNodeWithTag(Tags.subjectCard("a".repeat(MAX_SUBJECT_LENGTH)))
        .performScrollTo()
        .assertIsOn()
  }

  /** An emoji that does not fit shows the message one character early, until the name is added. */
  @Test
  fun subjectName_whenAnEmojiIsCut_showsAMessageUntilAdded() {
    launch()
    val input = composeTestRule.onNodeWithTag(Tags.SUBJECT_INPUT)
    val message = composeTestRule.onNodeWithTag(TextLimitMessageTestTags.MESSAGE)

    input.performScrollTo().performTextInput("a".repeat(MAX_SUBJECT_LENGTH - 1))
    input.performTextInput("😀")
    message.performScrollTo().assertIsDisplayed()

    // Moving the cursor does not change the text, so the message stays.
    input.performTextInputSelection(TextRange(0))
    message.assertExists()

    composeTestRule.onNodeWithTag(Tags.SUBJECT_ADD_BUTTON).activate()

    message.assertDoesNotExist()
  }

  @Test
  fun untickingASubject_showsNotTrackedAndUpdatesTheCounter() = runTest {
    tracked.saveDecisions(userId, mapOf("Algebra" to true, "Biology" to true))
    launch()
    composeTestRule.onNodeWithTag(Tags.SUBJECTS_COUNTER).performScrollTo()
    composeTestRule.onNodeWithTag(Tags.SUBJECTS_COUNTER).assertTextEquals(counter(2, 2))
    val notTracked = context.getString(R.string.preferences_subjects_not_tracked)

    composeTestRule.onNodeWithTag(Tags.subjectCard("Algebra")).activate()

    composeTestRule.onNodeWithTag(Tags.SUBJECTS_COUNTER).assertTextEquals(counter(1, 2))
    composeTestRule.onNodeWithText(notTracked).assertIsDisplayed()

    composeTestRule.onNodeWithTag(Tags.subjectCard("Algebra")).activate()

    composeTestRule.onNodeWithTag(Tags.SUBJECTS_COUNTER).assertTextEquals(counter(2, 2))
    composeTestRule.onNodeWithText(notTracked).assertDoesNotExist()
  }

  @Test
  fun edits_areNotStoredUntilSaveIsTapped() = runTest {
    tracked.saveDecisions(userId, mapOf("Algebra" to true))
    launch()

    composeTestRule.onNodeWithTag(Tags.subjectCard("Algebra")).activate()
    addSubject("Chemistry")

    val before = tracked.observeDecisions(userId).first().getOrThrow()
    assertTrue(before.isTracked("Algebra"))
    assertFalse(before.isDecided("Chemistry"))
    assertEquals(0, saved)
  }

  @Test
  fun save_persistsTheSubjectsAndCallsOnSaved() = runTest {
    tracked.saveDecisions(userId, mapOf("Algebra" to true))
    // A stored priority, so there is no default left to store.
    tracked.savePriority(userId, "Algebra", 3)
    launch()
    // Nothing changed yet, so Save is disabled in edit mode.
    composeTestRule.onNodeWithTag(Tags.SAVE_BUTTON).assertIsNotEnabled()

    composeTestRule.onNodeWithTag(Tags.subjectCard("Algebra")).activate()
    addSubject("Chemistry")
    composeTestRule.onNodeWithTag(Tags.SAVE_BUTTON).assertIsEnabled().performClick()

    val after = tracked.observeDecisions(userId).first().getOrThrow()
    assertFalse(after.isTracked("Algebra"))
    assertTrue(after.isTracked("Chemistry"))
    assertEquals(1, saved)
  }

  @Test
  fun atFiftySubjects_addIsDisabledWithAMessage_butSubjectsCanStillBeToggled() = runTest {
    tracked.saveDecisions(userId, (1..MAX_SUBJECTS).associate { "Subject $it" to true })
    launch()

    composeTestRule.onNodeWithTag(Tags.SUBJECTS_LIMIT_MESSAGE).performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag(Tags.SUBJECT_ADD_BUTTON).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(Tags.SUBJECTS_COUNTER).assertTextEquals(counter(50, 50))

    composeTestRule.onNodeWithTag(Tags.subjectCard("Subject 7")).activate()

    composeTestRule.onNodeWithTag(Tags.SUBJECTS_COUNTER).assertTextEquals(counter(49, 50))
  }

  @Test
  fun save_whenSubjectsFail_showsAnErrorAndStaysOpenWithTheDraft() = runTest {
    val failing =
        object : TrackedSubjectRepository by tracked {
          override suspend fun saveDecisions(ownerId: String, decisions: Map<String, Boolean>) =
              Result.failure<Unit>(TrackedSubjectException(TrackedSubjectError.STORAGE_FAILURE))
        }
    launch(failing)
    addSubject("Chemistry")

    composeTestRule.onNodeWithTag(Tags.SAVE_BUTTON).assertIsEnabled().performClick()

    // The error sits above the pinned Save button, so no scrolling is needed to see it.
    composeTestRule
        .onNodeWithTag(Tags.SUBJECTS_SAVE_ERROR)
        .assertIsDisplayed()
        .assertTextEquals(context.getString(R.string.preferences_subjects_save_failed))
    composeTestRule.onNodeWithTag(Tags.subjectCard("Chemistry")).assertExists()
    assertEquals(0, saved)
  }

  /** Stores each of [subjects] as tracked with a priority, so Save starts disabled. */
  private suspend fun seedRated(vararg subjects: String) {
    tracked.saveDecisions(userId, subjects.associateWith { true })
    subjects.forEach { tracked.savePriority(userId, it, 3) }
  }

  // Tapping the trash can removes only that card and enables Save, without writing yet.
  @Test
  fun trashCan_removesTheCardAndEnablesSaveWithoutWriting() = runTest {
    seedRated("Algebra", "Biology")
    launch()
    composeTestRule.onNodeWithTag(Tags.SAVE_BUTTON).assertIsNotEnabled()

    composeTestRule.onNodeWithTag(Tags.subjectDeleteButton("Algebra")).activate()

    composeTestRule.onNodeWithTag(Tags.subjectCard("Algebra")).assertDoesNotExist()
    composeTestRule.onNodeWithTag(Tags.subjectCard("Biology")).assertIsOn()
    composeTestRule.onNodeWithTag(Tags.SUBJECTS_COUNTER).assertTextEquals(counter(1, 1))
    composeTestRule.onNodeWithTag(Tags.SAVE_BUTTON).assertIsEnabled()
    assertTrue(tracked.observeDecisions(userId).first().getOrThrow().isTracked("Algebra"))
  }

  // Saving after a deletion removes the subject from storage and leaves the screen.
  @Test
  fun save_afterDeleting_removesTheSubjectFromStorage() = runTest {
    seedRated("Algebra")
    launch()

    composeTestRule.onNodeWithTag(Tags.subjectDeleteButton("Algebra")).activate()
    composeTestRule.onNodeWithTag(Tags.SAVE_BUTTON).performClick()

    assertFalse(tracked.observeDecisions(userId).first().getOrThrow().isDecided("Algebra"))
    assertEquals(1, saved)
  }

  // Unticked cards have a trash can too, and deleting the last card removes the counter.
  @Test
  fun trashCan_onTheOnlyUntickedSubject_leavesAnEmptyList() = runTest {
    tracked.saveDecisions(userId, mapOf("Algebra" to false))
    launch()

    composeTestRule.onNodeWithTag(Tags.subjectDeleteButton("Algebra")).activate()

    composeTestRule.onNodeWithTag(Tags.subjectCard("Algebra")).assertDoesNotExist()
    composeTestRule.onNodeWithTag(Tags.SUBJECTS_COUNTER).assertDoesNotExist()
  }

  // Screen readers hear which subject a trash can deletes.
  @Test
  fun trashCan_isDescribedWithTheSubjectName() = runTest {
    seedRated("Algebra")
    launch()

    composeTestRule
        .onNodeWithTag(Tags.subjectDeleteButton("Algebra"))
        .assertContentDescriptionEquals(
            context.getString(R.string.preferences_subjects_delete_description, "Algebra")
        )
  }

  // Deleting takes focus away from the name field, as deleting a task does.
  @Test
  fun trashCan_clearsTheFocusOfTheNameField() = runTest {
    seedRated("Algebra")
    launch()
    composeTestRule.onNodeWithTag(Tags.SUBJECT_INPUT).performScrollTo().performTextInput("Bio")
    composeTestRule.onNodeWithTag(Tags.SUBJECT_INPUT).assertIsFocused()

    composeTestRule.onNodeWithTag(Tags.subjectDeleteButton("Algebra")).activate()

    composeTestRule.onNodeWithTag(Tags.SUBJECT_INPUT).assertIsNotFocused()
  }

  // At the subject limit, deleting one lets the student add again.
  @Test
  fun trashCan_atTheLimit_removesTheLimitMessage() = runTest {
    tracked.saveDecisions(userId, (1..MAX_SUBJECTS).associate { "Subject $it" to true })
    launch()

    composeTestRule.onNodeWithTag(Tags.subjectDeleteButton("Subject 7")).activate()

    composeTestRule.onNodeWithTag(Tags.SUBJECTS_LIMIT_MESSAGE).assertDoesNotExist()
    composeTestRule.onNodeWithTag(Tags.SUBJECTS_COUNTER).assertTextEquals(counter(49, 49))
  }

  // A deletion that is not saved yet survives a configuration change.
  @Test
  fun pendingDeletion_survivesStateRestoration() = runTest {
    seedRated("Algebra", "Biology")
    val restorationTester = StateRestorationTester(composeTestRule)
    launch(restorationTester = restorationTester)
    composeTestRule.onNodeWithTag(Tags.subjectDeleteButton("Algebra")).activate()

    restorationTester.emulateSavedInstanceStateRestore()

    composeTestRule.onNodeWithTag(Tags.subjectCard("Algebra")).assertDoesNotExist()
    composeTestRule.onNodeWithTag(Tags.subjectCard("Biology")).assertExists()
    composeTestRule.onNodeWithTag(Tags.SAVE_BUTTON).assertIsEnabled()
  }

  @Test
  fun preview_showsTheSectionWithItsSubjects() {
    composeTestRule.setContent { TrackedSubjectsSectionPreview() }

    composeTestRule.onNodeWithTag(Tags.SUBJECTS_LABEL).assertIsDisplayed()
    composeTestRule.onNodeWithTag(Tags.subjectCard("Algebra")).assertIsDisplayed()
  }
}
