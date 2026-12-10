// Co-authored-by: Copilot
package com.android.sample.ui.preferences

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.roundToInt

/** Covers the pinned Save button's appearance and input handling. */
@RunWith(AndroidJUnit4::class)
class PreferencesSaveButtonTest {
  @get:Rule val composeTestRule = createComposeRule()

  /**
   * Ensures the disabled Save surface hides and blocks a selected choice beneath it.
   */
  @Test
  fun disabledSaveButtonIsOpaqueAndBlocksTouchesToUnderlyingChoice() {
    var studyTimeToggleCalls = 0
    setPreferenceScreen(saveEnabled = false) { studyTimeToggleCalls++ }

    val underlyingChoice = composeTestRule.onNodeWithTag(Tags.STUDY_TIME_MORNING)
    val choiceCenter = underlyingChoice.fetchSemanticsNode().boundsInRoot.center
    val saveBounds =
        composeTestRule.onNodeWithTag(Tags.SAVE_BUTTON).fetchSemanticsNode().boundsInRoot
    assertTrue(
        "The selected choice must be beneath the disabled Save button in this layout",
        choiceCenter.x >= saveBounds.left &&
            choiceCenter.x <= saveBounds.right &&
            choiceCenter.y >= saveBounds.top &&
            choiceCenter.y <= saveBounds.bottom,
    )

    val screen = composeTestRule.onNodeWithTag(Tags.PREFERENCE_SCREEN)
    val pixelMap = screen.captureToImage().toPixelMap()
    val actualPixel = pixelMap[choiceCenter.x.roundToInt(), choiceCenter.y.roundToInt()]
    val expectedDisabledContainer = Color.Black.copy(alpha = 0.12f).compositeOver(Color.White)
    assertEquals(expectedDisabledContainer, actualPixel)

    underlyingChoice.performTouchInput { click() }
    assertEquals(0, studyTimeToggleCalls)
  }

  /** Ensures the enabled Save button uses the primary container rather than a tonal container. */
  @Test
  fun enabledSaveButtonUsesPrimaryContainerColor() {
    setPreferenceScreen(saveEnabled = true)

    val save = composeTestRule.onNodeWithTag(Tags.SAVE_BUTTON)
    val bounds = save.fetchSemanticsNode().boundsInRoot
    val pixelMap =
        composeTestRule.onNodeWithTag(Tags.PREFERENCE_SCREEN).captureToImage().toPixelMap()
    val sampleX = (bounds.left + bounds.width * 0.25f).roundToInt()
    val sampleY = bounds.center.y.roundToInt()

    assertEquals(Color.Blue, pixelMap[sampleX, sampleY])
  }

  /**
   * Composes the stateless screen at a compact height so the study-time choice sits behind Save.
   */
  private fun setPreferenceScreen(
      saveEnabled: Boolean,
      onStudyTimeToggle: (StudyTime) -> Unit = {},
  ) {
    composeTestRule.setContent {
      MaterialTheme(
          colorScheme =
              lightColorScheme(
                  background = Color.White,
                  primary = Color.Blue,
                  secondary = Color.Red,
                  onSurface = Color.Black,
              )
      ) {
        Box(Modifier.width(360.dp).height(330.dp)) {
          PreferenceScreenStateless(
              selectedStudyTimes = listOf(StudyTime.MORNING),
              selectedSessionLength = SessionLength.ONE_HOUR,
              selectedBreakDuration = BreakDuration.FIVE_MIN,
              selectedBreakFrequency = BreakFrequency.EVERY_30_MIN,
              onImportClick = {},
              onAddLocationClick = {},
              onStudyTimeToggle = onStudyTimeToggle,
              onSessionLengthSelect = {},
              onBreakDurationSelect = {},
              onBreakFrequencySelect = {},
              onSaveClick = {},
              saveEnabled = saveEnabled,
          )
        }
      }
    }
  }

  private companion object {
    val Tags = PreferencesScreenTestTags
  }
}
