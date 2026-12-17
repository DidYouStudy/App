// Co-authored-by: Gemini <noreply@google.com>
package com.android.sample.ui.sharedComponents

import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onChildren
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.sample.ui.theme.DidYouStudyTheme
import com.android.sample.ui.theme.Dimens
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Unit tests for [PagerIndicator]. */
@RunWith(AndroidJUnit4::class)
class PagerIndicatorTest {
  @get:Rule val composeTestRule = createComposeRule()

  /** Renders one dot per page and marks only the active page as selected with active dot size. */
  @Test
  fun rendersDotPerPageAndHighlightsCurrentPage() {
    composeTestRule.setContent {
      DidYouStudyTheme {
        PagerIndicator(
            pageCount = 3,
            currentPage = 1,
            modifier = Modifier.testTag(INDICATOR_TAG),
        )
      }
    }

    val indicator = composeTestRule.onNodeWithTag(INDICATOR_TAG).assertIsDisplayed()
    val dots = indicator.onChildren()
    dots.assertCountEquals(3)

    dots[0]
        .assertIsNotSelected()
        .assertWidthIsEqualTo(Dimens.pagerIndicatorInactiveDotSize)
        .assertHeightIsEqualTo(Dimens.pagerIndicatorInactiveDotSize)
    dots[1]
        .assertIsSelected()
        .assertWidthIsEqualTo(Dimens.pagerIndicatorActiveDotSize)
        .assertHeightIsEqualTo(Dimens.pagerIndicatorActiveDotSize)
    dots[2]
        .assertIsNotSelected()
        .assertWidthIsEqualTo(Dimens.pagerIndicatorInactiveDotSize)
        .assertHeightIsEqualTo(Dimens.pagerIndicatorInactiveDotSize)
  }

  /** Renders no dots when the page count is zero. */
  @Test
  fun zeroPageCountRendersNoDots() {
    composeTestRule.setContent {
      DidYouStudyTheme {
        PagerIndicator(
            pageCount = 0,
            currentPage = 0,
            modifier = Modifier.testTag(INDICATOR_TAG),
        )
      }
    }

    composeTestRule.onNodeWithTag(INDICATOR_TAG).onChildren().assertCountEquals(0)
  }

  private companion object {
    const val INDICATOR_TAG = "pager_indicator_test"
  }
}
