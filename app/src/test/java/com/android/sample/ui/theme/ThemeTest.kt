// Co-authored-by: Claude Sonnet 5.5
package com.android.sample.ui.theme

import androidx.activity.ComponentActivity
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.sample.model.event.EventType
import com.android.sample.model.settings.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Tests for the in-app theme choice: [LocalDarkTheme], [ThemeMode.isDark] and the event colors that
 * follow the choice made in [DidYouStudyTheme] instead of the device setting.
 *
 * Dynamic color is switched off wherever the theme is applied, so the tests do not depend on the
 * wallpaper colors of the emulated device. Robolectric runs in light mode unless a test asks for
 * the "night" qualifier, which is how the device setting is changed here.
 */
@RunWith(AndroidJUnit4::class)
class ThemeTest {
  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  // ---------------------------------------------------------------------------
  // LocalDarkTheme
  // ---------------------------------------------------------------------------

  @Test
  fun localDarkThemeIsNullOutsideTheTheme() {
    var value: Boolean? = true
    composeTestRule.setContent { value = LocalDarkTheme.current }
    composeTestRule.waitForIdle()

    assertNull(value)
  }

  @Test
  fun themeProvidesTheDarkChoice() {
    var value: Boolean? = null
    composeTestRule.setContent {
      DidYouStudyTheme(darkTheme = true, dynamicColor = false) { value = LocalDarkTheme.current }
    }
    composeTestRule.waitForIdle()

    assertEquals(true, value)
  }

  @Test
  fun themeProvidesTheLightChoice() {
    var value: Boolean? = null
    composeTestRule.setContent {
      DidYouStudyTheme(darkTheme = false, dynamicColor = false) { value = LocalDarkTheme.current }
    }
    composeTestRule.waitForIdle()

    assertEquals(false, value)
  }

  // ---------------------------------------------------------------------------
  // ThemeMode.isDark
  // ---------------------------------------------------------------------------

  @Test
  fun lightModeIsNeverDark() {
    assertEquals(false, resolve(ThemeMode.LIGHT))
  }

  @Test
  fun darkModeIsAlwaysDark() {
    assertEquals(true, resolve(ThemeMode.DARK))
  }

  @Test
  fun systemModeIsLightWhenTheDeviceIsLight() {
    assertEquals(false, resolve(ThemeMode.SYSTEM))
  }

  @Test
  @Config(qualifiers = "night")
  fun systemModeIsDarkWhenTheDeviceIsDark() {
    assertEquals(true, resolve(ThemeMode.SYSTEM))
  }

  @Test
  @Config(qualifiers = "night")
  fun lightModeStaysLightOnADarkDevice() {
    assertEquals(false, resolve(ThemeMode.LIGHT))
  }

  // ---------------------------------------------------------------------------
  // Event colors
  // ---------------------------------------------------------------------------

  @Test
  fun eventColorsFollowTheDarkChoiceOnALightDevice() {
    val colors = colorsInsideTheme(darkTheme = true)

    assertEquals(EventTypeStudySessionDark, colors.first)
    assertEquals(Color.White, colors.second)
  }

  @Test
  @Config(qualifiers = "night")
  fun eventColorsFollowTheLightChoiceOnADarkDevice() {
    val colors = colorsInsideTheme(darkTheme = false)

    assertEquals(EventTypeStudySession, colors.first)
    assertEquals(LIGHT_ON_EVENT_COLOR, colors.second)
  }

  @Test
  fun eventColorsFollowTheDeviceOutsideTheTheme() {
    var background: Color? = null
    var content: Color? = null
    composeTestRule.setContent {
      background = eventColor(EventType.STUDY_SESSION)
      content = onEventColor()
    }
    composeTestRule.waitForIdle()

    assertEquals(EventTypeStudySession, background)
    assertEquals(LIGHT_ON_EVENT_COLOR, content)
  }

  @Test
  @Config(qualifiers = "night")
  fun eventColorsFollowADarkDeviceOutsideTheTheme() {
    var background: Color? = null
    var content: Color? = null
    composeTestRule.setContent {
      background = eventColor(EventType.STUDY_SESSION)
      content = onEventColor()
    }
    composeTestRule.waitForIdle()

    assertEquals(EventTypeStudySessionDark, background)
    assertEquals(Color.White, content)
  }

  @Test
  fun everyEventTypeHasItsOwnLightAndDarkColor() {
    val light = mutableMapOf<EventType, Color>()
    val dark = mutableMapOf<EventType, Color>()
    composeTestRule.setContent {
      EventType.entries.forEach { type ->
        light[type] = eventColor(type, darkTheme = false)
        dark[type] = eventColor(type, darkTheme = true)
      }
    }
    composeTestRule.waitForIdle()

    assertEquals(
        mapOf(
            EventType.STUDY_SESSION to EventTypeStudySession,
            EventType.COURSE to EventTypeCourse,
            EventType.EXERCISE_SESSION to EventTypeExerciseSession,
            EventType.LAB to EventTypeLab,
            EventType.PROJECT to EventTypeProject,
            EventType.EXAM to EventTypeExam,
            EventType.OTHER to EventTypeOther,
        ),
        light,
    )
    assertEquals(
        mapOf(
            EventType.STUDY_SESSION to EventTypeStudySessionDark,
            EventType.COURSE to EventTypeCourseDark,
            EventType.EXERCISE_SESSION to EventTypeExerciseSessionDark,
            EventType.LAB to EventTypeLabDark,
            EventType.PROJECT to EventTypeProjectDark,
            EventType.EXAM to EventTypeExamDark,
            EventType.OTHER to EventTypeOtherDark,
        ),
        dark,
    )
    EventType.entries.forEach { assertNotEquals(light[it], dark[it]) }
  }

  @Test
  fun eventTypeExtensionsUseTheChosenTheme() {
    var background: Color? = null
    var content: Color? = null
    composeTestRule.setContent {
      DidYouStudyTheme(darkTheme = true, dynamicColor = false) {
        background = EventType.COURSE.color
        content = EventType.COURSE.onColor
      }
    }
    composeTestRule.waitForIdle()

    assertEquals(EventTypeCourseDark, background)
    assertEquals(Color.White, content)
  }

  // ---------------------------------------------------------------------------
  // Helpers
  // ---------------------------------------------------------------------------

  /** Resolves [mode] inside a composition, the way the app does at its root. */
  private fun resolve(mode: ThemeMode): Boolean? {
    var result: Boolean? = null
    composeTestRule.setContent { result = mode.isDark() }
    composeTestRule.waitForIdle()
    return result
  }

  /** Returns the study-session color and the content color read inside the theme. */
  private fun colorsInsideTheme(darkTheme: Boolean): Pair<Color?, Color?> {
    var background: Color? = null
    var content: Color? = null
    composeTestRule.setContent {
      DidYouStudyTheme(darkTheme = darkTheme, dynamicColor = false) {
        background = eventColor(EventType.STUDY_SESSION)
        content = onEventColor()
      }
    }
    composeTestRule.waitForIdle()
    return background to content
  }

  private companion object {
    /** Content color used on event colors in the light theme. */
    val LIGHT_ON_EVENT_COLOR = Color(0xFF1D1B20)
  }
}
