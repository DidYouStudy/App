// Co-authored-by: Gemini 4 Neon
package com.android.sample.ui.theme

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.sample.model.event.EventType
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** Verifies that [EventType.labelRes] resolves every [EventType] to its expected UI label. */
@RunWith(AndroidJUnit4::class)
class EventTypeLabelTest {

  private val context: Context
    get() = ApplicationProvider.getApplicationContext()

  /** Ensures STUDY_SESSION and COURSE resolve to "Study session" and "Lecture". */
  @Test
  fun studySessionAndCourseResolveToExpectedLabels() {
    assertEquals("Study session", context.getString(EventType.STUDY_SESSION.labelRes()))
    assertEquals("Lecture", context.getString(EventType.COURSE.labelRes()))
  }

  /** Ensures every [EventType] maps to its expected localized display string. */
  @Test
  fun allEventTypesResolveToExpectedLabels() {
    val expectedLabels =
        mapOf(
            EventType.STUDY_SESSION to "Study session",
            EventType.COURSE to "Lecture",
            EventType.EXERCISE_SESSION to "Exercise session",
            EventType.LAB to "Lab",
            EventType.PROJECT to "Project",
            EventType.EXAM to "Exam",
            EventType.OTHER to "Other",
        )

    assertEquals(EventType.entries.toSet(), expectedLabels.keys)
    expectedLabels.forEach { (type, expected) ->
      assertEquals(expected, context.getString(type.labelRes()))
    }
  }
}
