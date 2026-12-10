// Co-authored-by: Gemini AI Agent
// Co-authored-by: Claude Sonnet 5.5
package com.android.sample.ui.sharedComponents

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Unit tests for [SegmentedChoiceRow] and [segmentShape]. */
@RunWith(AndroidJUnit4::class)
class SegmentedChoiceRowTest {
  @get:Rule val composeTestRule = createComposeRule()

  private data class TestOption(val id: String, val label: String)

  private val testOptions =
      listOf(
          TestOption("1", "Option 1"),
          TestOption("2", "Option 2"),
          TestOption("3", "Option 3"),
      )

  @Test
  fun segmentedChoiceRowDisplaysAllItemsAndLabels() {
    composeTestRule.setContent {
      MaterialTheme {
        SegmentedChoiceRow(
            items = testOptions,
            isSelected = { it.id == "1" },
            onClick = {},
            label = { it.label },
            testTag = { "tag_${it.id}" },
            role = Role.RadioButton,
        )
      }
    }

    testOptions.forEach { option ->
      composeTestRule
          .onNodeWithTag("tag_${option.id}")
          .assertIsDisplayed()
          .assertTextEquals(option.label)
    }
  }

  @Test
  fun segmentedChoiceRowMarksSelectedOptionCorrectly() {
    composeTestRule.setContent {
      MaterialTheme {
        SegmentedChoiceRow(
            items = testOptions,
            isSelected = { it.id == "2" },
            onClick = {},
            label = { it.label },
            testTag = { "tag_${it.id}" },
            role = Role.RadioButton,
        )
      }
    }

    composeTestRule.onNodeWithTag("tag_1").assertIsNotSelected()
    composeTestRule.onNodeWithTag("tag_2").assertIsSelected()
    composeTestRule.onNodeWithTag("tag_3").assertIsNotSelected()
  }

  @Test
  fun segmentedChoiceRowTriggersOnClickWhenTapped() {
    var selectedId by mutableStateOf("1")

    composeTestRule.setContent {
      MaterialTheme {
        SegmentedChoiceRow(
            items = testOptions,
            isSelected = { it.id == selectedId },
            onClick = { selectedId = it.id },
            label = { it.label },
            testTag = { "tag_${it.id}" },
            role = Role.Checkbox,
        )
      }
    }

    composeTestRule.onNodeWithTag("tag_1").assertIsSelected()
    composeTestRule.onNodeWithTag("tag_2").performClick()
    composeTestRule.runOnIdle { assertEquals("2", selectedId) }
    composeTestRule.onNodeWithTag("tag_2").assertIsSelected()
    composeTestRule.onNodeWithTag("tag_1").assertIsNotSelected()
  }

  @Test
  fun segmentedChoiceRowDoesNotTriggerOnClickWhenDisabled() {
    var clickedOption: TestOption? = null

    composeTestRule.setContent {
      MaterialTheme {
        SegmentedChoiceRow(
            items = testOptions,
            isSelected = { false },
            onClick = { clickedOption = it },
            label = { it.label },
            testTag = { "tag_${it.id}" },
            role = Role.RadioButton,
            enabled = false,
        )
      }
    }

    composeTestRule.onNodeWithTag("tag_1").assertIsNotEnabled().performClick()
    composeTestRule.runOnIdle { assertEquals(null, clickedOption) }
  }

  @Test
  fun segmentShapeReturnsCircleShapeWhenSelected() {
    composeTestRule.setContent {
      val shape = segmentShape(index = 0, count = 3, selected = true)
      assertEquals(CircleShape, shape)
    }
  }

  /** Gives each fixed-width item its requested width and allows scrolling to later items. */
  @Test
  fun fixedWidthItemsHaveRequestedWidthAndCanScrollIntoView() {
    val manyOptions = (1..20).map { TestOption("$it", "Option $it") }
    composeTestRule.setContent {
      MaterialTheme {
        SegmentedChoiceRow(
            items = manyOptions,
            isSelected = { false },
            onClick = {},
            label = { it.label },
            testTag = { "tag_${it.id}" },
            role = Role.RadioButton,
            itemWidth = 80.dp,
        )
      }
    }

    manyOptions.forEach { option ->
      composeTestRule
          .onNodeWithTag("tag_${option.id}")
          .performScrollTo()
          .assertWidthIsEqualTo(80.dp)
    }
    composeTestRule
        .onNodeWithTag("tag_20")
        .performScrollTo()
        .assertIsDisplayed()
        .assertWidthIsEqualTo(80.dp)
  }

