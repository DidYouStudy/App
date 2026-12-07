// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.sample.ui.groupsession

import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Checks that callers can adjust the participants sheet from outside. */
@RunWith(AndroidJUnit4::class)
class GroupSessionParticipantsSheetModifierTest {
  @get:Rule val composeTestRule = createComposeRule()

  /** The caller's modifier reaches the bottom sheet. */
  @Test
  fun callerModifierIsAppliedToTheSheet() {
    composeTestRule.setContent {
      GroupSessionParticipantsSheet(
          state =
              GroupSessionParticipantsSheetState(
                  sessionSubject = "Physics",
                  participantCount = 0,
                  rows = emptyList(),
              ),
          onDismiss = {},
          modifier = Modifier.testTag(CALLER_TAG),
      )
    }

    composeTestRule.onNodeWithTag(CALLER_TAG).assertExists()
  }

  private companion object {
    const val CALLER_TAG = "callerTag"
  }
}
