// Co-authored-by: Claude Sonnet 5.5
// Co-authored-by: Claude Opus 5.5
package com.android.sample.ui.preferences

import android.content.Context
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.sample.R
import com.android.sample.model.auth.UserAccount
import com.android.sample.model.preferences.PreferencesRepository
import com.android.sample.model.preferences.UserPreferences
import com.android.sample.model.subject.InMemoryTrackedSubjectRepository
import com.android.sample.model.subject.SubjectPriority
import com.android.sample.model.subject.TrackedSubjectError
import com.android.sample.model.subject.TrackedSubjectException
import com.android.sample.model.subject.TrackedSubjectRepository
import com.android.sample.ui.auth.TestAuthRepository
import com.android.sample.ui.preferences.PreferencesScreenTestTags as Tags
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
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import org.mockito.kotlin.any

/**
 * Checks the subject priorities on the whole [PreferencesScreen], with a real
 * [PreferencesViewModel] and an in-memory repository: what the cards show, what is only a draft,
 * and what Save stores.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class PreferencesScreenPriorityTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val context = ApplicationProvider.getApplicationContext<Context>()
  private val userId = "user-1"
  private lateinit var tracked: InMemoryTrackedSubjectRepository
  private var saved = 0

  /** Delegates to the in-memory repository, but can refuse to store priorities. */
  private inner class FlakyPriorityRepository : TrackedSubjectRepository by tracked {
    var failPriorities = false

    override suspend fun savePriority(
        ownerId: String,
        subject: String,
        priority: Int,
    ): Result<Unit> =
        if (failPriorities) {
          Result.failure(TrackedSubjectException(TrackedSubjectError.STORAGE_FAILURE))
        } else {
          tracked.savePriority(ownerId, subject, priority)
        }
  }

  @Before
  fun setUp() {
    Dispatchers.setMain(UnconfinedTestDispatcher())
    tracked = InMemoryTrackedSubjectRepository()
    saved = 0
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  /** Opens the screen in edit mode, where Save only enables once something changed. */
  private fun launch(subjects: TrackedSubjectRepository = tracked) {
    val preferences = mock(PreferencesRepository::class.java)
    runBlocking {
      `when`(preferences.getPreferences(userId))
          .thenReturn(Result.success(UserPreferences(userId = userId)))
      `when`(preferences.savePreferences(any())).thenReturn(Result.success(Unit))
    }
    val auth = TestAuthRepository()
    auth.currentUser.value = UserAccount(userId, null, null)
    val viewModel = PreferencesViewModel(preferences, auth, subjects)
    composeTestRule.setContent {
      PreferencesScreen(
          viewModel = viewModel,
          onImportClick = {},
          onSaved = { saved++ },
          onBack = {},
      )
    }
  }

  /**
   * Scrolls to the node and triggers its click action. The pinned Save button overlaps the bottom
   * of the scrolled content, so a touch at the node's position could land on Save instead.
   */
  private fun SemanticsNodeInteraction.activate() =
      performScrollTo().performSemanticsAction(SemanticsActions.OnClick)

  private suspend fun storedPriority(subject: String) =
      tracked.observeDecisions(userId).first().getOrThrow().priorityOf(subject)?.value

  /** Stores [subject] as tracked, optionally with a saved [priority]. */
  private suspend fun seedTracked(subject: String, priority: Int? = null) {
    tracked.saveDecisions(userId, mapOf(subject to true))
    if (priority != null) tracked.savePriority(userId, subject, priority)
  }

  private fun label(priority: Int) =
      context.getString(
          R.string.preferences_subjects_priority_label,
          priority,
          SubjectPriority.MAX,
      )

  // The labels sit inside the card header, whose semantics are merged into one node (the
  // checkbox), so they can only be found by their own tag in the unmerged tree.
  private fun priorityLabel(subject: String) =
      composeTestRule.onNodeWithTag(Tags.subjectPriorityLabel(subject), useUnmergedTree = true)

  private fun notTrackedLabel(subject: String) =
      composeTestRule.onNodeWithTag(Tags.subjectNotTrackedLabel(subject), useUnmergedTree = true)

  private fun button(subject: String, priority: Int) =
      composeTestRule.onNodeWithTag(Tags.subjectPriorityButton(subject, priority))

  private fun assertOnlySelected(subject: String, selected: Int) {
    SubjectPriority.ALL.forEach {
      val node = button(subject, it.value).performScrollTo()
      if (it.value == selected) node.assertIsSelected() else node.assertIsNotSelected()
    }
  }

  private fun addSubject(name: String) {
    composeTestRule.onNodeWithTag(Tags.SUBJECT_INPUT).performScrollTo().performTextInput(name)
    composeTestRule.onNodeWithTag(Tags.SUBJECT_ADD_BUTTON).activate()
  }

  @Test
  fun trackedCard_showsTheStoredPriorityAndTheFiveButtons() = runTest {
    seedTracked("Algebra", priority = 4)
    launch()

    // A literal rather than label(4), so a wrong string or swapped format arguments would fail.
    priorityLabel("Algebra")
        .performScrollTo()
        .assertIsDisplayed()
        .assertTextEquals("Priority 4 of 5")
    SubjectPriority.ALL.forEach {
      button("Algebra", it.value).performScrollTo().assertIsDisplayed()
    }
    assertOnlySelected("Algebra", 4)
  }

  @Test
  fun trackedCardWithoutAStoredPriority_showsPriorityThreeOfFiveImmediately() = runTest {
    seedTracked("Algebra")
    launch()

    priorityLabel("Algebra").performScrollTo().assertTextEquals(label(3))
    assertOnlySelected("Algebra", 3)
  }

  @Test
  fun trackedSubjectWithoutAStoredPriority_enablesSave_andSaveStoresTheDefault() = runTest {
    // E.g. tracked before priorities existed, or by a schedule import.
    seedTracked("Algebra")
    launch()
    priorityLabel("Algebra").performScrollTo().assertTextEquals(label(3))
    assertNull(storedPriority("Algebra"))

    composeTestRule.onNodeWithTag(Tags.SAVE_BUTTON).assertIsEnabled().performClick()

    assertEquals(3, storedPriority("Algebra"))
    assertEquals(1, saved)
  }

  @Test
  fun trackedSubjectsWithStoredPriorities_leaveSaveDisabledUntilSomethingChanges() = runTest {
    seedTracked("Algebra", priority = 2)
    seedTracked("Biology", priority = 5)
    launch()

    composeTestRule.onNodeWithTag(Tags.SAVE_BUTTON).assertIsNotEnabled()
  }

  @Test
  fun newlyAddedSubject_startsAtPriorityThree() {
    launch()

    addSubject("Chemistry")

    priorityLabel("Chemistry").performScrollTo().assertTextEquals(label(3))
    assertOnlySelected("Chemistry", 3)
  }

  @Test
  fun untrackedCard_showsNotTracked_andHidesThePriorityButtons() = runTest {
    tracked.saveDecisions(userId, mapOf("Algebra" to false))
    launch()

    notTrackedLabel("Algebra")
        .performScrollTo()
        .assertTextEquals(context.getString(R.string.preferences_subjects_not_tracked))
    priorityLabel("Algebra").assertDoesNotExist()
    composeTestRule.onNodeWithTag(Tags.subjectPriorityRow("Algebra")).assertDoesNotExist()
  }

  @Test
  fun tappingAButton_updatesTheCardAndEnablesSave_butStoresNothingUntilSave() = runTest {
    seedTracked("Algebra", priority = 4)
    launch()
    composeTestRule.onNodeWithTag(Tags.SAVE_BUTTON).assertIsNotEnabled()

    button("Algebra", 5).activate()

    priorityLabel("Algebra").assertTextEquals(label(5))
    assertOnlySelected("Algebra", 5)
    composeTestRule.onNodeWithTag(Tags.subjectCard("Algebra")).assertIsOn()
    composeTestRule.onNodeWithTag(Tags.SAVE_BUTTON).assertIsEnabled()
    assertEquals(4, storedPriority("Algebra"))
    assertEquals(0, saved)
  }

  @Test
  fun save_storesTheChosenPriorityAndThenLeavesTheScreen() = runTest {
    seedTracked("Algebra", priority = 4)
    launch()

    button("Algebra", 1).activate()
    composeTestRule.onNodeWithTag(Tags.SAVE_BUTTON).assertIsEnabled().performClick()

    assertEquals(1, storedPriority("Algebra"))
    assertEquals(1, saved)
  }

  @Test
  fun save_storesTheDefaultPriorityOfSubjectsTheStudentDidNotRate() = runTest {
    seedTracked("Algebra")
    launch()
    addSubject("Chemistry")

    composeTestRule.onNodeWithTag(Tags.SAVE_BUTTON).assertIsEnabled().performClick()

    assertEquals(3, storedPriority("Algebra"))
    assertEquals(3, storedPriority("Chemistry"))
    assertEquals(1, saved)
  }

  @Test
  fun untrackingAndRetracking_restoresThePriorityOnTheCard() = runTest {
    seedTracked("Algebra", priority = 5)
    launch()

    composeTestRule.onNodeWithTag(Tags.subjectCard("Algebra")).activate()

    priorityLabel("Algebra").assertDoesNotExist()
    composeTestRule.onNodeWithTag(Tags.subjectPriorityRow("Algebra")).assertDoesNotExist()

    composeTestRule.onNodeWithTag(Tags.subjectCard("Algebra")).activate()

    priorityLabel("Algebra").performScrollTo().assertTextEquals(label(5))
    assertOnlySelected("Algebra", 5)
  }

  @Test
  fun save_whenAPriorityCannotBeStored_showsAnErrorStaysOpenAndKeepsTheDraft() = runTest {
    seedTracked("Algebra", priority = 2)
    val flaky = FlakyPriorityRepository().apply { failPriorities = true }
    launch(flaky)

    button("Algebra", 5).activate()
    composeTestRule.onNodeWithTag(Tags.SAVE_BUTTON).assertIsEnabled().performClick()

    composeTestRule
        .onNodeWithTag(Tags.SUBJECTS_SAVE_ERROR)
        .assertIsDisplayed()
        .assertTextEquals(context.getString(R.string.preferences_subjects_save_failed))
    assertEquals(0, saved)
    assertEquals(2, storedPriority("Algebra"))
    priorityLabel("Algebra").performScrollTo().assertTextEquals(label(5))
    assertOnlySelected("Algebra", 5)

    // Retrying works once the storage is back, without choosing again.
    flaky.failPriorities = false
    composeTestRule.onNodeWithTag(Tags.SAVE_BUTTON).assertIsEnabled().performClick()

    assertEquals(5, storedPriority("Algebra"))
    assertEquals(1, saved)
  }

  @Test
  fun withoutTappingSave_neitherTheChosenNorTheDefaultPrioritiesAreStored() = runTest {
    seedTracked("Algebra", priority = 2)
    tracked.saveDecisions(userId, mapOf("Biology" to true))
    launch()

    button("Algebra", 4).activate()

    priorityLabel("Algebra").assertTextEquals(label(4))
    priorityLabel("Biology").performScrollTo().assertTextEquals(label(3))
    // The card shows the draft, but the repository still holds the old state.
    assertEquals(2, storedPriority("Algebra"))
    assertNull(storedPriority("Biology"))
    assertEquals(0, saved)
  }
}
