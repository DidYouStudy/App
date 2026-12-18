// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Gemini 4 Neon
package com.android.sample.ui.sharedComponents

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.sample.R
import com.android.sample.ui.theme.Dimens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Verifies chip sizing, scrolling, and text readability at large font scales. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h800dp")
class SegmentedChoiceRowLargeFontTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val timeLabels =
      listOf(
          R.string.group_session_filter_time_anytime,
          R.string.group_session_filter_time_within_one_hour,
          R.string.group_session_filter_time_today,
          R.string.group_session_filter_time_this_week,
      )

  private val typeLabels =
      listOf(
          R.string.group_session_filter_type_study,
          R.string.group_session_filter_type_lecture,
          R.string.group_session_filter_type_exercise,
          R.string.group_session_filter_type_lab,
          R.string.group_session_filter_type_project,
          R.string.group_session_filter_type_exam,
          R.string.group_session_filter_type_other,
      )

  /** Checks that every starting-time label stays on one readable line at font scale 2.0. */
  @Test
  fun equalWidthStartingTimeLabelsAreReadableAtLargeFontScale() {
    val labels = labelsFor(timeLabels)
    renderRow(labels, fontScale = 2f)

    labels.forEach { label ->
      composeTestRule.onNodeWithTag("chip_$label").performScrollTo().assertIsDisplayed()
      assertReadable(label)
    }
  }

  /** Checks that a fitting equal-width row exposes no horizontal scroll action. */
  @Test
  fun equalWidthStartingTimeRowDoesNotScrollWhenLabelsFit() {
    val labels = labelsFor(timeLabels)
    renderRow(labels, fontScale = 1f)

    composeTestRule.onAllNodes(hasScrollAction()).assertCountEquals(0)
  }

  /** Checks that an overflowing equal-width row exposes exactly one horizontal scroll action. */
  @Test
  fun equalWidthStartingTimeRowScrollsWhenLabelsOverflow() {
    val labels = labelsFor(timeLabels)
    renderRow(labels, fontScale = 2f)

    composeTestRule.onAllNodes(hasScrollAction()).assertCountEquals(1)
  }

  /** Checks that the last starting-time chip can be revealed and clicked at font scale 2.0. */
  @Test
  fun equalWidthStartingTimeLastChipScrollsIntoViewAndClicksAtLargeFontScale() {
    val labels = labelsFor(timeLabels)
    val clicked = mutableListOf<String>()
    renderRow(labels, fontScale = 2f, onClick = { clicked += it })

    val lastLabel = labels.last()
    composeTestRule
        .onNode(hasText(lastLabel), useUnmergedTree = true)
        .performScrollTo()
        .assertIsDisplayed()
        .performClick()
    composeTestRule.runOnIdle { assertEquals(listOf(lastLabel), clicked) }
  }

  /** Checks equal widths, total row width, and 40 dp height at the default font scale. */
  @Test
  fun equalWidthStartingTimeChipsKeepEqualWidthsAndDefaultHeight() {
    val labels = labelsFor(timeLabels)
    renderRow(labels, fontScale = 1f)

    val widthInDp = labels.map { chipWidthInDp(it) }
    val heightInDp = labels.map { chipHeightInDp(it) }
    val expectedGap = 2f
    val expectedRowWidth = 328f
    val expectedHeight = 40f
    val expectedWidth = (expectedRowWidth - expectedGap * (labels.size - 1)) / labels.size

    widthInDp.forEach { assertEquals(expectedWidth, it, 0.5f) }
    assertEquals(expectedRowWidth, widthInDp.sum() + expectedGap * (labels.size - 1), 1f)
    heightInDp.forEach { assertEquals(expectedHeight, it, 0.5f) }
  }

  /** Checks that every fixed-width session-type label stays readable at font scale 2.0. */
  @Test
  fun fixedWidthSessionTypeLabelsAreReadableAtLargeFontScale() {
    val labels = labelsFor(typeLabels)
    renderRow(labels, fontScale = 2f, itemWidth = Dimens.groupSessionFilterTypeChipWidth)

    labels.forEach { label ->
      composeTestRule.onNodeWithTag("chip_$label").performScrollTo().assertIsDisplayed()
      assertReadable(label)
    }
  }

  /** Checks that the last fixed-width session-type chip scrolls into view and is clickable. */
  @Test
  fun fixedWidthSessionTypeLastChipScrollsIntoViewAndClicks() {
    val labels = labelsFor(typeLabels)
    val clicked = mutableListOf<String>()
    renderRow(
        labels,
        fontScale = 2f,
        itemWidth = Dimens.groupSessionFilterTypeChipWidth,
        onClick = { clicked += it },
    )

    val lastLabel = labels.last()
    composeTestRule
        .onNodeWithTag("chip_$lastLabel")
        .performScrollTo()
        .assertIsDisplayed()
        .performClick()
    composeTestRule.runOnIdle { assertEquals(listOf(lastLabel), clicked) }
  }

  /** Checks that a fitting fixed-width row exposes no horizontal scroll action. */
  @Test
  fun fixedWidthSessionTypeRowDoesNotScrollWhenLabelsFit() {
    val labels = labelsFor(typeLabels.take(3))
    renderRow(labels, fontScale = 1f, itemWidth = Dimens.groupSessionFilterTypeChipWidth)

    composeTestRule.onAllNodes(hasScrollAction()).assertCountEquals(0)
  }

  /** Checks that every fixed-width session-type chip is 40 dp high at font scale 1.0. */
  @Test
  fun fixedWidthSessionTypeChipsKeepDefaultHeight() {
    val labels = labelsFor(typeLabels)
    renderRow(labels, fontScale = 1f, itemWidth = Dimens.groupSessionFilterTypeChipWidth)

    val heights = labels.map { chipHeightInDp(it, scroll = true) }
    val expectedHeight = 40f

    heights.forEach { assertEquals(expectedHeight, it, 0.5f) }
  }

  /**
   * Checks that session-type chips stay at least 85 dp wide at the default font scale, keeping the
   * 85 dp default for short labels and expanding for "Study session" so it stays readable.
   */
  @Test
  fun fixedWidthSessionTypeChipsKeepTheirDefaultWidth() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val studySessionLabel = context.getString(R.string.group_session_filter_type_study)
    val labels = labelsFor(typeLabels)
    renderRow(labels, fontScale = 1f, itemWidth = Dimens.groupSessionFilterTypeChipWidth)

    val expectedWidth = 85f
    labels.forEach { label ->
      val widthInDp = chipWidthInDp(label, scroll = true)
      if (label == studySessionLabel) {
        assertTrue(widthInDp > expectedWidth)
        assertReadable(label)
      } else {
        assertEquals(expectedWidth, widthInDp, 0.5f)
      }
    }
  }

  /** Checks that all equal-width chips have the same height at font scale 2.0. */
  @Test
  fun equalWidthStartingTimeChipsKeepEqualHeightsAtLargeFontScale() {
    val labels = labelsFor(timeLabels)
    renderRow(labels, fontScale = 2f)

    val heights = labels.map { chipHeightInDp(it) }

    assertTrue(heights.isNotEmpty())
    heights.forEach { assertEquals(heights.first(), it, 0.5f) }
  }

  /** Checks that all fixed-width chips have the same height at font scale 2.0. */
  @Test
  fun fixedWidthSessionTypeChipsKeepEqualHeightsAtLargeFontScale() {
    val labels = labelsFor(typeLabels)
    renderRow(labels, fontScale = 2f, itemWidth = Dimens.groupSessionFilterTypeChipWidth)

    val heights = labels.map { chipHeightInDp(it, scroll = true) }

    assertTrue(heights.isNotEmpty())
    heights.forEach { assertEquals(heights.first(), it, 0.5f) }
  }

  /** Resolves resource labels through the application context instead of hard-coding text. */
  private fun labelsFor(resources: List<Int>): List<String> {
    val context = ApplicationProvider.getApplicationContext<Context>()
    return resources.map(context::getString)
  }

  /** Returns a chip width in dp, optionally scrolling that chip into view. */
  private fun chipWidthInDp(label: String, scroll: Boolean = false): Float {
    val node = composeTestRule.onNodeWithTag("chip_$label")
    if (scroll) node.performScrollTo()
    val bounds = node.getBoundsInRoot()
    return (bounds.right - bounds.left).value
  }

  /** Returns a chip height in dp, optionally scrolling that chip into view. */
  private fun chipHeightInDp(label: String, scroll: Boolean = false): Float {
    val node = composeTestRule.onNodeWithTag("chip_$label")
    if (scroll) node.performScrollTo()
    val bounds = node.getBoundsInRoot()
    return (bounds.bottom - bounds.top).value
  }

  /** Renders one segmented row at the requested font scale and optional minimum item width. */
  private fun renderRow(
      labels: List<String>,
      fontScale: Float,
      itemWidth: Dp? = null,
      onClick: (String) -> Unit = {},
  ) {
    composeTestRule.setContent {
      val density = LocalDensity.current
      MaterialTheme {
        Box(Modifier.width(328.dp)) {
          CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
            TestRow(labels = labels, itemWidth = itemWidth, onClick = onClick)
          }
        }
      }
    }
  }

  /** Provides the public row API used by the tests without depending on filter-sheet callers. */
  @Composable
  private fun TestRow(labels: List<String>, itemWidth: Dp?, onClick: (String) -> Unit) {
    SegmentedChoiceRow(
        items = labels,
        isSelected = { false },
        onClick = onClick,
        label = { it },
        testTag = { "chip_$it" },
        role = Role.RadioButton,
        itemWidth = itemWidth,
    )
  }

  /** Asserts that a visible label occupies one line without visual overflow. */
  private fun assertReadable(label: String) {
    val results = mutableListOf<TextLayoutResult>()
    composeTestRule.onNode(hasText(label), useUnmergedTree = true).performSemanticsAction(
        SemanticsActions.GetTextLayoutResult
    ) {
      it(results)
    }
    assertEquals(1, results.size)
    val layout = results.single()
    assertEquals(1, layout.lineCount)
    assertFalse(layout.didOverflowHeight)
    assertEquals(label.length, layout.getLineEnd(0, visibleEnd = true))
    // Robolectric reports hasVisualOverflow for fitting text, so check natural-width layout
    // instead.
    assertTrue(
        layout.size.width + 1 >=
            kotlin.math.ceil(layout.multiParagraph.intrinsics.maxIntrinsicWidth)
    )
  }
}
