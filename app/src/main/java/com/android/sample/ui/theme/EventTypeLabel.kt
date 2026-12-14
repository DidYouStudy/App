// Co-authored-by: Codex AI Agent
// Co-authored-by: Gemini 4 Neon
package com.android.sample.ui.theme

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.android.sample.R
import com.android.sample.model.event.EventType

/** Returns the string resource for this event type's localized display label. */
@StringRes
fun EventType.labelRes(): Int =
    when (this) {
      EventType.STUDY_SESSION -> R.string.event_type_study_session
      EventType.COURSE -> R.string.event_type_course
      EventType.EXERCISE_SESSION -> R.string.event_type_exercise_session
      EventType.LAB -> R.string.event_type_lab
      EventType.PROJECT -> R.string.event_type_project
      EventType.EXAM -> R.string.event_type_exam
      EventType.OTHER -> R.string.event_type_other
    }

/** Resolves this event type's localized display label for Compose UI. */
@Composable fun EventType.label(): String = stringResource(labelRes())

/** Returns the string resource for this event type's localized plural display label. */
@StringRes
fun EventType.pluralLabelRes(): Int =
    when (this) {
      EventType.STUDY_SESSION -> R.string.event_type_study_session_plural
      EventType.COURSE -> R.string.event_type_course_plural
      EventType.EXERCISE_SESSION -> R.string.event_type_exercise_session_plural
      EventType.LAB -> R.string.event_type_lab_plural
      EventType.PROJECT -> R.string.event_type_project_plural
      EventType.EXAM -> R.string.event_type_exam_plural
      EventType.OTHER -> R.string.event_type_other_plural
    }

/** Resolves this event type's localized plural display label for Compose UI. */
@Composable fun EventType.pluralLabel(): String = stringResource(pluralLabelRes())
