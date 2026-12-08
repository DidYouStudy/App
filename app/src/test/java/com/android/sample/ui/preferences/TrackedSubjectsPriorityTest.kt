// Co-authored-by: Claude Sonnet 5.5
package com.android.sample.ui.preferences

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.sample.R
import com.android.sample.model.subject.SubjectPriority
import com.android.sample.ui.preferences.PreferencesScreenTestTags as Tags
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Checks the "Priority N of 5" label and the 1 to 5 priority buttons of [TrackedSubjectsSection] on
 * their own, with a small stand-in for the owner that keeps the draft like the ViewModel does.
 */
@RunWith(AndroidJUnit4::class)
class TrackedSubjectsPriorityTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val context = ApplicationProvider.getApplicationContext<Context>()
  private val reported = mutableListOf<Pair<String, Int>>()

  @Before
  fun setUp() {
    reported.clear()
  }

  /** The section inside a scrollable column, holding the subjects as the screen's owner would. */
  @Composable
  private fun SectionHarness(initial: List<TrackedSubjectItem>) {
    var items by remember { mutableStateOf(initial) }
    Column(Modifier.verticalScroll(rememberScrollState())) {
      TrackedSubjectsSection(
          subjects = items,
          onAdd = { true },
          onToggle = { spelling ->
            items = items.map {
              if (it.spelling == spelling) it.copy(tracked = !it.tracked) else it
            }
          },
          onPriorityChange = { spelling, priority ->
            reported += spelling to priority.value
            items = items.map { if (it.spelling == spelling) it.copy(priority = priority) else it }
          },
      )
    }
  }

  private fun setSection(vararg items: TrackedSubjectItem, fontScale: Float? = null) {
    composeTestRule.setContent {
      val base = LocalDensity.current
      val density = if (fontScale == null) base else Density(base.density, fontScale)
      CompositionLocalProvider(LocalDensity provides density) {
        MaterialTheme { SectionHarness(items.toList()) }
      }
    }
  }

  private fun label(priority: Int) =
      context.getString(
          R.string.preferences_subjects_priority_label,
          priority,
          SubjectPriority.MAX,
      )

  private fun description(priority: Int) =
      context.getString(
          R.string.preferences_subjects_priority_option_description,
          priority,
          SubjectPriority.MAX,
      )

  private val notTracked = context.getString(R.string.preferences_subjects_not_tracked)

  private fun button(subject: String, priority: Int) =
      composeTestRule.onNodeWithTag(Tags.subjectPriorityButton(subject, priority))

  // The labels sit inside the card header, whose semantics are merged into one node (the
  // checkbox), so they can only be found by their own tag in the unmerged tree.
  private fun priorityLabel(subject: String) =
      composeTestRule.onNodeWithTag(Tags.subjectPriorityLabel(subject), useUnmergedTree = true)

  private fun notTrackedLabel(subject: String) =
      composeTestRule.onNodeWithTag(Tags.subjectNotTrackedLabel(subject), useUnmergedTree = true)

  private fun SemanticsNodeInteraction.tap() = performScrollTo().performClick()

  private fun assertOnlySelected(subject: String, selected: Int) {
    SubjectPriority.ALL.forEach {
      val node = button(subject, it.value).performScrollTo()
      if (it.value == selected) node.assertIsSelected() else node.assertIsNotSelected()
    }
  }

  @Test
  fun trackedCard_showsTheLabelAndOneButtonPerPriority_withTheCurrentOneSelected() {
    setSection(TrackedSubjectItem("Algebra", tracked = true, priority = SubjectPriority(4)))

    priorityLabel("Algebra").performScrollTo().assertIsDisplayed().assertTextEquals(label(4))
    composeTestRule.onNodeWithTag(Tags.subjectPriorityRow("Algebra")).assertIsDisplayed()
    assertEquals(SubjectPriority.MAX, SubjectPriority.ALL.size)
    SubjectPriority.ALL.forEach {
      button("Algebra", it.value).performScrollTo().assertIsDisplayed()
    }
    assertOnlySelected("Algebra", 4)
    notTrackedLabel("Algebra").assertDoesNotExist()
  }

  @Test
  fun trackedCard_withTheDefaultPriority_showsPriorityThreeOfFive() {
    setSection(TrackedSubjectItem("Algebra", tracked = true))

    priorityLabel("Algebra").performScrollTo().assertTextEquals(label(3))
    assertOnlySelected("Algebra", 3)
  }

  @Test
  fun tappingAButton_updatesTheLabelAndTheSelectedState_andReportsTheChoice() {
    setSection(TrackedSubjectItem("Algebra", tracked = true, priority = SubjectPriority(4)))

    button("Algebra", 2).tap()

    priorityLabel("Algebra").assertTextEquals(label(2))
    assertOnlySelected("Algebra", 2)
    assertEquals(listOf("Algebra" to 2), reported)

    button("Algebra", 5).tap()

    priorityLabel("Algebra").assertTextEquals(label(5))
    assertOnlySelected("Algebra", 5)
    assertEquals(listOf("Algebra" to 2, "Algebra" to 5), reported)
  }

  @Test
  fun everyPriorityFromOneToFive_canBeChosen() {
    setSection(TrackedSubjectItem("Algebra", tracked = true))

    SubjectPriority.ALL.forEach {
      button("Algebra", it.value).tap()
      priorityLabel("Algebra").assertTextEquals(label(it.value))
    }

    assertEquals(SubjectPriority.ALL.map { "Algebra" to it.value }, reported)
  }

  @Test
  fun tappingAButton_doesNotFlipTheCheckbox() {
    setSection(TrackedSubjectItem("Algebra", tracked = true))

    button("Algebra", 5).tap()

    composeTestRule.onNodeWithTag(Tags.subjectCard("Algebra")).assertIsOn()
  }

  @Test
  fun eachCardKeepsItsOwnPriority() {
    setSection(
        TrackedSubjectItem("Algebra", tracked = true, priority = SubjectPriority(1)),
        TrackedSubjectItem("Biology", tracked = true, priority = SubjectPriority(5)),
    )

    button("Biology", 2).tap()

    priorityLabel("Algebra").performScrollTo().assertTextEquals(label(1))
    priorityLabel("Biology").performScrollTo().assertTextEquals(label(2))
    assertOnlySelected("Algebra", 1)
    assertOnlySelected("Biology", 2)
  }

  @Test
  fun untrackedCard_showsNotTracked_andHidesTheLabelAndTheButtons() {
    setSection(TrackedSubjectItem("Algebra", tracked = false, priority = SubjectPriority(4)))

    notTrackedLabel("Algebra").performScrollTo().assertIsDisplayed().assertTextEquals(notTracked)
    priorityLabel("Algebra").assertDoesNotExist()
    composeTestRule.onNodeWithTag(Tags.subjectPriorityRow("Algebra")).assertDoesNotExist()
    SubjectPriority.ALL.forEach { button("Algebra", it.value).assertDoesNotExist() }
  }

  @Test
  fun unticking_hidesTheButtons_andReticking_restoresThePreviousPriority() {
    setSection(TrackedSubjectItem("Algebra", tracked = true, priority = SubjectPriority(5)))

    composeTestRule.onNodeWithTag(Tags.subjectCard("Algebra")).tap()

    notTrackedLabel("Algebra").assertTextEquals(notTracked)
    priorityLabel("Algebra").assertDoesNotExist()
    composeTestRule.onNodeWithTag(Tags.subjectPriorityRow("Algebra")).assertDoesNotExist()

    composeTestRule.onNodeWithTag(Tags.subjectCard("Algebra")).tap()

    priorityLabel("Algebra").performScrollTo().assertTextEquals(label(5))
    notTrackedLabel("Algebra").assertDoesNotExist()
    assertOnlySelected("Algebra", 5)
  }

  @Test
  fun buttons_haveAnAccessibleDescriptionAndRadioRole_andExposeTheSelectedState() {
    setSection(TrackedSubjectItem("Algebra", tracked = true, priority = SubjectPriority(2)))

    SubjectPriority.ALL.forEach {
      button("Algebra", it.value)
          .performScrollTo()
          .assertContentDescriptionEquals(description(it.value))
          .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))
    }
    assertOnlySelected("Algebra", 2)
  }

  @Test
  fun atTheLargestFontScale_theLabelAndAllButtonsStayReachableAndWorking() {
    setSection(
        TrackedSubjectItem("A subject with quite a long name", tracked = true),
        fontScale = LARGEST_FONT_SCALE,
    )

    priorityLabel("A subject with quite a long name")
        .performScrollTo()
        .assertIsDisplayed()
        .assertTextEquals(label(3))
    SubjectPriority.ALL.forEach {
      button("A subject with quite a long name", it.value).performScrollTo().assertIsDisplayed()
    }

    button("A subject with quite a long name", 1).tap()

    priorityLabel("A subject with quite a long name").assertTextEquals(label(1))
  }

  @Test
  fun preview_showsTrackedCardsWithTheirPrioritiesAndUntrackedOnes() {
    composeTestRule.setContent { TrackedSubjectsSectionPreview() }

    priorityLabel("Algebra").assertTextEquals(label(5))
    priorityLabel("CompSec").assertTextEquals(label(4))
    // No saved priority: the default is shown.
    priorityLabel("ModStoch").assertTextEquals(label(3))
    notTrackedLabel("Analysis").assertTextEquals(notTracked)
    notTrackedLabel("SwEnt").assertTextEquals(notTracked)
    composeTestRule.onNodeWithTag(Tags.subjectPriorityRow("SwEnt")).assertDoesNotExist()
  }

  private companion object {
    /** The largest font scale Android offers in its accessibility settings. */
    const val LARGEST_FONT_SCALE = 2f
  }
}
