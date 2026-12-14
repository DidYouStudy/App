// Co-authored-by: Gemini <noreply@google.com>
package com.android.sample.ui.sharedComponents

import android.content.Context
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.sample.R
import com.android.sample.ui.theme.DidYouStudyTheme
import com.android.sample.ui.theme.Dimens
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Unit tests for [CompactParticipantsPill]. */
@RunWith(AndroidJUnit4::class)
class CompactParticipantsPillTest {
  @get:Rule val composeTestRule = createComposeRule()

  @Test
  fun displaysPluralDescriptionAndInvokesOnClick() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    var clicks = 0

    composeTestRule.setContent {
      DidYouStudyTheme {
        CompactParticipantsPill(
            participantCount = 4,
            onClick = { clicks++ },
            modifier = Modifier.testTag(PILL_TAG),
        )
      }
    }

    composeTestRule
        .onNodeWithTag(PILL_TAG)
        .assertIsDisplayed()
        .assertContentDescriptionEquals(
            context.resources.getQuantityString(R.plurals.group_session_view_participants, 4, 4)
        )
        .assertHeightIsEqualTo(Dimens.actionButtonHeight)
        .performClick()

    assertEquals(1, clicks)
  }

  @Test
  fun supportsSingularCountAndCustomHeight() {
    val context = ApplicationProvider.getApplicationContext<Context>()

    composeTestRule.setContent {
      DidYouStudyTheme {
        CompactParticipantsPill(
            participantCount = 1,
            onClick = {},
            height = Dimens.cornerPill,
            modifier = Modifier.testTag(PILL_TAG),
        )
      }
    }

    composeTestRule
        .onNodeWithTag(PILL_TAG)
        .assertIsDisplayed()
        .assertContentDescriptionEquals(
            context.resources.getQuantityString(R.plurals.group_session_view_participants, 1, 1)
        )
        .assertHeightIsEqualTo(Dimens.cornerPill)
  }

  private companion object {
    const val PILL_TAG = "compact_participants_pill_test"
  }
}