  /** Keeps default-width segments equally weighted when no fixed width is supplied. */
  @Test
  fun itemsWithoutFixedWidthRemainEqualWidth() {
    composeTestRule.setContent {
      MaterialTheme {
        SegmentedChoiceRow(
            items = testOptions,
            isSelected = { false },
            onClick = {},
            label = { it.label },
            testTag = { "tag_${it.id}" },
            role = Role.RadioButton,
        )
      }
    }

    val firstWidth =
        composeTestRule.onNodeWithTag("tag_1").getUnclippedBoundsInRoot().let { it.right - it.left }
    val secondWidth =
        composeTestRule.onNodeWithTag("tag_2").getUnclippedBoundsInRoot().let { it.right - it.left }
    val thirdWidth =
        composeTestRule.onNodeWithTag("tag_3").getUnclippedBoundsInRoot().let { it.right - it.left }

    assertEquals(firstWidth.value, secondWidth.value, 1f)
    assertEquals(firstWidth.value, thirdWidth.value, 1f)
  }

  /** Sets no accessibility description unless the caller asks for one. */
  @Test
  fun segmentedChoiceRowSetsNoContentDescriptionByDefault() {
    composeTestRule.setContent {
      MaterialTheme {
        SegmentedChoiceRow(
            items = testOptions,
            isSelected = { false },
            onClick = {},
            label = { it.label },
            testTag = { "tag_${it.id}" },
            role = Role.RadioButton,
        )
      }
    }

    testOptions.forEach { option ->
      composeTestRule
          .onNodeWithTag("tag_${option.id}")
          .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.ContentDescription))
    }
  }

  /** Describes each item with the supplied text and keeps the selected state. */
  @Test
  fun segmentedChoiceRowExposesTheContentDescriptionAndTheSelectedState() {
    composeTestRule.setContent {
      MaterialTheme {
        SegmentedChoiceRow(
            items = testOptions,
            isSelected = { it.id == "2" },
            onClick = {},
            label = { it.label },
            testTag = { "tag_${it.id}" },
            role = Role.RadioButton,
            contentDescription = { "Describe ${it.id}" },
        )
      }
    }

    testOptions.forEach { option ->
      composeTestRule
          .onNodeWithTag("tag_${option.id}")
          .assertContentDescriptionEquals("Describe ${option.id}")
    }
    composeTestRule.onNodeWithTag("tag_1").assertIsNotSelected()
    composeTestRule.onNodeWithTag("tag_2").assertIsSelected()
    composeTestRule.onNodeWithTag("tag_3").assertIsNotSelected()
  }

  /** Still reacts to taps when the items are described. */
  @Test
  fun segmentedChoiceRowWithContentDescriptionTriggersOnClickWhenTapped() {
    var selectedId by mutableStateOf("1")

    composeTestRule.setContent {
      MaterialTheme {
        SegmentedChoiceRow(
            items = testOptions,
            isSelected = { it.id == selectedId },
            onClick = { selectedId = it.id },
            label = { it.label },
            testTag = { "tag_${it.id}" },
            role = Role.RadioButton,
            contentDescription = { "Describe ${it.id}" },
        )
      }
    }

    composeTestRule.onNodeWithTag("tag_3").performClick()

    composeTestRule.runOnIdle { assertEquals("3", selectedId) }
    composeTestRule.onNodeWithTag("tag_3").assertIsSelected()
    composeTestRule.onNodeWithTag("tag_1").assertIsNotSelected()
  }

  /** An item whose description is null keeps its visible label as its accessible text. */
  @Test
  fun segmentedChoiceRowKeepsTheLabelForItemsWithoutADescription() {
    composeTestRule.setContent {
      MaterialTheme {
        SegmentedChoiceRow(
            items = testOptions,
            isSelected = { false },
            onClick = {},
            label = { it.label },
            testTag = { "tag_${it.id}" },
            role = Role.RadioButton,
            contentDescription = { if (it.id == "1") "Describe 1" else null },
        )
      }
    }

    composeTestRule.onNodeWithTag("tag_1").assertContentDescriptionEquals("Describe 1")
    composeTestRule
        .onNodeWithTag("tag_2")
        .assertTextEquals("Option 2")
        .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.ContentDescription))
  }
}
