// Co-authored-by: Claude Sonnet 5.5
package com.android.sample.ui.sharedComponents

import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Checks the trash can button shared by the task and tracked subject lists. */
@RunWith(AndroidJUnit4::class)
class DeleteItemButtonTest {
  @get:Rule val composeTestRule = createComposeRule()

  // The button shows the given description and tag, and reports each tap once.
  @Test
  fun tap_callsOnClickOnceAndKeepsDescriptionAndModifier() {
    var clicks = 0
    composeTestRule.setContent {
      DeleteItemButton(
          onClick = { clicks++ },
          contentDescription = "Delete Algebra",
          modifier = Modifier.testTag("delete"),
      )
    }

    composeTestRule
        .onNodeWithTag("delete")
        .assertHasClickAction()
        .assertContentDescriptionEquals("Delete Algebra")
        .performClick()

    assertEquals(1, clicks)
  }
}
